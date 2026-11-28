package app.pult.remote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

enum class Glyph {
    Tv,
    Settings,
    Keyboard,
    Grid,
    Power,
    Back,
    Home,
    Play,
    Plus,
    Minus,
    Speaker,
    ChevronUp,
    ChevronDown,
    Bell,
    Source,
}

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.078f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(s * x, s * y)

        when (glyph) {
            Glyph.Tv -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(0.08f, 0.16f),
                    size = Size(s * 0.84f, s * 0.56f),
                    cornerRadius = CornerRadius(s * 0.1f, s * 0.1f),
                    style = stroke,
                )
                drawLine(tint, p(0.5f, 0.72f), p(0.5f, 0.82f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.32f, 0.84f), p(0.68f, 0.84f), stroke.width, StrokeCap.Round)
            }
            Glyph.Settings -> {
                drawCircle(color = tint, radius = s * 0.16f, center = p(0.5f, 0.5f), style = stroke)
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45.0) - 90.0)
                    val c = cos(angle).toFloat()
                    val n = sin(angle).toFloat()
                    drawLine(
                        tint,
                        p(0.5f + c * 0.28f, 0.5f + n * 0.28f),
                        p(0.5f + c * 0.44f, 0.5f + n * 0.44f),
                        stroke.width,
                        StrokeCap.Round,
                    )
                }
            }
            Glyph.Keyboard -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(0.08f, 0.22f),
                    size = Size(s * 0.84f, s * 0.56f),
                    cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                    style = stroke,
                )
                val keys = listOf(0.24f to 0.40f, 0.42f to 0.40f, 0.60f to 0.40f, 0.33f to 0.58f, 0.51f to 0.58f)
                keys.forEach { (x, y) ->
                    drawCircle(tint, radius = s * 0.045f, center = p(x, y))
                }
            }
            Glyph.Grid -> {
                for (row in 0..2) {
                    for (col in 0..2) {
                        drawCircle(
                            tint,
                            radius = s * 0.055f,
                            center = p(0.26f + col * 0.24f, 0.26f + row * 0.24f),
                        )
                    }
                }
            }
            Glyph.Power -> {
                drawArc(
                    color = tint,
                    startAngle = 130f,
                    sweepAngle = 280f,
                    useCenter = false,
                    topLeft = p(0.2f, 0.2f),
                    size = Size(s * 0.6f, s * 0.6f),
                    style = stroke,
                )
                drawLine(tint, p(0.5f, 0.12f), p(0.5f, 0.48f), stroke.width, StrokeCap.Round)
            }
            Glyph.Back -> {
                val path = Path().apply {
                    moveTo(s * 0.68f, s * 0.30f)
                    cubicTo(s * 0.78f, s * 0.30f, s * 0.78f, s * 0.62f, s * 0.48f, s * 0.62f)
                    lineTo(s * 0.30f, s * 0.62f)
                }
                drawPath(path, tint, style = stroke)
                drawLine(tint, p(0.42f, 0.48f), p(0.28f, 0.62f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.28f, 0.62f), p(0.44f, 0.76f), stroke.width, StrokeCap.Round)
            }
            Glyph.Home -> {
                val roof = Path().apply {
                    moveTo(s * 0.16f, s * 0.46f)
                    lineTo(s * 0.50f, s * 0.18f)
                    lineTo(s * 0.84f, s * 0.46f)
                }
                drawPath(roof, tint, style = stroke)
                drawRoundRect(
                    color = tint,
                    topLeft = p(0.28f, 0.46f),
                    size = Size(s * 0.44f, s * 0.36f),
                    cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
                    style = stroke,
                )
            }
            Glyph.Play -> {
                val triangle = Path().apply {
                    moveTo(s * 0.16f, s * 0.24f)
                    lineTo(s * 0.16f, s * 0.76f)
                    lineTo(s * 0.48f, s * 0.50f)
                    close()
                }
                drawPath(triangle, tint, style = stroke)
                drawLine(tint, p(0.64f, 0.26f), p(0.64f, 0.74f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.82f, 0.26f), p(0.82f, 0.74f), stroke.width, StrokeCap.Round)
            }
            Glyph.Plus -> {
                drawLine(tint, p(0.5f, 0.22f), p(0.5f, 0.78f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.22f, 0.5f), p(0.78f, 0.5f), stroke.width, StrokeCap.Round)
            }
            Glyph.Minus -> {
                drawLine(tint, p(0.22f, 0.5f), p(0.78f, 0.5f), stroke.width, StrokeCap.Round)
            }
            Glyph.Speaker -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(0.16f, 0.36f),
                    size = Size(s * 0.18f, s * 0.28f),
                    cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
                    style = stroke,
                )
                val cone = Path().apply {
                    moveTo(s * 0.34f, s * 0.38f)
                    lineTo(s * 0.52f, s * 0.24f)
                    lineTo(s * 0.52f, s * 0.76f)
                    lineTo(s * 0.34f, s * 0.62f)
                    close()
                }
                drawPath(cone, tint, style = stroke)
                drawArc(
                    color = tint,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = p(0.48f, 0.30f),
                    size = Size(s * 0.28f, s * 0.40f),
                    style = stroke,
                )
            }
            Glyph.ChevronUp -> chevron(tint, stroke, p(0.22f, 0.58f), p(0.50f, 0.32f), p(0.78f, 0.58f))
            Glyph.ChevronDown -> chevron(tint, stroke, p(0.22f, 0.42f), p(0.50f, 0.68f), p(0.78f, 0.42f))
            Glyph.Bell -> {
                val bell = Path().apply {
                    moveTo(s * 0.50f, s * 0.14f)
                    cubicTo(s * 0.30f, s * 0.14f, s * 0.24f, s * 0.38f, s * 0.24f, s * 0.56f)
                    lineTo(s * 0.18f, s * 0.68f)
                    lineTo(s * 0.82f, s * 0.68f)
                    lineTo(s * 0.76f, s * 0.56f)
                    cubicTo(s * 0.76f, s * 0.38f, s * 0.70f, s * 0.14f, s * 0.50f, s * 0.14f)
                    close()
                }
                drawPath(bell, tint, style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = p(0.38f, 0.66f),
                    size = Size(s * 0.24f, s * 0.20f),
                    style = stroke,
                )
            }
            Glyph.Source -> {
                drawRoundRect(
                    color = tint,
                    topLeft = p(0.12f, 0.16f),
                    size = Size(s * 0.76f, s * 0.52f),
                    cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                    style = stroke,
                )
                drawLine(tint, p(0.5f, 0.68f), p(0.5f, 0.80f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.32f, 0.82f), p(0.68f, 0.82f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.chevron(
    tint: Color,
    stroke: Stroke,
    a: Offset,
    b: Offset,
    c: Offset,
) {
    drawLine(tint, a, b, stroke.width, StrokeCap.Round)
    drawLine(tint, b, c, stroke.width, StrokeCap.Round)
}
