package com.tringtring.alarm.sleep

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tringtring.alarm.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val NL = Locale.forLanguageTag("nl")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", NL)
private val shortDayFmt = DateTimeFormatter.ofPattern("EEE d MMM", NL)

private fun Long.toLocalTimeText(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)

internal fun formatDuration(minutes: Long): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "$h u ${"%02d".format(m)} min" else "$m min"
}

/** Minuten sinds 18:00 de avond voor [date]. */
private fun offsetMinutes(date: LocalDate, millis: Long): Int {
    val base = date.minusDays(1).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return ((millis - base) / 60_000).toInt()
}

private fun offsetToText(min: Int): String {
    val total = ((18 * 60 + min) % (24 * 60) + 24 * 60) % (24 * 60)
    return "%02d:%02d".format(total / 60, total % 60)
}

private fun wakeLabel(r: SleepRecord): String = when (r.wakeSource) {
    WakeSource.WAKE_CONFIRM -> "Bevestigd via 'Wakker!'"
    WakeSource.REAL_USAGE -> if (r.confirmedAwake) "Bevestigd: telefoon gebruikt na de wekker" else "Eerste echte telefoongebruik"
    WakeSource.ALARM_DISMISS -> "Wekker uitgezet, niet bevestigd"
    WakeSource.MANUAL -> "Handmatig ingevoerd"
    null -> if (r.source == SleepSource.MANUAL) "Handmatig ingevoerd" else if (r.confirmedAwake) "Bevestigd" else "Niet bevestigd"
}

private fun Context.startSafely(intent: Intent, fallback: Intent? = null) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        if (fallback != null) try { startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    } catch (_: Exception) {
    }
}

/** Het 'Slaap'-tabblad. */
@Composable
fun SleepScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by SleepTracker.data.collectAsState()
    val settingsFlow = remember { context.appContainer.settings }
    val settings by settingsFlow.settings.collectAsState()

    var usageAccess by remember { mutableStateOf(true) }
    var hcStatus by remember { mutableStateOf<HealthConnectStatus?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var nightsShown by remember { mutableStateOf(7) }
    var editing by remember { mutableStateOf<SleepRecord?>(null) }
    var adding by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            withContext(Dispatchers.IO) {
                try { SleepTracker.refresh(context) } catch (_: Exception) {}
            }
            usageAccess = SleepTracker.hasUsageAccess(context)
            hcStatus = withContext(Dispatchers.IO) { SleepHealthConnect.status(context) }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reload() }

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(SleepHealthConnect.PROVIDER_PACKAGE)
    ) { granted ->
        if (granted.containsAll(SleepHealthConnect.PERMISSIONS)) {
            settingsFlow.update { it.copy(sleep = it.sleep.copy(syncHealthConnect = true)) }
            SleepTracker.scheduleSyncNow(context)
        }
        reload()
    }

    fun syncNow() {
        syncing = true
        syncMessage = null
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                try { SleepTracker.refresh(context) } catch (_: Exception) {}
                SleepHealthConnect.sync(context, force = true)
            }
            syncing = false
            syncMessage = r.error?.let { "Synchroniseren mislukt: $it" }
                ?: if (r.written == 0 && r.deleted == 0) "Niets om te synchroniseren" else "${r.written} nacht(en) naar Health Connect geschreven"
        }
    }

    val records = data.records.sortedByDescending { it.date }
    val latest = records.firstOrNull()
    val today = LocalDate.now()
    val chartNights = (nightsShown - 1 downTo 0).map { i ->
        val date = today.minusDays(i.toLong())
        val r = records.firstOrNull { it.date == date.toString() && it.isComplete }
        ChartNight(
            date = date,
            startMin = r?.sleepStart?.let { offsetMinutes(date, it) },
            endMin = r?.wake?.let { offsetMinutes(date, it) },
            confirmed = r?.confirmedAwake == true,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { LastNightCard(latest, onEdit = { editing = it }, onAdd = { adding = true }) }

        if (settings.sleep.trackingEnabled && !usageAccess) {
            item { UsageAccessCard(onOpen = { context.startSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) }
        }

        item {
            ChartCard(chartNights, nightsShown, onNightsShown = { nightsShown = it })
        }

        item { AveragesRow(chartNights) }

        item {
            HealthConnectCard(
                status = hcStatus,
                syncEnabled = settings.sleep.syncHealthConnect,
                onSyncEnabledChange = { enabled ->
                    settingsFlow.update { it.copy(sleep = it.sleep.copy(syncHealthConnect = enabled)) }
                    if (enabled) SleepTracker.scheduleSyncNow(context)
                },
                syncing = syncing,
                syncMessage = syncMessage,
                lastSync = data.lastHealthSyncMillis,
                lastError = data.lastHealthSyncError,
                onInstall = { context.startSafely(SleepHealthConnect.playStoreIntent(), SleepHealthConnect.playStoreWebIntent()) },
                onRequestPermissions = {
                    try { permissionLauncher.launch(SleepHealthConnect.PERMISSIONS) } catch (_: Exception) {
                        context.startSafely(SleepHealthConnect.settingsIntent())
                    }
                },
                onManage = { context.startSafely(SleepHealthConnect.settingsIntent()) },
                onSyncNow = { syncNow() },
            )
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Geschiedenis", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { adding = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nacht toevoegen")
                }
            }
        }

        if (records.isEmpty()) {
            item {
                Text(
                    "Nog geen nachten opgeslagen. Ze verschijnen hier automatisch na een nacht slapen, of voeg er zelf een toe.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(records, key = { it.date }) { r ->
            HistoryRow(r, onClick = { editing = r })
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (editing != null || adding) {
        val initial = editing
        SleepEditDialog(
            initial = initial,
            existingDates = records.map { it.date }.toSet(),
            onDismiss = { editing = null; adding = false },
            onSave = { date, start, wake ->
                SleepTracker.saveManual(context, date, start, wake)
                editing = null; adding = false
            },
            onDelete = initial?.let {
                {
                    SleepTracker.delete(context, it.date)
                    editing = null; adding = false
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------------
// Kaarten

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
private fun LastNightCard(record: SleepRecord?, onEdit: (SleepRecord) -> Unit, onAdd: () -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = SleepColors.Hill),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val label = record?.let {
            when (val d = it.localDate) {
                LocalDate.now() -> "Afgelopen nacht"
                LocalDate.now().minusDays(1) -> "Gisternacht"
                else -> "Nacht tot " + d.format(dayFmt)
            }
        } ?: "Afgelopen nacht"
        Box(Modifier.fillMaxWidth().height(130.dp)) {
            SleepIllustration(Modifier.matchParentSize(), dawn = if (record?.confirmedAwake == true) 0.85f else 0.5f)
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f))
                if (record != null) {
                    IconButton(onClick = { onEdit(record) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Nacht aanpassen", tint = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            if (record == null) {
                Text("Nog geen gegevens", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "TringTring kijkt wanneer je je telefoon voor het laatst echt gebruikte en wanneer je echt wakker was. " +
                        "Na je eerste nacht verschijnt hier je slaap.",
                    color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onAdd) { Text("Zelf invoeren", color = Color.White) }
            } else {
                val dur = record.durationMinutes
                Text(
                    dur?.let { formatDuration(it) } ?: "Bedtijd onbekend",
                    color = Color.White, fontSize = if (dur != null) 42.sp else 28.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeChip(
                        title = "In slaap",
                        value = record.sleepStart?.toLocalTimeText() ?: "--:--",
                        sub = "laatste echte gebruik",
                        glyph = { SleepMoonGlyph(Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                    )
                    TimeChip(
                        title = "Wakker",
                        value = record.wake?.toLocalTimeText() ?: "--:--",
                        sub = if (record.confirmedAwake) "bevestigd" else "niet bevestigd",
                        glyph = { SleepSunGlyph(Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SleepStatusDot(if (record.confirmedAwake) SleepColors.Good else SleepColors.Warn, Modifier.size(10.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(wakeLabel(record), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
                }
                if (!record.isComplete) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onEdit(record) }) { Text("Bedtijd aanvullen", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun TimeChip(title: String, value: String, sub: String, glyph: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.07f),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                glyph()
                Spacer(Modifier.width(6.dp))
                Text(title, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            }
            Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun UsageAccessCard(onOpen: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SleepStatusDot(SleepColors.Warn, Modifier.size(12.dp))
                Spacer(Modifier.width(10.dp))
                Text("Gebruikstoegang nodig", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Om te zien wanneer je je telefoon voor het laatst echt gebruikte, heeft TringTring 'Gebruikstoegang' nodig. " +
                    "Er wordt alleen gekeken wanneer het scherm aan en uit ging en of de telefoon ontgrendeld was; " +
                    "niet welke apps je gebruikt. Alles blijft op je telefoon.\n\n" +
                    "Zonder deze toegang worden alleen het uitzetten van de wekker en 'Wakker!' bijgehouden, en kun je je bedtijd zelf invullen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpen) { Text("Gebruikstoegang openen") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChartCard(nights: List<ChartNight>, shown: Int, onNightsShown: (Int) -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Slaapritme", style = MaterialTheme.typography.titleMedium)
                Text("Van in slaap tot wakker", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SingleChoiceSegmentedButtonRow {
                listOf(7, 14).forEachIndexed { i, n ->
                    SegmentedButton(
                        selected = shown == n,
                        onClick = { onNightsShown(n) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                        icon = {},
                    ) { Text("$n") }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val chartBg = SleepColors.Night
        Box(
            Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(18.dp)).background(chartBg).padding(8.dp)
        ) {
            SleepChart(nights, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendItem(SleepColors.AvgBed, "gem. naar bed")
            LegendItem(SleepColors.AvgWake, "gem. wakker")
            Row(verticalAlignment = Alignment.CenterVertically) {
                SleepSunGlyph(Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text("bevestigd", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 14.dp, height = 3.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AveragesRow(nights: List<ChartNight>) {
    val valid = nights.filter { it.startMin != null && it.endMin != null }
    val avgDur = valid.takeIf { it.isNotEmpty() }?.map { it.endMin!! - it.startMin!! }?.average()?.toLong()
    val avgBed = valid.takeIf { it.isNotEmpty() }?.map { it.startMin!! }?.average()?.toInt()
    val avgWake = valid.takeIf { it.isNotEmpty() }?.map { it.endMin!! }?.average()?.toInt()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile("Gemiddelde duur", avgDur?.let { formatDuration(it) } ?: "-", Modifier.weight(1f))
        StatTile("Gem. naar bed", avgBed?.let { offsetToText(it) } ?: "-", Modifier.weight(1f))
        StatTile("Gem. wakker", avgWake?.let { offsetToText(it) } ?: "-", Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HealthConnectCard(
    status: HealthConnectStatus?,
    syncEnabled: Boolean,
    onSyncEnabledChange: (Boolean) -> Unit,
    syncing: Boolean,
    syncMessage: String?,
    lastSync: Long?,
    lastError: String?,
    onInstall: () -> Unit,
    onRequestPermissions: () -> Unit,
    onManage: () -> Unit,
    onSyncNow: () -> Unit,
) {
    SectionCard {
        Text("Health Connect & Samsung Health", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val (dotColor, statusText) = when (status) {
            null -> MaterialTheme.colorScheme.outline to "Status controleren..."
            HealthConnectStatus.NOT_INSTALLED -> SleepColors.Warn to "Health Connect is niet geinstalleerd"
            HealthConnectStatus.UPDATE_REQUIRED -> SleepColors.Warn to "Health Connect moet worden bijgewerkt"
            HealthConnectStatus.PERMISSIONS_NEEDED -> SleepColors.Warn to "Toestemming nodig"
            HealthConnectStatus.ACTIVE -> SleepColors.Good to if (syncEnabled) "Actief" else "Toegang gegeven, synchronisatie staat uit"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepStatusDot(dotColor, Modifier.size(12.dp))
            Spacer(Modifier.width(10.dp))
            Text(statusText, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(10.dp))
        when (status) {
            HealthConnectStatus.NOT_INSTALLED, HealthConnectStatus.UPDATE_REQUIRED -> {
                Text(
                    "Health Connect bewaart je gezondheidsgegevens op je telefoon en deelt ze met apps die jij kiest.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onInstall) {
                    Text(if (status == HealthConnectStatus.NOT_INSTALLED) "Health Connect installeren" else "Health Connect bijwerken")
                }
            }
            HealthConnectStatus.PERMISSIONS_NEEDED -> {
                Text(
                    "Geef TringTring toestemming om slaapsessies te lezen en te schrijven.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = onRequestPermissions) { Text("Toegang geven") }
            }
            HealthConnectStatus.ACTIVE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nachten naar Health Connect schrijven", style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f))
                    Switch(checked = syncEnabled, onCheckedChange = onSyncEnabledChange)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onSyncNow, enabled = !syncing) {
                        if (syncing) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Nu synchroniseren")
                    }
                    TextButton(onClick = onManage) { Text("Beheren") }
                }
                val info = syncMessage ?: lastError?.let { "Laatste synchronisatie mislukt: $it" }
                    ?: lastSync?.let {
                        val t = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                        "Laatst gesynchroniseerd: " + t.format(DateTimeFormatter.ofPattern("d MMM HH:mm", NL))
                    }
                if (info != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            null -> Unit
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Text("Samsung Health", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Samsung Health leest slaap uit Health Connect. Open Samsung Health > Instellingen > Health Connect en " +
                "zet het delen van Slaap aan. Daarna verschijnen je TringTring-nachten vanzelf in Samsung Health.\n\n" +
                "Een rechtstreekse koppeling met Samsung Health is niet mogelijk: daarvoor is een partnerovereenkomst " +
                "met Samsung nodig.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HistoryRow(r: SleepRecord, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.localDate.format(shortDayFmt).replaceFirstChar { it.titlecase(NL) },
                    style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SleepMoonGlyph(Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(r.sleepStart?.toLocalTimeText() ?: "--:--", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(12.dp))
                    SleepSunGlyph(Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(r.wake?.toLocalTimeText() ?: "--:--", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    when (r.source) {
                        SleepSource.MANUAL -> "Handmatig"
                        SleepSource.ALARM -> "Alleen wekker"
                        SleepSource.USAGE -> if (r.confirmedAwake) "Schermgebruik, bevestigd" else "Schermgebruik"
                    } + if (r.syncedToHealthConnect) " - in Health Connect" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                r.durationMinutes?.let { formatDuration(it) } ?: "onvolledig",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.Edit, contentDescription = "Aanpassen", modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------------
// Handmatig invoeren / aanpassen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepEditDialog(
    initial: SleepRecord?,
    existingDates: Set<String>,
    onDismiss: () -> Unit,
    onSave: (LocalDate, Long, Long) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val zone = ZoneId.systemDefault()
    val defaultDate = remember {
        initial?.localDate ?: run {
            var d = LocalDate.now()
            while (d.toString() in existingDates && d.isAfter(LocalDate.now().minusDays(30))) d = d.minusDays(1)
            d
        }
    }
    var date by remember { mutableStateOf(defaultDate) }
    var bed by remember {
        mutableStateOf(initial?.sleepStart?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.of(23, 0))
    }
    var wake by remember {
        mutableStateOf(initial?.wake?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: LocalTime.of(7, 0))
    }
    var picking by remember { mutableStateOf<String?>(null) }

    // Bedtijd na 12:00 hoort bij de avond ervoor.
    val bedDateTime = if (bed.hour >= 12) LocalDateTime.of(date.minusDays(1), bed) else LocalDateTime.of(date, bed)
    val wakeDateTime = LocalDateTime.of(date, wake)
    val minutes = ChronoUnit.MINUTES.between(bedDateTime, wakeDateTime)
    val valid = minutes in 30..(20 * 60) && !date.isAfter(LocalDate.now())
    val overwrites = initial == null && date.toString() in existingDates

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nacht toevoegen" else "Nacht aanpassen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EditRow("Ochtend van", date.format(dayFmt)) { picking = "date" }
                EditRow("Naar bed (in slaap)", bed.format(timeFmt)) { picking = "bed" }
                EditRow("Wakker", wake.format(timeFmt)) { picking = "wake" }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (valid) "Slaapduur: ${formatDuration(minutes)}"
                    else if (date.isAfter(LocalDate.now())) "Deze datum ligt in de toekomst."
                    else "Controleer de tijden: de slaapduur moet tussen 30 minuten en 20 uur liggen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (valid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
                if (overwrites) {
                    Spacer(Modifier.height(6.dp))
                    Text("Er is al een nacht op deze datum; die wordt vervangen.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onDelete != null) {
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onDelete) {
                        Text("Nacht verwijderen", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    date,
                    bedDateTime.atZone(zone).toInstant().toEpochMilli(),
                    wakeDateTime.atZone(zone).toInstant().toEpochMilli(),
                )
            }) { Text("Opslaan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleren") } },
    )

    when (picking) {
        "date" -> {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let {
                            date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Annuleren") } },
            ) { DatePicker(state = state) }
        }
        "bed", "wake" -> {
            val current = if (picking == "bed") bed else wake
            val state = rememberTimePickerState(initialHour = current.hour, initialMinute = current.minute, is24Hour = true)
            AlertDialog(
                onDismissRequest = { picking = null },
                title = { Text(if (picking == "bed") "Naar bed" else "Wakker") },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(onClick = {
                        val t = LocalTime.of(state.hour, state.minute)
                        if (picking == "bed") bed = t else wake = t
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Annuleren") } },
            )
        }
    }
}

@Composable
private fun EditRow(label: String, value: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ---------------------------------------------------------------------------------------------------
// Health Connect uitleg

/** Uitleg over Health Connect-toestemmingen (wordt geopend vanuit Health Connect). */
class HealthPermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFB5B2FF),
                onPrimary = Color(0xFF1E1B4B),
                background = Color(0xFF14122B),
                surface = Color(0xFF14122B),
                surfaceContainer = Color(0xFF221F45),
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    HealthRationaleContent(onClose = { finish() })
                }
            }
        }
    }
}

@Composable
private fun HealthRationaleContent(onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Slaapgegevens", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Sluiten") }
        }
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(150.dp)) {
            SleepIllustration(Modifier.fillMaxSize(), dawn = 0.7f)
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            RationaleBlock(
                "Wat schrijft TringTring?",
                "Per nacht één slaapsessie: van het moment dat je je telefoon voor het laatst echt gebruikte tot het " +
                    "moment dat je echt wakker was (bevestigd met 'Wakker!' of doordat je je telefoon weer gebruikte). " +
                    "Nachten die je zelf invoert of aanpast worden ook geschreven. Een nacht die opnieuw wordt " +
                    "berekend, vervangt de oude in plaats van een dubbele toe te voegen.",
            )
            RationaleBlock(
                "Wat leest TringTring?",
                "Alleen de slaapsessies die TringTring zelf heeft geschreven, om te controleren of de synchronisatie " +
                    "gelukt is. Andere gezondheidsgegevens worden niet gelezen.",
            )
            RationaleBlock(
                "Waarom?",
                "Zo kun je je slaap ook bekijken in Health Connect en in apps die daaruit lezen, zoals Samsung Health " +
                    "(zet in Samsung Health > Instellingen > Health Connect het delen van Slaap aan).",
            )
            RationaleBlock(
                "Je privacy",
                "Je gegevens blijven op je telefoon. TringTring stuurt geen slaapgegevens naar een server en je kunt de " +
                    "toestemming altijd intrekken in de instellingen van Health Connect.",
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Sluiten") }
        }
    }
}

@Composable
private fun RationaleBlock(title: String, body: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepStarGlyph(Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
