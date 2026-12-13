package com.tringtring.alarm.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal object SleepColors {
    val Night = Color(0xFF15123A)
    val NightMid = Color(0xFF2B2463)
    val Dusk = Color(0xFF6B4C9A)
    val Dawn = Color(0xFFF2996B)
    val Moon = Color(0xFFF7F0C6)
    val Sun = Color(0xFFFFC56B)
    val SunGlow = Color(0x55FFC56B)
    val Star = Color(0xFFFFF6DA)
    val Hill = Color(0xFF110E2C)
    val HillFar = Color(0xFF231C4E)
    val BarTop = Color(0xFF8C8CFF)
    val BarBottom = Color(0xFFFFB86B)
    val AvgBed = Color(0xFFB5B2FF)
    val AvgWake = Color(0xFFFFCF8A)
    val Good = Color(0xFF7FD6A4)
    val Warn = Color(0xFFFFB86B)
}

/**
 * Nachtelijk landschap: sterrenhemel met een maansikkel, en een opkomende zon achter de heuvels.
 * [dawn] (0..1) schuift de kleuren van nacht naar ochtend.
 */
@Composable
fun SleepIllustration(modifier: Modifier = Modifier, dawn: Float = 0.55f) {
    val stars = remember {
        val rnd = java.util.Random(42)
        List(26) { Triple(rnd.nextFloat(), rnd.nextFloat() * 0.62f, 0.6f + rnd.nextFloat() * 1.4f) }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val d = dawn.coerceIn(0f, 1f)
        drawRect(
            Brush.verticalGradient(
                0f to SleepColors.Night,
                0.45f to SleepColors.NightMid,
                0.78f to lerp(SleepColors.NightMid, SleepColors.Dusk, d),
                1f to lerp(SleepColors.Dusk, SleepColors.Dawn, d),
            )
        )
        // Sterren (kleine ruitjes en puntjes)
        stars.forEachIndexed { i, (x, y, r) ->
            val c = Offset(x * w, y * h)
            val rad = r * density
            if (i % 5 == 0) drawSparkle(c, rad * 2.6f, SleepColors.Star.copy(alpha = 0.9f))
            else drawCircle(SleepColors.Star.copy(alpha = 0.35f + (r / 2f) * 0.5f), rad, c)
        }
        // Maansikkel
        val moonR = min(w, h) * 0.17f
        val moonC = Offset(w * 0.80f, h * 0.36f)
        drawCircle(SleepColors.Moon.copy(alpha = 0.10f), moonR * 1.9f, moonC)
        drawCircle(SleepColors.Moon.copy(alpha = 0.08f), moonR * 1.45f, moonC)
        val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(moonC, moonR)) }
        val cut = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(Offset(moonC.x + moonR * 0.48f, moonC.y - moonR * 0.28f), moonR * 0.92f))
        }
        val crescent = Path().apply { op(full, cut, PathOperation.Difference) }
        drawPath(crescent, SleepColors.Moon)

        // Opkomende zon met stralen
        val sunC = Offset(w * 0.22f, h * 0.88f)
        val sunR = min(w, h) * 0.2f
        drawCircle(SleepColors.SunGlow.copy(alpha = 0.25f * (0.5f + d)), sunR * 2.4f, sunC)
        drawCircle(SleepColors.SunGlow.copy(alpha = 0.35f * (0.5f + d)), sunR * 1.6f, sunC)
        for (k in 0 until 9) {
            val a = PI + (k + 0.5) * PI / 9
            val from = Offset(sunC.x + cos(a).toFloat() * sunR * 1.25f, sunC.y + sin(a).toFloat() * sunR * 1.25f)
            val to = Offset(sunC.x + cos(a).toFloat() * sunR * 1.6f, sunC.y + sin(a).toFloat() * sunR * 1.6f)
            drawLine(SleepColors.Sun.copy(alpha = 0.8f), from, to, strokeWidth = 2.5f * density, cap = StrokeCap.Round)
        }
        drawCircle(SleepColors.Sun, sunR, sunC)

        // Heuvels
        val far = Path().apply {
            moveTo(0f, h * 0.80f)
            cubicTo(w * 0.25f, h * 0.68f, w * 0.45f, h * 0.86f, w * 0.65f, h * 0.78f)
            cubicTo(w * 0.80f, h * 0.72f, w * 0.92f, h * 0.80f, w, h * 0.76f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(far, SleepColors.HillFar)
        val near = Path().apply {
            moveTo(0f, h * 0.9f)
            cubicTo(w * 0.3f, h * 0.82f, w * 0.55f, h * 0.98f, w * 0.8f, h * 0.9f)
            cubicTo(w * 0.9f, h * 0.87f, w * 0.96f, h * 0.9f, w, h * 0.88f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(near, SleepColors.Hill)
    }
}

/** Kleine maan (voor 'In slaap'). */
@Composable
fun SleepMoonGlyph(modifier: Modifier = Modifier, color: Color = SleepColors.Moon) {
    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.85f
        val c = center
        val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
        val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.5f, c.y - r * 0.3f), r * 0.9f)) }
        drawPath(Path().apply { op(full, cut, PathOperation.Difference) }, color)
    }
}

/** Kleine zon (voor 'Wakker'). */
@Composable
fun SleepSunGlyph(modifier: Modifier = Modifier, color: Color = SleepColors.Sun) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        drawCircle(color, r * 0.42f, c)
        for (k in 0 until 8) {
            val a = k * PI / 4
            drawLine(
                color,
                Offset(c.x + cos(a).toFloat() * r * 0.62f, c.y + sin(a).toFloat() * r * 0.62f),
                Offset(c.x + cos(a).toFloat() * r * 0.92f, c.y + sin(a).toFloat() * r * 0.92f),
                strokeWidth = r * 0.14f, cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawSparkle(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticTo(c.x, c.y, c.x + r, c.y)
        quadraticTo(c.x, c.y, c.x, c.y + r)
        quadraticTo(c.x, c.y, c.x - r, c.y)
        quadraticTo(c.x, c.y, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

/** Eén kolom in de grafiek. Tijden in minuten vanaf 18:00 de avond ervoor; null = geen gegevens. */
data class ChartNight(val date: LocalDate, val startMin: Int?, val endMin: Int?, val confirmed: Boolean)

/**
 * Staafgrafiek van de laatste nachten: elke staaf loopt van in slaap (boven) tot wakker (onder) op een
 * tijdas. Gestippelde lijnen tonen de gemiddelde bedtijd en wektijd.
 */
@Composable
fun SleepChart(
    nights: List<ChartNight>,
    modifier: Modifier = Modifier,
    axisColor: Color = Color.White.copy(alpha = 0.55f),
    gridColor: Color = Color.White.copy(alpha = 0.10f),
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = axisColor, fontSize = 10.sp)
    val dayStyle = TextStyle(color = axisColor, fontSize = 10.sp)
    Canvas(modifier) {
        val valid = nights.filter { it.startMin != null && it.endMin != null }
        val rawMin = valid.minOfOrNull { it.startMin!! } ?: (4 * 60) // 22:00
        val rawMax = valid.maxOfOrNull { it.endMin!! } ?: (13 * 60) // 07:00
        var minMin = (min(rawMin, 5 * 60) / 60) * 60 // uiterlijk 23:00 als begin
        var maxMin = ((max(rawMax, 12 * 60) + 59) / 60) * 60 // minstens 06:00 als einde
        minMin = minMin.coerceAtLeast(0)
        maxMin = maxMin.coerceAtMost(20 * 60)
        if (maxMin - minMin < 6 * 60) maxMin = minMin + 6 * 60
        val span = (maxMin - minMin).toFloat()

        val leftPad = 40.dp.toPx()
        val rightPad = 8.dp.toPx()
        val topPad = 8.dp.toPx()
        val bottomPad = 30.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad
        fun y(m: Int) = topPad + (m - minMin) / span * plotH

        // Uurlijnen
        val stepH = if (span > 12 * 60) 3 else 2
        var m = minMin
        while (m <= maxMin) {
            val yy = y(m)
            drawLine(gridColor, Offset(leftPad, yy), Offset(size.width - rightPad, yy), strokeWidth = 1f)
            val hour = (18 + m / 60) % 24
            val tl = measurer.measure("%02d:00".format(hour), labelStyle)
            drawText(tl, topLeft = Offset(leftPad - tl.size.width - 6.dp.toPx(), yy - tl.size.height / 2f))
            m += stepH * 60
        }

        val n = max(nights.size, 1)
        val slot = plotW / n
        val barW = min(slot * 0.56f, 26.dp.toPx())
        nights.forEachIndexed { i, night ->
            val cx = leftPad + slot * (i + 0.5f)
            if (night.startMin != null && night.endMin != null) {
                val top = y(night.startMin.coerceIn(minMin, maxMin))
                val bottom = y(night.endMin.coerceIn(minMin, maxMin))
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(SleepColors.BarTop, SleepColors.BarBottom), startY = top, endY = bottom),
                    topLeft = Offset(cx - barW / 2, top),
                    size = Size(barW, max(bottom - top, 2f)),
                    cornerRadius = CornerRadius(barW / 2, barW / 2),
                )
                if (night.confirmed) {
                    drawCircle(SleepColors.Sun, barW * 0.16f, Offset(cx, bottom - barW * 0.32f))
                }
            } else {
                drawCircle(axisColor.copy(alpha = 0.35f), 2.dp.toPx(), Offset(cx, topPad + plotH / 2))
            }
            val showLabel = nights.size <= 7 || i % 2 == (nights.size - 1) % 2
            if (showLabel) {
                val dayName = night.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.forLanguageTag("nl")).take(2)
                val t1 = measurer.measure(dayName, dayStyle)
                val t2 = measurer.measure(night.date.dayOfMonth.toString(), dayStyle)
                drawText(t1, topLeft = Offset(cx - t1.size.width / 2f, size.height - bottomPad + 4.dp.toPx()))
                drawText(t2, topLeft = Offset(cx - t2.size.width / 2f, size.height - bottomPad + 4.dp.toPx() + t1.size.height))
            }
        }

        // Gemiddelden
        if (valid.isNotEmpty()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            val avgStart = valid.map { it.startMin!! }.average().toInt()
            val avgEnd = valid.map { it.endMin!! }.average().toInt()
            drawLine(SleepColors.AvgBed, Offset(leftPad, y(avgStart)), Offset(size.width - rightPad, y(avgStart)),
                strokeWidth = 1.5f * density, pathEffect = dash)
            drawLine(SleepColors.AvgWake, Offset(leftPad, y(avgEnd)), Offset(size.width - rightPad, y(avgEnd)),
                strokeWidth = 1.5f * density, pathEffect = dash)
        }
    }
}

/** Een ruitje met een stip, gebruikt als bullet/sterretje in de UI. */
@Composable
fun SleepStarGlyph(modifier: Modifier = Modifier, color: Color = SleepColors.Star) {
    Canvas(modifier) {
        drawSparkle(center, size.minDimension / 2f, color)
    }
}

/** Status-stip. */
@Composable
fun SleepStatusDot(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawCircle(color.copy(alpha = 0.3f), size.minDimension / 2f)
        drawCircle(color, size.minDimension / 3.2f)
        drawCircle(color, size.minDimension / 2f, style = Stroke(1f))
    }
}
