package com.padros.miragelens.model

import org.json.JSONObject

data class DetectedObjectUi(
    val trackId: Int?,
    val name: String,
    val score: Float,
    /** Normalized [ymin, xmin, ymax, xmax] in 0..1000 Mirage coordinate space */
    val bbox: FloatArray?
)

data class DetectedTextUi(
    val line: String,
    val confidence: Float?
)

data class SpatialRelationUi(
    val subject: String,
    val relation: String,
    val obj: String
)

data class WatchEventUi(
    val kind: String, // "entered" or "exited"
    val trackId: Int,
    val name: String,
    val score: Float
)

data class InferenceMetaUi(
    val inferenceMs: Long,
    val preprocessMs: Long,
    val totalMs: Long,
    val inputWidth: Int,
    val inputHeight: Int,
    val threads: Int
)

data class DetectedBlockUi(
    val id: Int,
    val label: String,
    val score: Float,
    /** Normalized [ymin, xmin, ymax, xmax] in 0..1000 Mirage coordinate space */
    val bbox: FloatArray?,
    val description: String,
    val text: List<String> = emptyList()
)

data class MirageScanResult(
    val rawJson: String,
    val scene: String,
    val objects: List<DetectedObjectUi>,
    val blocks: List<DetectedBlockUi> = emptyList(),
    val text: List<DetectedTextUi>,
    val relations: List<SpatialRelationUi>,
    val events: List<WatchEventUi>,
    val formJson: String?,
    val meta: InferenceMetaUi?,
    val error: String? = null
)

object MirageJsonParser {
    fun parse(jsonText: String): MirageScanResult {
        return try {
            val root = JSONObject(jsonText)
            if (root.has("error")) {
                return MirageScanResult(
                    rawJson = jsonText,
                    scene = "",
                    objects = emptyList(),
                    text = emptyList(),
                    relations = emptyList(),
                    events = emptyList(),
                    formJson = null,
                    meta = null,
                    error = root.optString("error", "Bilinmeyen hata")
                )
            }

            val scene = root.optString("scene", "")

            val objects = buildList {
                val arr = root.optJSONArray("objects")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val bboxArr = item.optJSONArray("bbox")
                        val bbox = if (bboxArr != null && bboxArr.length() == 4) {
                            floatArrayOf(
                                bboxArr.optDouble(0).toFloat(),
                                bboxArr.optDouble(1).toFloat(),
                                bboxArr.optDouble(2).toFloat(),
                                bboxArr.optDouble(3).toFloat()
                            )
                        } else null
                        val tid = if (item.has("track_id") && !item.isNull("track_id")) {
                            item.optInt("track_id")
                        } else null
                        add(
                            DetectedObjectUi(
                                trackId = tid,
                                name = item.optString("name", "unknown"),
                                score = item.optDouble("score", 0.0).toFloat(),
                                bbox = bbox
                            )
                        )
                    }
                }
            }

            val text = buildList {
                val arr = root.optJSONArray("text")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val line = item.optString("line", "").trim()
                        if (line.isNotEmpty()) {
                            val conf = if (item.has("confidence") && !item.isNull("confidence")) {
                                item.optDouble("confidence").toFloat()
                            } else null
                            add(DetectedTextUi(line = line, confidence = conf))
                        }
                    }
                }
            }

            val relations = buildList {
                val arr = root.optJSONArray("relations")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        add(
                            SpatialRelationUi(
                                subject = item.optString("subject", ""),
                                relation = item.optString("relation", ""),
                                obj = item.optString("object", "")
                            )
                        )
                    }
                }
            }

            val events = buildList {
                val arr = root.optJSONArray("events")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        add(
                            WatchEventUi(
                                kind = item.optString("kind", ""),
                                trackId = item.optInt("track_id", 0),
                                name = item.optString("name", ""),
                                score = item.optDouble("score", 0.0).toFloat()
                            )
                        )
                    }
                }
            }

            val formJson = if (root.has("form") && !root.isNull("form")) {
                root.optJSONObject("form")?.toString(2) ?: root.opt("form")?.toString()
            } else null

            val metaObj = root.optJSONObject("meta")
            val meta = metaObj?.let {
                InferenceMetaUi(
                    inferenceMs = it.optLong("inference_ms", 0L),
                    preprocessMs = it.optLong("preprocess_ms", 0L),
                    totalMs = it.optLong("total_ms", 0L),
                    inputWidth = it.optInt("input_width", 0),
                    inputHeight = it.optInt("input_height", 0),
                    threads = it.optInt("threads", 6)
                )
            }

            val blocks = buildList {
                val arr = root.optJSONArray("blocks")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val bboxArr = item.optJSONArray("bbox")
                        val bbox = if (bboxArr != null && bboxArr.length() == 4) {
                            floatArrayOf(
                                bboxArr.optDouble(0).toFloat(),
                                bboxArr.optDouble(1).toFloat(),
                                bboxArr.optDouble(2).toFloat(),
                                bboxArr.optDouble(3).toFloat()
                            )
                        } else null
                        val lines = buildList {
                            val tArr = item.optJSONArray("text")
                            if (tArr != null) {
                                for (j in 0 until tArr.length()) {
                                    val s = tArr.optString(j, "").trim()
                                    if (s.isNotEmpty()) add(s)
                                }
                            }
                        }
                        add(
                            DetectedBlockUi(
                                id = item.optInt("id", i + 1),
                                label = item.optString("label", "blok"),
                                score = item.optDouble("score", 0.0).toFloat(),
                                bbox = bbox,
                                description = item.optString("description", "").trim(),
                                text = lines
                            )
                        )
                    }
                }
            }

            val pretty = root.toString(2)

            MirageScanResult(
                rawJson = pretty,
                scene = scene,
                objects = objects,
                blocks = blocks,
                text = text,
                relations = relations,
                events = events,
                formJson = formJson,
                meta = meta
            )
        } catch (e: Exception) {
            MirageScanResult(
                rawJson = jsonText,
                scene = "",
                objects = emptyList(),
                text = emptyList(),
                relations = emptyList(),
                events = emptyList(),
                formJson = null,
                meta = null,
                error = "JSON ayrıştırma hatası: ${e.message}"
            )
        }
    }
}
