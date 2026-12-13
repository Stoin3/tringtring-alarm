package com.tringtring.alarm.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/*
 * Tekenwerk voor het Slaap-tabblad. Alle kleuren komen uit MaterialTheme.colorScheme (of worden als
 * parameter meegegeven), zodat alles werkt in elk thema, licht of donker.
 *
 * Kleurafspraak door het hele scherm: secondary = in slaap (avond/nacht), primary = wakker (ochtend).
 */

private fun crescentPath(c: Offset, r: Float): Path {
    val full = Path().apply { addOval(Rect(c, r)) }
    val cut = Path().apply { addOval(Rect(Offset(c.x + r * 0.5f, c.y - r * 0.32f), r * 0.88f)) }
    return Path().apply { op(full, cut, PathOperation.Difference) }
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

/**
 * Rond nachtembleem: een maansikkel met een sterretje, volledig binnen de cirkel getekend.
 * Bedoeld als klein kopicoon (zo'n 40 dp), nooit achter tekst.
 */
@Composable
fun SleepNightBadge(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
    foreground: Color = MaterialTheme.colorScheme.secondary,
) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(background, r, c)
        clipRect {
            val moonR = r * 0.46f
            drawPath(crescentPath(Offset(c.x - r * 0.08f, c.y + r * 0.05f), moonR), foreground)
            drawSparkle(Offset(c.x + r * 0.40f, c.y - r * 0.36f), r * 0.15f, foreground.copy(alpha = 0.9f))
            drawCircle(foreground.copy(alpha = 0.6f), r * 0.05f, Offset(c.x + r * 0.50f, c.y + r * 0.20f))
        }
    }
}

/** Kleine maansikkel. */
@Composable
fun SleepMoonGlyph(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.secondary) {
    Canvas(modifier) {
        drawPath(crescentPath(center, size.minDimension / 2f * 0.85f), color)
    }
}

/** Een vierpuntig sterretje, gebruikt als opsommingsteken. */
@Composable
fun SleepStarGlyph(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.secondary) {
    Canvas(modifier) {
        drawSparkle(center, size.minDimension / 2f, color)
    }
}

/** Status-stip. */
@Composable
fun SleepStatusDot(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawCircle(color.copy(alpha = 0.25f), size.minDimension / 2f)
        drawCircle(color, size.minDimension / 3.2f)
    }
}

/** Kort streepje (of gestippeld streepje) voor een legenda. */
@Composable
fun SleepLegendDash(color: Color, modifier: Modifier = Modifier, dashed: Boolean = true) {
    Canvas(modifier) {
        val y = size.height / 2f
        val w = 2.dp.toPx()
        drawLine(
            color, Offset(w / 2, y), Offset(size.width - w / 2, y), strokeWidth = w,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
        )
    }
}

/** Stip voor een legenda; [hollow] = alleen een rand. */
@Composable
fun SleepLegendDot(color: Color, modifier: Modifier = Modifier, hollow: Boolean = false) {
    Canvas(modifier) {
        val r = min(size.minDimension / 2f, 3.5.dp.toPx())
        if (hollow) drawCircle(color, r - 0.75.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        else drawCircle(color, r, center)
    }
}

/**
 * Horizontale tijdbalk van in slaap (links) tot wakker (rechts). Kleur loopt van [startColor] naar
 * [endColor]; [hourMarks] (0..1) zijn de hele uren, die als smalle onderbrekingen worden getekend zodat je
 * de uren kunt tellen. [gapColor] moet de achtergrondkleur zijn.
 */
@Composable
fun SleepTimeline(
    hourMarks: List<Float>,
    gapColor: Color,
    modifier: Modifier = Modifier,
    startColor: Color = MaterialTheme.colorScheme.secondary,
    endColor: Color = MaterialTheme.colorScheme.primary,
) {
    Canvas(modifier) {
        val h = size.height
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(startColor, endColor)),
            size = size,
            cornerRadius = CornerRadius(h / 2, h / 2),
        )
        val gap = 2.dp.toPx()
        hourMarks.forEach { f ->
            val x = f * size.width
            // Niet vlak bij de afgeronde uiteinden.
            if (x > h / 2 && x < size.width - h / 2) {
                drawLine(gapColor, Offset(x, 0f), Offset(x, h), strokeWidth = gap)
            }
        }
    }
}

/** Eén kolom in de grafiek. Tijden in minuten vanaf 18:00 de avond ervoor; null = geen gegevens. */
data class ChartNight(val date: LocalDate, val startMin: Int?, val endMin: Int?, val confirmed: Boolean)

/**
 * Grafiek van de laatste nachten: elke balk loopt van in slaap (boven) tot wakker (onder) op een tijdas.
 * Gestippelde lijnen tonen het gemiddelde; een stip onder een balk betekent 'wakker bevestigd'.
 */
@Composable
fun SleepChart(nights: List<ChartNight>, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val bedColor = cs.secondary
    val wakeColor = cs.primary
    val axisColor = cs.onSurfaceVariant
    val gridColor = cs.outlineVariant.copy(alpha = 0.7f)
    val emptyColor = cs.outline
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = axisColor)
    val todayStyle = labelStyle.copy(color = cs.onSurface, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val nl = Locale.forLanguageTag("nl")

    Canvas(modifier) {
        val valid = nights.filter { it.startMin != null && it.endMin != null }
        val rawMin = valid.minOfOrNull { it.startMin!! } ?: (5 * 60) // 23:00
        val rawMax = valid.maxOfOrNull { it.endMin!! } ?: (13 * 60) // 07:00
        var minMin = (min(rawMin, 5 * 60) / 60) * 60
        var maxMin = ((max(rawMax, 13 * 60) + 59) / 60) * 60
        minMin = minMin.coerceAtLeast(0)
        maxMin = maxMin.coerceAtMost(20 * 60)
        if (maxMin - minMin < 6 * 60) maxMin = minMin + 6 * 60
        val span = (maxMin - minMin).toFloat()
        val stepH = if (span > 12 * 60) 3 else 2

        // Ruimte voor de labels meten (werkt ook bij grotere lettergrootte).
        val sample = measurer.measure("00:00", labelStyle)
        val leftPad = sample.size.width + 8.dp.toPx()
        val rightPad = 4.dp.toPx()
        val topPad = sample.size.height / 2f
        val bottomPad = sample.size.height * 2f + 14.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad
        fun y(m: Int) = topPad + (m - minMin) / span * plotH

        // Uurlijnen + labels
        var m = minMin
        while (m <= maxMin) {
            val yy = y(m)
            drawLine(gridColor, Offset(leftPad, yy), Offset(size.width - rightPad, yy), strokeWidth = 1.dp.toPx())
            val hour = (18 + m / 60) % 24
            val tl = measurer.measure("%02d:00".format(hour), labelStyle)
            drawText(tl, topLeft = Offset(leftPad - tl.size.width - 6.dp.toPx(), yy - tl.size.height / 2f))
            m += stepH * 60
        }

        // Gemiddelden (achter de balken)
        if (valid.isNotEmpty()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            val avgStart = valid.map { it.startMin!! }.average().toInt()
            val avgEnd = valid.map { it.endMin!! }.average().toInt()
            drawLine(bedColor, Offset(leftPad, y(avgStart)), Offset(size.width - rightPad, y(avgStart)),
                strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
            drawLine(wakeColor, Offset(leftPad, y(avgEnd)), Offset(size.width - rightPad, y(avgEnd)),
                strokeWidth = 1.5.dp.toPx(), pathEffect = dash)
        }

        val n = max(nights.size, 1)
        val slot = plotW / n
        val barW = min(slot * 0.5f, 18.dp.toPx())
        val plotBottom = topPad + plotH
        nights.forEachIndexed { i, night ->
            val cx = leftPad + slot * (i + 0.5f)
            if (night.startMin != null && night.endMin != null) {
                val top = y(night.startMin.coerceIn(minMin, maxMin))
                val bottom = y(night.endMin.coerceIn(minMin, maxMin))
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(bedColor, wakeColor), startY = top, endY = bottom),
                    topLeft = Offset(cx - barW / 2, top),
                    size = Size(barW, max(bottom - top, barW)),
                    cornerRadius = CornerRadius(barW / 2, barW / 2),
                )
                if (night.confirmed) {
                    drawCircle(wakeColor, 3.dp.toPx(), Offset(cx, max(bottom, top + barW) + 7.dp.toPx()))
                }
            } else {
                drawCircle(emptyColor, 2.5.dp.toPx(), Offset(cx, topPad + plotH / 2), style = Stroke(1.5.dp.toPx()))
            }
            val isLast = i == nights.size - 1
            val showLabel = nights.size <= 7 || (nights.size - 1 - i) % 2 == 0
            if (showLabel) {
                val style = if (isLast) todayStyle else labelStyle
                val dayName = night.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, nl).take(2)
                val t1 = measurer.measure(dayName, style)
                val t2 = measurer.measure(night.date.dayOfMonth.toString(), style)
                val ly = plotBottom + 12.dp.toPx()
                drawText(t1, topLeft = Offset(cx - t1.size.width / 2f, ly))
                drawText(t2, topLeft = Offset(cx - t2.size.width / 2f, ly + t1.size.height))
            }
        }
    }
}
