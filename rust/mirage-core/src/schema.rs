use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

/// Request options passed down to `cactus_describe`.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DescribeConfig {
    /// Confidence threshold for object detections (0.0..=1.0).
    #[serde(default = "default_conf")]
    pub conf: f32,
    /// Optional sections to request from Mirage, e.g. ["scene", "objects", "text", "relations"].
    #[serde(default = "default_sections")]
    pub sections: Vec<String>,
    /// Optional target language code (e.g. "tr", "en"). Empty means model default.
    #[serde(default)]
    pub language: Option<String>,
    /// Optional comma-separated hint keywords (useful for domain-specific items).
    #[serde(default)]
    pub keywords: Option<String>,
    /// Optional Mirage constrained form schema (enum/int/text/box fields).
    #[serde(default)]
    pub form: Option<Value>,
    /// Max side length for Mirage encoder (512 is native canvas).
    #[serde(default = "default_max_side")]
    pub max_side: u32,
    /// Apply gentle low-light contrast lift + unsharp sharpening before inference.
    #[serde(default = "default_true")]
    pub enhance: bool,
    /// Run 2x2 overlapping SAHI tile scan + NMS fusion for small objects & fine OCR.
    #[serde(default)]
    pub deep_scan: bool,
    /// Automatically re-crop & verify borderline or small detections from full-res source.
    #[serde(default = "default_true")]
    pub auto_refine: bool,
    /// Whether to include raw Mirage response under `raw_mirage`.
    #[serde(default)]
    pub include_raw: bool,
}

fn default_true() -> bool {
    true
}

fn default_conf() -> f32 {
    0.25
}

fn default_sections() -> Vec<String> {
    vec![
        "scene".to_string(),
        "objects".to_string(),
        "text".to_string(),
        "relations".to_string(),
    ]
}

fn default_max_side() -> u32 {
    crate::preprocess::MIRAGE_CANVAS_SIZE
}

impl Default for DescribeConfig {
    fn default() -> Self {
        Self {
            conf: default_conf(),
            sections: default_sections(),
            language: None,
            keywords: None,
            form: None,
            max_side: default_max_side(),
            enhance: true,
            deep_scan: false,
            auto_refine: true,
            include_raw: false,
        }
    }
}

impl DescribeConfig {
    /// Serializes the options subset expected by `cactus_describe`.
    pub fn to_cactus_options_json(&self) -> String {
        let mut map = serde_json::Map::new();
        map.insert("conf".to_string(), json!(self.conf.clamp(0.05, 0.99)));
        if !self.sections.is_empty() {
            map.insert("sections".to_string(), json!(self.sections));
        }
        if let Some(form) = &self.form {
            if form.is_object() {
                map.insert("form".to_string(), form.clone());
            }
        }
        Value::Object(map).to_string()
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DetectedObject {
    #[serde(skip_serializing_if = "Option::is_none")]
    pub track_id: Option<u32>,
    pub name: String,
    pub score: f32,
    /// Normalized [ymin, xmin, ymax, xmax] in 0..1000 space (Mirage convention).
    #[serde(skip_serializing_if = "Option::is_none")]
    pub bbox: Option<[f32; 4]>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DetectedText {
    pub line: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub confidence: Option<f32>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub bbox: Option<[f32; 4]>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SpatialRelation {
    pub subject: String,
    pub relation: String,
    pub object: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DetectionSummary {
    pub unique_labels: Vec<String>,
    pub label_counts: BTreeMap<String, usize>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub top_object: Option<String>,
    pub has_text: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InferenceMeta {
    pub model: String,
    pub engine: String,
    pub inference_ms: u64,
    pub preprocess_ms: u64,
    pub total_ms: u64,
    pub input_width: u32,
    pub input_height: u32,
    pub source_width: u32,
    pub source_height: u32,
    pub threads: i32,
    pub sharpness: f32,
    pub passes: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MirageResult {
    pub scene: String,
    pub object_count: usize,
    pub summary: DetectionSummary,
    pub objects: Vec<DetectedObject>,
    pub text: Vec<DetectedText>,
    pub relations: Vec<SpatialRelation>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub form: Option<Value>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub events: Vec<crate::tracker::WatchEvent>,
    pub meta: InferenceMeta,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub raw_mirage: Option<Value>,
}

/// Normalizes Mirage's raw JSON output into a stable, strongly-typed application JSON schema.
/// Handles minor schema variations across Mirage checkpoints gracefully.
pub fn normalize_mirage_json(
    raw_str: &str,
    min_conf: f32,
    meta: InferenceMeta,
    include_raw: bool,
) -> Result<MirageResult, serde_json::Error> {
    let raw: Value = serde_json::from_str(raw_str)?;

    let scene = raw
        .get("scene")
        .or_else(|| raw.get("description"))
        .or_else(|| raw.get("caption"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim()
        .to_string();

    let mut objects = Vec::new();
    if let Some(arr) = raw
        .get("objects")
        .or_else(|| raw.get("detections"))
        .and_then(Value::as_array)
    {
        for item in arr {
            let name = item
                .get("name")
                .or_else(|| item.get("label"))
                .or_else(|| item.get("class"))
                .and_then(Value::as_str)
                .unwrap_or("unknown")
                .trim()
                .to_string();
            let score = item
                .get("score")
                .or_else(|| item.get("confidence"))
                .or_else(|| item.get("conf"))
                .and_then(Value::as_f64)
                .map(|v| v as f32)
                .unwrap_or(1.0);
            if score < min_conf {
                continue;
            }
            let bbox = parse_bbox(item.get("bbox").or_else(|| item.get("box")));
            objects.push(DetectedObject {
                track_id: None,
                name,
                score,
                bbox,
            });
        }
    }
    objects.sort_by(|a, b| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
    });

    let mut label_counts: BTreeMap<String, usize> = BTreeMap::new();
    let mut unique_labels: Vec<String> = Vec::new();
    for obj in &objects {
        let entry = label_counts.entry(obj.name.clone()).or_insert(0);
        if *entry == 0 {
            unique_labels.push(obj.name.clone());
        }
        *entry += 1;
    }

    let mut text = Vec::new();
    if let Some(arr) = raw
        .get("text")
        .or_else(|| raw.get("ocr"))
        .and_then(Value::as_array)
    {
        for item in arr {
            if let Some(s) = item.as_str() {
                if !s.trim().is_empty() {
                    text.push(DetectedText {
                        line: s.trim().to_string(),
                        confidence: None,
                        bbox: None,
                    });
                }
            } else if let Some(obj) = item.as_object() {
                let line = obj
                    .get("line")
                    .or_else(|| obj.get("text"))
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .trim()
                    .to_string();
                if !line.is_empty() {
                    let confidence = obj
                        .get("confidence")
                        .or_else(|| obj.get("score"))
                        .and_then(Value::as_f64)
                        .map(|v| v as f32);
                    let bbox = parse_bbox(obj.get("bbox").or_else(|| obj.get("box")));
                    text.push(DetectedText {
                        line,
                        confidence,
                        bbox,
                    });
                }
            }
        }
    }

    let mut relations = Vec::new();
    if let Some(arr) = raw.get("relations").and_then(Value::as_array) {
        for item in arr {
            let subject = item
                .get("subject")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_string();
            let relation = item
                .get("relation")
                .or_else(|| item.get("predicate"))
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_string();
            let object = item
                .get("object")
                .and_then(Value::as_str)
                .unwrap_or("")
                .trim()
                .to_string();
            if !subject.is_empty() && !relation.is_empty() && !object.is_empty() {
                relations.push(SpatialRelation {
                    subject,
                    relation,
                    object,
                });
            }
        }
    }

    let form = raw.get("form").filter(|v| !v.is_null()).cloned();
    let summary = DetectionSummary {
        top_object: objects.first().map(|o| o.name.clone()),
        unique_labels,
        label_counts,
        has_text: !text.is_empty(),
    };

    let object_count = objects.len();
    Ok(MirageResult {
        scene,
        object_count,
        summary,
        objects,
        text,
        relations,
        form,
        events: Vec::new(),
        meta,
        raw_mirage: if include_raw { Some(raw) } else { None },
    })
}

fn parse_bbox(val: Option<&Value>) -> Option<[f32; 4]> {
    let arr = val?.as_array()?;
    if arr.len() != 4 {
        return None;
    }
    Some([
        arr[0].as_f64()? as f32,
        arr[1].as_f64()? as f32,
        arr[2].as_f64()? as f32,
        arr[3].as_f64()? as f32,
    ])
}
