package com.tringtring.alarm.info

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SunCore = Color(0xFFFFD66B)
private val SunEdge = Color(0xFFFFA63D)
private val CloudLight = Color(0xFFF4F7FF)
private val CloudShade = Color(0xFFC9D3EA)
private val CloudDark = Color(0xFF9AA6C2)
private val RainBlue = Color(0xFF7CC4FF)
private val BoltYellow = Color(0xFFFFE066)
private val MoonColor = Color(0xFFF3EBC8)

/** Getekend weericoon (geen emoji), licht geanimeerd. Ontworpen op een 48x48 raster. */
@Composable
fun WeatherGlyph(kind: WeatherKind, isDay: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "weer")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "spin")
    val fall by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing)), label = "fall")
    val flash by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "flash")
    val drift by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(3_000), RepeatMode.Reverse), label = "drift")

    Canvas(modifier) {
        val s = size.minDimension / 48f
        translate((size.width - 48f * s) / 2f, (size.height - 48f * s) / 2f) {
            scale(s, s, pivot = Offset.Zero) {
                when (kind) {
                    WeatherKind.CLEAR -> if (isDay) sun(Offset(24f, 24f), 9f, spin) else moon(Offset(24f, 24f), 12f)
                    WeatherKind.PARTLY_CLOUDY -> {
                        if (isDay) sun(Offset(30f, 17f), 7f, spin) else moon(Offset(31f, 16f), 8.5f)
                        cloud(Offset(21f + drift, 29f), 1f)
                    }
                    WeatherKind.CLOUDY -> {
                        cloud(Offset(29f - drift, 20f), 0.75f, back = true)
                        cloud(Offset(21f + drift, 28f), 1f)
                    }
                    WeatherKind.FOG -> {
                        cloud(Offset(24f, 20f), 0.9f)
                        for (i in 0..2) {
                            val y = 33f + i * 5f
                            val off = drift * (if (i % 2 == 0) 2f else -2f)
                            drawLine(CloudShade, Offset(8f + off + i * 2, y), Offset(40f + off - i * 3, y), 2.6f, StrokeCap.Round)
                        }
                    }
                    WeatherKind.DRIZZLE -> {
                        cloud(Offset(24f, 20f), 1f)
                        drops(fall, count = 4, long = false)
                    }
                    WeatherKind.RAIN -> {
                        cloud(Offset(24f, 20f), 1f, dark = true)
                        drops(fall, count = 4, long = true)
                    }
                    WeatherKind.SNOW -> {
                        cloud(Offset(24f, 19f), 1f)
                        flakes(fall)
                    }
                    WeatherKind.THUNDER -> {
                        cloud(Offset(24f, 19f), 1f, dark = true)
                        val a = if (flash in 0.05f..0.12f || flash in 0.18f..0.24f) 1f else 0.85f
                        bolt(a)
                        drops(fall, count = 2, long = true)
                    }
                }
            }
        }
    }
}

private fun DrawScope.sun(c: Offset, r: Float, spin: Float) {
    drawCircle(Brush.radialGradient(listOf(SunCore.copy(alpha = 0.45f), Color.Transparent), c, r * 2.4f), r * 2.4f, c)
    rotate(spin, c) {
        for (i in 0 until 8) {
            val a = (i * 45f) * PI.toFloat() / 180f
            val p1 = Offset(c.x + cos(a) * r * 1.45f, c.y + sin(a) * r * 1.45f)
            val p2 = Offset(c.x + cos(a) * r * 1.95f, c.y + sin(a) * r * 1.95f)
            drawLine(SunEdge, p1, p2, r * 0.28f, StrokeCap.Round)
        }
    }
    drawCircle(Brush.radialGradient(listOf(SunCore, SunEdge), Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.4f), r, c)
}

private fun DrawScope.moon(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(MoonColor.copy(alpha = 0.35f), Color.Transparent), c, r * 2f), r * 2f, c)
    val outer = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.55f, c.y - r * 0.35f), r * 0.85f)) }
    val crescent = Path().apply { op(outer, cut, PathOperation.Difference) }
    drawPath(crescent, MoonColor)
    drawCircle(Color(0x33A89F7A), r * 0.16f, Offset(c.x - r * 0.35f, c.y + r * 0.2f))
    drawCircle(Color(0x33A89F7A), r * 0.1f, Offset(c.x - r * 0.1f, c.y + r * 0.55f))
}

/** Wolk met middelpunt [c] (ongeveer 30 breed bij scale 1). */
private fun DrawScope.cloud(c: Offset, k: Float, back: Boolean = false, dark: Boolean = false) {
    val top = if (dark) CloudShade else if (back) CloudShade else CloudLight
    val bottom = if (dark) CloudDark else if (back) CloudDark else CloudShade
    val brush = Brush.verticalGradient(listOf(top, bottom), startY = c.y - 10f * k, endY = c.y + 7f * k)
    val p = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(Offset(c.x - 6f * k, c.y - 3.5f * k), 8.5f * k))
        addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + 5.5f * k, c.y - 0.5f * k), 6.5f * k))
        addOval(androidx.compose.ui.geometry.Rect(Offset(c.x - 12.5f * k, c.y + 1.5f * k), 5.5f * k))
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = c.x - 15f * k, top = c.y, right = c.x + 15f * k, bottom = c.y + 7f * k,
                radiusX = 3.5f * k, radiusY = 3.5f * k,
            )
        )
    }
    drawPath(p, brush)
}

private fun DrawScope.drops(fall: Float, count: Int, long: Boolean) {
    val len = if (long) 5f else 1.6f
    for (i in 0 until count) {
        val x = 14f + i * (20f / (count - 1).coerceAtLeast(1))
        val phase = (fall + i * 0.37f) % 1f
        val y = 30f + phase * 12f
        val alpha = 1f - phase * 0.8f
        drawLine(RainBlue.copy(alpha = alpha), Offset(x, y), Offset(x - len * 0.35f, y + len), if (long) 2.2f else 2.6f, StrokeCap.Round)
    }
}

private fun DrawScope.flakes(fall: Float) {
    for (i in 0 until 3) {
        val phase = (fall * 0.6f + i * 0.33f) % 1f
        val c = Offset(15f + i * 9f + sin(phase * 6.28f) * 1.5f, 31f + phase * 12f)
        val a = 1f - phase * 0.7f
        for (k in 0 until 3) {
            val ang = k * 60f * PI.toFloat() / 180f
            val d = Offset(cos(ang) * 2.6f, sin(ang) * 2.6f)
            drawLine(Color.White.copy(alpha = a), c - d, c + d, 1.2f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.bolt(alpha: Float) {
    val p = Path().apply {
        moveTo(26f, 27f); lineTo(19f, 37f); lineTo(24f, 37f); lineTo(21f, 46f); lineTo(30f, 33.5f); lineTo(25f, 33.5f); lineTo(28f, 27f); close()
    }
    drawPath(p, BoltYellow.copy(alpha = alpha))
}

// ---------------------------------------------------------------- dierenriem

/** Tekent het astrologische symbool van [sign] als lijntekening (24x24 raster). */
@Composable
fun ZodiacGlyph(sign: ZodiacSign, modifier: Modifier = Modifier, color: Color = Color.White) {
    val path = androidx.compose.runtime.remember(sign) { PathParser().parsePathString(sign.glyphPath).toPath() }
    Canvas(modifier) {
        val s = size.minDimension / 24f
        translate((size.width - 24f * s) / 2f, (size.height - 24f * s) / 2f) {
            scale(s, s, pivot = Offset.Zero) {
                drawPath(path, color, style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

/** Kleine maan met sterretjes voor het slaapblok. */
@Composable
fun SleepGlyph(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "slaap")
    val twinkle by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(1_600), RepeatMode.Reverse), label = "tw")
    Canvas(modifier) {
        val s = size.minDimension / 48f
        scale(s, s, pivot = Offset.Zero) {
            moon(Offset(22f, 26f), 14f)
            fun star(c: Offset, r: Float, a: Float) {
                val p = Path().apply {
                    moveTo(c.x, c.y - r)
                    quadraticTo(c.x, c.y, c.x + r, c.y)
                    quadraticTo(c.x, c.y, c.x, c.y + r)
                    quadraticTo(c.x, c.y, c.x - r, c.y)
                    quadraticTo(c.x, c.y, c.x, c.y - r)
                    close()
                }
                drawPath(p, Color.White.copy(alpha = a))
            }
            star(Offset(38f, 10f), 4.5f, twinkle)
            star(Offset(42f, 24f), 2.8f, 1.3f - twinkle)
        }
    }
}

/** Kleine kalender voor het agendablok. */
@Composable
fun CalendarGlyph(modifier: Modifier = Modifier, day: Int) {
    Canvas(modifier) {
        val s = size.minDimension / 48f
        scale(s, s, pivot = Offset.Zero) {
            drawRoundRect(Color.White, Offset(6f, 9f), Size(36f, 33f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawRoundRect(Color(0xFFFF7A8A), Offset(6f, 9f), Size(36f, 11f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawRect(Color(0xFFFF7A8A), Offset(6f, 15f), Size(36f, 5f))
            drawLine(Color(0xFF3B3355), Offset(15f, 5f), Offset(15f, 13f), 3f, StrokeCap.Round)
            drawLine(Color(0xFF3B3355), Offset(33f, 5f), Offset(33f, 13f), 3f, StrokeCap.Round)
            // dag als stippenpatroon: eenvoudig raster dat 'vandaag' markeert
            for (r in 0..2) for (c in 0..4) {
                val idx = r * 5 + c
                val col = if (idx == (day % 15)) Color(0xFFFF7A8A) else Color(0xFFB9B3CF)
                drawCircle(col, if (idx == (day % 15)) 2.6f else 1.8f, Offset(12f + c * 6f, 26f + r * 6f))
            }
        }
    }
}
