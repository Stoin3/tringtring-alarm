package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.alarm.RingingSession
import com.tringtring.alarm.data.InfoWidget
import com.tringtring.alarm.data.SoundSource
import com.tringtring.alarm.info.InfoWidgetsColumn

/**
 * Het wekkerscherm zelf. Werkt zowel voor een echte wekker als voor het voorbeeld uit de editor.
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
                .padding(top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (preview) {
                InfoPill("Voorbeeld van je wekkerscherm")
                Spacer(Modifier.height(8.dp))
            }
            AnimatedVisibility(shown, enter = fadeIn(tween(700)) + slideInVertically(tween(700)) { -it / 3 }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RingingBell(Modifier.size(120.dp), ringing = active)
                    val title = session.alarm.label.ifBlank { "Wekker" }
                    val showTime = InfoWidget.CLOCK !in profile.infoWidgets
                    Text(
                        text = if (showTime) "${session.alarm.timeText}  ·  $title" else title,
                        color = Color.White,
                        style = TextStyle(fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, shadow = com.tringtring.alarm.info.TextShadow),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (session.isWakeCheckRetry) {
                        Spacer(Modifier.height(8.dp))
                        InfoPill(
                            "Je reageerde niet op de wake-up check",
                            color = Color(0xCCFF5C7A),
                        )
                    }
                    youTubeProblem?.let {
                        Spacer(Modifier.height(8.dp))
                        InfoPill(
                            if (preview) "YouTube kon niet worden afgespeeld" else "YouTube lukt niet, reservegeluid speelt",
                            color = Color(0x99000000),
                        )
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
            ) {
                AnimatedVisibility(shown, enter = fadeIn(tween(900, delayMillis = 250)) + slideInVertically(tween(900, delayMillis = 250)) { it / 4 }) {
                    InfoWidgetsColumn(profile.infoWidgets)
                }
            }

            AnimatedVisibility(shown, enter = fadeIn(tween(700, delayMillis = 400)) + slideInVertically(tween(700, delayMillis = 400)) { it }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (session.canSnooze) {
                        SnoozeButton(profile.snoozeMinutes, session.snoozesLeft, onSnooze)
                    } else {
                        Text(
                            if (profile.maxSnoozes == 0) "Snoozen staat uit voor deze wekker" else "Geen snoozes meer over",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            style = TextStyle(fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Body, shadow = com.tringtring.alarm.info.TextShadow),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    SlideToDismiss(onDismiss = onDismiss)
                }
            }
        }
    }
}
