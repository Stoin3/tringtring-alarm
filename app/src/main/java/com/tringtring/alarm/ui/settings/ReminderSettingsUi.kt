package com.tringtring.alarm.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.tringtring.alarm.data.Reminder
import com.tringtring.alarm.data.ReminderKind
import com.tringtring.alarm.data.ReminderSettings
import com.tringtring.alarm.ui.components.SettingRow
import com.tringtring.alarm.ui.components.SettingsCard

/** Lijst met reminders van één soort: aan/uit per reminder, tik om te bewerken, en toevoegen. */
@Composable
internal fun ReminderListCard(
    kind: ReminderKind,
    settings: ReminderSettings,
    onUpdate: ((ReminderSettings) -> ReminderSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val icon = if (kind == ReminderKind.MORNING) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime

    SettingsCard(modifier) {
        for (r in settings.list(kind)) {
            SettingRow(
                r.text,
                subtitle = if (r.enabled) "Aan" else "Uit",
                icon = icon,
                modifier = Modifier.clickable { editingId = r.id },
                trailing = {
                    Switch(r.enabled, { on -> onUpdate { it.with(kind, r.copy(enabled = on)) } })
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
        SettingRow(
            "${kind.title} toevoegen",
            icon = Icons.Rounded.Add,
            modifier = Modifier.clickable { adding = true },
        )
    }

    val editing = settings.list(kind).firstOrNull { it.id == editingId }
    if (adding || editing != null) {
        fun close() {
            adding = false
            editingId = null
        }
        ReminderDialog(
            kind = kind,
            initial = editing?.text.orEmpty(),
            onSave = { text ->
                onUpdate { it.with(kind, editing?.copy(text = text) ?: Reminder(text = text)) }
                close()
            },
            onDelete = editing?.let { r ->
                {
                    onUpdate { it.without(kind, r.id) }
                    close()
                }
            },
            onDismiss = ::close,
        )
    }
}

@Composable
private fun ReminderDialog(
    kind: ReminderKind,
    initial: String,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(kind.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Waar wil je aan herinnerd worden?") },
                placeholder = { Text(if (kind == ReminderKind.MORNING) "Medicijnen innemen" else "Tas inpakken") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) { Text("Opslaan") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Verwijderen", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Annuleren") }
            }
        },
    )
}
