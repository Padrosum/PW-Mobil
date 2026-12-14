package com.padros.miragelens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padros.miragelens.model.DetectedObjectUi
import com.padros.miragelens.ui.theme.InkPrimary
import com.padros.miragelens.ui.theme.SignalOrange
import com.padros.miragelens.ui.theme.VoidBlack

/**
 * Optical reticle & technical bounding-box overlay (no rainbow neon, sharp corner ticks).
 * Tapping inside a box selects it; tapping empty space forwards tap coordinates for camera focus.
 */
@Composable
fun DetectionOverlay(
    objects: List<DetectedObjectUi>,
    selectedIndex: Int?,
    focusPoint: Offset?,
    showViewfinderTicks: Boolean,
    onSelectObject: (Int?) -> Unit,
    onTapEmpty: (Offset, Float, Float) -> Unit,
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

                    if (bestIdx != null) {
                        onSelectObject(bestIdx)
                    } else {
                        onSelectObject(null)
                        onTapEmpty(tapOffset, w, h)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Optical corner brackets (Leica / Zeiss viewfinder framing)
        if (showViewfinderTicks) {
            val inset = 14.dp.toPx()
            val arm = 16.dp.toPx()
            val strokeW = 1.25.dp.toPx()
            val bracketColor = InkPrimary.copy(alpha = 0.45f)

            // Top-left
            drawLine(bracketColor, Offset(inset, inset), Offset(inset + arm, inset), strokeW)
            drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + arm), strokeW)
            // Top-right
            drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset - arm, inset), strokeW)
            drawLine(bracketColor, Offset(w - inset, inset), Offset(w - inset, inset + arm), strokeW)
            // Bottom-left
            drawLine(bracketColor, Offset(inset, h - inset), Offset(inset + arm, h - inset), strokeW)
            drawLine(bracketColor, Offset(inset, h - inset), Offset(inset, h - inset - arm), strokeW)
            // Bottom-right
            drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), strokeW)
            drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), strokeW)

            // Subtle center crosshair
            val cx = w / 2f
            val cy = h / 2f
            val cross = 6.dp.toPx()
            val crossColor = InkPrimary.copy(alpha = 0.28f)
            drawLine(crossColor, Offset(cx - cross, cy), Offset(cx + cross, cy), 1.dp.toPx())
            drawLine(crossColor, Offset(cx, cy - cross), Offset(cx, cy + cross), 1.dp.toPx())
        }

        // Tap-to-focus indicator square
        focusPoint?.let { pt ->
            val half = 26.dp.toPx()
            drawRect(
                color = SignalOrange,
                topLeft = Offset(pt.x - half, pt.y - half),
                size = Size(half * 2, half * 2),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Detection boxes
        objects.forEachIndexed { idx, obj ->
            val bbox = obj.bbox ?: return@forEachIndexed
            val isSelected = selectedIndex == idx
            val boxColor = if (isSelected) SignalOrange else InkPrimary.copy(alpha = 0.88f)

            val top = (bbox[0] / 1000f).coerceIn(0f, 1f) * h
            val left = (bbox[1] / 1000f).coerceIn(0f, 1f) * w
            val bottom = (bbox[2] / 1000f).coerceIn(0f, 1f) * h
            val right = (bbox[3] / 1000f).coerceIn(0f, 1f) * w

            val boxW = (right - left).coerceAtLeast(6f)
            val boxH = (bottom - top).coerceAtLeast(6f)

            if (isSelected) {
                drawRect(
                    color = SignalOrange.copy(alpha = 0.12f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH)
                )
            }

            drawRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = Stroke(width = if (isSelected) 2.2.dp.toPx() else 1.25.dp.toPx())
            )

            // Sharp corner ticks on each detection box
            val tick = 7.dp.toPx().coerceAtMost(minOf(boxW, boxH) / 3f)
            val tickW = 2.4.dp.toPx()
            drawLine(boxColor, Offset(left, top), Offset(left + tick, top), tickW)
            drawLine(boxColor, Offset(left, top), Offset(left, top + tick), tickW)
            drawLine(boxColor, Offset(right, bottom), Offset(right - tick, bottom), tickW)
            drawLine(boxColor, Offset(right, bottom), Offset(right, bottom - tick), tickW)

            val trackPrefix = obj.trackId?.let { "#$it " } ?: ""
            val label = "$trackPrefix${obj.name.uppercase()} ${(obj.score * 100).toInt()}%"
            val layout = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = if (isSelected) VoidBlack else VoidBlack,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            val padX = 5.dp.toPx()
            val padY = 2.5.dp.toPx()
            val pillW = layout.size.width + padX * 2
            val pillH = layout.size.height + padY * 2
            val pillTop = (top - pillH).coerceAtLeast(0f)
            val pillLeft = left.coerceIn(0f, (w - pillW).coerceAtLeast(0f))

            drawRect(
                color = boxColor,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH)
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(pillLeft + padX, pillTop + padY)
            )
        }
    }
}
