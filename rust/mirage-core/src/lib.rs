pub mod ffi;
pub mod fusion;
pub mod lan_server;
pub mod preprocess;
pub mod schema;
pub mod tracker;

#[cfg(target_os = "android")]
pub mod jni_bridge;

use std::fs;
use std::path::Path;
use std::sync::{Mutex, OnceLock};
use std::time::Instant;

use thiserror::Error;

use crate::fusion::{
    bbox_area_fraction, dedup_text, nms_merge_objects, project_bbox_from_tile, sahi_2x2_tiles,
};
use crate::preprocess::{
    crop_norm_and_prepare, decode_and_rotate, decode_crop_and_prepare_rgb, prepare_dynamic_image,
    yuv420_to_rgb_resized, PreparedRgb,
};
use crate::schema::{
    normalize_mirage_json, DescribeConfig, DetectionSummary, InferenceMeta, MirageResult,
};
use crate::tracker::ObjectTracker;

/// Default thread count tuned for Samsung Galaxy S25 (Snapdragon 8 Elite: 2 Prime + 6 Perf cores).
pub const S25_DEFAULT_THREADS: i32 = 6;

#[derive(Debug, Error)]
pub enum MirageError {
    #[error("Mirage model is not loaded yet")]
    NotLoaded,
    #[error("libcactus.a was not linked at build time (set CACTUS_LIB_DIR)")]
    NotLinked,
    #[error("invalid input: {0}")]
    InvalidInput(String),
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
    #[error("image decode error: {0}")]
    ImageDecode(String),
    #[error("cactus engine error: {0}")]
    Engine(String),
    #[error("JSON parse error: {0}")]
    Json(#[from] serde_json::Error),
}

struct EngineState {
    loaded: bool,
    threads: i32,
    out_buf: Vec<u8>,
    tracker: ObjectTracker,
}

impl Default for EngineState {
    fn default() -> Self {
        Self {
            loaded: false,
            threads: S25_DEFAULT_THREADS,
            out_buf: Vec::new(),
            tracker: ObjectTracker::default(),
        }
    }
}

static ENGINE: OnceLock<Mutex<EngineState>> = OnceLock::new();

fn engine() -> &'static Mutex<EngineState> {
    ENGINE.get_or_init(|| Mutex::new(EngineState::default()))
}

/// Loads `mirage.cact` weights from a file path and configures thread count.
pub fn init_model_from_file<P: AsRef<Path>>(path: P, threads: i32) -> Result<(), MirageError> {
    let bytes = fs::read(path)?;
    init_model_from_bytes(&bytes, threads)
}

/// Loads `mirage.cact` weights from memory bytes and configures thread count.
pub fn init_model_from_bytes(bytes: &[u8], threads: i32) -> Result<(), MirageError> {
    let mut guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    let t = if threads <= 0 {
        S25_DEFAULT_THREADS
    } else {
        threads.clamp(1, 16)
    };
    ffi::set_threads(t);
    ffi::load_model(bytes)?;
    guard.loaded = true;
    guard.threads = t;
    Ok(())
}

pub fn set_threads(threads: i32) {
    let mut guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    let t = threads.clamp(1, 16);
    ffi::set_threads(t);
    guard.threads = t;
}

pub fn is_model_loaded() -> bool {
    let guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    guard.loaded
}

pub fn reset_engine() {
    let mut guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    guard.tracker.reset();
    if guard.loaded {
        ffi::reset();
    }
}

pub fn reset_tracker() {
    let mut guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    guard.tracker.reset();
}

/// Decodes an encoded image (JPEG/PNG/WebP), optionally enhances contrast/sharpness,
/// runs Mirage inference, and when enabled performs 2x2 SAHI Deep Scan and/or Auto-Refine.
pub fn describe_encoded_image(
    encoded: &[u8],
    rotation_degrees: i32,
    config: &DescribeConfig,
) -> Result<MirageResult, MirageError> {
    let t0 = Instant::now();
    let decoded = decode_and_rotate(encoded, rotation_degrees)?;
    let prepared = prepare_dynamic_image(&decoded, config.max_side, config.enhance);
    let preprocess_ms = t0.elapsed().as_millis() as u64;

    let mut base = run_prepared(prepared, preprocess_ms, config, false)?;
    let mut total_passes = 1u32;

    // 1. Optional 2x2 overlapping SAHI Deep Scan (1 full frame + 4 quadrants -> NMS merge)
    if config.deep_scan && (decoded.width() > 640 || decoded.height() > 640) {
        let mut tile_cfg = config.clone();
        tile_cfg.form = None;
        tile_cfg.sections = vec!["objects".to_string(), "text".to_string()];

        let mut all_objects = base.objects.clone();
        let mut all_text = base.text.clone();
        let t_sahi = Instant::now();

        for tile in sahi_2x2_tiles() {
            let tile_prep = crop_norm_and_prepare(
                &decoded,
                tile.ymin,
                tile.xmin,
                tile.ymax,
                tile.xmax,
                0.0,
                config.max_side,
                config.enhance,
            );
            if let Ok(tile_res) = run_prepared(tile_prep, 0, &tile_cfg, false) {
                total_passes += 1;
                for mut obj in tile_res.objects {
                    if let Some(lb) = obj.bbox {
                        obj.bbox = Some(project_bbox_from_tile(lb, tile));
                    }
                    all_objects.push(obj);
                }
                for mut txt in tile_res.text {
                    if let Some(lb) = txt.bbox {
                        txt.bbox = Some(project_bbox_from_tile(lb, tile));
                    }
                    all_text.push(txt);
                }
            }
        }

        base.objects = nms_merge_objects(all_objects, 0.45);
        base.text = dedup_text(all_text);
        base.meta.inference_ms += t_sahi.elapsed().as_millis() as u64;
        base.meta.total_ms = base.meta.preprocess_ms + base.meta.inference_ms;
    }

    // 2. Optional Auto-Refine 2nd Pass for borderline (0.18..0.48) or small (<6% area) detections
    if config.auto_refine && !config.deep_scan && !base.objects.is_empty() {
        let mut refine_cfg = config.clone();
        refine_cfg.form = None;
        refine_cfg.conf = (config.conf * 0.85).clamp(0.10, 0.90);
        refine_cfg.sections = vec!["objects".to_string(), "text".to_string()];

        let candidates: Vec<usize> = base
            .objects
            .iter()
            .enumerate()
            .filter_map(|(idx, obj)| {
                let b = obj.bbox?;
                let area = bbox_area_fraction(b);
                let borderline = obj.score >= 0.18 && obj.score <= 0.48;
                let small = area > 0.002 && area < 0.06;
                if borderline || small {
                    Some(idx)
                } else {
                    None
                }
            })
            .take(3)
            .collect();

        if !candidates.is_empty() {
            let t_ref = Instant::now();
            let mut extra_text = base.text.clone();
            let mut drop_indices = Vec::new();

            for idx in candidates {
                let Some(orig_bbox) = base.objects[idx].bbox else {
                    continue;
                };
                let crop_prep = crop_norm_and_prepare(
                    &decoded,
                    (orig_bbox[0] / 1000.0).clamp(0.0, 1.0),
                    (orig_bbox[1] / 1000.0).clamp(0.0, 1.0),
                    (orig_bbox[2] / 1000.0).clamp(0.0, 1.0),
                    (orig_bbox[3] / 1000.0).clamp(0.0, 1.0),
                    0.15,
                    config.max_side,
                    config.enhance,
                );
                if let Ok(ref_res) = run_prepared(crop_prep, 0, &refine_cfg, false) {
                    total_passes += 1;
                    extra_text.extend(ref_res.text);
                    if let Some(best) = ref_res.objects.first() {
                        if best.score > base.objects[idx].score {
                            base.objects[idx].name = best.name.clone();
                            base.objects[idx].score = best.score;
                        } else if base.objects[idx].score < 0.30 && best.score < 0.25 {
                            drop_indices.push(idx);
                        }
                    } else if base.objects[idx].score < 0.28 {
                        drop_indices.push(idx);
                    }
                }
            }

            if !drop_indices.is_empty() {
                let mut i = 0usize;
                base.objects.retain(|_| {
                    let keep = !drop_indices.contains(&i);
                    i += 1;
                    keep
                });
            }
            base.text = dedup_text(extra_text);
            base.meta.inference_ms += t_ref.elapsed().as_millis() as u64;
            base.meta.total_ms = base.meta.preprocess_ms + base.meta.inference_ms;
        }
    }

    // Recompute summary & object_count after multi-pass fusion/refinement
    base.meta.passes = total_passes;
    recompute_summary(&mut base);

    if lan_server::is_running() {
        if let Ok(serialized) = serde_json::to_string(&base) {
            lan_server::publish_latest(&serialized);
        }
    }

    Ok(base)
}

fn recompute_summary(res: &mut MirageResult) {
    res.objects.sort_by(|a, b| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    let mut label_counts = std::collections::BTreeMap::new();
    let mut unique_labels = Vec::new();
    for obj in &res.objects {
        let entry = label_counts.entry(obj.name.clone()).or_insert(0);
        if *entry == 0 {
            unique_labels.push(obj.name.clone());
        }
        *entry += 1;
    }
    res.object_count = res.objects.len();
    res.summary = DetectionSummary {
        top_object: res.objects.first().map(|o| o.name.clone()),
        unique_labels,
        label_counts,
        has_text: !res.text.is_empty(),
    };
}

/// 2-Pass Detail Scan: crops the selected normalized `[ymin, xmin, ymax, xmax]` (0..1000) region
/// from the full-resolution image and runs Mirage on the zoomed crop.
pub fn describe_cropped_image(
    encoded: &[u8],
    rotation_degrees: i32,
    bbox_norm: [f32; 4],
    config: &DescribeConfig,
) -> Result<MirageResult, MirageError> {
    let t0 = Instant::now();
    let prepared = decode_crop_and_prepare_rgb(encoded, bbox_norm, config.max_side, rotation_degrees)?;
    let preprocess_ms = t0.elapsed().as_millis() as u64;
    run_prepared(prepared, preprocess_ms, config, false)
}

/// Directly converts a CameraX `YUV_420_888` frame to resized RGB24 and runs Mirage inference
/// with IoU + EMA object tracking and enter/exit Watcher events.
#[allow(clippy::too_many_arguments)]
pub fn describe_yuv420_frame(
    y_plane: &[u8],
    u_plane: &[u8],
    v_plane: &[u8],
    width: u32,
    height: u32,
    y_row_stride: u32,
    uv_row_stride: u32,
    uv_pixel_stride: u32,
    rotation_degrees: i32,
    config: &DescribeConfig,
) -> Result<MirageResult, MirageError> {
    let t0 = Instant::now();
    let prepared = yuv420_to_rgb_resized(
        y_plane,
        u_plane,
        v_plane,
        width,
        height,
        y_row_stride,
        uv_row_stride,
        uv_pixel_stride,
        rotation_degrees,
        config.max_side,
    )?;
    let preprocess_ms = t0.elapsed().as_millis() as u64;
    run_prepared(prepared, preprocess_ms, config, true)
}

fn run_prepared(
    prepared: PreparedRgb,
    preprocess_ms: u64,
    config: &DescribeConfig,
    enable_tracking: bool,
) -> Result<MirageResult, MirageError> {
    let mut guard = engine().lock().unwrap_or_else(|e| e.into_inner());
    if !guard.loaded {
        return Err(MirageError::NotLoaded);
    }

    let options_json = config.to_cactus_options_json();
    let t_inf = Instant::now();
    let raw_json = ffi::describe_rgb(
        &prepared.rgb,
        prepared.width,
        prepared.height,
        &options_json,
        config.language.as_deref(),
        config.keywords.as_deref(),
        &mut guard.out_buf,
    )?;
    let inference_ms = t_inf.elapsed().as_millis() as u64;

    let meta = InferenceMeta {
        model: "Cactus-Compute/mirage".to_string(),
        engine: "cactus-4.2.2".to_string(),
        inference_ms,
        preprocess_ms,
        total_ms: preprocess_ms + inference_ms,
        input_width: prepared.width,
        input_height: prepared.height,
        source_width: prepared.source_width,
        source_height: prepared.source_height,
        threads: guard.threads,
        sharpness: prepared.sharpness,
        passes: 1,
    };

    let mut result = normalize_mirage_json(&raw_json, config.conf, meta, config.include_raw)?;
    if enable_tracking {
        result.events = guard.tracker.update(&mut result.objects);
    }
    if lan_server::is_running() {
        if let Ok(serialized) = serde_json::to_string(&result) {
            lan_server::publish_latest(&serialized);
        }
    }
    Ok(result)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::preprocess::decode_and_prepare_rgb;
    use image::{ImageBuffer, Rgb};
    use std::io::Cursor;

    #[test]
    fn test_decode_and_resize_respects_canvas_limit() {
        let img: ImageBuffer<Rgb<u8>, Vec<u8>> =
            ImageBuffer::from_pixel(1024, 512, Rgb([20, 120, 220]));
        let mut buf = Cursor::new(Vec::new());
        img.write_to(&mut buf, image::ImageFormat::Png).unwrap();

        let prepared = decode_and_prepare_rgb(buf.get_ref(), 512, 90).unwrap();
        assert_eq!(prepared.source_width, 512);
        assert_eq!(prepared.source_height, 1024);
        assert_eq!(prepared.width, 256);
        assert_eq!(prepared.height, 512);
        assert_eq!(prepared.rgb.len(), (256 * 512 * 3) as usize);
    }

    #[test]
    fn test_yuv420_to_rgb_rotation_and_downscale() {
        let w = 640u32;
        let h = 480u32;
        let y = vec![200u8; (w * h) as usize];
        let u = vec![128u8; ((w / 2) * (h / 2)) as usize];
        let v = vec![128u8; ((w / 2) * (h / 2)) as usize];

        let prepared = yuv420_to_rgb_resized(&y, &u, &v, w, h, w, w / 2, 1, 90, 512).unwrap();
        assert_eq!(prepared.width, 384);
        assert_eq!(prepared.height, 512);
        // Neutral gray Y=200, U=128, V=128 -> RGB ~ (200, 200, 200)
        assert_eq!(prepared.rgb[0], 200);
        assert_eq!(prepared.rgb[1], 200);
        assert_eq!(prepared.rgb[2], 200);
    }

    #[test]
    fn test_normalize_mirage_json_filters_and_sorts() {
        let raw = r#"{
            "scene": "A wooden desk with a coffee mug and a laptop.",
            "objects": [
                {"name": "coffee mug", "score": 0.91, "bbox": [400, 120, 700, 320]},
                {"name": "laptop", "score": 0.96, "bbox": [100, 300, 800, 900]},
                {"name": "blurry pen", "score": 0.12, "bbox": [800, 50, 860, 140]}
            ],
            "text": [
                {"line": "SAMSUNG", "confidence": 0.95, "bbox": [120, 340, 160, 460]}
            ],
            "relations": [
                {"subject": "coffee mug", "relation": "to the left of", "object": "laptop"}
            ]
        }"#;

        let meta = InferenceMeta {
            model: "Cactus-Compute/mirage".into(),
            engine: "cactus-4.2.2".into(),
            inference_ms: 85,
            preprocess_ms: 6,
            total_ms: 91,
            input_width: 512,
            input_height: 384,
            source_width: 4000,
            source_height: 3000,
            threads: 6,
            sharpness: 42.5,
            passes: 1,
        };

        let result = normalize_mirage_json(raw, 0.25, meta, false).unwrap();
        assert_eq!(result.object_count, 2);
        assert_eq!(result.objects[0].name, "laptop");
        assert_eq!(result.objects[1].name, "coffee mug");
        assert_eq!(result.summary.top_object.as_deref(), Some("laptop"));
        assert_eq!(result.summary.label_counts.get("laptop"), Some(&1));
        assert!(result.summary.has_text);
        assert_eq!(result.text.len(), 1);
        assert_eq!(result.relations.len(), 1);
        assert!(result.raw_mirage.is_none());
    }

    #[test]
    fn test_describe_config_with_form_options() {
        let cfg = DescribeConfig {
            conf: 0.35,
            form: Some(serde_json::json!({
                "category": {"enum": ["electronics", "furniture", "other"]}
            })),
            ..DescribeConfig::default()
        };
        let encoded = cfg.to_cactus_options_json();
        let parsed: serde_json::Value = serde_json::from_str(&encoded).unwrap();
        assert!(parsed.get("form").is_some());
        assert!(parsed.get("sections").is_some());
    }

    #[test]
    fn test_tracker_smoothing_and_enter_exit_events() {
        use crate::schema::DetectedObject;
        let mut tracker = ObjectTracker::default();

        let mut frame1 = vec![DetectedObject {
            track_id: None,
            name: "mug".into(),
            score: 0.9,
            bbox: Some([100.0, 100.0, 300.0, 300.0]),
        }];
        let ev1 = tracker.update(&mut frame1);
        assert_eq!(frame1[0].track_id, Some(1));
        assert_eq!(ev1.len(), 1);
        assert_eq!(ev1[0].kind, "entered");

        // Slightly shifted box -> same track_id, EMA smoothed
        let mut frame2 = vec![DetectedObject {
            track_id: None,
            name: "mug".into(),
            score: 0.92,
            bbox: Some([120.0, 100.0, 320.0, 300.0]),
        }];
        let ev2 = tracker.update(&mut frame2);
        assert_eq!(frame2[0].track_id, Some(1));
        assert!(ev2.is_empty());
        assert!(frame2[0].bbox.unwrap()[0] > 100.0 && frame2[0].bbox.unwrap()[0] < 120.0);

        // Missing for > max_missed frames -> emits "exited"
        for _ in 0..2 {
            assert!(tracker.update(&mut []).is_empty());
        }
        let ev_exit = tracker.update(&mut []);
        assert_eq!(ev_exit.len(), 1);
        assert_eq!(ev_exit[0].kind, "exited");
        assert_eq!(ev_exit[0].track_id, 1);
    }

    #[test]
    fn test_decode_crop_region_zooms_selected_box() {
        let img: ImageBuffer<Rgb<u8>, Vec<u8>> =
            ImageBuffer::from_pixel(1000, 1000, Rgb([40, 200, 120]));
        let mut buf = Cursor::new(Vec::new());
        img.write_to(&mut buf, image::ImageFormat::Png).unwrap();

        let cropped = decode_crop_and_prepare_rgb(
            buf.get_ref(),
            [200.0, 200.0, 400.0, 400.0],
            512,
            0,
        )
        .unwrap();
        assert!(cropped.source_width > 200 && cropped.source_width < 300);
        assert_eq!(cropped.width, cropped.source_width);
    }

    #[test]
    fn test_sahi_tile_projection_and_nms_merge() {
        use crate::fusion::{dedup_text, nms_merge_objects, project_bbox_from_tile, sahi_2x2_tiles};
        use crate::schema::{DetectedObject, DetectedText};

        let tiles = sahi_2x2_tiles();
        // Bottom-right tile: [0.43..1.0, 0.43..1.0]; local [0, 0, 500, 500] -> ~[430, 430, 715, 715]
        let proj = project_bbox_from_tile([0.0, 0.0, 500.0, 500.0], tiles[3]);
        assert!((proj[0] - 430.0).abs() < 1.0);
        assert!((proj[2] - 715.0).abs() < 1.0);

        let merged = nms_merge_objects(
            vec![
                DetectedObject {
                    track_id: None,
                    name: "keys".into(),
                    score: 0.70,
                    bbox: Some([430.0, 430.0, 600.0, 600.0]),
                },
                DetectedObject {
                    track_id: None,
                    name: "keys".into(),
                    score: 0.80,
                    bbox: Some([435.0, 435.0, 605.0, 605.0]),
                },
                DetectedObject {
                    track_id: None,
                    name: "coin".into(),
                    score: 0.65,
                    bbox: Some([100.0, 100.0, 180.0, 180.0]),
                },
            ],
            0.45,
        );
        assert_eq!(merged.len(), 2);
        assert_eq!(merged[0].name, "keys");
        assert!(merged[0].score > 0.80);

        let texts = dedup_text(vec![
            DetectedText { line: "SAMSUNG".into(), confidence: Some(0.8), bbox: None },
            DetectedText { line: "samsung ".into(), confidence: Some(0.95), bbox: None },
        ]);
        assert_eq!(texts.len(), 1);
        assert_eq!(texts[0].confidence, Some(0.95));
    }

    #[test]
    fn test_auto_enhance_lifts_dark_image() {
        use crate::preprocess::auto_enhance_rgb;
        let mut dark = vec![30u8; 32 * 32 * 3];
        auto_enhance_rgb(&mut dark, 32, 32);
        assert!(dark[0] > 30);
    }
}
