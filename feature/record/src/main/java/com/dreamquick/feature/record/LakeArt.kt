package com.dreamquick.feature.record

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun MoonDisc(modifier: Modifier, recording: Boolean) {
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val light = Color(0xFFFFD698)
        drawCircle(
            brush = Brush.radialGradient(
                0f to light.copy(alpha = .36f),
                .45f to light.copy(alpha = .21f),
                .59f to light.copy(alpha = .07f),
                1f to light.copy(alpha = 0f),
                center = center, radius = radius * 2.1f,
            ),
            radius = radius * 2.1f,
        )
        drawCircle(light.copy(alpha = .16f), radius * 1.1f, style = Stroke(.7.dp.toPx()))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFFAE0),
                    if (recording) Color(0xFFFFD198) else Color(0xFFFFE5B3),
                    if (recording) Color(0xFFE9996F) else Color(0xFFEBBA7C),
                ),
                center = Offset(radius * .71f, radius * .58f),
                radius = radius * 1.65f,
            ),
            radius = radius,
        )
        drawCircle(Color(0xFFFFF7D5).copy(alpha = .78f), radius - .5.dp.toPx(), style = Stroke(1.dp.toPx()))
    }
}

/** No synthetic activity when the mic is silent. The image underneath already contains still water. */
@Composable
internal fun LakeReflection(modifier: Modifier, level: Float) {
    val amplitude by animateFloatAsState(level.coerceIn(0f, 1f), tween(88), label = "Sound reflection")
    Canvas(modifier) {
        val strength = amplitude
        if (strength <= .001f) return@Canvas
        val spread = size.minDimension * (.18f + strength * .45f)
        val light = Color(0xFFFFD99E)
        repeat(4) { index ->
            val width = spread * (.65f + index * .25f)
            val y = size.height * (.686f + index * .021f)
            val height = (2f + 3f * index + 5f * strength).dp.toPx()
            drawOval(
                color = light.copy(alpha = strength * (.72f - index * .12f)),
                topLeft = Offset(center.x - width / 2f, y - height / 2f),
                size = Size(width, height),
                style = Stroke((.6f + strength).dp.toPx()),
            )
        }
    }
}

internal enum class LakeMark { Moonrise, Settings, Mic, Stop, Write, Journal }

@Composable
internal fun LakeIcon(mark: LakeMark, diameter: Dp, color: Color) {
    Canvas(Modifier.size(diameter)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            val line = Stroke(width = if (mark == LakeMark.Mic) 1.6f else 1.45f, cap = StrokeCap.Round)
            fun segment(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = line.width, cap = StrokeCap.Round)
            }
            when (mark) {
                LakeMark.Moonrise -> {
                    drawArc(color, 180f, 180f, false, topLeft = Offset(5f, 3.5f), size = Size(14f, 14f))
                    segment(1.5f, 13.5f, 22.5f, 13.5f)
                    segment(5.5f, 16.8f, 17f, 16.8f)
                    segment(9.5f, 20f, 15f, 20f)
                }
                LakeMark.Settings -> {
                    segment(3f, 7.5f, 6f, 7.5f)
                    segment(11.4f, 7.5f, 21f, 7.5f)
                    drawCircle(color, 2.7f, Offset(8.7f, 7.5f), style = line)
                    segment(3f, 16.5f, 13f, 16.5f)
                    segment(18.4f, 16.5f, 21f, 16.5f)
                    drawCircle(color, 2.7f, Offset(15.7f, 16.5f), style = line)
                }
                LakeMark.Mic -> {
                    drawRoundRect(color, Offset(8.65f, 2f), Size(6.7f, 12f), CornerRadius(3.35f), style = line)
                    drawArc(color, 0f, 180f, false, topLeft = Offset(5f, 3.6f), size = Size(14f, 14f), style = line)
                    segment(12f, 17.6f, 12f, 21.7f)
                    segment(9f, 21.7f, 15f, 21.7f)
                }
                LakeMark.Stop -> drawRoundRect(color, Offset(4f, 4f), Size(16f, 16f), CornerRadius(3.3f))
                LakeMark.Write -> {
                    drawPath(
                        Path().apply {
                            moveTo(3.5f, 20.5f)
                            lineTo(4.7f, 15.5f)
                            lineTo(16.8f, 3.4f)
                            quadraticBezierTo(18.3f, 1.9f, 20.2f, 3.8f)
                            quadraticBezierTo(22.1f, 5.7f, 20.6f, 7.2f)
                            lineTo(8.5f, 19.3f)
                            close()
                        },
                        color, style = line,
                    )
                    segment(14.5f, 5.7f, 18.3f, 9.5f)
                    segment(13f, 20.5f, 21f, 20.5f)
                }
                LakeMark.Journal -> {
                    drawPath(
                        Path().apply {
                            moveTo(2.5f, 4.4f)
                            quadraticBezierTo(8f, 3f, 12f, 6.3f)
                            quadraticBezierTo(16f, 3f, 21.5f, 4.4f)
                            lineTo(21.5f, 18.6f)
                            quadraticBezierTo(16f, 17f, 12f, 20.5f)
                            quadraticBezierTo(8f, 17f, 2.5f, 18.6f)
                            close()
                        },
                        color, style = line,
                    )
                    segment(12f, 6.3f, 12f, 20f)
                }
            }
        }
    }
}
