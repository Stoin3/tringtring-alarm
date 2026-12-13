package com.tringtring.alarm.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import coil3.compose.AsyncImage
import com.tringtring.alarm.alarm.SoundPreview
import com.tringtring.alarm.data.AlarmOverrides
import com.tringtring.alarm.data.AlarmProfile
import com.tringtring.alarm.data.BackgroundSource
import com.tringtring.alarm.data.BuiltinBackgrounds
import com.tringtring.alarm.data.BuiltinSounds
import com.tringtring.alarm.data.HomeAssistantConfig
import com.tringtring.alarm.data.InfoWidget
import com.tringtring.alarm.data.LightSettings
import com.tringtring.alarm.data.SoundSource
import com.tringtring.alarm.data.WakeCheckSettings
import com.tringtring.alarm.data.YouTubeUtils
import com.tringtring.alarm.ha.LightSettingsEditor
import kotlin.math.roundToInt

/** De velden van een [AlarmProfile] die per wekker overschreven kunnen worden. */
enum class ProfileField { SOUND, VOLUME, FADE_IN, VIBRATE, SNOOZE_MINUTES, MAX_SNOOZES, WAKE_CHECK, BACKGROUND, INFO_WIDGETS, LIGHTS }

val AllProfileFields: Set<ProfileField> = ProfileField.entries.toSet()

fun AlarmOverrides.isSet(field: ProfileField): Boolean = when (field) {
    ProfileField.SOUND -> sound != null
    ProfileField.VOLUME -> volumePct != null
    ProfileField.FADE_IN -> fadeInSeconds != null
    ProfileField.VIBRATE -> vibrate != null
    ProfileField.SNOOZE_MINUTES -> snoozeMinutes != null
    ProfileField.MAX_SNOOZES -> maxSnoozes != null
    ProfileField.WAKE_CHECK -> wakeCheck != null
    ProfileField.BACKGROUND -> background != null
    ProfileField.INFO_WIDGETS -> infoWidgets != null
    ProfileField.LIGHTS -> lights != null
}

/** Neem de waarde van [field] uit [profile] over als override. */
fun AlarmOverrides.withField(field: ProfileField, profile: AlarmProfile): AlarmOverrides = when (field) {
    ProfileField.SOUND -> copy(sound = profile.sound)
    ProfileField.VOLUME -> copy(volumePct = profile.volumePct)
    ProfileField.FADE_IN -> copy(fadeInSeconds = profile.fadeInSeconds)
    ProfileField.VIBRATE -> copy(vibrate = profile.vibrate)
    ProfileField.SNOOZE_MINUTES -> copy(snoozeMinutes = profile.snoozeMinutes)
    ProfileField.MAX_SNOOZES -> copy(maxSnoozes = profile.maxSnoozes)
    ProfileField.WAKE_CHECK -> copy(wakeCheck = profile.wakeCheck)
    ProfileField.BACKGROUND -> copy(background = profile.background)
    ProfileField.INFO_WIDGETS -> copy(infoWidgets = profile.infoWidgets)
    ProfileField.LIGHTS -> copy(lights = profile.lights)
}

/** Zet [field] terug naar de globale standaard. */
fun AlarmOverrides.cleared(field: ProfileField): AlarmOverrides = when (field) {
    ProfileField.SOUND -> copy(sound = null)
    ProfileField.VOLUME -> copy(volumePct = null)
    ProfileField.FADE_IN -> copy(fadeInSeconds = null)
    ProfileField.VIBRATE -> copy(vibrate = null)
    ProfileField.SNOOZE_MINUTES -> copy(snoozeMinutes = null)
    ProfileField.MAX_SNOOZES -> copy(maxSnoozes = null)
    ProfileField.WAKE_CHECK -> copy(wakeCheck = null)
    ProfileField.BACKGROUND -> copy(background = null)
    ProfileField.INFO_WIDGETS -> copy(infoWidgets = null)
    ProfileField.LIGHTS -> copy(lights = null)
}

/** Hoe een veld getoond wordt: globaal (geen badge) of per wekker (overgeërfd of aangepast). */
sealed interface FieldMode {
    data object Global : FieldMode
    data class PerAlarm(val overridden: Boolean, val onReset: () -> Unit) : FieldMode
}

/**
 * Alle wekkerinstellingen onder elkaar. Wordt gebruikt in de wekker-editor (met [overridden] en
 * [onReset], zodat overgeërfde waarden grijs met een 'Standaard'-badge verschijnen) en in de globale
 * instellingen (zonder; [overridden] = null).
 *
 * @param fields welke velden getoond worden (standaard alle); de instellingen tonen per categorie een deel.
 * @param initiallyExpanded uitklapbare velden die bij de eerste weergave al open staan.
 * @param fieldModifier extra modifier per veld, bijv. om naar een veld te kunnen scrollen.
 * @param profile de effectieve waarden die getoond worden.
 * @param onChange wordt aangeroepen met het gewijzigde veld en het profiel met de nieuwe waarde.
 */
@Composable
fun AlarmProfileEditor(
    profile: AlarmProfile,
    haConfig: HomeAssistantConfig,
    onChange: (ProfileField, AlarmProfile) -> Unit,
    modifier: Modifier = Modifier,
    overridden: ((ProfileField) -> Boolean)? = null,
    onReset: (ProfileField) -> Unit = {},
    fields: Set<ProfileField> = AllProfileFields,
    initiallyExpanded: Set<ProfileField> = emptySet(),
    fieldModifier: @Composable (ProfileField) -> Modifier = { Modifier },
) {
    fun mode(f: ProfileField): FieldMode =
        if (overridden == null) FieldMode.Global else FieldMode.PerAlarm(overridden(f)) { onReset(f) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ProfileField.SOUND in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.SOUND),
                icon = Icons.Rounded.MusicNote,
                title = "Geluid",
                summary = soundSummary(profile.sound),
                mode = mode(ProfileField.SOUND),
                expandable = true,
                initiallyExpanded = ProfileField.SOUND in initiallyExpanded,
            ) {
                SoundEditor(profile.sound, profile.volumePct) { onChange(ProfileField.SOUND, profile.copy(sound = it)) }
            }
        }
        if (ProfileField.VOLUME in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.VOLUME),
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Volume",
                summary = "${profile.volumePct}%",
                mode = mode(ProfileField.VOLUME),
            ) {
                VolumeEditor(profile.volumePct) { onChange(ProfileField.VOLUME, profile.copy(volumePct = it)) }
            }
        }
        if (ProfileField.FADE_IN in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.FADE_IN),
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                title = "Fade-in duur",
                summary = formatSeconds(profile.fadeInSeconds, "Direct vol volume"),
                mode = mode(ProfileField.FADE_IN),
            ) {
                FadeInEditor(profile.fadeInSeconds) { onChange(ProfileField.FADE_IN, profile.copy(fadeInSeconds = it)) }
            }
        }
        if (ProfileField.VIBRATE in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.VIBRATE),
                icon = Icons.Rounded.Vibration,
                title = "Trillen",
                summary = if (profile.vibrate) "Aan" else "Uit",
                mode = mode(ProfileField.VIBRATE),
                headerTrailing = {
                    Switch(checked = profile.vibrate, onCheckedChange = { onChange(ProfileField.VIBRATE, profile.copy(vibrate = it)) })
                },
            )
        }
        if (ProfileField.SNOOZE_MINUTES in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.SNOOZE_MINUTES),
                icon = Icons.Rounded.Snooze,
                title = "Snooze-duur",
                summary = "${profile.snoozeMinutes} min",
                mode = mode(ProfileField.SNOOZE_MINUTES),
            ) {
                SnoozeMinutesEditor(profile.snoozeMinutes) { onChange(ProfileField.SNOOZE_MINUTES, profile.copy(snoozeMinutes = it)) }
            }
        }
        if (ProfileField.MAX_SNOOZES in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.MAX_SNOOZES),
                icon = Icons.Rounded.Repeat,
                title = "Maximaal aantal snoozes",
                summary = formatMaxSnoozes(profile.maxSnoozes),
                mode = mode(ProfileField.MAX_SNOOZES),
            ) {
                MaxSnoozesEditor(profile.maxSnoozes) { onChange(ProfileField.MAX_SNOOZES, profile.copy(maxSnoozes = it)) }
            }
        }
        if (ProfileField.WAKE_CHECK in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.WAKE_CHECK),
                icon = Icons.Rounded.WbSunny,
                title = "Wake-up check",
                summary = if (profile.wakeCheck.enabled) "Aan, na ${profile.wakeCheck.delayMinutes} min" else "Uit",
                mode = mode(ProfileField.WAKE_CHECK),
            ) {
                WakeCheckEditor(profile.wakeCheck) { onChange(ProfileField.WAKE_CHECK, profile.copy(wakeCheck = it)) }
            }
        }
        if (ProfileField.BACKGROUND in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.BACKGROUND),
                icon = Icons.Rounded.Wallpaper,
                title = "Achtergrond",
                summary = backgroundSummary(profile.background),
                mode = mode(ProfileField.BACKGROUND),
                expandable = true,
                initiallyExpanded = ProfileField.BACKGROUND in initiallyExpanded,
            ) {
                BackgroundEditor(profile.background) { onChange(ProfileField.BACKGROUND, profile.copy(background = it)) }
            }
        }
        if (ProfileField.INFO_WIDGETS in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.INFO_WIDGETS),
                icon = Icons.Rounded.Dashboard,
                title = "Info op het wekkerscherm",
                summary = if (profile.infoWidgets.isEmpty()) "Niets" else profile.infoWidgets.joinToString(", ") { it.label },
                mode = mode(ProfileField.INFO_WIDGETS),
                expandable = true,
                initiallyExpanded = ProfileField.INFO_WIDGETS in initiallyExpanded,
            ) {
                InfoWidgetsEditor(profile.infoWidgets) { onChange(ProfileField.INFO_WIDGETS, profile.copy(infoWidgets = it)) }
            }
        }
        if (ProfileField.LIGHTS in fields) {
            FieldCard(
                modifier = fieldModifier(ProfileField.LIGHTS),
                icon = Icons.Rounded.Lightbulb,
                title = "Lampen",
                summary = lightsSummary(profile.lights),
                mode = mode(ProfileField.LIGHTS),
                expandable = true,
                initiallyExpanded = ProfileField.LIGHTS in initiallyExpanded,
            ) {
                LightsEditor(profile.lights, haConfig) { onChange(ProfileField.LIGHTS, profile.copy(lights = it)) }
            }
        }
    }
}

fun soundSummary(sound: SoundSource): String = when (sound) {
    is SoundSource.Builtin -> BuiltinSounds.byId(sound.id).name
    is SoundSource.LocalFile -> sound.displayName
    is SoundSource.YouTube -> sound.title ?: "YouTube-link"
}

fun backgroundSummary(bg: BackgroundSource): String = when (bg) {
    is BackgroundSource.Builtin -> BuiltinBackgrounds.byId(bg.id).name
    is BackgroundSource.CustomImage -> "Eigen afbeelding"
}

fun lightsSummary(l: LightSettings): String = when {
    !l.enabled -> "Uit"
    l.entityIds.isEmpty() -> "Aan, geen lampen gekozen"
    l.entityIds.size == 1 -> "1 lamp tot ${l.targetBrightnessPct}%"
    else -> "${l.entityIds.size} lampen tot ${l.targetBrightnessPct}%"
}

/**
 * Kaart voor één instelling. In [FieldMode.PerAlarm] zonder override wordt de inhoud gedimd met een
 * 'Standaard'-badge; aanpassen maakt er een override van. Met override verschijnt 'Terug naar standaard'.
 */
@Composable
fun FieldCard(
    icon: ImageVector,
    title: String,
    summary: String,
    mode: FieldMode,
    modifier: Modifier = Modifier,
    expandable: Boolean = false,
    initiallyExpanded: Boolean = false,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val inherited = mode is FieldMode.PerAlarm && !mode.overridden
    val overridden = mode is FieldMode.PerAlarm && mode.overridden
    val dim = if (inherited) 0.55f else 1f
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (overridden) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
    ) {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (expandable) Modifier.clickable { expanded = !expanded } else Modifier)
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = if (content != null && !expandable) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(icon, Modifier.alpha(if (inherited) 0.7f else 1f))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                        if (inherited) Pill("Standaard")
                        if (overridden) {
                            Pill(
                                "Aangepast",
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (inherited) 0.75f else 1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (headerTrailing != null) Box(Modifier.alpha(dim)) { headerTrailing() }
                if (expandable) {
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Inklappen" else "Uitklappen",
                        modifier = Modifier.rotate(chevron),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (content != null) {
                AnimatedVisibility(visible = !expandable || expanded) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .alpha(dim)
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = if (expandable) 0.dp else 4.dp),
                        content = content,
                    )
                }
            }
            if (overridden) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                TextButton(
                    onClick = (mode as FieldMode.PerAlarm).onReset,
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Terug naar standaard")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Afzonderlijke veld-editors
// ---------------------------------------------------------------------------------------------

@Composable
fun SoundEditor(value: SoundSource, volumePct: Int, onChange: (SoundSource) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable {
        mutableIntStateOf(
            when (value) {
                is SoundSource.Builtin -> 0
                is SoundSource.LocalFile -> 1
                is SoundSource.YouTube -> 2
            },
        )
    }
    var playingKey by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { SoundPreview.stop() } }

    fun togglePreview(key: String, source: SoundSource) {
        if (playingKey == key) {
            SoundPreview.stop(); playingKey = null
        } else {
            SoundPreview.stop()
            SoundPreview.play(context, source, volumePct)
            playingKey = key
        }
    }

    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            takeReadPermission(context, uri)
            onChange(SoundSource.LocalFile(uri.toString(), displayNameOf(context, uri)))
        }
    }

    val tabs = listOf("Ingebouwd", "Eigen mp3", "YouTube")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        tabs.forEachIndexed { i, label ->
            SegmentedButton(
                selected = tab == i,
                onClick = { tab = i },
                shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
            ) { Text(label, maxLines = 1) }
        }
    }

    when (tab) {
        0 -> Column {
            BuiltinSounds.all.forEach { s ->
                val selected = value is SoundSource.Builtin && value.id == s.id
                val key = "builtin:${s.id}"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onChange(SoundSource.Builtin(s.id)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = { onChange(SoundSource.Builtin(s.id)) })
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.bodyLarge)
                        Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PreviewButton(playing = playingKey == key) { togglePreview(key, SoundSource.Builtin(s.id)) }
                }
            }
        }

        1 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (value is SoundSource.LocalFile) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = true, onClick = {})
                    Text(value.displayName, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    PreviewButton(playing = playingKey == "file") { togglePreview("file", value) }
                }
            } else {
                Text(
                    "Kies een mp3 of ander audiobestand van je telefoon. TringTring onthoudt de toegang tot dit bestand.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = { pickAudio.launch(arrayOf("audio/*")) }) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (value is SoundSource.LocalFile) "Ander bestand kiezen" else "Audiobestand kiezen")
            }
        }

        else -> Column {
            var text by rememberSaveable { mutableStateOf((value as? SoundSource.YouTube)?.url ?: "") }
            val valid = YouTubeUtils.isValid(text)
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    if (YouTubeUtils.isValid(it)) onChange(SoundSource.YouTube(it.trim()))
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("YouTube-link") },
                placeholder = { Text("https://youtu.be/...") },
                singleLine = true,
                isError = text.isNotBlank() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = {
                    Text(
                        when {
                            text.isBlank() -> "Plak een link naar een video of afspeellijst."
                            !valid -> "Dit is geen geldige YouTube-link."
                            value is SoundSource.YouTube && value.url == text.trim() -> "Ingesteld. Vereist internet bij het afgaan."
                            else -> "Geldige link."
                        },
                    )
                },
                trailingIcon = if (valid) {
                    { Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun PreviewButton(playing: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Surface(
            shape = CircleShape,
            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Stop voorbeeld" else "Speel voorbeeld",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    startLabel: String,
    endLabel: String,
) {
    Slider(value = value, onValueChange = onValueChange, valueRange = valueRange, steps = steps)
    Row(Modifier.fillMaxWidth()) {
        Text(startLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(endLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun VolumeEditor(value: Int, onChange: (Int) -> Unit) {
    ExactNumberRow("Eindvolume", value, min = 1, max = 100, unit = "%", onChange = onChange)
    LabeledSlider(
        value = value.toFloat(),
        onValueChange = { v -> v.roundToInt().coerceIn(1, 100).let { if (it != value) onChange(it) } },
        valueRange = 1f..100f,
        steps = 0,
        startLabel = "1%",
        endLabel = "100%",
    )
}

/** Mogelijke fade-in duren in seconden voor de slider (0 s .. 10 min); exact invullen kan tot 60 min. */
val FadeInSteps = listOf(0, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 300, 420, 600)

@Composable
fun FadeInEditor(value: Int, onChange: (Int) -> Unit) {
    ExactDurationRow("Fade-in duur", value, minSeconds = 0, maxSeconds = 3600, onChange = onChange, zeroText = "Direct")
    val index = FadeInSteps.indices.minByOrNull { kotlin.math.abs(FadeInSteps[it] - value) } ?: 0
    LabeledSlider(
        value = index.toFloat(),
        onValueChange = { v -> FadeInSteps[v.roundToInt().coerceIn(0, FadeInSteps.lastIndex)].let { if (it != value) onChange(it) } },
        valueRange = 0f..FadeInSteps.lastIndex.toFloat(),
        steps = FadeInSteps.size - 2,
        startLabel = "Direct",
        endLabel = "10 min",
    )
    Text(
        "Het volume klimt in deze tijd van stil naar het ingestelde volume. Tik op de waarde om een exacte tijd in te vullen.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SnoozeMinutesEditor(value: Int, onChange: (Int) -> Unit) {
    ExactDurationRow(
        "Snooze-duur", value * 60, minSeconds = 60, maxSeconds = 120 * 60,
        onChange = { onChange((it / 60).coerceIn(1, 120)) }, withSeconds = false,
    )
    LabeledSlider(
        value = value.coerceIn(1, 30).toFloat(),
        onValueChange = { v -> v.roundToInt().coerceIn(1, 30).let { if (it != value) onChange(it) } },
        valueRange = 1f..30f,
        steps = 28,
        startLabel = "1 min",
        endLabel = "30 min",
    )
}

/** Slider-posities: 0..10 en daarna 'onbeperkt' (-1). */
private val MaxSnoozeSteps = (0..10).toList() + (-1)

@Composable
fun MaxSnoozesEditor(value: Int, onChange: (Int) -> Unit) {
    ExactNumberRow(
        "Maximaal", if (value < 0) -1 else value, min = 0, max = 99, unit = " keer",
        onChange = onChange, valueText = formatMaxSnoozes(value), specialOption = "Onbeperkt" to -1,
    )
    val index = MaxSnoozeSteps.indexOf(if (value < 0) -1 else value.coerceIn(0, 10)).coerceAtLeast(0)
    LabeledSlider(
        value = index.toFloat(),
        onValueChange = { v -> MaxSnoozeSteps[v.roundToInt().coerceIn(0, MaxSnoozeSteps.lastIndex)].let { if (it != value) onChange(it) } },
        valueRange = 0f..MaxSnoozeSteps.lastIndex.toFloat(),
        steps = MaxSnoozeSteps.size - 2,
        startLabel = "Geen",
        endLabel = "Onbeperkt",
    )
}

@Composable
fun WakeCheckEditor(value: WakeCheckSettings, onChange: (WakeCheckSettings) -> Unit) {
    val windowMin = (value.responseWindowSeconds / 60).coerceAtLeast(1)
    val windowText = if (value.responseWindowSeconds % 60 == 0) "$windowMin ${if (windowMin == 1) "minuut" else "minuten"}" else "${value.responseWindowSeconds} seconden"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Controleer of ik echt wakker ben", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = value.enabled, onCheckedChange = { onChange(value.copy(enabled = it)) })
    }
    Text(
        "Na het uitzetten van de wekker verschijnt na ${value.delayMinutes} min de vraag 'Ben je wakker?'. " +
            "Druk binnen $windowText op 'Wakker!', anders gaat de wekker opnieuw af.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
    )
    AnimatedVisibility(value.enabled) {
        Column {
            ExactDurationRow(
                "Wachttijd", value.delayMinutes * 60, minSeconds = 60, maxSeconds = 180 * 60,
                onChange = { onChange(value.copy(delayMinutes = (it / 60).coerceIn(1, 180))) }, withSeconds = false,
                modifier = Modifier.padding(top = 4.dp),
            )
            LabeledSlider(
                value = value.delayMinutes.coerceIn(1, 30).toFloat(),
                onValueChange = { v -> v.roundToInt().coerceIn(1, 30).let { if (it != value.delayMinutes) onChange(value.copy(delayMinutes = it)) } },
                valueRange = 1f..30f,
                steps = 28,
                startLabel = "1 min",
                endLabel = "30 min",
            )
        }
    }
}

@Composable
fun BackgroundEditor(value: BackgroundSource, onChange: (BackgroundSource) -> Unit) {
    val context = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            takeReadPermission(context, uri)
            onChange(BackgroundSource.CustomImage(uri.toString()))
        }
    }
    val tiles: List<Any> = BuiltinBackgrounds.all + "custom"
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile ->
                    Box(Modifier.weight(1f)) {
                        if (tile is com.tringtring.alarm.data.BuiltinBackground) {
                            val selected = value is BackgroundSource.Builtin && value.id == tile.id
                            BackgroundTile(tile.name, selected, onClick = { onChange(BackgroundSource.Builtin(tile.id)) }) {
                                Image(
                                    painterResource(tile.resId),
                                    contentDescription = tile.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            val selected = value is BackgroundSource.CustomImage
                            BackgroundTile("Eigen afbeelding", selected, onClick = { pickImage.launch(arrayOf("image/*")) }) {
                                if (value is BackgroundSource.CustomImage) {
                                    AsyncImage(
                                        model = Uri.parse(value.uri),
                                        contentDescription = "Eigen afbeelding",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.AddPhotoAlternate,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp).padding(bottom = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BackgroundTile(name: String, selected: Boolean, onClick: () -> Unit, image: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.6f)
            .clip(shape)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick),
    ) {
        image()
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(36.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
        )
        Text(
            name,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        if (selected) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp),
            ) {
                Icon(Icons.Rounded.Check, "Gekozen", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(3.dp))
            }
        }
    }
}

/** Meerkeuzelijst met volgorde: gekozen blokken bovenaan (met pijltjes), daaronder de rest. */
@Composable
fun InfoWidgetsEditor(value: List<InfoWidget>, onChange: (List<InfoWidget>) -> Unit) {
    val unselected = InfoWidget.entries.filter { it !in value }
    Text(
        "Kies wat je ziet als de wekker afgaat. De volgorde bepaalt de volgorde op het scherm.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    value.forEachIndexed { index, w ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = true, onCheckedChange = { onChange(value - w) })
            Text("${index + 1}. ${w.label}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            IconButton(
                onClick = { onChange(value.toMutableList().apply { add(index - 1, removeAt(index)) }) },
                enabled = index > 0,
            ) { Icon(Icons.Rounded.KeyboardArrowUp, "Omhoog") }
            IconButton(
                onClick = { onChange(value.toMutableList().apply { add(index + 1, removeAt(index)) }) },
                enabled = index < value.lastIndex,
            ) { Icon(Icons.Rounded.KeyboardArrowDown, "Omlaag") }
        }
    }
    if (value.isNotEmpty() && unselected.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
    unselected.forEach { w ->
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onChange(value + w) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = false, onCheckedChange = { onChange(value + w) })
            Text(w.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LightsEditor(value: LightSettings, haConfig: HomeAssistantConfig, onChange: (LightSettings) -> Unit) {
    if (!haConfig.isConfigured) {
        Text(
            "Koppel eerst Home Assistant (Instellingen, Lampen & Home Assistant) om lampen langzaam aan te laten gaan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    LightSettingsEditor(settings = value, haConfig = haConfig, onChange = onChange, modifier = Modifier.fillMaxWidth())
}
