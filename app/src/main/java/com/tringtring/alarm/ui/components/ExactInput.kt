package com.tringtring.alarm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** "1 u 5 min 30 s", "45 s", of [zeroText] bij 0. */
fun formatDuration(seconds: Int, zeroText: String = "0 s"): String {
    if (seconds <= 0) return zeroText
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return buildList {
        if (h > 0) add("$h u")
        if (m > 0) add("$m min")
        if (s > 0) add("$s s")
    }.joinToString(" ")
}

/**
 * Regel met een label en de huidige waarde als knop. Tikken opent een dialoog om een exacte waarde in te typen.
 */
@Composable
fun ExactValueRow(label: String, valueText: String, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        AssistChip(
            onClick = onEdit,
            label = { Text(valueText, style = MaterialTheme.typography.titleSmall) },
            trailingIcon = { Icon(Icons.Rounded.Edit, contentDescription = "Exact invullen", Modifier.size(16.dp)) },
            colors = AssistChipDefaults.assistChipColors(
                labelColor = MaterialTheme.colorScheme.primary,
                trailingIconContentColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

/** Label + exacte-waardeknop + dialoog voor een duur in seconden. */
@Composable
fun ExactDurationRow(
    label: String,
    seconds: Int,
    minSeconds: Int,
    maxSeconds: Int,
    onChange: (Int) -> Unit,
    zeroText: String = "0 s",
    withSeconds: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    ExactValueRow(label, formatDuration(seconds, zeroText), onEdit = { open = true }, modifier = modifier)
    if (open) {
        DurationInputDialog(
            title = label,
            initialSeconds = seconds,
            minSeconds = minSeconds,
            maxSeconds = maxSeconds,
            withSeconds = withSeconds,
            onDismiss = { open = false },
            onConfirm = { open = false; onChange(it) },
        )
    }
}

/** Label + exacte-waardeknop + dialoog voor een geheel getal (procent, aantal). */
@Composable
fun ExactNumberRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    unit: String,
    onChange: (Int) -> Unit,
    valueText: String = "$value$unit",
    /** Optionele extra keuze, bijv. "Onbeperkt" -> -1. */
    specialOption: Pair<String, Int>? = null,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    ExactValueRow(label, valueText, onEdit = { open = true }, modifier = modifier)
    if (open) {
        NumberInputDialog(
            title = label,
            initial = value,
            min = min,
            max = max,
            unit = unit,
            specialOption = specialOption,
            onDismiss = { open = false },
            onConfirm = { open = false; onChange(it) },
        )
    }
}

private fun String.digitsOnly(maxLen: Int) = filter { it.isDigit() }.take(maxLen)

@Composable
fun DurationInputDialog(
    title: String,
    initialSeconds: Int,
    minSeconds: Int,
    maxSeconds: Int,
    withSeconds: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val withHours = maxSeconds >= 3600
    val init = initialSeconds.coerceAtLeast(0)
    var hours by rememberSaveable { mutableStateOf(if (withHours) (init / 3600).toString() else "") }
    var minutes by rememberSaveable {
        mutableStateOf((if (withHours) (init % 3600) / 60 else init / 60).toString())
    }
    var secs by rememberSaveable { mutableStateOf((init % 60).toString()) }

    val total = (if (withHours) (hours.toIntOrNull() ?: 0) * 3600 else 0) +
        (minutes.toIntOrNull() ?: 0) * 60 +
        (if (withSeconds) secs.toIntOrNull() ?: 0 else 0)
    val valid = total in minSeconds..maxSeconds

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (withHours) {
                        NumberField("Uur", hours, { hours = it.digitsOnly(2) }, Modifier.weight(1f))
                    }
                    NumberField("Min", minutes, { minutes = it.digitsOnly(4) }, Modifier.weight(1f))
                    if (withSeconds) {
                        NumberField("Sec", secs, { secs = it.digitsOnly(4) }, Modifier.weight(1f))
                    }
                }
                Text(
                    if (valid) "= ${formatDuration(total, "0 s")}"
                    else "Kies tussen ${formatDuration(minSeconds)} en ${formatDuration(maxSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(total) }, enabled = valid) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleren") } },
    )
}

@Composable
fun NumberInputDialog(
    title: String,
    initial: Int,
    min: Int,
    max: Int,
    unit: String,
    specialOption: Pair<String, Int>?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by rememberSaveable {
        mutableStateOf(if (specialOption != null && initial == specialOption.second) "" else initial.toString())
    }
    val number = text.toIntOrNull()
    val valid = number != null && number in min..max

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberField("Waarde", text, { text = it.digitsOnly(4) }, Modifier.weight(1f))
                    if (unit.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(unit.trim(), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    "Van $min tot $max${unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid || text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
                if (specialOption != null) {
                    TextButton(onClick = { onConfirm(specialOption.second) }, modifier = Modifier.padding(top = 4.dp)) {
                        Text(specialOption.first)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(number!!) }, enabled = valid) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuleren") } },
    )
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = modifier,
    )
}
