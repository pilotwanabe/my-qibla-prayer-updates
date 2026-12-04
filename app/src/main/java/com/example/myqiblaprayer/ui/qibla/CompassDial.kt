package com.example.myqiblaprayer.ui.qibla

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myqiblaprayer.ui.theme.LocalAppPalette
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CompassDial(
    heading: Float,
    qiblaBearing: Float,
    aligned: Boolean,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val palette = LocalAppPalette.current
    val labelStyle = remember(palette.primaryInk) {
        TextStyle(color = palette.primaryInk, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
    val northStyle = remember(palette.accent) {
        TextStyle(color = palette.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f * 0.78f
        val ring = if (aligned) palette.aligned else palette.accent
        val tick = if (aligned) palette.aligned else palette.secondary

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.activePill, palette.background),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
        if (aligned) {
            drawCircle(
                color = palette.aligned.copy(alpha = 0.18f),
                radius = radius + 10.dp.toPx(),
                center = center,
            )
        }
        drawCircle(
            color = ring,
            radius = radius,
            center = center,
            style = Stroke(width = if (aligned) 4.dp.toPx() else 2.dp.toPx()),
        )

        rotate(degrees = -heading, pivot = center) {
            for (degree in 0 until 360 step 5) {
                val major = degree % 30 == 0
                val angle = Math.toRadians((degree - 90).toDouble())
                val outer = radius - 6.dp.toPx()
                val inner = outer - if (major) 16.dp.toPx() else 8.dp.toPx()
                drawLine(
                    color = if (degree == 0) palette.accent else tick.copy(alpha = if (major) 0.95f else 0.45f),
                    start = polar(center, angle, inner),
                    end = polar(center, angle, outer),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (label, bearing) ->
                val point = polar(center, Math.toRadians(bearing - 90.0), radius - 38.dp.toPx())
                val style = if (label == "N") northStyle else labelStyle
                val layout = textMeasurer.measure(label, style)
                rotate(degrees = heading, pivot = point) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            point.x - layout.size.width / 2f,
                            point.y - layout.size.height / 2f,
                        ),
                    )
                }
            }

            val qiblaAngle = Math.toRadians(qiblaBearing.toDouble() - 90.0)
            val markerRadius = radius - 8.dp.toPx()
            drawLine(
                color = palette.accent,
                start = center,
                end = polar(center, qiblaAngle, markerRadius - 18.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val marker = polar(center, qiblaAngle, markerRadius)
            drawKaaba(marker, 18.dp.toPx(), palette.accent, palette.kaabaBody)
        }

        val pointer = Path().apply {
            val tip = Offset(center.x, center.y - radius + 14.dp.toPx())
            moveTo(tip.x, tip.y)
            lineTo(center.x - 8.dp.toPx(), center.y - radius - 8.dp.toPx())
            lineTo(center.x + 8.dp.toPx(), center.y - radius - 8.dp.toPx())
            close()
        }
        drawPath(pointer, color = if (aligned) palette.aligned else palette.accent)
        drawCircle(color = if (aligned) palette.aligned else palette.accent, radius = 5.dp.toPx(), center = center)
        drawCircle(color = palette.background, radius = 2.5.dp.toPx(), center = center)
    }
}

private fun polar(center: Offset, radians: Double, radius: Float): Offset {
    return Offset(
        x = center.x + cos(radians).toFloat() * radius,
        y = center.y + sin(radians).toFloat() * radius,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKaaba(
    center: Offset,
    sizePx: Float,
    accent: Color,
    body: Color,
) {
    val topLeft = Offset(center.x - sizePx / 2f, center.y - sizePx / 2f)
    drawRect(color = body, topLeft = topLeft, size = Size(sizePx, sizePx))
    drawRect(
        color = accent,
        topLeft = topLeft,
        size = Size(sizePx, sizePx),
        style = Stroke(width = 1.6.dp.toPx()),
    )
    val bandY = center.y - sizePx * 0.18f
    drawLine(
        color = accent,
        start = Offset(center.x - sizePx / 2f, bandY),
        end = Offset(center.x + sizePx / 2f, bandY),
        strokeWidth = 2.dp.toPx(),
    )
}
