use crate::schema::{DetectedObject, DetectedText};
use crate::tracker::compute_iou;

/// Tile specification in normalized `[ymin, xmin, ymax, xmax]` (0.0..=1.0) coordinates.
#[derive(Debug, Clone, Copy)]
pub struct TileRect {
    pub ymin: f32,
    pub xmin: f32,
    pub ymax: f32,
    pub xmax: f32,
}

/// Returns 4 overlapping 2x2 quadrants (14% overlap) for SAHI Deep Scan.
pub fn sahi_2x2_tiles() -> [TileRect; 4] {
    let hi = 0.57;
    let lo = 0.43;
    [
        TileRect { ymin: 0.0, xmin: 0.0, ymax: hi, xmax: hi },
        TileRect { ymin: 0.0, xmin: lo, ymax: hi, xmax: 1.0 },
        TileRect { ymin: lo, xmin: 0.0, ymax: 1.0, xmax: hi },
        TileRect { ymin: lo, xmin: lo, ymax: 1.0, xmax: 1.0 },
    ]
}

/// Projects a bounding box from tile-local `0..1000` space back into full-image `0..1000` space.
pub fn project_bbox_from_tile(local_bbox: [f32; 4], tile: TileRect) -> [f32; 4] {
    let tile_h = (tile.ymax - tile.ymin).max(0.01);
    let tile_w = (tile.xmax - tile.xmin).max(0.01);
    [
        ((tile.ymin + (local_bbox[0] / 1000.0) * tile_h) * 1000.0).clamp(0.0, 1000.0),
        ((tile.xmin + (local_bbox[1] / 1000.0) * tile_w) * 1000.0).clamp(0.0, 1000.0),
        ((tile.ymin + (local_bbox[2] / 1000.0) * tile_h) * 1000.0).clamp(0.0, 1000.0),
        ((tile.xmin + (local_bbox[3] / 1000.0) * tile_w) * 1000.0).clamp(0.0, 1000.0),
    ]
}

/// Class-aware Weighted Boxes Fusion / NMS for merging full-frame and 2x2 SAHI tile detections.
/// Overlapping boxes of the same label (IoU >= `iou_threshold`) are fused via confidence-weighted
/// averaging and receive a small multi-view consensus boost.
pub fn nms_merge_objects(mut objects: Vec<DetectedObject>, iou_threshold: f32) -> Vec<DetectedObject> {
    objects.sort_by(|a, b| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
    });

    let mut merged: Vec<DetectedObject> = Vec::new();
    let mut weights: Vec<f32> = Vec::new();

    for cand in objects {
        let Some(cand_box) = cand.bbox else {
            // Keep box-less entries if label isn't already present
            if !merged.iter().any(|m| m.name.eq_ignore_ascii_case(&cand.name)) {
                merged.push(cand);
                weights.push(1.0);
            }
            continue;
        };

        let mut matched_idx: Option<usize> = None;
        for (idx, existing) in merged.iter().enumerate() {
            if !existing.name.eq_ignore_ascii_case(&cand.name) {
                continue;
            }
            if let Some(ex_box) = existing.bbox {
                if compute_iou(ex_box, cand_box) >= iou_threshold {
                    matched_idx = Some(idx);
                    break;
                }
            }
        }

        if let Some(idx) = matched_idx {
            let ex = &mut merged[idx];
            let w_prev = weights[idx];
            let w_new = cand.score.max(0.05);
            let w_sum = w_prev + w_new;
            if let Some(ref mut ex_box) = ex.bbox {
                for i in 0..4 {
                    ex_box[i] = (ex_box[i] * w_prev + cand_box[i] * w_new) / w_sum;
                }
            }
            // Small multi-pass consensus boost, capped at 0.99
            ex.score = (ex.score.max(cand.score) + 0.04).min(0.99);
            weights[idx] = w_sum;
        } else {
            weights.push(cand.score.max(0.05));
            merged.push(cand);
        }
    }

    merged.sort_by(|a, b| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    merged
}

/// Deduplicates OCR lines across tiles (case-insensitive trimmed equality, keeping highest confidence).
pub fn dedup_text(lines: Vec<DetectedText>) -> Vec<DetectedText> {
    let mut out: Vec<DetectedText> = Vec::new();
    for item in lines {
        let norm = item.line.trim().to_lowercase();
        if norm.is_empty() {
            continue;
        }
        if let Some(existing) = out
            .iter_mut()
            .find(|e| e.line.trim().to_lowercase() == norm)
        {
            if item.confidence.unwrap_or(0.0) > existing.confidence.unwrap_or(0.0) {
                *existing = item;
            }
        } else {
            out.push(item);
        }
    }
    out
}

/// Returns area fraction (0.0..=1.0) of a normalized `0..1000` bbox.
pub fn bbox_area_fraction(bbox: [f32; 4]) -> f32 {
    let h = ((bbox[2] - bbox[0]) / 1000.0).max(0.0);
    let w = ((bbox[3] - bbox[1]) / 1000.0).max(0.0);
    (h * w).clamp(0.0, 1.0)
}
