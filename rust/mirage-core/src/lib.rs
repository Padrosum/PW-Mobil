pub mod ffi;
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

use crate::preprocess::{
    decode_and_prepare_rgb, decode_crop_and_prepare_rgb, yuv420_to_rgb_resized, PreparedRgb,
};
use crate::schema::{normalize_mirage_json, DescribeConfig, InferenceMeta, MirageResult};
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

/// Decodes an encoded image (JPEG/PNG/WebP), resizes for Mirage's 512px canvas,
/// runs on-device inference, and returns a normalized structured JSON result.
pub fn describe_encoded_image(
    encoded: &[u8],
    rotation_degrees: i32,
    config: &DescribeConfig,
) -> Result<MirageResult, MirageError> {
    let t0 = Instant::now();
    let prepared = decode_and_prepare_rgb(encoded, config.max_side, rotation_degrees)?;
    let preprocess_ms = t0.elapsed().as_millis() as u64;
    run_prepared(prepared, preprocess_ms, config, false)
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
}
