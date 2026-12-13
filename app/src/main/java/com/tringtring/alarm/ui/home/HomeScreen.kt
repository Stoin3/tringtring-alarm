package com.tringtring.alarm.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tringtring.alarm.R
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmTime
import com.tringtring.alarm.ui.art.EmptyAlarmsArt
import com.tringtring.alarm.ui.components.Pill
import com.tringtring.alarm.ui.components.relativeDayText
import com.tringtring.alarm.ui.components.rememberNow
import com.tringtring.alarm.ui.navigation.LocalMessenger
import com.tringtring.alarm.ui.permissions.rememberPermissionStates
import com.tringtring.alarm.ui.theme.TimeStyles
import com.tringtring.alarm.ui.theme.TringColors
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenAlarm: (String) -> Unit,
    onNewAlarm: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val repo = context.appContainer.alarms
    val alarms by repo.alarms.collectAsStateWithLifecycle()
    val messenger = LocalMessenger.current
    val now = rememberNow()
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(alarms, query) { AlarmSearch.filter(alarms, query) }
    val permissions = rememberPermissionStates()
    val missingEssential = permissions.filter { (p, ok) -> p.essential && !ok }.keys
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    fun delete(alarm: Alarm) {
        repo.delete(alarm.id)
        messenger.show("Wekker van ${alarm.timeText} verwijderd", "Ongedaan maken") { repo.save(alarm) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ui_logo), contentDescription = null, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("TringTring", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewAlarm,
                expanded = fabExpanded,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Nieuwe wekker") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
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
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") { NextAlarmHeader(alarms, now) }

            if (missingEssential.isNotEmpty()) {
                item(key = "perm") {
                    PermissionBanner(missingEssential.size, onOpenSettings)
                }
            }

            if (alarms.isEmpty()) {
                item(key = "empty") { EmptyState(onNewAlarm) }
            } else {
                item(key = "search") {
                    SearchField(query, { query = it })
                }
                if (filtered.isEmpty()) {
                    item(key = "noresults") {
                        Text(
                            "Geen wekkers gevonden voor \"${query.trim()}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        )
                    }
                }
                items(filtered, key = { it.id }) { alarm ->
                    SwipeableAlarmCard(
                        alarm = alarm,
                        now = now,
                        onClick = { onOpenAlarm(alarm.id) },
                        onToggle = { on ->
                            repo.setEnabled(alarm.id, on)
                            if (on) {
                                val next = AlarmTime.nextTrigger(alarm)
                                messenger.show("Wekker gaat af ${AlarmTime.untilText(next)}")
                            }
                        },
                        onDelete = { delete(alarm) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextAlarmHeader(alarms: List<Alarm>, now: ZonedDateTime) {
    val next = alarms.filter { it.enabled }
        .map { it to AlarmTime.nextTrigger(it, now) }
        .minByOrNull { it.second }
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(TringColors.Indigo, TringColors.Violet, Color(0xFF8C4A6E))),
                shape,
            ),
    ) {
        // decoratieve zonsopgang rechtsonder
        Canvas(Modifier.matchParentSize()) {
            val r = size.height * 0.55f
            val c = Offset(size.width - r * 0.55f, size.height + r * 0.15f)
            drawCircle(TringColors.Sun.copy(alpha = 0.10f), r * 1.5f, c)
            drawCircle(TringColors.Sun.copy(alpha = 0.16f), r * 1.15f, c)
            drawCircle(Brush.verticalGradient(listOf(TringColors.Sun, TringColors.Orange), startY = c.y - r, endY = c.y), r * 0.8f, c)
            for (i in 0..5) {
                val a = Math.toRadians((-170 + i * 28).toDouble())
                drawLine(
                    TringColors.Sun.copy(alpha = 0.35f),
                    Offset(c.x + r * 0.95f * kotlin.math.cos(a).toFloat(), c.y + r * 0.95f * kotlin.math.sin(a).toFloat()),
                    Offset(c.x + r * 1.08f * kotlin.math.cos(a).toFloat(), c.y + r * 1.08f * kotlin.math.sin(a).toFloat()),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round,
                )
            }
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
            Text(
                if (next != null) "Volgende wekker" else "Geen wekker gepland",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.75f),
            )
            if (next != null) {
                val (alarm, at) = next
                Text(alarm.timeText, style = TimeStyles.hero, color = Color.White)
                Text(
                    "${relativeDayText(at, now).replaceFirstChar { it.uppercase() }}, ${AlarmTime.untilText(at, now)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TringColors.Sun,
                )
                if (alarm.label.isNotBlank()) {
                    Text(
                        alarm.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (alarms.isEmpty()) "Maak een wekker aan om goed de dag te beginnen." else "Zet een wekker aan om hier te zien wanneer hij afgaat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(end = 80.dp),
                )
            }
        }
    }
}

@Composable
private fun PermissionBanner(count: Int, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.large,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WarningAmber, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (count == 1) "1 belangrijke machtiging ontbreekt" else "$count belangrijke machtigingen ontbreken",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text("Zonder deze machtigingen kan een wekker te laat of stil afgaan.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onClick) { Text("Regelen") }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Zoek op naam of tijd, bijv. 7:30") },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            AnimatedVisibility(query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, "Wissen") }
            }
        },
        singleLine = true,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableAlarmCard(
    alarm: Alarm,
    now: ZonedDateTime,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleted by remember { mutableStateOf(false) }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled && !deleted) {
                deleted = true
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val active = state.targetValue != SwipeToDismissBoxValue.Settled
            val bg by animateColorAsState(
                if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer,
                label = "swipe-bg",
            )
            val alignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            Box(
                Modifier
                    .fillMaxSize()
                    .background(bg, MaterialTheme.shapes.large)
                    .padding(horizontal = 24.dp),
                contentAlignment = alignment,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Verwijderen",
                        color = if (active) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) {
        AlarmCard(alarm, now, onClick, onToggle)
    }
}

@Composable
private fun AlarmCard(alarm: Alarm, now: ZonedDateTime, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val enabled = alarm.enabled
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).alpha(if (enabled) 1f else 0.5f)) {
                if (alarm.label.isNotBlank()) {
                    Text(
                        alarm.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    alarm.timeText,
                    style = TimeStyles.card,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        AlarmTime.daysText(alarm.days),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (enabled) {
                        Text(
                            AlarmTime.untilText(AlarmTime.nextTrigger(alarm, now), now),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
                val n = alarm.overrides.count
                if (n > 0) {
                    Pill(
                        if (n == 1) "1 eigen instelling" else "$n eigen instellingen",
                        icon = Icons.Rounded.Tune,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun EmptyState(onNewAlarm: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyAlarmsArt(Modifier.size(220.dp))
        Spacer(Modifier.height(20.dp))
        Text("Nog geen wekkers", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Alles is rustig. Zet je eerste wekker en word wakker zoals jij dat wilt.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        TextButton(onClick = onNewAlarm) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(6.dp))
            Text("Wekker toevoegen")
        }
    }
}
