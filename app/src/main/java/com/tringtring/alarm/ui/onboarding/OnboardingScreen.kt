package com.tringtring.alarm.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tringtring.alarm.R
import com.tringtring.alarm.ui.art.PermissionsArt
import com.tringtring.alarm.ui.art.PersonalizeArt
import com.tringtring.alarm.ui.art.SunriseArt
import com.tringtring.alarm.ui.art.WakeCheckArt
import com.tringtring.alarm.ui.components.SettingsCard
import com.tringtring.alarm.ui.permissions.PermissionsList
import kotlinx.coroutines.launch

private data class IntroPage(
    val title: String,
    val text: String,
    val art: @Composable (Modifier) -> Unit,
)

private val pages = listOf(
    IntroPage(
        "Welkom bij TringTring",
        "Word rustig wakker met zelfgemaakte geluiden die langzaam harder worden, en een wekkerscherm met het weer, je agenda en meer.",
    ) { SunriseArt(it) },
    IntroPage(
        "Elke wekker op zijn eigen manier",
        "Stel standaarden in voor alle wekkers en pas per wekker aan wat je wilt: geluid, eigen mp3 of YouTube, snooze, achtergrond en zelfs je lampen via Home Assistant.",
    ) { PersonalizeArt(it) },
    IntroPage(
        "Ben je echt wakker?",
        "Met de wake-up check vraagt TringTring na het uitzetten of je wakker bent. Reageer je niet op tijd, dan gaat de wekker opnieuw af. Ook je slaap wordt bijgehouden.",
    ) { WakeCheckArt(it) },
)

/** Introductie bij eerste gebruik, eindigt met de lijst van machtigingen. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pageCount = pages.size + 1
    val pager = rememberPagerState { pageCount }
    val scope = rememberCoroutineScope()
    val isLast = pager.currentPage == pageCount - 1

    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surfaceContainer),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ui_logo), null, Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text("TringTring", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (!isLast) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(pageCount - 1) } }) { Text("Overslaan") }
            }
        }

        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
            if (index < pages.size) {
                val page = pages[index]
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    page.art(Modifier.size(260.dp))
                    Spacer(Modifier.height(32.dp))
                    Text(page.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        page.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PermissionsArt(Modifier.size(150.dp).padding(top = 8.dp))
                    Text("Nog even regelen", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(
                        "Zodat je wekker altijd op tijd en schermvullend afgaat. Je kunt dit later ook nog bij Instellingen doen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp, start = 12.dp, end = 12.dp),
                    )
                    SettingsCard { PermissionsList() }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                repeat(pageCount) { i ->
                    val selected = pager.currentPage == i
                    val w by animateDpAsState(if (selected) 22.dp else 8.dp, label = "dot")
                    val c by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        label = "dotc",
                    )
                    Box(
                        Modifier
                            .height(8.dp)
                            .width(w)
                            .background(c, CircleShape),
                    )
                }
            }
            Button(
                onClick = {
                    if (isLast) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier.height(52.dp),
            ) {
                Text(if (isLast) "Aan de slag" else "Volgende")
                Spacer(Modifier.width(8.dp))
                Icon(if (isLast) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
    }
}
