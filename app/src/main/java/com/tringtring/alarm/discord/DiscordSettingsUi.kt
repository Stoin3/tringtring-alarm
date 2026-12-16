package com.tringtring.alarm.discord

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.DiscordSyncConfig
import kotlinx.coroutines.launch

/** Instellingen voor het automatisch overnemen van de wekkertijd uit Discord. */
@Composable
fun DiscordSettingsCard(
    config: DiscordSyncConfig,
    onConfigChange: (DiscordSyncConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status by DiscordAlarmSync.status.collectAsStateWithLifecycle()
    var showToken by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Automatisch instellen", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Elke avond na 20:00 de wekkertijd van ${config.personName.ifBlank { "jou" }} uit het " +
                            "'Treinreis Morgen'-bericht overnemen",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(config.enabled, { on -> onConfigChange(config.copy(enabled = on)) })
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = config.personName,
                onValueChange = { onConfigChange(config.copy(personName = it.trimStart())) },
                label = { Text("Naam in het bericht") },
                placeholder = { Text("Stijn") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.channelId,
                onValueChange = { v -> onConfigChange(config.copy(channelId = v.filter { it.isDigit() })) },
                label = { Text("Kanaal-id") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.botToken,
                onValueChange = { onConfigChange(config.copy(botToken = it.trim())) },
                label = { Text("Bot-token") },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (showToken) "Token verbergen" else "Token tonen",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Het token vind je in het Discord Developer Portal: kies je bot > Bot > Reset Token. Zet daar ook " +
                    "'Message Content Intent' aan. De bot moet in het kanaal 'Kanaal bekijken' en " +
                    "'Berichtgeschiedenis lezen' mogen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = !running && config.isConfigured,
                onClick = {
                    running = true
                    // App-scope: loopt door als je de pagina verlaat.
                    context.appContainer.scope.launch {
                        DiscordAlarmSync.sync(context, automatic = false)
                        running = false
                    }
                },
            ) {
                if (running) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Nu ophalen en wekker zetten")
            }

            if (status.lastRunAt > 0) {
                Spacer(Modifier.height(12.dp))
                ResultBox(status)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (config.enabled && status.nextAttemptAt > 0) {
                    "Volgende controle: ${DiscordAlarmSync.dateTimeText(status.nextAttemptAt)}. Lukt het niet, dan " +
                        "probeert TringTring het opnieuw tot ${DiscordAlarmSync.lastAttemptText} en krijg je een melding " +
                        "als de wekker NIET is ingesteld."
                } else {
                    "Automatisch instellen staat uit."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ResultBox(status: DiscordSyncStatus) {
    val ok = status.lastOk
    val container = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val content = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, Modifier.size(20.dp))
            Column {
                Text(status.lastTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (status.lastText.isNotBlank()) Text(status.lastText, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Gecontroleerd: ${DiscordAlarmSync.dateTimeText(status.lastRunAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
