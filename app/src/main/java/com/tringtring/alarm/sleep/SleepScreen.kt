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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Smartphone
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.ui.theme.TringTheme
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

/** Pagina-opbouw: vaste maten zodat alles dezelfde ritmiek heeft. */
private val PagePadding = 16.dp
private val CardGap = 12.dp
private val SectionGap = 28.dp
private val CardShape = RoundedCornerShape(24.dp)

/** Zoveel nachten staan standaard in de geschiedenis; de rest via 'Alles tonen'. */
private const val HISTORY_PREVIEW = 7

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

private fun String.capitalizeNl() = replaceFirstChar { it.titlecase(NL) }

/** Eén zin die uitlegt waar de wektijd vandaan komt. Tweede waarde: bevestigd. */
private fun wakeExplanation(r: SleepRecord): Pair<String, Boolean> = when (r.wakeSource) {
    WakeSource.WAKE_CONFIRM -> "Wakker bevestigd met 'Wakker!'" to true
    WakeSource.REAL_USAGE ->
        if (r.confirmedAwake) "Wakker bevestigd: telefoon gebruikt na de wekker" to true
        else "Wakker = eerste echte telefoongebruik (niet bevestigd)" to false
    WakeSource.ALARM_DISMISS -> "Wakker = wekker uitgezet (niet bevestigd)" to false
    WakeSource.MANUAL -> "Zelf ingevoerd" to false
    null -> when {
        r.source == SleepSource.MANUAL -> "Zelf ingevoerd" to false
        r.confirmedAwake -> "Wakker bevestigd" to true
        else -> "Wakker niet bevestigd" to false
    }
}

/** Kort label voor in de geschiedenis. */
private fun shortSourceLabel(r: SleepRecord): String = when {
    r.source == SleepSource.MANUAL -> "Zelf ingevoerd"
    r.confirmedAwake -> "Bevestigd"
    r.source == SleepSource.ALARM -> "Alleen wekker"
    else -> "Niet bevestigd"
}

/** Posities (0..1) van de hele uren tussen [start] en [end]. */
private fun hourMarks(start: Long, end: Long): List<Float> {
    if (end <= start) return emptyList()
    val zone = ZoneId.systemDefault()
    var t = Instant.ofEpochMilli(start).atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1)
    val out = mutableListOf<Float>()
    while (t.toInstant().toEpochMilli() < end && out.size < 30) {
        out += (t.toInstant().toEpochMilli() - start).toFloat() / (end - start)
        t = t.plusHours(1)
    }
    return out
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
    var nightsShown by rememberSaveable { mutableIntStateOf(7) }
    var showAllHistory by rememberSaveable { mutableStateOf(false) }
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

    val openUsageAccess = { context.startSafely(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    val trackingEnabled = settings.sleep.trackingEnabled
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
    val history = if (showAllHistory) records else records.take(HISTORY_PREVIEW)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = PagePadding, end = PagePadding, top = PagePadding, bottom = 32.dp),
    ) {
        // 1. Afgelopen nacht
        item(key = "hero") {
            if (latest == null) {
                EmptyHeroCard(
                    trackingEnabled = trackingEnabled,
                    usageAccess = usageAccess,
                    onOpenUsageAccess = openUsageAccess,
                    onAdd = { adding = true },
                )
            } else {
                LastNightCard(latest, onEdit = { editing = it })
            }
        }

        if (latest != null) {
            // 2. Slaapritme
            item(key = "rhythm-header") {
                SectionHeader("Slaapritme", Modifier.padding(top = SectionGap)) {
                    RangeToggle(shown = nightsShown, onChange = { nightsShown = it })
                }
            }
            item(key = "chart") { ChartCard(chartNights) }

            // 3. Gemiddelden
            item(key = "averages") { AveragesCard(chartNights, Modifier.padding(top = CardGap)) }

            // 4. Geschiedenis
            item(key = "history-header") {
                SectionHeader("Geschiedenis", Modifier.padding(top = SectionGap)) {
                    TextButton(onClick = { adding = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Toevoegen")
                    }
                }
            }
            itemsIndexed(history, key = { _, r -> "night-" + r.date }) { i, r ->
                HistoryRow(
                    r,
                    first = i == 0,
                    last = i == history.lastIndex,
                    onClick = { editing = r },
                    modifier = Modifier.padding(top = if (i == 0) 0.dp else 2.dp),
                )
            }
            if (records.size > HISTORY_PREVIEW) {
                item(key = "history-more") {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { showAllHistory = !showAllHistory }) {
                            Text(if (showAllHistory) "Minder tonen" else "Alle ${records.size} nachten tonen")
                        }
                    }
                }
            }
        }

        // 5. Status en koppelingen
        item(key = "status-header") {
            SectionHeader("Gegevensbronnen", Modifier.padding(top = SectionGap))
        }
        // In de lege staat staat de knop voor gebruikstoegang al bovenaan.
        if (trackingEnabled && !usageAccess && latest != null) {
            item(key = "usage") {
                UsageAccessCard(onOpen = openUsageAccess, modifier = Modifier.padding(bottom = CardGap))
            }
        }
        item(key = "health") {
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
// Bouwstenen

/** Sectiekop buiten de kaarten, met optioneel een actie rechts. */
@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        action?.invoke()
    }
}

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

/** Compacte keuze tussen een week en twee weken. */
@Composable
private fun RangeToggle(shown: Int, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = cs.surfaceContainerHigh) {
        Row(Modifier.padding(3.dp)) {
            listOf(7 to "Week", 14 to "2 weken").forEach { (n, label) ->
                val selected = shown == n
                Surface(
                    selected = selected,
                    onClick = { onChange(n) },
                    shape = CircleShape,
                    color = if (selected) cs.secondaryContainer else Color.Transparent,
                    contentColor = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------
// 1. Afgelopen nacht

@Composable
private fun HeroCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) { content() }
    }
}

@Composable
private fun HeroHeader(title: String, subtitle: String?, action: (@Composable () -> Unit)? = null) {
    val fg = LocalContentColor.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        SleepNightBadge(Modifier.size(40.dp), background = fg.copy(alpha = 0.10f), foreground = fg)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.75f), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        action?.invoke()
    }
}

@Composable
private fun LastNightCard(record: SleepRecord, onEdit: (SleepRecord) -> Unit) {
    val cs = MaterialTheme.colorScheme
    HeroCard {
        val fg = LocalContentColor.current
        val muted = fg.copy(alpha = 0.75f)
        val date = record.localDate
        val title = if (date == LocalDate.now()) "Afgelopen nacht" else "Laatste nacht"
        HeroHeader(title, "Ochtend van " + date.format(dayFmt)) {
            IconButton(onClick = { onEdit(record) }) {
                Icon(Icons.Filled.Edit, contentDescription = "Nacht aanpassen")
            }
        }
        Spacer(Modifier.height(16.dp))

        val dur = record.durationMinutes
        if (dur != null) {
            Text(formatDuration(dur), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("geslapen", style = MaterialTheme.typography.bodyMedium, color = muted)
        } else {
            Text("Bedtijd onbekend", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "TringTring weet niet wanneer je ging slapen. Vul je bedtijd zelf aan.",
                style = MaterialTheme.typography.bodyMedium, color = muted,
            )
        }
        Spacer(Modifier.height(20.dp))

        if (record.isComplete) {
            SleepTimeline(
                hourMarks = hourMarks(record.sleepStart!!, record.wake!!),
                gapColor = cs.secondaryContainer,
                modifier = Modifier.fillMaxWidth().height(12.dp),
            )
            Spacer(Modifier.height(10.dp))
        }
        val wakeText = record.wake?.toLocalTimeText() ?: "--:--"
        if (record.sleepStart != null) {
            Row(verticalAlignment = Alignment.Top) {
                TimeLabel("In slaap", record.sleepStart.toLocalTimeText(), cs.secondary, Alignment.Start)
                Spacer(Modifier.weight(1f))
                TimeLabel("Wakker", wakeText, cs.primary, Alignment.End)
            }
        } else {
            TimeLabel("Wakker", wakeText, cs.primary, Alignment.Start)
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = fg.copy(alpha = 0.12f))
        Spacer(Modifier.height(12.dp))
        val (explanation, confirmed) = wakeExplanation(record)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (confirmed) Icons.Filled.CheckCircle else Icons.Outlined.Info,
                contentDescription = null,
                tint = if (confirmed) cs.primary else muted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(explanation, style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = 0.9f))
        }
        if (!record.isComplete) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = { onEdit(record) }) { Text("Bedtijd aanvullen") }
        }
    }
}

/** 'In slaap 02:56' of 'Wakker 10:51' met een stip in de kleur van het uiteinde van de balk. */
@Composable
private fun TimeLabel(label: String, time: String, dotColor: Color, align: Alignment.Horizontal) {
    val fg = LocalContentColor.current
    Column(horizontalAlignment = align) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepLegendDot(dotColor, Modifier.size(8.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f), maxLines = 1)
        }
        Text(time, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun EmptyHeroCard(
    trackingEnabled: Boolean,
    usageAccess: Boolean,
    onOpenUsageAccess: () -> Unit,
    onAdd: () -> Unit,
) {
    HeroCard {
        val fg = LocalContentColor.current
        val muted = fg.copy(alpha = 0.8f)
        HeroHeader("Nog geen nachten", "Je slaap verschijnt hier vanzelf")
        Spacer(Modifier.height(16.dp))
        Text(
            "TringTring meet je nacht van het moment dat je je telefoon weglegt tot je echt wakker bent. " +
                "Daarvoor is een van deze twee nodig:",
            style = MaterialTheme.typography.bodyMedium, color = muted,
        )
        Spacer(Modifier.height(16.dp))
        EmptyStep(
            icon = Icons.Outlined.Smartphone,
            title = "Gebruikstoegang",
            body = when {
                !trackingEnabled -> "Slaap bijhouden via schermgebruik staat uit in de instellingen."
                usageAccess -> "Staat aan. Na je eerste nacht zie je hier wanneer je in slaap viel en wakker werd."
                else -> "Dan ziet TringTring wanneer je je telefoon voor het laatst en weer voor het eerst echt gebruikte."
            },
            done = trackingEnabled && usageAccess,
        ) {
            if (trackingEnabled && !usageAccess) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onOpenUsageAccess) { Text("Gebruikstoegang geven") }
            }
        }
        Spacer(Modifier.height(14.dp))
        EmptyStep(
            icon = Icons.Outlined.Alarm,
            title = "Of druk op 'Wakker!'",
            body = "Druk 's ochtends na de wekker op 'Wakker!'. Dan weet TringTring wanneer je echt wakker was; " +
                "je bedtijd kun je zelf aanvullen.",
            done = false,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Zelf een nacht invoeren")
        }
    }
}

@Composable
private fun EmptyStep(
    icon: ImageVector,
    title: String,
    body: String,
    done: Boolean,
    extra: @Composable () -> Unit = {},
) {
    val fg = LocalContentColor.current
    Row(verticalAlignment = Alignment.Top) {
        Surface(Modifier.size(36.dp), shape = CircleShape, color = fg.copy(alpha = 0.10f), contentColor = fg) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (done) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (done) MaterialTheme.colorScheme.primary else fg,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
            extra()
        }
    }
}

// ---------------------------------------------------------------------------------------------------
// 2. Slaapritme en 3. gemiddelden

@Composable
private fun ChartCard(nights: List<ChartNight>) {
    val cs = MaterialTheme.colorScheme
    SectionCard {
        Text(
            "Elke balk is een nacht: van in slaap (boven) tot wakker (onder).",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(230.dp)) {
            SleepChart(nights, Modifier.fillMaxSize())
            if (nights.none { it.startMin != null && it.endMin != null }) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        "Geen nachten in deze periode",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            LegendItem("Gemiddeld in slaap", Modifier.weight(1f)) { SleepLegendDash(cs.secondary, Modifier.size(16.dp, 8.dp)) }
            LegendItem("Gemiddeld wakker", Modifier.weight(1f)) { SleepLegendDash(cs.primary, Modifier.size(16.dp, 8.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            LegendItem("Wakker bevestigd", Modifier.weight(1f)) { SleepLegendDot(cs.primary, Modifier.size(16.dp, 8.dp)) }
            LegendItem("Geen gegevens", Modifier.weight(1f)) { SleepLegendDot(cs.outline, Modifier.size(16.dp, 8.dp), hollow = true) }
        }
    }
}

@Composable
private fun LegendItem(text: String, modifier: Modifier = Modifier, glyph: @Composable () -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        glyph()
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AveragesCard(nights: List<ChartNight>, modifier: Modifier = Modifier) {
    val valid = nights.filter { it.startMin != null && it.endMin != null }
    val avgDur = valid.takeIf { it.isNotEmpty() }?.map { it.endMin!! - it.startMin!! }?.average()?.toLong()
    val avgBed = valid.takeIf { it.isNotEmpty() }?.map { it.startMin!! }?.average()?.toInt()
    val avgWake = valid.takeIf { it.isNotEmpty() }?.map { it.endMin!! }?.average()?.toInt()
    val divider = MaterialTheme.colorScheme.outlineVariant
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatColumn("Gem. slaap", avgDur?.let { formatDuration(it) } ?: "-", Modifier.weight(1.15f))
            VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = divider)
            StatColumn("Gem. in slaap", avgBed?.let { offsetToText(it) } ?: "-", Modifier.weight(1f))
            VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 4.dp), color = divider)
            StatColumn("Gem. wakker", avgWake?.let { offsetToText(it) } ?: "-", Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------------------------------
// 4. Geschiedenis

@Composable
private fun HistoryRow(r: SleepRecord, first: Boolean, last: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val big = 20.dp
    val small = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (first) big else small, topEnd = if (first) big else small,
        bottomStart = if (last) big else small, bottomEnd = if (last) big else small,
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = cs.surfaceContainer,
        contentColor = cs.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    r.localDate.format(shortDayFmt).capitalizeNl(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    (r.sleepStart?.toLocalTimeText() ?: "--:--") + "  tot  " + (r.wake?.toLocalTimeText() ?: "--:--"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    r.durationMinutes?.let { formatDuration(it) } ?: "onvolledig",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (r.confirmedAwake) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        shortSourceLabel(r),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (r.confirmedAwake) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.Edit, contentDescription = "Aanpassen", modifier = Modifier.padding(8.dp).size(18.dp),
                tint = cs.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------------
// 5. Gegevensbronnen

@Composable
private fun UsageAccessCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepStatusDot(cs.tertiary, Modifier.size(12.dp))
            Spacer(Modifier.width(10.dp))
            Text("Gebruikstoegang staat uit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Hiermee ziet TringTring wanneer je je telefoon voor het laatst en weer voor het eerst echt gebruikte. " +
                "Er wordt alleen gekeken wanneer het scherm aan en uit ging en of de telefoon ontgrendeld was, " +
                "niet welke apps je gebruikt. Alles blijft op je telefoon.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Zonder toegang worden alleen 'Wakker!' en het uitzetten van de wekker bijgehouden; je bedtijd vul je dan zelf in.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onOpen) { Text("Gebruikstoegang geven") }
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
    val cs = MaterialTheme.colorScheme
    var showSamsung by rememberSaveable { mutableStateOf(false) }
    SectionCard {
        Text("Health Connect", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        val (dotColor, statusText) = when (status) {
            null -> cs.outline to "Status controleren..."
            HealthConnectStatus.NOT_INSTALLED -> cs.tertiary to "Niet geinstalleerd"
            HealthConnectStatus.UPDATE_REQUIRED -> cs.tertiary to "Moet worden bijgewerkt"
            HealthConnectStatus.PERMISSIONS_NEEDED -> cs.tertiary to "Toestemming nodig"
            HealthConnectStatus.ACTIVE -> cs.primary to if (syncEnabled) "Actief" else "Synchronisatie staat uit"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleepStatusDot(dotColor, Modifier.size(12.dp))
            Spacer(Modifier.width(8.dp))
            Text(statusText, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        when (status) {
            HealthConnectStatus.NOT_INSTALLED, HealthConnectStatus.UPDATE_REQUIRED -> {
                Text(
                    "Health Connect bewaart je gezondheidsgegevens op je telefoon en deelt ze met apps die jij kiest.",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onInstall) {
                    Text(if (status == HealthConnectStatus.NOT_INSTALLED) "Health Connect installeren" else "Health Connect bijwerken")
                }
            }
            HealthConnectStatus.PERMISSIONS_NEEDED -> {
                Text(
                    "Geef TringTring toestemming om slaapsessies te lezen en te schrijven.",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onRequestPermissions) { Text("Toegang geven") }
            }
            HealthConnectStatus.ACTIVE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nachten naar Health Connect schrijven", style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = syncEnabled, onCheckedChange = onSyncEnabledChange)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = onSyncNow, enabled = !syncing) {
                        if (syncing) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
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
                    Text(info, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            null -> Unit
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { showSamsung = !showSamsung }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Samsung Health gebruiken", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                if (showSamsung) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (showSamsung) "Uitleg verbergen" else "Uitleg tonen",
                tint = cs.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = showSamsung) {
            Text(
                "Samsung Health leest slaap uit Health Connect. Open Samsung Health > Instellingen > Health Connect en " +
                    "zet het delen van Slaap aan. Daarna verschijnen je TringTring-nachten vanzelf in Samsung Health.\n\n" +
                    "Een rechtstreekse koppeling met Samsung Health is niet mogelijk: daarvoor is een partnerovereenkomst " +
                    "met Samsung nodig.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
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
            TringTheme {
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
            Spacer(Modifier.width(8.dp))
            SleepNightBadge(Modifier.size(40.dp))
            Text("Slaapgegevens", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Sluiten") }
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
