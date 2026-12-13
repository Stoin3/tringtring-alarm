package com.tringtring.alarm.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tringtring.alarm.data.WeatherLocation
import com.tringtring.alarm.info.WeatherClient
import com.tringtring.alarm.ui.components.DutchLocale
import com.tringtring.alarm.ui.components.SettingRow
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/* Persoonlijke instellingen: geboortedatum (horoscoop) en weerlocatie. */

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
internal fun BirthDateRow(birthDate: String?, onChange: (String?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val date = remember(birthDate) { birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    SettingRow(
        "Geboortedatum",
        subtitle = date?.let { "${it.format(birthFormatter)} (${zodiacSign(it)})" } ?: "Voor je dagelijkse horoscoop op het wekkerscherm",
        icon = Icons.Rounded.Cake,
        modifier = modifier.clickable { open = true },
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
internal fun WeatherLocationSetting(location: WeatherLocation?, onChange: (WeatherLocation?) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var searching by remember { mutableStateOf(false) }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Column(modifier) {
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
    }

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
