package com.tringtring.alarm.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.BuildConfig
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.GlobalSettings
import com.tringtring.alarm.data.ReminderKind
import com.tringtring.alarm.ui.components.backgroundSummary
import com.tringtring.alarm.ui.components.formatMaxSnoozes
import com.tringtring.alarm.ui.components.formatSeconds
import com.tringtring.alarm.ui.components.lightsSummary
import com.tringtring.alarm.ui.components.soundSummary
import com.tringtring.alarm.ui.navigation.LocalMessenger
import com.tringtring.alarm.ui.permissions.AppPermission
import com.tringtring.alarm.ui.permissions.rememberPermissionStates
import com.tringtring.alarm.ui.theme.AppThemes
import com.tringtring.alarm.ui.theme.LocalTringPalette
import java.time.LocalDate

/**
 * Instellingen-overzicht: zoekbalk en categorieën. Een categorie of zoekresultaat opent een eigen
 * pagina ([SettingsCategoryScreen]); de zoekopdracht blijft bewaard als je terugkomt.
 *
 * @param onOpenCategory opent een categorie, optioneel met de sleutel van een instelling om naartoe te scrollen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onOpenCategory: (SettingsCategory, String?) -> Unit) {
    val context = LocalContext.current
    val repo = context.appContainer.settings
    val settings by repo.settings.collectAsStateWithLifecycle()
    val messenger = LocalMessenger.current
    val permissions = rememberPermissionStates()
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { SettingsIndex.search(query) }
    val searching = query.isNotBlank()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Instellingen") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        snackbarHost = { SnackbarHost(messenger.hostState) },
    ) { padding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "search") {
                SettingsSearchField(query, onQueryChange = { query = it }, onSearch = { focusManager.clearFocus() })
            }
            when {
                !searching -> {
                    CategoryGroup.entries.forEach { group ->
                        item(key = "group_${group.name}") {
                            CategoryGroupCard(
                                group = group,
                                settings = settings,
                                permissions = permissions,
                                onOpen = { onOpenCategory(it, null) },
                            )
                        }
                    }
                }

                results.isEmpty() -> item(key = "noresults") {
                    NoResults(query.trim(), onSuggestion = { query = it })
                }

                else -> {
                    item(key = "count") {
                        Text(
                            if (results.size == 1) "1 instelling gevonden" else "${results.size} instellingen gevonden",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                        )
                    }
                    items(results, key = { it.key }) { entry ->
                        SearchResultRow(
                            entry,
                            onClick = {
                                focusManager.clearFocus()
                                onOpenCategory(entry.category, entry.key)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Zoek in instellingen") },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            AnimatedVisibility(query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, "Wissen") }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        shape = RoundedCornerShape(50),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

@Composable
private fun CategoryGroupCard(
    group: CategoryGroup,
    settings: GlobalSettings,
    permissions: Map<AppPermission, Boolean>,
    onOpen: (SettingsCategory) -> Unit,
) {
    Column {
        Text(
            group.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp),
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                val categories = SettingsCategory.entries.filter { it.group == group }
                categories.forEachIndexed { i, category ->
                    if (i > 0) {
                        HorizontalDivider(
                            Modifier.padding(start = 76.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                    val summary = categorySummary(category, settings, permissions)
                    CategoryRow(category, summary.text, summary.attention) { onOpen(category) }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(category: SettingsCategory, summary: String, attention: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryGlyph(category)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(category.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (attention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class Summary(val text: String, val attention: Boolean = false)

/** Eén regel met de huidige waarden van een categorie. */
private fun categorySummary(
    category: SettingsCategory,
    s: GlobalSettings,
    permissions: Map<AppPermission, Boolean>,
): Summary {
    val d = s.defaults
    return when (category) {
        SettingsCategory.SOUND -> Summary(
            listOf(
                soundSummary(d.sound),
                "${d.volumePct}%",
                if (d.fadeInSeconds > 0) "fade-in ${formatSeconds(d.fadeInSeconds)}" else "direct vol",
                if (d.vibrate) "trillen" else "niet trillen",
            ).joinToString(" · "),
        )

        SettingsCategory.SNOOZE -> Summary(
            if (d.maxSnoozes == 0) "Geen snooze" else "${d.snoozeMinutes} min · ${formatMaxSnoozes(d.maxSnoozes).lowercase()}",
        )

        SettingsCategory.WAKE_CHECK -> Summary(
            if (d.wakeCheck.enabled) "Aan · ${d.wakeCheck.delayMinutes} min na het uitzetten" else "Uit",
        )

        SettingsCategory.ALARM_SCREEN -> Summary(
            backgroundSummary(d.background) + " · " +
                if (d.infoWidgets.isEmpty()) "geen info" else d.infoWidgets.joinToString(", ") { it.label.lowercase() },
        )

        SettingsCategory.LIGHTS -> Summary(
            if (!s.homeAssistant.isConfigured) {
                "Home Assistant niet gekoppeld"
            } else {
                "Gekoppeld · lampen: " + lightsSummary(d.lights).replaceFirstChar { it.lowercase() }
            },
        )

        SettingsCategory.REMINDERS -> {
            val evening = s.reminders.active(ReminderKind.EVENING).size
            val morning = s.reminders.active(ReminderKind.MORNING).size
            when {
                evening + morning == 0 -> Summary("Uit")
                permissions[AppPermission.NOTIFICATIONS] != true -> Summary("Aan, maar meldingen zijn niet toegestaan", attention = true)
                else -> Summary("Avond: $evening aan · ochtend: $morning aan")
            }
        }

        SettingsCategory.DISCORD -> when {
            !s.discord.enabled -> Summary("Uit")
            permissions[AppPermission.NOTIFICATION_ACCESS] != true && !s.discord.hasBot ->
                Summary("Aan, maar toegang tot meldingen ontbreekt", attention = true)
            else -> Summary("Aan · elke avond de tijd van ${s.discord.personName}")
        }

        SettingsCategory.WEATHER -> {
            val birth = s.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            Summary(
                (s.weatherLocation?.name ?: "Apparaatlocatie") + " · " +
                    (birth?.let { zodiacSign(it) } ?: "geen geboortedatum"),
            )
        }

        SettingsCategory.SLEEP -> Summary(
            (if (s.sleep.trackingEnabled) "Bijhouden aan" else "Bijhouden uit") +
                " · Health Connect " + (if (s.sleep.syncHealthConnect) "aan" else "uit"),
        )

        SettingsCategory.APPEARANCE -> Summary("Thema: ${AppThemes.optionName(s.themeId)}")

        SettingsCategory.PERMISSIONS -> {
            val missingEssential = permissions.count { (p, ok) -> p.essential && !ok }
            val missingOptional = permissions.count { (p, ok) -> !p.essential && !ok }
            when {
                missingEssential == 1 -> Summary("1 belangrijke machtiging ontbreekt", attention = true)
                missingEssential > 1 -> Summary("$missingEssential belangrijke machtigingen ontbreken", attention = true)
                missingOptional == 0 -> Summary("Alles toegestaan")
                else -> Summary("Belangrijke toegestaan · $missingOptional optioneel open")
            }
        }

        SettingsCategory.ABOUT -> Summary("Versie ${BuildConfig.VERSION_NAME} · introductie")
    }
}

@Composable
private fun SearchResultRow(entry: SettingEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryGlyph(entry.category, size = 38.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    entry.category.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = entry.category.tintColor(),
                )
                Text(
                    entry.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val suggestions = listOf("volume", "snooze", "lamp", "thema", "weer", "melding")

@Composable
private fun NoResults(query: String, onSuggestion: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NoResultsArt(Modifier.size(120.dp))
        Spacer(Modifier.size(16.dp))
        Text(
            "Niets gevonden voor \"$query\"",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            "Probeer een ander woord. Je kunt ook zoeken op wat je wilt, zoals 'luider' of 'donker'.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { s ->
                SuggestionChip(onClick = { onSuggestion(s) }, label = { Text(s) })
            }
        }
    }
}

/** Vergrootglas boven een slapende maan: niets gevonden. */
@Composable
private fun NoResultsArt(modifier: Modifier = Modifier) {
    val palette = LocalTringPalette.current
    val ring = MaterialTheme.colorScheme.primary
    val disc = MaterialTheme.colorScheme.surfaceContainerHigh
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val s = size.minDimension
        val c = Offset(s * 0.44f, s * 0.42f)
        val r = s * 0.28f
        drawCircle(disc, s * 0.48f, Offset(s / 2, s / 2))
        // maantje in de lens
        val moonC = Offset(c.x - r * 0.05f, c.y + r * 0.02f)
        drawCircle(palette.sun, r * 0.5f, moonC)
        drawCircle(disc, r * 0.44f, Offset(moonC.x + r * 0.26f, moonC.y - r * 0.2f))
        // lens en handvat
        drawCircle(ring, r, c, style = Stroke(s * 0.06f))
        drawLine(
            ring,
            Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            Offset(c.x + r * 1.45f, c.y + r * 1.45f),
            strokeWidth = s * 0.08f,
            cap = StrokeCap.Round,
        )
        // drie puntjes: 'niets'
        for (i in 0..2) {
            drawCircle(dim.copy(alpha = 0.5f + 0.2f * i), s * 0.022f, Offset(s * (0.74f + i * 0.07f), s * 0.18f - i * s * 0.03f))
        }
    }
}
