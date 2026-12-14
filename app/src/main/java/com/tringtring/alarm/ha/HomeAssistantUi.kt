package com.tringtring.alarm.ha

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import com.tringtring.alarm.ui.components.ExactDurationRow
import com.tringtring.alarm.ui.components.ExactNumberRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tringtring.alarm.data.HomeAssistantConfig
import com.tringtring.alarm.data.LightSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val SuccessColor = Color(0xFF7FD6A4)

/** Keuzes voor de vertraging (seconden). */
internal val DELAY_OPTIONS = listOf(0, 30, 60, 120, 300, 600, 900, 1200, 1800, 2700, 3600)

/** Keuzes voor de fade-duur (seconden). */
internal val FADE_OPTIONS = listOf(10, 30, 60, 120, 180, 300, 600, 900, 1200, 1800, 2700, 3600)

internal fun formatSeconds(s: Int): String = when {
    s <= 0 -> "Direct"
    s < 60 -> "$s s"
    s % 60 == 0 -> "${s / 60} min"
    else -> "${s / 60} min ${s % 60} s"
}

private fun nearestIndex(options: List<Int>, value: Int): Int =
    options.indices.minByOrNull { abs(options[it] - value) } ?: 0

// -------------------------------------------------------------------------------------------------
// Instellingenkaart

/** Instellingenkaart voor URL + token + verbinding testen. */
@Composable
fun HomeAssistantSettingsCard(
    config: HomeAssistantConfig,
    onConfigChange: (HomeAssistantConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var showToken by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HaHouseGlyph(Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Home Assistant", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Laat je lampen langzaam aangaan als de wekker afgaat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = config.baseUrl,
                onValueChange = { onConfigChange(config.copy(baseUrl = it.trim())); result = null },
                label = { Text("Adres van Home Assistant") },
                placeholder = { Text("http://homeassistant.local:8123") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = config.token,
                onValueChange = { onConfigChange(config.copy(token = it.trim())); result = null },
                label = { Text("Langlevend toegangstoken") },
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
                "Een token maak je in Home Assistant: open je Profiel (linksonder je naam) > tabblad Beveiliging > " +
                    "Langlevende toegangstokens > Token aanmaken. Kopieer het token meteen; Home Assistant toont het maar één keer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = !testing && config.isConfigured,
                    onClick = {
                        testing = true
                        result = null
                        scope.launch {
                            result = try {
                                val client = HomeAssistantClient(config)
                                val info = client.testConnection()
                                if (client.baseUrl != config.baseUrl) onConfigChange(config.copy(baseUrl = client.baseUrl))
                                val where = info.locationName?.let { "Verbonden met $it" } ?: "Verbonden"
                                true to (where + (info.version?.let { " (Home Assistant $it)" } ?: ""))
                            } catch (e: Exception) {
                                false to (e.message ?: "Verbinding mislukt")
                            }
                            testing = false
                        }
                    },
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Verbinding testen")
                }
            }
            result?.let { (ok, msg) ->
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (ok) SuccessColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        msg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ok) SuccessColor else MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Lampkeuze per wekker

private sealed interface LightsState {
    data object Loading : LightsState
    data class Error(val message: String) : LightsState
    data class Loaded(val lights: List<HaLight>) : LightsState
}

/** Lampkeuze + felheid + vertraging + fade-duur. */
@Composable
fun LightSettingsEditor(
    settings: LightSettings,
    haConfig: HomeAssistantConfig,
    onChange: (LightSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = settings.enabled, role = Role.Switch) { onChange(settings.copy(enabled = it)) }
                .padding(vertical = 6.dp),
        ) {
            HaBulbGlyph(Modifier.size(28.dp), level = if (settings.enabled) settings.targetBrightnessPct / 100f else 0f)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Lampen langzaam aan", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Lampen via Home Assistant geleidelijk feller laten worden",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = settings.enabled, onCheckedChange = null)
        }

        if (!settings.enabled) return@Column

        if (!haConfig.isConfigured) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    HaHouseGlyph(Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Home Assistant is nog niet ingesteld. Vul het adres en een toegangstoken in bij Instellingen > Home Assistant.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            return@Column
        }

        LightsPicker(settings, haConfig, onChange)

        Spacer(Modifier.height(12.dp))
        // Maximale felheid
        var brightness by remember(settings.targetBrightnessPct) { mutableFloatStateOf(settings.targetBrightnessPct.toFloat()) }
        ExactNumberRow(
            "Maximale felheid", settings.targetBrightnessPct, min = 1, max = 100, unit = "%",
            valueText = "${brightness.roundToInt()}%",
            onChange = { onChange(settings.copy(targetBrightnessPct = it)) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            HaBulbGlyph(Modifier.size(20.dp), level = 0.15f)
            Slider(
                value = brightness,
                onValueChange = { brightness = it },
                onValueChangeFinished = { onChange(settings.copy(targetBrightnessPct = brightness.roundToInt().coerceIn(1, 100))) },
                valueRange = 1f..100f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            HaBulbGlyph(Modifier.size(24.dp), level = 1f)
        }
        Text(
            "De lampen gaan van 1% naar deze felheid, niet verder.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
        // Vertraging
        var delayIdx by remember(settings.delaySeconds) { mutableIntStateOf(nearestIndex(DELAY_OPTIONS, settings.delaySeconds)) }
        var delayDragging by remember { mutableStateOf(false) }
        ExactDurationRow(
            "Vertraging", if (delayDragging) DELAY_OPTIONS[delayIdx] else settings.delaySeconds,
            minSeconds = 0, maxSeconds = 4 * 3600, zeroText = "Direct",
            onChange = { onChange(settings.copy(delaySeconds = it)) },
        )
        Slider(
            value = delayIdx.toFloat(),
            onValueChange = { delayDragging = true; delayIdx = it.roundToInt().coerceIn(0, DELAY_OPTIONS.lastIndex) },
            onValueChangeFinished = { delayDragging = false; onChange(settings.copy(delaySeconds = DELAY_OPTIONS[delayIdx])) },
            valueRange = 0f..DELAY_OPTIONS.lastIndex.toFloat(),
            steps = DELAY_OPTIONS.size - 2,
        )
        Text(
            "Tijd na het afgaan van de wekker voordat de lampen aangaan. Zet je de wekker uit voordat deze tijd voorbij is, dan blijven de lampen uit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))
        // Fade-duur
        var fadeIdx by remember(settings.fadeSeconds) { mutableIntStateOf(nearestIndex(FADE_OPTIONS, settings.fadeSeconds)) }
        var fadeDragging by remember { mutableStateOf(false) }
        ExactDurationRow(
            "Fade-duur", if (fadeDragging) FADE_OPTIONS[fadeIdx] else settings.fadeSeconds,
            minSeconds = 1, maxSeconds = 4 * 3600,
            onChange = { onChange(settings.copy(fadeSeconds = it)) },
        )
        Slider(
            value = fadeIdx.toFloat(),
            onValueChange = { fadeDragging = true; fadeIdx = it.roundToInt().coerceIn(0, FADE_OPTIONS.lastIndex) },
            onValueChangeFinished = { fadeDragging = false; onChange(settings.copy(fadeSeconds = FADE_OPTIONS[fadeIdx])) },
            valueRange = 0f..FADE_OPTIONS.lastIndex.toFloat(),
            steps = FADE_OPTIONS.size - 2,
        )
        Text(
            "Hoe lang het duurt om van 1% naar ${brightness.roundToInt()}% te gaan. Zijn de lampen al begonnen, dan loopt de fade door als je de wekker uitzet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LightsPicker(settings: LightSettings, haConfig: HomeAssistantConfig, onChange: (LightSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var reloadKey by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<LightsState>(LightsState.Loading) }
    val context = LocalContext.current
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testStarted by remember { mutableStateOf(false) }
    var logExpanded by remember { mutableStateOf(false) }
    val running by LightFadeController.running.collectAsState()
    val logLines by LightFadeLog.lines.collectAsState()

    LaunchedEffect(Unit) { LightFadeLog.ensureLoaded(context.applicationContext) }
    LaunchedEffect(running) {
        if (!running && testStarted) {
            testStarted = false
            testStatus = "Test klaar. Details staan in de lamp-log hieronder."
        }
    }

    LaunchedEffect(haConfig.baseUrl, haConfig.token, reloadKey) {
        state = LightsState.Loading
        state = try {
            LightsState.Loaded(HomeAssistantClient(haConfig).lights())
        } catch (e: Exception) {
            LightsState.Error(e.message ?: "Lampen laden mislukt")
        }
    }

    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Lampen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (settings.entityIds.isNotEmpty()) {
            Text(
                "${settings.entityIds.size} gekozen",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { reloadKey++ }, enabled = state !is LightsState.Loading) {
            Icon(Icons.Filled.Refresh, contentDescription = "Lampen opnieuw laden")
        }
    }

    when (val s = state) {
        LightsState.Loading -> Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text("Lampen ophalen uit Home Assistant...", style = MaterialTheme.typography.bodyMedium)
        }
        is LightsState.Error -> Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Kon de lampen niet ophalen", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer)
                Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                TextButton(onClick = { reloadKey++ }) { Text("Opnieuw proberen") }
            }
        }
        is LightsState.Loaded -> Unit
    }

    // Lijst: lampen uit HA + eerder gekozen lampen die niet (meer) gevonden zijn.
    val loaded = (state as? LightsState.Loaded)?.lights
    val known = loaded?.map { it.entityId }?.toSet()
    val rows: List<Pair<String, HaLight?>> = buildList {
        loaded?.forEach { add(it.entityId to it) }
        settings.entityIds.filter { known == null || it !in known }.forEach { add(it to null) }
    }
    if (loaded != null && loaded.isEmpty()) {
        Text(
            "Geen lampen (light.*) gevonden in Home Assistant.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    Column {
        rows.forEach { (id, light) ->
            val checked = id in settings.entityIds
            LightRow(
                entityId = id,
                light = light,
                missing = light == null && loaded != null,
                checked = checked,
                onCheckedChange = { c ->
                    val ids = if (c) (settings.entityIds + id).distinct() else settings.entityIds - id
                    onChange(settings.copy(entityIds = ids))
                },
            )
        }
    }

    Spacer(Modifier.height(6.dp))
    val testFade = settings.fadeSeconds.coerceIn(0, LightFadeController.TEST_MAX_FADE_SECONDS)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            enabled = settings.entityIds.isNotEmpty() && !running,
            onClick = {
                testStarted = LightFadeController.startTest(context, settings)
                testStatus = if (testStarted) {
                    "Test: lampen gaan in $testFade s van 1% naar ${settings.targetBrightnessPct}% (zelfde fade als de wekker, zonder vertraging)..."
                } else "Test kon niet starten"
            },
        ) {
            if (running) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text("Test")
        }
        TextButton(
            enabled = settings.entityIds.isNotEmpty(),
            onClick = {
                // Loopt er een fade (test of wekker)? Die eerst stoppen, anders gaan de lampen weer aan.
                if (running) LightFadeController.stop(context)
                testStarted = false
                scope.launch {
                    testStatus = try {
                        HomeAssistantClient(haConfig).turnOff(settings.entityIds)
                        "Lampen uit"
                    } catch (e: Exception) {
                        "Uitzetten mislukt: ${e.message}"
                    }
                }
            },
        ) { Text("Lampen uit") }
    }
    testStatus?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Spacer(Modifier.height(6.dp))
    LightFadeLogSection(logLines, expanded = logExpanded, onExpandedChange = { logExpanded = it })
}

/** Uitklapbare diagnose-log van de laatste lampen-fade, met kopieerknop. */
@Composable
private fun LightFadeLogSection(lines: List<String>, expanded: Boolean, onExpandedChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = expanded, role = Role.Button, onValueChange = onExpandedChange)
                .padding(vertical = 8.dp),
        ) {
            Text("Laatste lamp-log", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Log inklappen" else "Log uitklappen",
            )
        }
        if (!expanded) return@Column
        if (lines.isEmpty()) {
            Text(
                "Nog geen log. Druk op Test of wacht tot de volgende wekker de lampen aanzet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SelectionContainer {
                Text(
                    lines.joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                copied = try {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Lamp-log", lines.joinToString("\n")))
                    true
                } catch (e: Exception) {
                    false
                }
            }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kopiëren")
            }
            if (copied) {
                Text("Gekopieerd", style = MaterialTheme.typography.bodySmall, color = SuccessColor)
                LaunchedEffect(lines) { delay(2_500); copied = false }
            }
        }
    }
}

@Composable
private fun LightRow(entityId: String, light: HaLight?, missing: Boolean, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 2.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                light?.friendlyName ?: entityId,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entityId,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when {
                missing -> Text("Niet meer gevonden in Home Assistant", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error)
                light != null && !light.isAvailable -> Text("Niet bereikbaar", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error)
                light != null && !light.isDimmable -> Text("Kan niet dimmen: gaat direct aan", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (light != null) {
            HaBulbGlyph(Modifier.size(20.dp).padding(end = 4.dp), level = if (light.state == "on") 1f else 0f)
        }
    }
}
