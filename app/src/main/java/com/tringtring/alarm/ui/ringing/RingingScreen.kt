package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.alarm.RingingSession
import com.tringtring.alarm.data.InfoWidget
import com.tringtring.alarm.data.SoundSource
import com.tringtring.alarm.info.ClockText
import com.tringtring.alarm.info.ClockTexts
import com.tringtring.alarm.info.DateText
import com.tringtring.alarm.info.InfoData
import com.tringtring.alarm.info.InfoDensity
import com.tringtring.alarm.info.InfoPanel
import com.tringtring.alarm.info.TextShadow
import com.tringtring.alarm.info.panelWidgets
import com.tringtring.alarm.info.rememberClockTexts
import com.tringtring.alarm.info.rememberInfoData
import com.tringtring.alarm.ui.theme.AppFonts

/**
 * Het wekkerscherm zelf. Werkt zowel voor een echte wekker als voor het voorbeeld uit de editor.
 *
 * Opbouw: bovenaan grote klok en datum, daaronder één rustig info-paneel, onderaan de schuifknop
 * en de snoozeknop. Het bovenste deel krijgt precies de ruimte boven de knoppen en kiest zelf de
 * compactste stand die nodig is om alles zonder scrollen en zonder overlap te tonen.
 *
 * @param active false zodra de sessie voorbij is (dan stopt o.a. YouTube direct).
 * @param playYouTube of de YouTube-speler gestart moet worden (alleen als het geluid YouTube is).
 */
@Composable
fun RingingScreen(
    session: RingingSession,
    preview: Boolean,
    active: Boolean,
    playYouTube: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onYouTubePlaying: () -> Unit,
    onYouTubeFailed: (String) -> Unit,
) {
    val profile = session.profile
    var youTubeProblem by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown) 1f else 0f, tween(800), label = "verschijnen")
    val controlsAppear by animateFloatAsState(if (shown) 1f else 0f, tween(700, delayMillis = 300), label = "knoppen")

    val widgets = profile.infoWidgets.distinct()
    val data = rememberInfoData(widgets)
    val clock = rememberClockTexts()

    Box(Modifier.fillMaxSize()) {
        // De YouTube-speler ligt achter de achtergrond: onzichtbaar, maar groot genoeg om af te spelen.
        val sound = profile.sound
        if (playYouTube && sound is SoundSource.YouTube) {
            YouTubeAlarmPlayer(
                sound = sound,
                volumePct = profile.volumePct,
                fadeInSeconds = profile.fadeInSeconds,
                active = active,
                onPlaying = onYouTubePlaying,
                onFailed = {
                    youTubeProblem = it
                    onYouTubeFailed(it)
                },
                modifier = Modifier
                    .size(256.dp, 144.dp)
                    .align(Alignment.Center),
            )
        }

        RingingBackground(profile.background)

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Bovenste deel: alles wat boven de knoppen past; nooit eronder.
            FitToHeight(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .graphicsLayer {
                        alpha = appear
                        translationY = (1f - appear) * -24.dp.toPx()
                    },
            ) { density, live ->
                TopContent(
                    session = session,
                    preview = preview,
                    youTubeProblem = youTubeProblem,
                    widgets = widgets,
                    data = data,
                    clock = clock,
                    density = density,
                    live = live,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Altijd aanwezig (vaste hoogte vanaf het eerste frame), alleen in beeld laten glijden.
            Column(
                Modifier.graphicsLayer {
                    alpha = controlsAppear
                    translationY = (1f - controlsAppear) * 48.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SlideToDismiss(onDismiss = onDismiss)
                Spacer(Modifier.height(10.dp))
                if (session.canSnooze) {
                    SnoozeButton(profile.snoozeMinutes, session.snoozesLeft, onSnooze)
                } else {
                    Text(
                        if (profile.maxSnoozes == 0) "Snoozen staat uit voor deze wekker" else "Geen snoozes meer over",
                        color = Color.White.copy(alpha = 0.8f),
                        style = TextStyle(fontFamily = AppFonts.Body, fontSize = 14.sp, shadow = TextShadow),
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** Klok, datum, meldingen en het info-paneel in de gekozen [density]. */
@Composable
private fun TopContent(
    session: RingingSession,
    preview: Boolean,
    youTubeProblem: String?,
    widgets: List<InfoWidget>,
    data: InfoData,
    clock: ClockTexts,
    density: InfoDensity,
    live: Boolean,
) {
    val showClock = InfoWidget.CLOCK in widgets
    val showDate = InfoWidget.DATE in widgets
    val label = session.alarm.label.trim()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (preview) {
            InfoPill("Voorbeeld van je wekkerscherm")
            Spacer(Modifier.height(if (density == InfoDensity.Roomy) 10.dp else 6.dp))
        }

        if (showClock) {
            // Kleine titel boven de klok: de naam van de wekker (of gewoon "Wekker").
            Text(
                label.ifBlank { "Wekker" },
                color = Color.White.copy(alpha = 0.85f),
                style = TextStyle(
                    fontFamily = AppFonts.Display,
                    fontSize = if (density == InfoDensity.Roomy) 18.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = TextShadow,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ClockText(clock.time, density)
        } else {
            val title = label.ifBlank { "Wekker" }
            Text(
                "${session.alarm.timeText}  ·  $title",
                color = Color.White,
                style = TextStyle(
                    fontFamily = AppFonts.Display,
                    fontSize = if (density == InfoDensity.Roomy) 30.sp else 26.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = TextShadow,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showDate) {
            if (!showClock) Spacer(Modifier.height(4.dp))
            DateText(clock.date, density)
        }

        if (session.isWakeCheckRetry) {
            Spacer(Modifier.height(8.dp))
            InfoPill("Je reageerde niet op de wake-up check", color = Color(0xCCFF5C7A))
        }
        if (youTubeProblem != null) {
            Spacer(Modifier.height(8.dp))
            InfoPill(
                if (preview) "YouTube kon niet worden afgespeeld" else "YouTube lukt niet, reservegeluid speelt",
                color = Color(0x99000000),
            )
        }

        if (panelWidgets(widgets).isNotEmpty()) {
            Spacer(
                Modifier.height(
                    when (density) {
                        InfoDensity.Roomy -> 22.dp
                        InfoDensity.Compact -> 16.dp
                        InfoDensity.Tight -> 12.dp
                        InfoDensity.Minimal -> 8.dp
                    }
                )
            )
            InfoPanel(widgets, data, density, live = live)
        }
    }
}

/**
 * Meet de inhoud in elke [InfoDensity] (van ruim naar compact) en toont de eerste die in de
 * beschikbare hoogte past; past geen enkele, dan de compactste (afgekapt, nooit over de knoppen).
 * De meetversies worden niet getekend en draaien zonder animaties. De gekozen versie staat iets
 * boven het midden van de vrije ruimte.
 */
@Composable
private fun FitToHeight(
    modifier: Modifier = Modifier,
    content: @Composable (density: InfoDensity, live: Boolean) -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val levels = InfoDensity.entries
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        var chosen = levels.last()
        if (!constraints.hasBoundedHeight) {
            chosen = levels.first()
        } else {
            for (level in levels) {
                val height = subcompose("meet-$level") { content(level, false) }
                    .maxOfOrNull { it.measure(loose).height } ?: 0
                if (height <= constraints.maxHeight) {
                    chosen = level
                    break
                }
            }
        }
        val placeables = subcompose("scherm") { content(chosen, true) }
            .map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            placeables.forEach {
                val free = (height - it.height).coerceAtLeast(0)
                it.placeRelative((width - it.width) / 2, (free * 0.3f).toInt())
            }
        }
    }
}
