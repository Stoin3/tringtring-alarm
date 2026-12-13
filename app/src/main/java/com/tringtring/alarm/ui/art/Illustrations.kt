package com.tringtring.alarm.ui.art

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.tringtring.alarm.ui.theme.TringColors
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Eigen illustraties, getekend met Compose Canvas in de huisstijl
 * (nachtblauw/indigo met warme zonsopgang-accenten).
 */

private val starPositions = listOf(
    0.18f to 0.22f, 0.32f to 0.12f, 0.70f to 0.16f, 0.84f to 0.30f, 0.12f to 0.42f,
    0.58f to 0.08f, 0.88f to 0.52f, 0.26f to 0.32f, 0.46f to 0.20f, 0.78f to 0.40f,
)

/** Teken een gestileerde wekker (zoals het logo) met middelpunt [c] en straal [r]. */
fun DrawScope.drawAlarmClock(c: Offset, r: Float, sleeping: Boolean = false, faceColor: Color = Color(0xFF221E52)) {
    val bodyBrush = Brush.verticalGradient(listOf(TringColors.Sun, TringColors.Orange, TringColors.Coral), startY = c.y - r, endY = c.y + r)
    // pootjes
    for (deg in listOf(125f, 55f)) {
        val a = Math.toRadians(deg.toDouble())
        drawLine(
            TringColors.Orange,
            Offset(c.x + (r * 0.9f) * cos(a).toFloat(), c.y + (r * 0.9f) * sin(a).toFloat()),
            Offset(c.x + (r * 1.3f) * cos(a).toFloat(), c.y + (r * 1.3f) * sin(a).toFloat()),
            strokeWidth = r * 0.2f,
            cap = StrokeCap.Round,
        )
    }
    // belletjes
    for ((deg, tilt) in listOf(225f to -45f, 315f to 45f)) {
        val a = Math.toRadians(deg.toDouble())
        val bc = Offset(c.x + r * 1.16f * cos(a).toFloat(), c.y + r * 1.16f * sin(a).toFloat())
        rotate(tilt, pivot = bc) {
            drawArc(
                brush = Brush.verticalGradient(listOf(Color(0xFFFFC56B), TringColors.Orange), startY = bc.y - r * 0.45f, endY = bc.y),
                startAngle = 180f, sweepAngle = 180f, useCenter = true,
                topLeft = Offset(bc.x - r * 0.45f, bc.y - r * 0.45f), size = Size(r * 0.9f, r * 0.9f),
            )
            drawCircle(Color(0xFFFFC56B), r * 0.1f, Offset(bc.x, bc.y - r * 0.52f))
        }
    }
    // hamertje
    drawLine(Color(0xFFFFC56B), Offset(c.x, c.y - r), Offset(c.x, c.y - r * 1.22f), strokeWidth = r * 0.15f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFFFC56B), r * 0.13f, Offset(c.x, c.y - r * 1.32f))
    // behuizing en wijzerplaat
    drawCircle(bodyBrush, r, c)
    drawCircle(faceColor, r * 0.76f, c)
    if (sleeping) {
        // dichte oogjes en een glimlach
        val eyeW = r * 0.18f
        for (dx in listOf(-0.27f, 0.27f)) {
            drawArc(
                TringColors.Sun, 0f, 180f, false,
                topLeft = Offset(c.x + dx * r - eyeW, c.y - r * 0.18f), size = Size(eyeW * 2, eyeW * 1.2f),
                style = Stroke(r * 0.07f, cap = StrokeCap.Round),
            )
        }
        drawArc(
            TringColors.Orange, 20f, 140f, false,
            topLeft = Offset(c.x - r * 0.18f, c.y + r * 0.08f), size = Size(r * 0.36f, r * 0.24f),
            style = Stroke(r * 0.06f, cap = StrokeCap.Round),
        )
    } else {
        // zonsopgang op de wijzerplaat
        val horizon = c.y + r * 0.2f
        clipPath(Path().apply { addOval(Rect(c, r * 0.76f)) }) {
            drawArc(
                Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB347)), startY = horizon - r * 0.37f, endY = horizon),
                180f, 180f, true,
                topLeft = Offset(c.x - r * 0.37f, horizon - r * 0.37f), size = Size(r * 0.74f, r * 0.74f),
            )
            for (i in 0..4) {
                val a = Math.toRadians((-150 + i * 30).toDouble())
                drawLine(
                    TringColors.Sun,
                    Offset(c.x + r * 0.48f * cos(a).toFloat(), horizon + r * 0.48f * sin(a).toFloat()),
                    Offset(c.x + r * 0.6f * cos(a).toFloat(), horizon + r * 0.6f * sin(a).toFloat()),
                    strokeWidth = r * 0.08f, cap = StrokeCap.Round,
                )
            }
            drawLine(TringColors.Orange, Offset(c.x - r * 0.6f, horizon), Offset(c.x + r * 0.6f, horizon), r * 0.09f, StrokeCap.Round)
            drawLine(TringColors.Orange.copy(alpha = 0.6f), Offset(c.x - r * 0.34f, horizon + r * 0.19f), Offset(c.x + r * 0.34f, horizon + r * 0.19f), r * 0.08f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawStar(center: Offset, size: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - size)
        quadraticTo(center.x, center.y, center.x + size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + size)
        quadraticTo(center.x, center.y, center.x - size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - size)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.drawZ(topLeft: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(topLeft.x, topLeft.y)
        lineTo(topLeft.x + s, topLeft.y)
        lineTo(topLeft.x, topLeft.y + s)
        lineTo(topLeft.x + s, topLeft.y + s)
    }
    drawPath(p, color, style = Stroke(s * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawHills(w: Float, h: Float, top: Float, back: Color, front: Color) {
    val backHill = Path().apply {
        moveTo(0f, h * (top + 0.06f))
        cubicTo(w * 0.25f, h * (top - 0.06f), w * 0.5f, h * (top + 0.02f), w * 0.72f, h * (top - 0.02f))
        cubicTo(w * 0.86f, h * (top - 0.05f), w * 0.95f, h * top, w, h * (top + 0.02f))
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(backHill, back)
    val frontHill = Path().apply {
        moveTo(0f, h * (top + 0.16f))
        cubicTo(w * 0.3f, h * (top + 0.06f), w * 0.6f, h * (top + 0.2f), w, h * (top + 0.1f))
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(frontHill, front)
}

/** Lege staat van de wekkerlijst: slapende wekker onder een sterrenhemel. */
@Composable
fun EmptyAlarmsArt(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "twinkle")
    val twinkle by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "tw")
    val zFloat by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "z")
    Canvas(modifier) {
        val s = min(size.width, size.height)
        val c = Offset(size.width / 2, size.height / 2)
        translate(c.x - s / 2, c.y - s / 2) {
            val disc = Path().apply { addOval(Rect(Offset(s / 2, s / 2), s / 2)) }
            clipPath(disc) {
                drawRect(Brush.verticalGradient(listOf(TringColors.NightDeep, TringColors.Indigo, TringColors.Violet)), size = Size(s, s))
                starPositions.forEachIndexed { i, (x, y) ->
                    val a = if (i % 2 == 0) twinkle else 1.35f - twinkle
                    drawStar(Offset(x * s, y * s), s * (if (i % 3 == 0) 0.022f else 0.014f), TringColors.Star.copy(alpha = a.coerceIn(0.2f, 1f)))
                }
                // maansikkel
                val moonC = Offset(s * 0.74f, s * 0.24f)
                val moon = Path().apply {
                    addOval(Rect(moonC, s * 0.1f))
                }
                val bite = Path().apply { addOval(Rect(Offset(moonC.x + s * 0.045f, moonC.y - s * 0.03f), s * 0.09f)) }
                val crescent = Path().apply { op(moon, bite, androidx.compose.ui.graphics.PathOperation.Difference) }
                drawCircle(TringColors.Sun.copy(alpha = 0.12f), s * 0.16f, moonC)
                drawPath(crescent, Color(0xFFFFE6A8))
                drawHills(s, s, 0.7f, Color(0xFF2B2661), Color(0xFF1A1740))
            }
            drawAlarmClock(Offset(s * 0.42f, s * 0.6f), s * 0.15f, sleeping = true)
            // zwevende z'tjes
            for (i in 0..2) {
                val p = (zFloat + i / 3f) % 1f
                val zs = s * (0.04f + 0.015f * i)
                drawZ(
                    Offset(s * (0.58f + 0.07f * i) + p * s * 0.03f, s * (0.42f - 0.08f * i) - p * s * 0.05f),
                    zs,
                    TringColors.Star.copy(alpha = (1f - p) * 0.9f),
                )
            }
        }
    }
}

/** Onboarding 1: zonsopgang achter heuvels met de wekker. */
@Composable
fun SunriseArt(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "sun")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "pulse")
    Canvas(modifier) {
        val s = min(size.width, size.height)
        translate((size.width - s) / 2, (size.height - s) / 2) {
            val disc = Path().apply { addOval(Rect(Offset(s / 2, s / 2), s / 2)) }
            clipPath(disc) {
                drawRect(
                    Brush.verticalGradient(
                        0f to TringColors.Indigo, 0.45f to TringColors.Violet, 0.7f to Color(0xFFE0736A), 0.85f to TringColors.Amber,
                    ),
                    size = Size(s, s),
                )
                val sunC = Offset(s * 0.5f, s * 0.72f)
                for (i in 0..2) {
                    val k = (pulse + i / 3f) % 1f
                    drawCircle(TringColors.Sun.copy(alpha = 0.25f * (1f - k)), s * (0.2f + 0.25f * k), sunC)
                }
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF1B8), TringColors.Sun), startY = sunC.y - s * 0.2f, endY = sunC.y), s * 0.2f, sunC)
                for (i in 0..8) {
                    val a = Math.toRadians((-180 + i * 22.5).toDouble())
                    drawLine(
                        TringColors.Sun.copy(alpha = 0.7f),
                        Offset(sunC.x + s * 0.25f * cos(a).toFloat(), sunC.y + s * 0.25f * sin(a).toFloat()),
                        Offset(sunC.x + s * 0.31f * cos(a).toFloat(), sunC.y + s * 0.31f * sin(a).toFloat()),
                        strokeWidth = s * 0.018f, cap = StrokeCap.Round,
                    )
                }
                drawHills(s, s, 0.7f, Color(0xFF3A2C6E), Color(0xFF221D4F))
                starPositions.take(5).forEach { (x, y) -> drawStar(Offset(x * s, y * s * 0.8f), s * 0.014f, TringColors.Star.copy(alpha = 0.8f)) }
            }
            drawAlarmClock(Offset(s * 0.5f, s * 0.38f), s * 0.13f)
            // geluidsgolven
            for (side in listOf(-1f, 1f)) {
                for (k in 0..1) {
                    val rr = s * (0.2f + k * 0.06f)
                    drawArc(
                        TringColors.Amber.copy(alpha = if (k == 0) 0.9f else 0.55f),
                        startAngle = if (side < 0) 160f else -20f, sweepAngle = 40f, useCenter = false,
                        topLeft = Offset(s * 0.5f - rr, s * 0.38f - rr), size = Size(rr * 2, rr * 2),
                        style = Stroke(s * 0.018f, cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

/** Onboarding 2: instellingen per wekker (schuifjes, geluid, lamp). */
@Composable
fun PersonalizeArt(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "sliders")
    val k by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "k")
    Canvas(modifier) {
        val s = min(size.width, size.height)
        translate((size.width - s) / 2, (size.height - s) / 2) {
            drawCircle(Brush.radialGradient(listOf(TringColors.IndigoLight, TringColors.Indigo.copy(alpha = 0f)), Offset(s / 2, s / 2), s / 2), s / 2, Offset(s / 2, s / 2))
            // kaart
            val cardTL = Offset(s * 0.16f, s * 0.22f)
            val cardSize = Size(s * 0.6f, s * 0.56f)
            drawRoundRect(Color(0xFF2B2760), cardTL, cardSize, CornerRadius(s * 0.06f))
            drawRoundRect(Color(0xFF3A3580), cardTL, cardSize, CornerRadius(s * 0.06f), style = Stroke(s * 0.006f))
            val fractions = listOf(0.3f + 0.5f * k, 0.75f - 0.35f * k, 0.5f + 0.25f * k)
            val colors = listOf(TringColors.Sun, TringColors.Orange, TringColors.Coral)
            fractions.forEachIndexed { i, f ->
                val y = cardTL.y + cardSize.height * (0.25f + i * 0.25f)
                val x0 = cardTL.x + cardSize.width * 0.12f
                val x1 = cardTL.x + cardSize.width * 0.88f
                drawLine(Color(0xFF4A4590), Offset(x0, y), Offset(x1, y), s * 0.022f, StrokeCap.Round)
                val xf = x0 + (x1 - x0) * f
                drawLine(colors[i], Offset(x0, y), Offset(xf, y), s * 0.022f, StrokeCap.Round)
                drawCircle(Color.White, s * 0.03f, Offset(xf, y))
                drawCircle(colors[i], s * 0.018f, Offset(xf, y))
            }
            // muzieknoot
            val nC = Offset(s * 0.8f, s * 0.3f)
            drawCircle(TringColors.Amber, s * 0.05f, nC)
            drawCircle(TringColors.NightDeep, s * 0.02f, Offset(nC.x - s * 0.012f, nC.y + s * 0.012f))
            drawLine(TringColors.Sun, Offset(nC.x - s * 0.012f, nC.y + s * 0.012f), Offset(nC.x - s * 0.012f, nC.y - s * 0.1f), s * 0.014f, StrokeCap.Round)
            drawLine(TringColors.Sun, Offset(nC.x - s * 0.012f, nC.y - s * 0.1f), Offset(nC.x + s * 0.05f, nC.y - s * 0.075f), s * 0.014f, StrokeCap.Round)
            // lamp
            val bC = Offset(s * 0.78f, s * 0.72f)
            drawCircle(TringColors.Sun.copy(alpha = 0.18f + 0.2f * k), s * 0.11f, bC)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF4C2), TringColors.Sun), bC, s * 0.07f), s * 0.065f, bC)
            drawRoundRect(Color(0xFFB9B5D9), Offset(bC.x - s * 0.03f, bC.y + s * 0.055f), Size(s * 0.06f, s * 0.045f), CornerRadius(s * 0.01f))
        }
    }
}

/** Onboarding 3: wake-up check (telefoon met 'Wakker!'-knop) en slaap. */
@Composable
fun WakeCheckArt(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "wake")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "ring")
    Canvas(modifier) {
        val s = min(size.width, size.height)
        translate((size.width - s) / 2, (size.height - s) / 2) {
            drawCircle(Brush.radialGradient(listOf(TringColors.Violet, TringColors.Indigo.copy(alpha = 0f)), Offset(s / 2, s / 2), s / 2), s / 2, Offset(s / 2, s / 2))
            // telefoon
            val tl = Offset(s * 0.32f, s * 0.12f)
            val ps = Size(s * 0.36f, s * 0.72f)
            drawRoundRect(Color(0xFF0C0B1E), tl, ps, CornerRadius(s * 0.05f))
            val inner = Offset(tl.x + s * 0.018f, tl.y + s * 0.018f)
            val isz = Size(ps.width - s * 0.036f, ps.height - s * 0.036f)
            drawRoundRect(
                Brush.verticalGradient(listOf(TringColors.Indigo, Color(0xFF8C4A6E), TringColors.Amber), startY = inner.y, endY = inner.y + isz.height),
                inner, isz, CornerRadius(s * 0.04f),
            )
            // tijdregels
            drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(s * 0.4f, s * 0.24f), Size(s * 0.2f, s * 0.05f), CornerRadius(s * 0.02f))
            drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(s * 0.43f, s * 0.32f), Size(s * 0.14f, s * 0.022f), CornerRadius(s * 0.01f))
            // knop met pulserende ringen
            val bc = Offset(s * 0.5f, s * 0.6f)
            for (i in 0..1) {
                val k = (ring + i / 2f) % 1f
                drawCircle(Color.White.copy(alpha = 0.35f * (1f - k)), s * (0.08f + 0.08f * k), bc, style = Stroke(s * 0.008f))
            }
            drawCircle(Color.White, s * 0.08f, bc)
            val check = Path().apply {
                moveTo(bc.x - s * 0.035f, bc.y)
                lineTo(bc.x - s * 0.008f, bc.y + s * 0.028f)
                lineTo(bc.x + s * 0.04f, bc.y - s * 0.025f)
            }
            drawPath(check, TringColors.Orange, style = Stroke(s * 0.018f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // maan linksboven, zon rechtsonder
            val moonC = Offset(s * 0.17f, s * 0.26f)
            val moon = Path().apply { addOval(Rect(moonC, s * 0.07f)) }
            val bite = Path().apply { addOval(Rect(Offset(moonC.x + s * 0.035f, moonC.y - s * 0.02f), s * 0.062f)) }
            drawPath(Path().apply { op(moon, bite, androidx.compose.ui.graphics.PathOperation.Difference) }, Color(0xFFFFE6A8))
            drawCircle(TringColors.Sun, s * 0.06f, Offset(s * 0.83f, s * 0.72f))
            drawCircle(TringColors.Sun.copy(alpha = 0.2f), s * 0.1f, Offset(s * 0.83f, s * 0.72f))
        }
    }
}

/** Onboarding 4: schild met belletje (machtigingen). */
@Composable
fun PermissionsArt(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = min(size.width, size.height)
        translate((size.width - s) / 2, (size.height - s) / 2) {
            drawCircle(Brush.radialGradient(listOf(TringColors.IndigoLight, TringColors.Indigo.copy(alpha = 0f)), Offset(s / 2, s / 2), s / 2), s / 2, Offset(s / 2, s / 2))
            val shield = Path().apply {
                moveTo(s * 0.5f, s * 0.14f)
                cubicTo(s * 0.62f, s * 0.22f, s * 0.72f, s * 0.24f, s * 0.8f, s * 0.24f)
                cubicTo(s * 0.8f, s * 0.56f, s * 0.7f, s * 0.76f, s * 0.5f, s * 0.88f)
                cubicTo(s * 0.3f, s * 0.76f, s * 0.2f, s * 0.56f, s * 0.2f, s * 0.24f)
                cubicTo(s * 0.28f, s * 0.24f, s * 0.38f, s * 0.22f, s * 0.5f, s * 0.14f)
                close()
            }
            drawPath(shield, Brush.verticalGradient(listOf(TringColors.Sun, TringColors.Orange, TringColors.Coral), startY = s * 0.14f, endY = s * 0.88f))
            val inner = Path().apply {
                moveTo(s * 0.5f, s * 0.2f)
                cubicTo(s * 0.6f, s * 0.27f, s * 0.68f, s * 0.29f, s * 0.74f, s * 0.29f)
                cubicTo(s * 0.74f, s * 0.55f, s * 0.66f, s * 0.71f, s * 0.5f, s * 0.81f)
                cubicTo(s * 0.34f, s * 0.71f, s * 0.26f, s * 0.55f, s * 0.26f, s * 0.29f)
                cubicTo(s * 0.32f, s * 0.29f, s * 0.4f, s * 0.27f, s * 0.5f, s * 0.2f)
                close()
            }
            drawPath(inner, Color(0xFF221E52))
            // belletje
            val bc = Offset(s * 0.5f, s * 0.5f)
            val bell = Path().apply {
                moveTo(bc.x - s * 0.12f, bc.y + s * 0.08f)
                cubicTo(bc.x - s * 0.09f, bc.y + s * 0.04f, bc.x - s * 0.1f, bc.y - s * 0.13f, bc.x, bc.y - s * 0.13f)
                cubicTo(bc.x + s * 0.1f, bc.y - s * 0.13f, bc.x + s * 0.09f, bc.y + s * 0.04f, bc.x + s * 0.12f, bc.y + s * 0.08f)
                close()
            }
            drawPath(bell, TringColors.Sun)
            drawCircle(TringColors.Amber, s * 0.03f, Offset(bc.x, bc.y + s * 0.11f))
            drawCircle(TringColors.Sun, s * 0.018f, Offset(bc.x, bc.y - s * 0.15f))
            for (side in listOf(-1f, 1f)) {
                drawArc(
                    TringColors.Sun.copy(alpha = 0.7f),
                    startAngle = if (side < 0) 150f else -30f, sweepAngle = 60f, useCenter = false,
                    topLeft = Offset(bc.x - s * 0.2f, bc.y - s * 0.2f), size = Size(s * 0.4f, s * 0.4f),
                    style = Stroke(s * 0.015f, cap = StrokeCap.Round),
                )
            }
        }
    }
}
