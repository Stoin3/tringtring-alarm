package com.tringtring.alarm.info

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.InfoWidget
import com.tringtring.alarm.sleep.SleepSummary
import com.tringtring.alarm.sleep.SleepTracker
import com.tringtring.alarm.ui.theme.AppFonts
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Dutch: Locale = Locale.forLanguageTag("nl-NL")
private val TimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Dutch)
private val DateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Dutch)

/** Zachte schaduw zodat witte tekst leesbaar blijft op elke achtergrond. */
internal val TextShadow = Shadow(Color(0x80000000), Offset(0f, 2f), 10f)
private val Soft = Color.White.copy(alpha = 0.74f)

/** "zaterdag 13 december" */
fun dutchDate(date: LocalDate = LocalDate.now()): String = date.format(DateFmt)

/**
 * Hoe compact het wekkerscherm getekend wordt. Het scherm probeert [Roomy] eerst en zakt automatisch
 * naar een compactere stand zolang de inhoud niet in de beschikbare hoogte past.
 */
enum class InfoDensity { Roomy, Compact, Tight, Minimal }

/** De info-blokken die in het gedeelde paneel komen (klok en datum staan erboven). */
fun panelWidgets(widgets: List<InfoWidget>): List<InfoWidget> =
    widgets.distinct().filter { it != InfoWidget.CLOCK && it != InfoWidget.DATE }

// ------------------------------------------------------------------ klok en datum

/** Huidige tijd, elke seconde bijgewerkt. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000L - System.currentTimeMillis() % 1_000L)
        }
    }
    return now
}

@Immutable
data class ClockTexts(val time: String, val date: String)

/** Tijd ("06:30") en datum als tekst; verandert (en hertekent) alleen als de tekst echt verandert. */
@Composable
fun rememberClockTexts(): ClockTexts {
    fun current(): ClockTexts {
        val now = LocalDateTime.now()
        return ClockTexts(now.format(TimeFmt), dutchDate(now.toLocalDate()))
    }
    var texts by remember { mutableStateOf(current()) }
    LaunchedEffect(Unit) {
        while (true) {
            texts = current()
            delay(1_000L - System.currentTimeMillis() % 1_000L)
        }
    }
    return texts
}

@Composable
fun ClockText(time: String, density: InfoDensity, modifier: Modifier = Modifier) {
    val size = when (density) {
        InfoDensity.Roomy -> 92.sp
        InfoDensity.Compact -> 80.sp
        InfoDensity.Tight -> 68.sp
        InfoDensity.Minimal -> 56.sp
    }
    Text(
        text = time,
        modifier = modifier,
        color = Color.White,
        maxLines = 1,
        style = TextStyle(
            fontFamily = AppFonts.Display,
            fontSize = size,
            lineHeight = size * 1.04f,
            fontWeight = FontWeight.Light,
            letterSpacing = (-1).sp,
            shadow = TextShadow,
            textAlign = TextAlign.Center,
        ),
    )
}

@Composable
fun DateText(date: String, density: InfoDensity, modifier: Modifier = Modifier) {
    val size = when (density) {
        InfoDensity.Roomy -> 21.sp
        InfoDensity.Compact -> 19.sp
        InfoDensity.Tight -> 17.sp
        InfoDensity.Minimal -> 16.sp
    }
    Text(
        text = date,
        modifier = modifier,
        color = Color.White.copy(alpha = 0.94f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = AppFonts.Body, fontSize = size, fontWeight = FontWeight.SemiBold, shadow = TextShadow, textAlign = TextAlign.Center),
    )
}

// ------------------------------------------------------------------ gegevens

/** Alle gegevens voor het paneel, één keer opgehaald (null = nog aan het laden). */
@Immutable
data class InfoData(
    val weather: WeatherState = WeatherState.Loading,
    val agenda: Result<AgendaDay?>? = null,
    val sleep: Result<SleepSummary?>? = null,
    val sign: ZodiacSign? = null,
    val horoscope: DailyHoroscope? = null,
)

/** Haalt alleen de gegevens op van de gekozen blokken. */
@Composable
fun rememberInfoData(widgets: List<InfoWidget>): InfoData {
    val context = LocalContext.current
    val settings by context.appContainer.settings.settings.collectAsState()
    val wantWeather = InfoWidget.WEATHER in widgets
    val wantAgenda = InfoWidget.AGENDA in widgets
    val wantSleep = InfoWidget.SLEEP in widgets
    val wantHoroscope = InfoWidget.HOROSCOPE in widgets

    val weather by produceState<WeatherState>(WeatherState.Loading, settings.weatherLocation, wantWeather) {
        if (wantWeather) value = WeatherClient.load(context)
    }
    val agenda by produceState<Result<AgendaDay?>?>(null, wantAgenda) {
        if (wantAgenda) value = runCatching { AgendaReader.today(context) }
    }
    val sleep by produceState<Result<SleepSummary?>?>(null, wantSleep) {
        if (wantSleep) value = runCatching { SleepTracker.lastNight(context) }
    }
    val sign = remember(settings.birthDate, wantHoroscope) {
        if (wantHoroscope) Horoscope.signFor(settings.birthDate) else null
    }
    val today = LocalDate.now()
    val horoscope = remember(sign, today) { sign?.let { Horoscope.daily(it, today) } }
    return InfoData(weather, agenda, sleep, sign, horoscope)
}

// ------------------------------------------------------------------ paneel

private class Metrics(
    val padH: Dp,
    val padV: Dp,
    val glyph: Dp,
    val main: TextUnit,
    val sub: TextUnit,
)

private fun metrics(d: InfoDensity) = when (d) {
    InfoDensity.Roomy -> Metrics(16.dp, 11.dp, 36.dp, 16.sp, 13.sp)
    InfoDensity.Compact -> Metrics(16.dp, 9.dp, 30.dp, 15.sp, 12.5.sp)
    InfoDensity.Tight -> Metrics(14.dp, 8.dp, 28.dp, 15.sp, 12.5.sp)
    InfoDensity.Minimal -> Metrics(14.dp, 6.dp, 26.dp, 14.sp, 12.sp)
}

private sealed interface Block {
    data class Wide(val widget: InfoWidget) : Block
    data class Pair(val left: InfoWidget, val right: InfoWidget) : Block
}

/**
 * Eén rustig, doorschijnend donker paneel met compacte regels per blok. Bij veel blokken (3 of meer)
 * en een compacte stand worden korte blokken (weer, slaap, en in de kleinste stand de horoscoop)
 * naast elkaar in twee kolommen gezet.
 *
 * @param live false tijdens het meten: dan zonder animaties.
 */
@Composable
fun InfoPanel(
    widgets: List<InfoWidget>,
    data: InfoData,
    density: InfoDensity,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    val items = panelWidgets(widgets)
    if (items.isEmpty()) return
    val blocks = remember(items, density) { layoutBlocks(items, density) }
    val m = metrics(density)
    val shape = RoundedCornerShape(if (density == InfoDensity.Roomy) 24.dp else 20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0x5C0A0818))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
    ) {
        blocks.forEachIndexed { i, block ->
            if (i > 0) HorizontalLine(m.padH)
            when (block) {
                is Block.Wide -> Box(Modifier.fillMaxWidth().padding(horizontal = m.padH, vertical = m.padV)) {
                    WidgetContent(block.widget, data, density, chip = false, live = live)
                }
                is Block.Pair -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(start = m.padH, end = 10.dp, top = m.padV, bottom = m.padV)) {
                        WidgetContent(block.left, data, density, chip = true, live = live)
                    }
                    Box(Modifier.width(1.dp).height(m.glyph).background(Color.White.copy(alpha = 0.12f)))
                    Box(Modifier.weight(1f).padding(start = 12.dp, end = m.padH, top = m.padV, bottom = m.padV)) {
                        WidgetContent(block.right, data, density, chip = true, live = live)
                    }
                }
            }
        }
    }
}

private fun layoutBlocks(items: List<InfoWidget>, density: InfoDensity): List<Block> {
    val grid = items.size >= 3 && density != InfoDensity.Roomy
    if (!grid) return items.map { Block.Wide(it) }
    fun isShort(w: InfoWidget) = w == InfoWidget.WEATHER || w == InfoWidget.SLEEP ||
        (w == InfoWidget.HOROSCOPE && density == InfoDensity.Minimal)
    val shorts = items.filter(::isShort)
    val result = mutableListOf<Block>()
    var pairedUpTo = 0 // aantal korte blokken dat al geplaatst is
    for (w in items) {
        if (!isShort(w)) {
            result += Block.Wide(w)
            continue
        }
        val idx = shorts.indexOf(w)
        if (idx < pairedUpTo) continue
        if (idx + 1 < shorts.size) {
            result += Block.Pair(w, shorts[idx + 1])
            pairedUpTo = idx + 2
        } else {
            result += Block.Wide(w)
            pairedUpTo = idx + 1
        }
    }
    return result
}

@Composable
private fun HorizontalLine(pad: Dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = pad)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.10f))
    )
}

@Composable
private fun WidgetContent(w: InfoWidget, data: InfoData, density: InfoDensity, chip: Boolean, live: Boolean) {
    when (w) {
        InfoWidget.WEATHER -> WeatherRow(data.weather, density, chip, live)
        InfoWidget.AGENDA -> AgendaRow(data.agenda, density)
        InfoWidget.HOROSCOPE -> HoroscopeRow(data.sign, data.horoscope, density, chip)
        InfoWidget.SLEEP -> SleepRow(data.sleep, density, chip, live)
        InfoWidget.CLOCK, InfoWidget.DATE -> Unit
    }
}

// ------------------------------------------------------------------ bouwstenen

private fun body(size: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = AppFonts.Body, fontSize = size, fontWeight = weight, lineHeight = size * 1.3f)

private fun display(size: TextUnit, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = AppFonts.Display, fontSize = size, fontWeight = weight, lineHeight = size * 1.15f)

@Composable
private fun Line(
    text: String,
    style: TextStyle,
    color: Color = Color.White,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier = modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Icoon links, tekst rechts. */
@Composable
private fun GlyphRow(
    glyphSize: Dp,
    glyph: @Composable () -> Unit,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = verticalAlignment) {
        Box(Modifier.size(glyphSize), contentAlignment = Alignment.Center) { glyph() }
        Spacer(Modifier.width(12.dp))
        content()
    }
}

/** Melding in plaats van gegevens (laden, geen toestemming, ...). */
@Composable
private fun RowScope.Message(text: String, m: Metrics, chip: Boolean) {
    Line(text, body(m.sub), Soft, maxLines = if (chip) 2 else 1, modifier = Modifier.weight(1f))
}

// ------------------------------------------------------------------ weer

@Composable
private fun WeatherRow(state: WeatherState, density: InfoDensity, chip: Boolean, live: Boolean) {
    val m = metrics(density)
    val glyphSize = if (density == InfoDensity.Roomy && !chip) 42.dp else m.glyph
    val ready = state as? WeatherState.Ready
    GlyphRow(glyphSize, glyph = {
        when {
            ready == null -> CloudDot(Modifier.size(glyphSize * 0.55f))
            live -> WeatherGlyph(ready.weather.kind, ready.weather.isDay, Modifier.size(glyphSize))
            else -> Spacer(Modifier.size(glyphSize))
        }
    }) {
        when (state) {
            WeatherState.Loading -> Message("Weer ophalen...", m, chip)
            WeatherState.NeedsLocation -> Message("Stel een locatie in voor het weer", m, chip)
            is WeatherState.Failed -> Message(state.message, m, chip)
            is WeatherState.Ready -> {
                val w = state.weather
                val temp = "${w.temperature.roundToInt()}°"
                val range = if (w.maxTemp != null && w.minTemp != null) "${w.maxTemp.roundToInt()}° / ${w.minTemp.roundToInt()}°" else null
                val rain = w.precipitationProbability
                when {
                    chip -> Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Line(temp, display(m.main * 1.25f))
                            Spacer(Modifier.width(6.dp))
                            Line(w.description, body(m.sub, FontWeight.SemiBold), Color.White.copy(alpha = 0.92f))
                        }
                        val sub = listOfNotNull(range, rain?.let { "$it% regen" }).joinToString("  ·  ")
                        if (sub.isNotEmpty()) Line(sub, body(m.sub), Soft)
                    }
                    density == InfoDensity.Roomy -> {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Line(temp, display(28.sp))
                                Spacer(Modifier.width(8.dp))
                                Line(w.description, body(m.main, FontWeight.SemiBold))
                            }
                            val place = w.locationName.substringBefore(",")
                            val updated = if (state.stale) " · bijgewerkt " + Instant.ofEpochMilli(w.fetchedAtMillis).atZone(ZoneId.systemDefault()).format(TimeFmt) else ""
                            Line(place + updated, body(m.sub), Soft)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            range?.let { Line(it, display(m.main)) }
                            rain?.let { RainLine(it, m.sub) }
                        }
                    }
                    else -> {
                        Line(temp, display(m.main * 1.35f))
                        Spacer(Modifier.width(8.dp))
                        Line(w.description, body(m.main, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                        range?.let {
                            Spacer(Modifier.width(8.dp))
                            Line(it, body(m.sub, FontWeight.SemiBold))
                        }
                        rain?.let {
                            Spacer(Modifier.width(10.dp))
                            RainLine(it, m.sub)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RainLine(percent: Int, size: TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RainDot(Modifier.size(9.dp))
        Spacer(Modifier.width(4.dp))
        Line("$percent%", body(size, FontWeight.SemiBold), Soft)
    }
}

@Composable
private fun RainDot(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.5f, 0f)
            cubicTo(w * 0.5f, 0f, w, w * 0.55f, w, w * 0.68f)
            cubicTo(w, w * 0.88f, w * 0.78f, w, w * 0.5f, w)
            cubicTo(w * 0.22f, w, 0f, w * 0.88f, 0f, w * 0.68f)
            cubicTo(0f, w * 0.55f, w * 0.5f, 0f, w * 0.5f, 0f)
            close()
        }
        drawPath(p, Color(0xFF7CC4FF))
    }
}

/** Neutraal bolletje zolang er (nog) geen weer is. */
@Composable
private fun CloudDot(modifier: Modifier) {
    Box(modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
}

// ------------------------------------------------------------------ agenda

@Composable
private fun AgendaRow(result: Result<AgendaDay?>?, density: InfoDensity) {
    val m = metrics(density)
    val glyphSize = (m.glyph * 0.8f)
    val day = result?.getOrNull()
    val hasEvents = day != null && day.events.isNotEmpty()
    GlyphRow(
        glyphSize,
        glyph = { CalendarGlyph(Modifier.size(glyphSize), LocalDate.now().dayOfMonth) },
        verticalAlignment = if (hasEvents) Alignment.Top else Alignment.CenterVertically,
    ) {
        when {
            result == null -> Message("Afspraken laden...", m, chip = false)
            result.isFailure -> Message("Agenda kon niet worden gelezen", m, chip = false)
            day == null -> Message("Geef agenda-toegang om je afspraken te zien", m, chip = false)
            day.events.isEmpty() -> Message("Geen afspraken meer vandaag", m, chip = false)
            else -> {
                val max = when (density) {
                    InfoDensity.Roomy, InfoDensity.Compact -> 3
                    InfoDensity.Tight -> 2
                    InfoDensity.Minimal -> 1
                }
                val shown = day.events.take(max)
                val more = day.more + (day.events.size - shown.size)
                val moreInline = density == InfoDensity.Tight || density == InfoDensity.Minimal
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    shown.forEachIndexed { i, e ->
                        val trailing = if (moreInline && more > 0 && i == shown.lastIndex) "+$more meer" else null
                        EventLine(e, m, trailing)
                    }
                    if (!moreInline && more > 0) {
                        Line("+ $more meer", body(m.sub), Soft, modifier = Modifier.padding(start = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EventLine(e: AgendaEvent, m: Metrics, trailing: String?) {
    val time = if (e.allDay) "Hele dag" else Instant.ofEpochMilli(e.beginMillis).atZone(ZoneId.systemDefault()).format(TimeFmt)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(e.color?.let { Color(it) } ?: Color(0xFFFF7A8A))
        )
        Spacer(Modifier.width(7.dp))
        Text(
            time,
            color = Color.White,
            style = body(m.main, FontWeight.Bold),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(if (e.allDay) 70.dp else 50.dp),
        )
        Line(e.title, body(m.main), Color.White.copy(alpha = 0.92f), modifier = Modifier.weight(1f))
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Line(trailing, body(m.sub, FontWeight.SemiBold), Soft)
        }
    }
}

// ------------------------------------------------------------------ horoscoop

/** Eerste zin van de horoscoop: kort genoeg voor het wekkerscherm. */
private fun firstSentence(text: String): String {
    val end = Regex("[.!?](\\s|$)").find(text)?.range?.first ?: return text.trim()
    return text.substring(0, end + 1).trim()
}

@Composable
private fun HoroscopeRow(sign: ZodiacSign?, h: DailyHoroscope?, density: InfoDensity, chip: Boolean) {
    val m = metrics(density)
    val glyphSize = m.glyph
    GlyphRow(glyphSize, glyph = {
        if (sign == null) {
            CloudDot(Modifier.size(glyphSize * 0.55f))
        } else {
            Box(
                Modifier
                    .size(glyphSize)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(sign.element.colorTop), Color(sign.element.colorBottom)))),
                contentAlignment = Alignment.Center,
            ) {
                ZodiacGlyph(sign, Modifier.size(glyphSize * 0.6f))
            }
        }
    }) {
        if (sign == null || h == null) {
            Message("Stel je geboortedatum in voor je horoscoop", m, chip)
            return@GlyphRow
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Line(sign.dutchName, body(m.main, FontWeight.Bold))
                if (!chip && density != InfoDensity.Minimal) {
                    Line("  ·  geluksgetal ${h.luckyNumber}", body(m.sub), Soft)
                }
            }
            val lines = when {
                chip -> 1
                density == InfoDensity.Roomy || density == InfoDensity.Compact -> 2
                else -> 1
            }
            Line(firstSentence(h.text), body(m.sub * 1.08f), Color.White.copy(alpha = 0.88f), maxLines = lines)
        }
    }
}

// ------------------------------------------------------------------ slaap

private fun durationText(minutes: Long): String {
    val mins = minutes.coerceAtLeast(0)
    return "${mins / 60} u ${mins % 60} min"
}

@Composable
private fun SleepRow(result: Result<SleepSummary?>?, density: InfoDensity, chip: Boolean, live: Boolean) {
    val m = metrics(density)
    val glyphSize = m.glyph
    val s = result?.getOrNull()
    GlyphRow(glyphSize, glyph = {
        if (live) SleepGlyph(Modifier.size(glyphSize)) else Spacer(Modifier.size(glyphSize))
    }) {
        when {
            result == null -> Message("Slaap laden...", m, chip)
            s == null -> Message("Nog geen slaapgegevens van vannacht", m, chip)
            chip -> Column(Modifier.weight(1f)) {
                Line(durationText(s.durationMinutes), display(m.main * 1.15f))
                Line("geslapen", body(m.sub), Soft)
            }
            else -> {
                Line("${durationText(s.durationMinutes)} geslapen", body(m.main, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                if (density != InfoDensity.Minimal) {
                    val zone = ZoneId.systemDefault()
                    val from = Instant.ofEpochMilli(s.sleepStartMillis).atZone(zone).format(TimeFmt)
                    val to = Instant.ofEpochMilli(s.wakeMillis).atZone(zone).format(TimeFmt)
                    Spacer(Modifier.width(8.dp))
                    Line("$from - $to", body(m.sub), Soft)
                }
            }
        }
    }
}
