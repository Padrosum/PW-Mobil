package com.padros.miragelens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.model.DetectedObjectUi

private val BoxPalette = listOf(
    Color(0xFF34D399), // Emerald
    Color(0xFF38BDF8), // Cyan
    Color(0xFFFBBF24), // Amber
    Color(0xFFF472B6), // Pink
    Color(0xFFA78BFA), // Violet
    Color(0xFFFB7185)  // Rose
)

/**
 * Interactive bounding box overlay for Mirage's normalized [ymin, xmin, ymax, xmax] (0..1000) space.
 * Tapping a box selects that object for focused JSON inspection and 2-Pass Detail Crop re-scan.
 */
@Composable
fun DetectionOverlay(
    objects: List<DetectedObjectUi>,
    selectedIndex: Int?,
    onSelectObject: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(objects) {
                detectTapGestures { tapOffset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    if (w <= 0f || h <= 0f) return@detectTapGestures

                    val ny = (tapOffset.y / h) * 1000f
                    val nx = (tapOffset.x / w) * 1000f

                    // Pick the smallest bounding box containing the tap point
                    var bestIdx: Int? = null
                    var bestArea = Float.MAX_VALUE
                    objects.forEachIndexed { idx, obj ->
                        val b = obj.bbox ?: return@forEachIndexed
                        if (ny in b[0]..b[2] && nx in b[1]..b[3]) {
                            val area = (b[2] - b[0]) * (b[3] - b[1])
                            if (area < bestArea) {
                                bestArea = area
                                bestIdx = idx
                            }
                        }
                    }
                    onSelectObject(bestIdx)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        objects.forEachIndexed { idx, obj ->
            val bbox = obj.bbox ?: return@forEachIndexed
            val isSelected = selectedIndex == idx
            val color = if (isSelected) Color.White else BoxPalette[idx % BoxPalette.size]

            val top = (bbox[0] / 1000f).coerceIn(0f, 1f) * h
            val left = (bbox[1] / 1000f).coerceIn(0f, 1f) * w
            val bottom = (bbox[2] / 1000f).coerceIn(0f, 1f) * h
            val right = (bbox[3] / 1000f).coerceIn(0f, 1f) * w

            val boxW = (right - left).coerceAtLeast(4f)
            val boxH = (bottom - top).coerceAtLeast(4f)

            if (isSelected) {
                drawRoundRect(
                    color = Color(0xFF34D399).copy(alpha = 0.16f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }

            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = if (isSelected) 3.5.dp.toPx() else 2.2.dp.toPx())
            )

            val trackPrefix = obj.trackId?.let { "#$it " } ?: ""
            val label = "$trackPrefix${obj.name} ${(obj.score * 100).toInt()}%"
            val layout = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            val padX = 6.dp.toPx()
            val padY = 3.dp.toPx()
            val pillW = layout.size.width + padX * 2
            val pillH = layout.size.height + padY * 2
            val pillTop = (top - pillH - 2f).coerceAtLeast(0f)
            val pillLeft = left.coerceIn(0f, (w - pillW).coerceAtLeast(0f))

            drawRoundRect(
                color = color.copy(alpha = 0.94f),
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(pillLeft + padX, pillTop + padY)
            )
        }
    }
}
