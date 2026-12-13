package com.tringtring.alarm.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.BuildConfig
import com.tringtring.alarm.R
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.WeatherLocation
import com.tringtring.alarm.ha.HomeAssistantSettingsCard
import com.tringtring.alarm.info.WeatherClient
import com.tringtring.alarm.ui.components.AlarmProfileEditor
import com.tringtring.alarm.ui.components.DutchLocale
import com.tringtring.alarm.ui.components.SectionHeader
import com.tringtring.alarm.ui.components.SettingRow
import com.tringtring.alarm.ui.components.SettingsCard
import com.tringtring.alarm.ui.navigation.LocalMessenger
import com.tringtring.alarm.ui.permissions.PermissionsList
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val repo = context.appContainer.settings
    val settings by repo.settings.collectAsStateWithLifecycle()
    val messenger = LocalMessenger.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Instellingen") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(messenger.hostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SectionHeader(
                "Standaardinstellingen voor alle wekkers",
                subtitle = "Elke wekker gebruikt deze instellingen, tenzij je ze in de wekker zelf aanpast.",
            )
            AlarmProfileEditor(
                profile = settings.defaults,
                haConfig = settings.homeAssistant,
                onChange = { _, p -> repo.update { it.copy(defaults = p) } },
            )

            SectionHeader("Home Assistant", subtitle = "Laat lampen langzaam aangaan als de wekker afgaat.")
            HomeAssistantSettingsCard(
                config = settings.homeAssistant,
                onConfigChange = { c -> repo.update { it.copy(homeAssistant = c) } },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader("Persoonlijk")
            SettingsCard {
                BirthDateRow(settings.birthDate) { iso -> repo.update { it.copy(birthDate = iso) } }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                WeatherLocationSetting(settings.weatherLocation) { loc -> repo.update { it.copy(weatherLocation = loc) } }
            }

            SectionHeader("Slaap", subtitle = "Health Connect-toegang regel je in het tabblad Slaap.")
            SettingsCard {
                val sleep = settings.sleep
                SettingRow(
                    "Slaap bijhouden",
                    subtitle = "Schat je slaap aan de hand van wanneer je je telefoon gebruikt. Vereist gebruikstoegang.",
                    icon = Icons.Rounded.Visibility,
                    trailing = {
                        Switch(sleep.trackingEnabled, { on -> repo.update { it.copy(sleep = it.sleep.copy(trackingEnabled = on)) } })
                    },
                )
                Column(Modifier.padding(start = 68.dp, end = 16.dp, bottom = 8.dp)) {
                    Text(
                        "Korter dan ${sleep.minRealUsageSeconds} s op je telefoon kijken telt niet als wakker zijn",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.tringtring.alarm.ui.components.ExactDurationRow(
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
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SettingRow(
                    "Synchroniseren met Health Connect",
                    subtitle = "Slaap opslaan in Health Connect, zodat ook Samsung Health het ziet.",
                    icon = Icons.Rounded.Favorite,
                    trailing = {
                        Switch(sleep.syncHealthConnect, { on -> repo.update { it.copy(sleep = it.sleep.copy(syncHealthConnect = on)) } })
                    },
                )
            }

            SectionHeader("Machtigingen", subtitle = "Wordt bijgewerkt zodra je terugkomt in de app.")
            SettingsCard { PermissionsList() }

            SectionHeader("Over")
            SettingsCard {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ui_logo), null, Modifier.size(48.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TringTring", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Versie ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { repo.update { it.copy(onboardingDone = false) } }) { Text("Introductie") }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private val birthFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", DutchLocale)

/** Westers sterrenbeeld bij een datum. */
fun zodiacSign(date: LocalDate): String {
    val md = date.monthValue * 100 + date.dayOfMonth
    return when {
        md >= 1222 || md <= 119 -> "Steenbok"
        md <= 218 -> "Waterman"
        md <= 320 -> "Vissen"
        md <= 419 -> "Ram"
        md <= 520 -> "Stier"
        md <= 620 -> "Tweelingen"
        md <= 722 -> "Kreeft"
        md <= 822 -> "Leeuw"
        md <= 922 -> "Maagd"
        md <= 1022 -> "Weegschaal"
        md <= 1121 -> "Schorpioen"
        else -> "Boogschutter"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDateRow(birthDate: String?, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val date = remember(birthDate) { birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    SettingRow(
        "Geboortedatum",
        subtitle = date?.let { "${it.format(birthFormatter)} (${zodiacSign(it)})" } ?: "Voor je dagelijkse horoscoop op het wekkerscherm",
        icon = Icons.Rounded.Cake,
        modifier = Modifier.clickable { open = true },
        trailing = {
            if (date != null) TextButton(onClick = { onChange(null) }) { Text("Wissen") }
        },
    )
    if (open) {
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialDisplayedMonthMillis = (date ?: today.minusYears(30)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1900..today.year,
            initialDisplayMode = DisplayMode.Picker,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let {
                            onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString())
                        }
                        open = false
                    },
                    enabled = state.selectedDateMillis != null,
                ) { Text("Opslaan") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Annuleren") } },
        ) {
            DatePicker(state = state, title = { Text("Geboortedatum", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun WeatherLocationSetting(location: WeatherLocation?, onChange: (WeatherLocation?) -> Unit) {
    val context = LocalContext.current
    var searching by remember { mutableStateOf(false) }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    SettingRow(
        "Weerlocatie",
        subtitle = "Voor het weerbericht op het wekkerscherm",
        icon = Icons.Rounded.Cloud,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                onChange(null)
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
            .padding(start = 56.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = location == null, onClick = null, modifier = Modifier.padding(12.dp))
        Icon(Icons.Rounded.MyLocation, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text("Apparaatlocatie", style = MaterialTheme.typography.bodyLarge)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { searching = true }
            .padding(start = 56.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = location != null, onClick = null, modifier = Modifier.padding(12.dp))
        Icon(Icons.Rounded.Place, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(location?.name ?: "Vaste plaats kiezen", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.Search, "Zoeken", tint = MaterialTheme.colorScheme.primary)
    }
    Spacer(Modifier.height(8.dp))

    if (searching) {
        LocationSearchDialog(
            onDismiss = { searching = false },
            onPick = {
                onChange(it)
                searching = false
            },
        )
    }
}

@Composable
private fun LocationSearchDialog(onDismiss: () -> Unit, onPick: (WeatherLocation) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WeatherLocation>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList(); loading = false; failed = false
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        val r = runCatching { WeatherClient.searchLocations(q) }
        loading = false
        failed = r.isFailure
        results = r.getOrDefault(emptyList())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plaats zoeken") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Plaatsnaam") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.heightIn(min = 80.dp, max = 320.dp).padding(top = 8.dp)) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp))
                        failed -> Text("Zoeken mislukt. Controleer je internetverbinding.", color = MaterialTheme.colorScheme.error)
                        query.trim().length >= 2 && results.isEmpty() -> Text("Geen plaatsen gevonden.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> LazyColumn {
                            items(results) { loc ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onPick(loc) }
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(loc.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "%.2f, %.2f".format(DutchLocale, loc.latitude, loc.longitude),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Sluiten") } },
    )
}
