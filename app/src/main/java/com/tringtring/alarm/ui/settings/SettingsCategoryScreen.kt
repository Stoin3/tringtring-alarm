package com.tringtring.alarm.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.BuildConfig
import com.tringtring.alarm.R
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.GlobalSettings
import com.tringtring.alarm.data.ReminderKind
import com.tringtring.alarm.data.ReminderSettings
import com.tringtring.alarm.data.SettingsRepository
import com.tringtring.alarm.discord.DiscordSettingsCard
import com.tringtring.alarm.ha.HomeAssistantSettingsCard
import com.tringtring.alarm.ui.components.AlarmProfileEditor
import com.tringtring.alarm.ui.components.ExactDurationRow
import com.tringtring.alarm.ui.components.ProfileField
import com.tringtring.alarm.ui.components.SectionHeader
import com.tringtring.alarm.ui.components.SettingRow
import com.tringtring.alarm.ui.components.SettingsCard
import com.tringtring.alarm.ui.navigation.LocalMessenger
import com.tringtring.alarm.ui.permissions.PermissionsList
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Pagina met de instellingen van één categorie. Met [focusKey] (vanuit de zoekfunctie) scrollt
 * de pagina naar die instelling en licht die even op.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsCategoryScreen(
    categoryId: String?,
    focusKey: String?,
    onBack: () -> Unit,
    onOpenCategory: (SettingsCategory, String?) -> Unit,
) {
    val category = SettingsCategory.byId(categoryId) ?: SettingsCategory.SOUND
    val context = LocalContext.current
    val repo = context.appContainer.settings
    val settings by repo.settings.collectAsStateWithLifecycle()
    val messenger = LocalMessenger.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scroll = rememberScrollState()
    val anchors = remember { SettingAnchors() }
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var focusHandled by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current

    LaunchedEffect(focusKey) {
        if (focusKey == null || focusHandled) return@LaunchedEffect
        focusHandled = true
        // Wacht tot de pagina is opgebouwd en de overgangsanimatie grotendeels klaar is.
        delay(280)
        val vp = viewport
        val y = vp?.let { anchors.offsetIn(it, focusKey) }
        if (y != null) {
            val margin = with(density) { 12.dp.toPx() }
            scroll.animateScrollTo((scroll.value + y - margin).roundToInt().coerceAtLeast(0))
        }
        anchors.highlighted = focusKey
        delay(1600)
        anchors.highlighted = null
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryGlyph(category, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(category.title, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Terug") }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(messenger.hostState) },
    ) { padding ->
        CompositionLocalProvider(LocalSettingAnchors provides anchors) {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .onGloballyPositioned { viewport = it }
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp),
            ) {
                CategoryContent(category, settings, repo, focusKey, onOpenCategory)
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun ColumnScope.CategoryContent(
    category: SettingsCategory,
    settings: GlobalSettings,
    repo: SettingsRepository,
    focusKey: String?,
    onOpenCategory: (SettingsCategory, String?) -> Unit,
) {
    val focusField = SettingKeys.profileField(focusKey)

    when (category) {
        SettingsCategory.SOUND -> {
            DefaultsNote()
            DefaultsEditor(
                settings, repo, focusField,
                setOf(ProfileField.SOUND, ProfileField.VOLUME, ProfileField.FADE_IN, ProfileField.VIBRATE),
                expanded = setOf(ProfileField.SOUND),
            )
        }

        SettingsCategory.SNOOZE -> {
            DefaultsNote()
            DefaultsEditor(settings, repo, focusField, setOf(ProfileField.SNOOZE_MINUTES, ProfileField.MAX_SNOOZES))
            Hint("Zet het maximum op 'Geen' om snoozen helemaal uit te zetten. De snooze-knop verdwijnt dan van het wekkerscherm.")
        }

        SettingsCategory.WAKE_CHECK -> {
            DefaultsNote()
            DefaultsEditor(settings, repo, focusField, setOf(ProfileField.WAKE_CHECK))
            Hint("Handig als je de neiging hebt om na het uitzetten weer in slaap te vallen.")
        }

        SettingsCategory.ALARM_SCREEN -> {
            DefaultsNote()
            DefaultsEditor(
                settings, repo, focusField,
                setOf(ProfileField.BACKGROUND, ProfileField.INFO_WIDGETS),
                expanded = setOf(ProfileField.BACKGROUND, ProfileField.INFO_WIDGETS),
            )
        }

        SettingsCategory.LIGHTS -> {
            SectionHeader("Koppeling", subtitle = "Verbind TringTring met je Home Assistant.")
            HomeAssistantSettingsCard(
                config = settings.homeAssistant,
                onConfigChange = { c -> repo.update { it.copy(homeAssistant = c) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .settingAnchor(SettingKeys.HOME_ASSISTANT),
            )
            SectionHeader(
                "Standaard voor alle wekkers",
                subtitle = "Welke lampen aangaan, hoe fel en hoe snel. Per wekker aan te passen.",
            )
            DefaultsEditor(settings, repo, focusField, setOf(ProfileField.LIGHTS), expanded = setOf(ProfileField.LIGHTS))
        }

        SettingsCategory.REMINDERS -> {
            val update = { f: (ReminderSettings) -> ReminderSettings -> repo.update { it.copy(reminders = f(it.reminders)) } }
            SectionHeader("Avond", subtitle = "Komt binnen zodra je tussen 18:00 en 04:00 een wekker aanzet of opslaat.")
            ReminderListCard(
                ReminderKind.EVENING, settings.reminders, update,
                Modifier.settingAnchor(SettingKeys.EVENING_REMINDERS),
            )
            SectionHeader(
                "Ochtend",
                subtitle = "Komt binnen ${ReminderSettings.MORNING_DELAY_MINUTES} minuten nadat je wekker is afgegaan, ook als je snoozet.",
            )
            ReminderListCard(
                ReminderKind.MORNING, settings.reminders, update,
                Modifier.settingAnchor(SettingKeys.MORNING_REMINDERS),
            )
            Hint("Tik op een reminder om de tekst te wijzigen of hem te verwijderen.")
        }

        SettingsCategory.DISCORD -> {
            SectionHeader(
                "Treinreis Morgen",
                subtitle = "De bot stuurt elke avond om 20:00 de wekkertijden in Discord. TringTring leest die melding op je telefoon en zet je wekker.",
            )
            DiscordSettingsCard(
                config = settings.discord,
                onConfigChange = { c -> repo.update { it.copy(discord = c) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .settingAnchor(SettingKeys.DISCORD),
            )
            Hint(
                "Staat er 'vakantie' als les in het bericht, dan wordt er géén wekker gezet. Je krijgt altijd een melding: " +
                    "als de wekker is ingesteld, en ook als het NIET gelukt is. De wekker gebruikt je standaard " +
                    "wekkerinstellingen en is in de lijst als gewone eenmalige wekker te zien en aan te passen.",
            )
        }

        SettingsCategory.WEATHER -> {
            SectionHeader("Op het wekkerscherm", subtitle = "Voor het weerbericht en je dagelijkse horoscoop.")
            SettingsCard {
                WeatherLocationSetting(
                    settings.weatherLocation,
                    onChange = { loc -> repo.update { it.copy(weatherLocation = loc) } },
                    modifier = Modifier.settingAnchor(SettingKeys.WEATHER),
                )
                CardDivider()
                BirthDateRow(
                    settings.birthDate,
                    onChange = { iso -> repo.update { it.copy(birthDate = iso) } },
                    modifier = Modifier.settingAnchor(SettingKeys.BIRTH_DATE),
                )
            }
            LinkRow("Kies welke info je ziet bij het afgaan") {
                onOpenCategory(SettingsCategory.ALARM_SCREEN, SettingKeys.field(ProfileField.INFO_WIDGETS))
            }
        }

        SettingsCategory.SLEEP -> SleepSettings(settings, repo)

        SettingsCategory.APPEARANCE -> {
            SectionHeader("Thema", subtitle = "Wijzigt meteen. Het wekkerscherm zelf blijft donker.")
            ThemePicker(
                selectedId = settings.themeId,
                onSelect = { id -> repo.update { it.copy(themeId = id) } },
                modifier = Modifier.settingAnchor(SettingKeys.THEME),
            )
        }

        SettingsCategory.PERMISSIONS -> {
            SectionHeader(
                "Wat TringTring mag",
                subtitle = "Wordt bijgewerkt zodra je terugkomt in de app. 'Belangrijk' is nodig om op tijd wakker te worden.",
            )
            SettingsCard {
                PermissionsList(rowModifier = { p -> Modifier.settingAnchor(SettingKeys.permission(p)) })
            }
        }

        SettingsCategory.ABOUT -> {
            Spacer(Modifier.height(12.dp))
            SettingsCard {
                Row(
                    Modifier
                        .settingAnchor(SettingKeys.VERSION)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(R.drawable.ui_logo), null, Modifier.size(56.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TringTring", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Versie ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                CardDivider()
                SettingRow(
                    "Introductie opnieuw bekijken",
                    subtitle = "De rondleiding van de eerste start, inclusief machtigingen",
                    icon = Icons.Rounded.Replay,
                    modifier = Modifier
                        .settingAnchor(SettingKeys.INTRO)
                        .clickable { repo.update { it.copy(onboardingDone = false) } },
                    trailing = {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                )
            }
        }
    }
}

@Composable
private fun SleepSettings(settings: GlobalSettings, repo: SettingsRepository) {
    val sleep = settings.sleep
    SectionHeader("Slaapmeting", subtitle = "Health Connect-toegang regel je in het tabblad Slaap.")
    SettingsCard {
        SettingRow(
            "Slaap bijhouden",
            subtitle = "Schat je slaap aan de hand van wanneer je je telefoon gebruikt. Vereist gebruikstoegang.",
            icon = Icons.Rounded.Visibility,
            modifier = Modifier.settingAnchor(SettingKeys.SLEEP_TRACKING),
            trailing = {
                Switch(sleep.trackingEnabled, { on -> repo.update { it.copy(sleep = it.sleep.copy(trackingEnabled = on)) } })
            },
        )
        Column(
            Modifier
                .settingAnchor(SettingKeys.SLEEP_MIN_USAGE)
                .padding(start = 68.dp, end = 16.dp, bottom = 8.dp),
        ) {
            Text(
                "Korter dan ${sleep.minRealUsageSeconds} s op je telefoon kijken telt niet als wakker zijn",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ExactDurationRow(
                "Minimale gebruiksduur", sleep.minRealUsageSeconds, minSeconds = 5, maxSeconds = 1800,
                onChange = { sec -> repo.update { it.copy(sleep = it.sleep.copy(minRealUsageSeconds = sec)) } },
            )
            Slider(
                value = sleep.minRealUsageSeconds.coerceIn(10, 300).toFloat(),
                onValueChange = { v ->
                    val sec = ((v / 10f).roundToInt() * 10).coerceIn(10, 300)
                    if (sec != sleep.minRealUsageSeconds) repo.update { it.copy(sleep = it.sleep.copy(minRealUsageSeconds = sec)) }
                },
                valueRange = 10f..300f,
                steps = 28,
                enabled = sleep.trackingEnabled,
            )
        }
        CardDivider()
        SettingRow(
            "Synchroniseren met Health Connect",
            subtitle = "Slaap opslaan in Health Connect, zodat ook Samsung Health het ziet.",
            icon = Icons.Rounded.Favorite,
            modifier = Modifier.settingAnchor(SettingKeys.HEALTH_CONNECT),
            trailing = {
                Switch(sleep.syncHealthConnect, { on -> repo.update { it.copy(sleep = it.sleep.copy(syncHealthConnect = on)) } })
            },
        )
    }
}

/** Editor voor een deel van de standaard-wekkerinstellingen ([GlobalSettings.defaults]). */
@Composable
private fun DefaultsEditor(
    settings: GlobalSettings,
    repo: SettingsRepository,
    focusField: ProfileField?,
    fields: Set<ProfileField>,
    expanded: Set<ProfileField> = emptySet(),
) {
    AlarmProfileEditor(
        profile = settings.defaults,
        haConfig = settings.homeAssistant,
        onChange = { _, p -> repo.update { it.copy(defaults = p) } },
        fields = fields,
        initiallyExpanded = expanded + listOfNotNull(focusField),
        fieldModifier = { f -> Modifier.settingAnchor(SettingKeys.field(f)) },
    )
}

/** Uitleg bovenaan categorieën met standaard-wekkerinstellingen. */
@Composable
private fun DefaultsNote() {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 14.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                "Standaard voor alle wekkers. Per wekker pas je dit aan in de wekker zelf.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp),
    )
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.padding(top = 8.dp)) {
        Text(text)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}
