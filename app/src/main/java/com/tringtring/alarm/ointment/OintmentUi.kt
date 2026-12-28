package com.tringtring.alarm.ointment

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tringtring.alarm.data.OintmentSettings
import com.tringtring.alarm.ui.components.DutchLocale
import com.tringtring.alarm.ui.components.ExactNumberRow
import com.tringtring.alarm.ui.components.IconBadge
import com.tringtring.alarm.ui.components.SectionHeader
import com.tringtring.alarm.ui.components.SettingRow
import com.tringtring.alarm.ui.components.SettingsCard
import com.tringtring.alarm.ui.components.rememberNow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("d MMMM", DutchLocale)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", DutchLocale)

/** Kaart op het beginscherm van de app met de zalf van vandaag. */
@Composable
fun OintmentCard(settings: OintmentSettings, day: OintmentDay, onDone: (Boolean) -> Unit, onOpen: () -> Unit) {
    val done = OintmentPlan.isDone(settings, day.date)
    val tomorrow = OintmentPlan.dayFor(settings, day.date.plusDays(1))
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(if (done) Icons.Rounded.Check else Icons.Rounded.Healing, tint = day.ointment.tint())
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (done) "Vandaag gesmeerd" else "Vandaag smeren",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(day.ointment.label, style = MaterialTheme.typography.titleLarge, color = day.ointment.tint())
                if (tomorrow != null) {
                    Text(
                        "Morgen: ${tomorrow.ointment.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (day.reviewDue) {
                    Text(
                        "Al 4 weken of langer bezig: overleg met je arts of apotheek",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (done) {
                TextButton(onClick = { onDone(false) }) { Text("Ongedaan") }
            } else {
                Button(onClick = { onDone(true) }) { Text("Gesmeerd") }
            }
        }
    }
}

@Composable
private fun Ointment.tint() =
    if (this == Ointment.DERMOVATE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary

/** Inhoud van de instellingenpagina 'Zalf'. */
@Composable
fun OintmentSettingsContent(
    settings: OintmentSettings,
    onChange: ((OintmentSettings) -> OintmentSettings) -> Unit,
    anchor: Modifier = Modifier,
) {
    val today = OintmentPlan.today(rememberNow().toLocalDateTime())
    val day = OintmentPlan.dayFor(settings, today)
    var pickTime by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }

    SectionHeader("Avondreminder", subtitle = "Je krijgt een melding als je 's avonds een wekker zet.")
    SettingsCard(anchor) {
        SettingRow(
            "Zalfreminder",
            subtitle = if (settings.enabled) "Aan" else "Uit. Je schema blijft bewaard.".takeIf { settings.startDate != null } ?: "Uit",
            icon = Icons.Rounded.NotificationsActive,
            trailing = {
                Switch(settings.enabled, { on ->
                    onChange { it.copy(enabled = on, startDate = it.startDate ?: today.toString()) }
                })
            },
        )
        if (settings.enabled) {
            SettingRow(
                "Uiterlijk om ${timeText(settings.reminderMinutes)}",
                subtitle = "Elke avond, als je dan nog niet hebt afgevinkt dat je gesmeerd hebt",
                icon = Icons.Rounded.Schedule,
                modifier = Modifier.clickable { pickTime = true },
            )
        }
    }

    if (day != null) {
        val canSwap = !day.tapering || OintmentPlan.alternatesForever(settings)
        SectionHeader("Schema", subtitle = "Pas dit aan als je arts of apotheek iets anders zegt.")
        SettingsCard {
            SettingRow(
                "Vandaag: ${day.ointment.label}",
                subtitle = if (!canSwap) OintmentPlan.phaseText(settings, day) else "Klopt dit niet? Tik om te wisselen.",
                icon = Icons.Rounded.SwapHoriz,
                modifier = if (!canSwap) {
                    Modifier
                } else {
                    Modifier.clickable { onChange { it.copy(startWithDermovate = !it.startWithDermovate) } }
                },
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ExactNumberRow(
                    "Eerste periode", settings.alternateWeeks, min = 0, max = 26, unit = " weken",
                    onChange = { n -> onChange { it.copy(alternateWeeks = n) } },
                )
                ExactNumberRow(
                    "Daarna maximaal Dermovate per week", settings.dermovateDaysPerWeek, min = 1, max = 4, unit = "x",
                    onChange = { n -> onChange { it.copy(dermovateDaysPerWeek = n) } },
                )
                OintmentPlan.taperStart(settings)?.let { start ->
                    Text(
                        "De zalven wisselen elkaar altijd af. Maximaal ${settings.dermovateDaysPerWeek}x per week Dermovate " +
                            (if (start > today) "begint op ${start.format(dateFormat)}" else "sinds ${start.format(dateFormat)}") +
                            ". Op de andere dagen Tacrolimus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SettingRow(
                "Schema opnieuw beginnen",
                subtitle = OintmentPlan.startDate(settings)?.let { "Begonnen op ${it.format(dateFormat)}" },
                icon = Icons.Rounded.Replay,
                modifier = Modifier.clickable { confirmRestart = true },
            )
        }

        SectionHeader("Komende 14 dagen")
        SettingsCard {
            for (i in 0L until 14L) {
                val d = OintmentPlan.dayFor(settings, today.plusDays(i)) ?: continue
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(dayLabel(d.date, today), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(d.ointment.label, style = MaterialTheme.typography.titleSmall, color = d.ointment.tint())
                }
            }
        }
        Text(
            "De eerste periode van ${settings.alternateWeeks} weken is een instelling van de app, geen doktersadvies. " +
                "Een gemiste avond wordt niet ingehaald. Na 4 weken herinnert de app je eraan om te overleggen.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp),
        )
    }

    if (pickTime) {
        ReminderTimeDialog(settings.reminderMinutes, { pickTime = false }) { m ->
            pickTime = false
            onChange { it.copy(reminderMinutes = m) }
        }
    }
    if (confirmRestart) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Schema opnieuw beginnen?") },
            text = { Text("Vandaag wordt dan weer dag 1 van om de dag wisselen.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    onChange { it.copy(startDate = today.toString(), startWithDermovate = false, lastDoneDate = null) }
                }) { Text("Opnieuw beginnen") }
            },
            dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Annuleren") } },
        )
    }
}

fun ointmentSummary(s: OintmentSettings, today: LocalDate): String =
    OintmentPlan.dayFor(s, today)?.let { "Aan · vandaag ${it.ointment.label}" } ?: "Uit"

private fun dayLabel(date: LocalDate, today: LocalDate): String =
    if (date == today) "Vandaag" else date.format(dayFormat).replaceFirstChar { it.uppercase() }

private fun timeText(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(minutes: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Uiterlijke tijd") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("Opslaan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleren") } },
    )
}
