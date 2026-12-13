package com.tringtring.alarm.info

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.InfoWidget
import com.tringtring.alarm.sleep.SleepSummary
import com.tringtring.alarm.sleep.SleepTracker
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
internal val TextShadow = Shadow(Color(0x66000000), Offset(0f, 2f), 8f)
private val Soft = Color.White.copy(alpha = 0.72f)

/** "zaterdag 13 december" */
fun dutchDate(date: LocalDate = LocalDate.now()): String = date.format(DateFmt)

/**
 * De info-blokken die de gebruiker koos, in die volgorde. CLOCK en DATE zijn grote tekst,
 * de overige blokken zijn glazen kaarten. Elk blok haalt zijn eigen gegevens op.
 */
@Composable
fun InfoWidgetsColumn(widgets: List<InfoWidget>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        widgets.distinct().forEach { w ->
            when (w) {
                InfoWidget.CLOCK -> BigClock()
                InfoWidget.DATE -> DateLine()
                InfoWidget.WEATHER -> WeatherCard()
                InfoWidget.AGENDA -> AgendaCard()
                InfoWidget.HOROSCOPE -> HoroscopeCard()
                InfoWidget.SLEEP -> SleepCard()
            }
        }
    }
}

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

@Composable
fun BigClock(modifier: Modifier = Modifier) {
    val now = rememberNow()
    val text = now.format(TimeFmt)
    Text(
        text = text,
        modifier = modifier,
        color = Color.White,
        style = TextStyle(
            fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display,
            fontSize = 96.sp,
            lineHeight = 100.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-2).sp,
            shadow = TextShadow,
            textAlign = TextAlign.Center,
        ),
    )
}

@Composable
fun DateLine(modifier: Modifier = Modifier) {
    val now = rememberNow()
    Text(
        text = dutchDate(now.toLocalDate()),
        modifier = modifier,
        color = Color.White.copy(alpha = 0.92f),
        style = TextStyle(fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Body, fontSize = 22.sp, fontWeight = FontWeight.Medium, shadow = TextShadow, textAlign = TextAlign.Center),
    )
}

/** Glasachtige kaart: doorschijnend wit met een lichte rand. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.09f))))
            .background(Color(0x1A0B0820))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))), shape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        content = content,
    )
}

@Composable
private fun CardTitle(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(Dutch),
            color = Soft,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.6.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Text(trailing, color = Soft, fontSize = 12.sp, maxLines = 1)
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 20.sp)
}

// ------------------------------------------------------------------ weer

@Composable
fun WeatherCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by context.appContainer.settings.settings.collectAsState()
    val state by produceState<WeatherState>(WeatherState.Loading, settings.weatherLocation) {
        value = WeatherClient.load(context)
    }
    GlassCard(modifier) {
        AnimatedContent(state, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "weer") { s ->
            when (s) {
                WeatherState.Loading -> Column {
                    CardTitle("Weer")
                    Hint("Weer ophalen...")
                }
                WeatherState.NeedsLocation -> Column {
                    CardTitle("Weer")
                    Hint("Stel een locatie in")
                }
                is WeatherState.Failed -> Column {
                    CardTitle("Weer")
                    Hint(s.message)
                }
                is WeatherState.Ready -> WeatherContent(s.weather, s.stale)
            }
        }
    }
}

@Composable
private fun WeatherContent(w: WeatherNow, stale: Boolean) {
    Column {
        val updated = if (stale) "bijgewerkt " + Instant.ofEpochMilli(w.fetchedAtMillis).atZone(ZoneId.systemDefault()).format(TimeFmt) else null
        CardTitle("Weer · " + w.locationName.substringBefore(","), updated)
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherGlyph(w.kind, w.isDay, Modifier.size(64.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${w.temperature.roundToInt()}°",
                    color = Color.White,
                    fontSize = 40.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Light,
                )
                Text(w.description, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (w.maxTemp != null && w.minTemp != null) {
                    Text("${w.maxTemp.roundToInt()}° / ${w.minTemp.roundToInt()}°", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
                w.precipitationProbability?.let { p ->
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RainDot(Modifier.size(10.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("$p% kans op regen", color = Soft, fontSize = 13.sp)
                    }
                }
            }
        }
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

// ------------------------------------------------------------------ agenda

@Composable
fun AgendaCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val day by produceState<Result<AgendaDay?>?>(null) {
        value = runCatching { AgendaReader.today(context) }
    }
    GlassCard(modifier) {
        val today = LocalDate.now()
        Row(verticalAlignment = Alignment.Top) {
            CalendarGlyph(Modifier.size(28.dp).padding(top = 1.dp), today.dayOfMonth)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                CardTitle("Agenda vandaag")
                val result = day
                when {
                    result == null -> Hint("Afspraken laden...")
                    result.isFailure -> Hint("Agenda kon niet worden gelezen")
                    result.getOrNull() == null -> Hint("Geef agenda-toegang in Instellingen om je afspraken te zien")
                    else -> {
                        val d = result.getOrNull()!!
                        if (d.events.isEmpty()) {
                            Hint("Geen afspraken meer vandaag. Geniet ervan!")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                d.events.forEach { AgendaRow(it) }
                                if (d.more > 0) {
                                    Text("+ ${d.more} meer", color = Soft, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaRow(e: AgendaEvent) {
    val zone = ZoneId.systemDefault()
    val time = if (e.allDay) "Hele dag" else Instant.ofEpochMilli(e.beginMillis).atZone(zone).format(TimeFmt)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(e.color?.let { Color(it) } ?: Color(0xFFFF7A8A))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            time,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(72.dp),
            maxLines = 1,
        )
        Text(e.title, color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ------------------------------------------------------------------ horoscoop

@Composable
fun HoroscopeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by context.appContainer.settings.settings.collectAsState()
    val sign = remember(settings.birthDate) { Horoscope.signFor(settings.birthDate) }
    GlassCard(modifier) {
        if (sign == null) {
            CardTitle("Horoscoop")
            Hint("Stel je geboortedatum in bij Instellingen")
            return@GlassCard
        }
        val today = LocalDate.now()
        val h = remember(sign, today) { Horoscope.daily(sign, today) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(sign.element.colorTop), Color(sign.element.colorBottom)))),
                contentAlignment = Alignment.Center,
            ) {
                ZodiacGlyph(sign, Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(sign.dutchName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("${sign.rangeText} · ${sign.element.label}", color = Soft, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${h.luckyNumber}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("geluksgetal", color = Soft, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(h.text, color = Color.White.copy(alpha = 0.93f), fontSize = 15.sp, lineHeight = 21.sp)
    }
}

// ------------------------------------------------------------------ slaap

/** "Je sliep 7 u 12 min (23:41 - 06:53)" */
fun sleepText(s: SleepSummary): String {
    val zone = ZoneId.systemDefault()
    val mins = s.durationMinutes.coerceAtLeast(0)
    val from = Instant.ofEpochMilli(s.sleepStartMillis).atZone(zone).format(TimeFmt)
    val to = Instant.ofEpochMilli(s.wakeMillis).atZone(zone).format(TimeFmt)
    return "Je sliep ${mins / 60} u ${mins % 60} min ($from - $to)"
}

@Composable
fun SleepCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val summary by produceState<Result<SleepSummary?>?>(null) {
        value = runCatching { SleepTracker.lastNight(context) }
    }
    GlassCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepGlyph(Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                CardTitle("Slaap afgelopen nacht")
                val s = summary?.getOrNull()
                when {
                    summary == null -> Hint("Slaapgegevens laden...")
                    s == null -> Hint("Nog geen slaapgegevens van afgelopen nacht")
                    else -> {
                        Text(sleepText(s), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(8.dp))
                        SleepBar(s.durationMinutes / (8f * 60f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepBar(fraction: Float) {
    Canvas(Modifier.fillMaxWidth().height(6.dp)) {
        val y = size.height / 2
        drawLine(Color.White.copy(alpha = 0.18f), Offset(y, y), Offset(size.width - y, y), size.height, StrokeCap.Round)
        val f = fraction.coerceIn(0.03f, 1f)
        drawLine(
            Brush.horizontalGradient(listOf(Color(0xFF8B7CFF), Color(0xFF66E0FF))),
            Offset(y, y), Offset(y + (size.width - 2 * y) * f, y), size.height, StrokeCap.Round,
        )
    }
}
