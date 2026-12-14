package com.padros.miragelens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Draws Mirage's normalized [ymin, xmin, ymax, xmax] (0..1000) bounding boxes
 * over either live camera preview or a loaded/captured photo.
 */
@Composable
fun DetectionOverlay(
    objects: List<DetectedObjectUi>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        objects.forEachIndexed { idx, obj ->
            val bbox = obj.bbox ?: return@forEachIndexed
            val color = BoxPalette[idx % BoxPalette.size]

            // Mirage bbox convention: [ymin, xmin, ymax, xmax] in 0..1000
            val top = (bbox[0] / 1000f).coerceIn(0f, 1f) * h
            val left = (bbox[1] / 1000f).coerceIn(0f, 1f) * w
            val bottom = (bbox[2] / 1000f).coerceIn(0f, 1f) * h
            val right = (bbox[3] / 1000f).coerceIn(0f, 1f) * w

            val boxW = (right - left).coerceAtLeast(4f)
            val boxH = (bottom - top).coerceAtLeast(4f)

            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 2.5.dp.toPx())
            )

            val label = "${obj.name} ${(obj.score * 100).toInt()}%"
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
                color = color.copy(alpha = 0.92f),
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
