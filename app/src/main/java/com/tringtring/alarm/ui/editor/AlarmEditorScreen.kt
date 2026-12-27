package com.tringtring.alarm.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.alarm.Reminders
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmOverrides
import com.tringtring.alarm.data.AlarmTime
import com.tringtring.alarm.data.Weekday
import com.tringtring.alarm.ui.components.AlarmProfileEditor
import com.tringtring.alarm.ui.components.SectionHeader
import com.tringtring.alarm.ui.components.cleared
import com.tringtring.alarm.ui.components.isSet
import com.tringtring.alarm.ui.components.relativeDayText
import com.tringtring.alarm.ui.components.rememberNow
import com.tringtring.alarm.ui.components.withField
import com.tringtring.alarm.ui.navigation.LocalMessenger
import com.tringtring.alarm.ui.ringing.AlarmRingingActivity
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

private val AlarmSaver = Saver<Alarm, String>(
    save = { json.encodeToString(Alarm.serializer(), it) },
    restore = { runCatching { json.decodeFromString(Alarm.serializer(), it) }.getOrNull() },
)

private val NullableAlarmSaver = Saver<Alarm?, String>(
    save = { a -> a?.let { json.encodeToString(Alarm.serializer(), it) } },
    restore = { runCatching { json.decodeFromString(Alarm.serializer(), it) }.getOrNull() },
)

private enum class AfterSave { CLOSE, PREVIEW }

/** "ma, di" of null voor eenmalig. */
private fun shortDays(days: Set<Weekday>): String? =
    if (days.isEmpty()) null else Weekday.entries.filter { it in days }.joinToString(", ") { it.short }

/** Tekst voor de bevestiging bij het overschrijven van bestaande wekkers. */
fun conflictMessage(conflicts: List<Alarm>): String {
    if (conflicts.size == 1) {
        val c = conflicts.first()
        val name = if (c.label.isNotBlank()) " (\"${c.label}\")" else ""
        val days = shortDays(c.days)
        return if (days != null) {
            "Er is al een wekker$name om ${c.timeText} op $days. Deze wordt overschreven."
        } else {
            "Er is al een eenmalige wekker$name om ${c.timeText}. Deze wordt overschreven."
        }
    }
    val parts = conflicts.joinToString("; ") { shortDays(it.days) ?: "eenmalig" }
    return "Er zijn al ${conflicts.size} wekkers om ${conflicts.first().timeText} ($parts). Deze worden overschreven."
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorScreen(alarmId: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val repo = container.alarms
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val messenger = LocalMessenger.current
    val now = rememberNow()

    // Opgeslagen versie (null = nieuwe wekker die nog niet bestaat).
    var saved by rememberSaveable(stateSaver = NullableAlarmSaver) { mutableStateOf(alarmId?.let { repo.get(it) }) }
    val initial = rememberSaveable(saver = AlarmSaver) { saved ?: Alarm(hour = 7, minute = 0) }
    var draft by rememberSaveable(stateSaver = AlarmSaver) { mutableStateOf(initial) }
    val timeState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    var keyboardInput by rememberSaveable { mutableStateOf(false) }

    var conflictDialog by remember { mutableStateOf<Pair<Alarm, List<Alarm>>?>(null) }
    var pendingAfter by remember { mutableStateOf(AfterSave.CLOSE) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val current = draft.copy(hour = timeState.hour, minute = timeState.minute)
    val baseline = saved ?: initial
    val dirty = saved == null || current.copy(enabled = baseline.enabled) != baseline

    fun startPreview(id: String?) {
        context.startActivity(AlarmRingingActivity.previewIntent(context, id))
    }

    fun doSave(alarm: Alarm, after: AfterSave) {
        // Nieuw, weer aangezet of gewijzigd; niet als je zonder wijziging nog eens op Opslaan tikt.
        val switchedOn = alarm != saved
        val result = repo.save(alarm)
        if (switchedOn) Reminders.onAlarmSwitchedOn(context)
        saved = result.saved
        draft = result.saved
        if (result.overwritten.isNotEmpty()) {
            messenger.show("Bestaande wekker overschreven")
        } else {
            messenger.show("Wekker gezet, gaat af ${AlarmTime.untilText(AlarmTime.nextTrigger(alarm))}")
        }
        when (after) {
            AfterSave.CLOSE -> onClose()
            AfterSave.PREVIEW -> startPreview(alarm.id)
        }
    }

    fun attemptSave(after: AfterSave) {
        // Een vaste datum hoort alleen bij een eenmalige wekker.
        val alarm = current.copy(
            enabled = true,
            label = current.label.trim(),
            date = if (current.days.isEmpty()) current.date else null,
        )
        val conflicts = repo.conflictsFor(alarm)
        if (conflicts.isEmpty()) {
            doSave(alarm, after)
        } else {
            pendingAfter = after
            conflictDialog = alarm to conflicts
        }
    }

    BackHandler(enabled = dirty && current != initial) { confirmDiscard = true }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (saved == null) "Nieuwe wekker" else "Wekker bewerken") },
                navigationIcon = {
                    IconButton(onClick = { if (dirty && current != initial) confirmDiscard = true else onClose() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Terug")
                    }
                },
                actions = {
                    TextButton(onClick = { attemptSave(AfterSave.CLOSE) }) {
                        Text("Opslaan", fontWeight = FontWeight.SemiBold)
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val s = saved
                            when {
                                s == null -> startPreview(null)
                                dirty -> attemptSave(AfterSave.PREVIEW)
                                else -> startPreview(s.id)
                            }
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.PlayCircleOutline, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Voorbeeld")
                    }
                    Button(
                        onClick = { attemptSave(AfterSave.CLOSE) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Opslaan")
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(messenger.hostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // --- Tijd ---
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val next = AlarmTime.nextTrigger(current, now)
                        Text(
                            "Gaat ${relativeDayText(next, now)} af, ${AlarmTime.untilText(next, now)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { keyboardInput = !keyboardInput }) {
                            Icon(
                                if (keyboardInput) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                                if (keyboardInput) "Klok gebruiken" else "Tijd typen",
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val pickerColors = TimePickerDefaults.colors(
                        clockDialColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    if (keyboardInput) {
                        TimeInput(state = timeState, colors = pickerColors)
                    } else {
                        TimePicker(state = timeState, colors = pickerColors)
                    }
                }
            }

            // --- Naam ---
            OutlinedTextField(
                value = draft.label,
                onValueChange = { draft = draft.copy(label = it) },
                label = { Text("Naam") },
                placeholder = { Text("Bijv. Werk, Sporten") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )

            // --- Dagen ---
            SectionHeader("Herhalen", subtitle = AlarmTime.daysText(draft.days))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Weekday.entries.forEach { day ->
                    val selected = day in draft.days
                    DayToggle(
                        label = day.short,
                        selected = selected,
                        onClick = { draft = draft.copy(days = if (selected) draft.days - day else draft.days + day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "Werkdagen" to Weekday.WORKDAYS,
                    "Weekend" to Weekday.WEEKEND,
                    "Elke dag" to Weekday.entries.toSet(),
                    "Eenmalig" to emptySet(),
                ).forEach { (label, days) ->
                    FilterChip(
                        selected = draft.days == days,
                        onClick = { draft = draft.copy(days = days) },
                        label = { Text(label) },
                    )
                }
            }

            // --- Instellingen per wekker ---
            HorizontalDivider(Modifier.padding(top = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader(
                    "Instellingen voor deze wekker",
                    subtitle = "Gedimde instellingen volgen de standaard uit Instellingen. Pas iets aan om het alleen voor deze wekker te wijzigen.",
                    modifier = Modifier.weight(1f),
                )
            }
            if (draft.overrides.count > 0) {
                TextButton(onClick = { draft = draft.copy(overrides = AlarmOverrides()) }) {
                    Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Alles terug naar standaard (${draft.overrides.count})")
                }
            }
            AlarmProfileEditor(
                profile = draft.overrides.resolve(settings.defaults),
                haConfig = settings.homeAssistant,
                onChange = { field, profile -> draft = draft.copy(overrides = draft.overrides.withField(field, profile)) },
                overridden = { draft.overrides.isSet(it) },
                onReset = { draft = draft.copy(overrides = draft.overrides.cleared(it)) },
                modifier = Modifier.padding(top = 4.dp),
            )

            if (saved != null) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .height(52.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Verwijderen")
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    conflictDialog?.let { (alarm, conflicts) ->
        AlertDialog(
            onDismissRequest = { conflictDialog = null },
            title = { Text("Wekker overschrijven?") },
            text = { Text(conflictMessage(conflicts)) },
            confirmButton = {
                Button(onClick = {
                    conflictDialog = null
                    doSave(alarm, pendingAfter)
                }) { Text("Overschrijven") }
            },
            dismissButton = { TextButton(onClick = { conflictDialog = null }) { Text("Annuleren") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Wekker verwijderen?") },
            text = { Text("De wekker van ${baseline.timeText} wordt verwijderd.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        val s = saved ?: return@Button
                        repo.delete(s.id)
                        messenger.show("Wekker van ${s.timeText} verwijderd", "Ongedaan maken") { repo.save(s) }
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Verwijderen") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuleren") } },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Wijzigingen weggooien?") },
            text = { Text("Je wijzigingen aan deze wekker zijn nog niet opgeslagen.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onClose()
                }) { Text("Weggooien") }
            },
            dismissButton = {
                Button(onClick = {
                    confirmDiscard = false
                    attemptSave(AfterSave.CLOSE)
                }) { Text("Opslaan") }
            },
        )
    }
}

@Composable
private fun DayToggle(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.aspectRatio(1f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
