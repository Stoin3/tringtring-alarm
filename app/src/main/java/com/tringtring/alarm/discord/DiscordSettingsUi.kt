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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.ui.permissions.AppPermission
import com.tringtring.alarm.ui.permissions.PermissionStatus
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
    var access by remember { mutableStateOf(DiscordAlarmSync.hasNotificationAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = DiscordAlarmSync.hasNotificationAccess(context) }
    var running by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(config.hasBot) }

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
                        "Zodra de Discord-melding 'Treinreis Morgen' binnenkomt, zet TringTring je wekker op de tijd van " +
                            config.personName.ifBlank { "jou" } + ".",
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
                label = { Text("Jouw naam in het bericht") },
                placeholder = { Text("Stijn") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            AccessRow(access)

            Spacer(Modifier.height(12.dp))
            Text(
                "In Discord: zet meldingen voor dit kanaal op 'Alle berichten' en laat Discord-meldingen op je " +
                    "telefoon aan (stil mag). Ben je om 20:00 actief op je pc, dan stuurt Discord de melding soms " +
                    "niet naar je telefoon; zet dan op de pc bij Instellingen > Meldingen de 'Time-out voor " +
                    "pushmeldingen bij inactiviteit' zo kort mogelijk.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (status.lastRunAt > 0) {
                Spacer(Modifier.height(12.dp))
                ResultBox(status)
            }
            if (status.captures.any { it.relevant }) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !running,
                    onClick = {
                        running = true
                        context.appContainer.scope.launch {
                            DiscordAlarmSync.reprocessLastCapture(context)
                            running = false
                        }
                    },
                ) { Text("Laatste treinmelding opnieuw verwerken") }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                if (config.enabled && status.nextAttemptAt > 0) {
                    "Controle: ${DiscordAlarmSync.dateTimeText(status.nextAttemptAt)}. Is de wekker dan nog niet gezet, " +
                        "dan krijg je de melding 'Wekker NIET ingesteld' met de reden."
                } else {
                    "Automatisch instellen staat uit."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (status.captures.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Wat TringTring van Discord zag", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Discord-meldingen van de avond, nieuwste eerst. Handig om te zien of de wekkertijden in de melding staan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (c in status.captures) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                DiscordAlarmSync.dateTimeText(c.at) + if (c.relevant) " · treinbericht" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (c.relevant) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(c.text.take(600), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(if (showAdvanced) "Geavanceerd verbergen" else "Geavanceerd: bot-token (optioneel)")
            }
            if (showAdvanced) BotSection(config, onConfigChange)
        }
    }
}

@Composable
private fun AccessRow(granted: Boolean) {
    val context = LocalContext.current
    Surface(
        color = if (granted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (granted) "Toegang tot meldingen staat aan" else "Toegang tot meldingen is nodig",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!granted) {
                Text(
                    "Hiermee leest TringTring de Discord-melding van 20:00. Alleen meldingen van Discord worden bekeken.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "Kun je TringTring daar niet aanzetten ('beperkte instelling')? Tik op 'App-info', dan rechtsboven " +
                        "op ⋮ > 'Beperkte instellingen toestaan', en probeer het daarna opnieuw.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { PermissionStatus.openSettings(context, AppPermission.NOTIFICATION_ACCESS) }) {
                        Text("Toestaan")
                    }
                    OutlinedButton(onClick = {
                        runCatching { context.startActivity(PermissionStatus.appDetails(context)) }
                    }) { Text("App-info") }
                }
            }
        }
    }
}

@Composable
private fun BotSection(config: DiscordSyncConfig, onConfigChange: (DiscordSyncConfig) -> Unit) {
    val context = LocalContext.current
    var showToken by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    Text(
        "Alleen nodig als je toegang hebt tot een Discord-bot in de server. Dan haalt TringTring het bericht bij " +
            "de controle ook via de bot op, voor het geval de melding niet binnenkwam.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        label = { Text("Bot-token (optioneel)") },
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
    Spacer(Modifier.height(8.dp))
    Button(
        enabled = !running && config.hasBot,
        onClick = {
            running = true
            context.appContainer.scope.launch {
                DiscordAlarmSync.fetchViaBot(context, automatic = false)
                running = false
            }
        },
    ) {
        if (running) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
        }
        Text("Nu ophalen via bot")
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
