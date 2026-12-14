use serde::{Deserialize, Serialize};

use crate::schema::DetectedObject;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WatchEvent {
    /// "entered" or "exited"
    pub kind: String,
    pub track_id: u32,
    pub name: String,
    pub score: f32,
}

#[derive(Debug, Clone)]
struct TrackEntry {
    id: u32,
    name: String,
    score: f32,
    bbox: [f32; 4],
    missed_frames: u32,
}

/// Lightweight IoU + EMA bounding-box tracker for smooth Live Scan overlays
/// and enter/exit Watcher events.
#[derive(Debug)]
pub struct ObjectTracker {
    next_id: u32,
    tracks: Vec<TrackEntry>,
    ema_alpha: f32,
    iou_threshold: f32,
    max_missed: u32,
}

impl Default for ObjectTracker {
    fn default() -> Self {
        Self {
            next_id: 1,
            tracks: Vec::new(),
            ema_alpha: 0.45,
            iou_threshold: 0.25,
            max_missed: 2,
        }
    }
}

impl ObjectTracker {
    pub fn reset(&mut self) {
        self.next_id = 1;
        self.tracks.clear();
    }

    /// Updates active tracks with detections from a new frame.
    /// Assigns stable `track_id`, smooths bounding boxes via EMA, and returns enter/exit events.
    pub fn update(&mut self, objects: &mut [DetectedObject]) -> Vec<WatchEvent> {
        let mut events = Vec::new();
        let mut matched_tracks = vec![false; self.tracks.len()];

        for obj in objects.iter_mut() {
            let Some(det_box) = obj.bbox else {
                continue;
            };

            // Find best matching existing track with same label (case-insensitive)
            let mut best_idx: Option<usize> = None;
            let mut best_iou = self.iou_threshold;

            for (idx, tr) in self.tracks.iter().enumerate() {
                if matched_tracks[idx] {
                    continue;
                }
                if !tr.name.eq_ignore_ascii_case(&obj.name) {
                    continue;
                }
                let iou = compute_iou(tr.bbox, det_box);
                if iou >= best_iou {
                    best_iou = iou;
                    best_idx = Some(idx);
                }
            }

            if let Some(idx) = best_idx {
                matched_tracks[idx] = true;
                let tr = &mut self.tracks[idx];
                tr.missed_frames = 0;
                tr.score = obj.score;
                let a = self.ema_alpha;
                for i in 0..4 {
                    tr.bbox[i] = a * det_box[i] + (1.0 - a) * tr.bbox[i];
                }
                obj.bbox = Some(tr.bbox);
                obj.track_id = Some(tr.id);
            } else {
                let id = self.next_id;
                self.next_id = self.next_id.wrapping_add(1).max(1);
                self.tracks.push(TrackEntry {
                    id,
                    name: obj.name.clone(),
                    score: obj.score,
                    bbox: det_box,
                    missed_frames: 0,
                });
                matched_tracks.push(true);
                obj.track_id = Some(id);
                events.push(WatchEvent {
                    kind: "entered".to_string(),
                    track_id: id,
                    name: obj.name.clone(),
                    score: obj.score,
                });
            }
        }

        // Age unmatched tracks and emit "exited" events once expired
        let mut keep = Vec::with_capacity(self.tracks.len());
        for (idx, mut tr) in self.tracks.drain(..).enumerate() {
            let was_matched = matched_tracks.get(idx).copied().unwrap_or(false);
            if was_matched {
                keep.push(tr);
            } else {
                tr.missed_frames += 1;
                if tr.missed_frames > self.max_missed {
                    events.push(WatchEvent {
                        kind: "exited".to_string(),
                        track_id: tr.id,
                        name: tr.name,
                        score: tr.score,
                    });
                } else {
                    keep.push(tr);
                }
            }
        }
        self.tracks = keep;
        events
    }
}

/// Computes IoU for `[ymin, xmin, ymax, xmax]` boxes.
pub fn compute_iou(a: [f32; 4], b: [f32; 4]) -> f32 {
    let inter_ymin = a[0].max(b[0]);
    let inter_xmin = a[1].max(b[1]);
    let inter_ymax = a[2].min(b[2]);
    let inter_xmax = a[3].min(b[3]);

    let inter_h = (inter_ymax - inter_ymin).max(0.0);
    let inter_w = (inter_xmax - inter_xmin).max(0.0);
    let inter_area = inter_h * inter_w;
    if inter_area <= 0.0 {
        return 0.0;
    }

    let area_a = (a[2] - a[0]).max(0.0) * (a[3] - a[1]).max(0.0);
    let area_b = (b[2] - b[0]).max(0.0) * (b[3] - b[1]).max(0.0);
    let union = area_a + area_b - inter_area;
    if union <= 0.0 {
        0.0
    } else {
        inter_area / union
    }
}
