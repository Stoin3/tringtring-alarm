package com.tringtring.alarm.ui.permissions

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tringtring.alarm.ui.components.IconBadge
import com.tringtring.alarm.ui.components.Pill

/** Alle machtigingen/systeeminstellingen die TringTring gebruikt. */
enum class AppPermission(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val essential: Boolean,
) {
    NOTIFICATIONS(
        "Meldingen",
        "Nodig om de wekker te laten afgaan en te tonen dat een wekker gaat.",
        Icons.Rounded.Notifications,
        true,
    ),
    FULL_SCREEN(
        "Volledig scherm meldingen",
        "Laat het wekkerscherm verschijnen, ook als je telefoon vergrendeld is.",
        Icons.Rounded.Fullscreen,
        true,
    ),
    EXACT_ALARMS(
        "Exacte wekkers",
        "Zorgt dat de wekker precies op tijd afgaat.",
        Icons.Rounded.Alarm,
        true,
    ),
    BATTERY(
        "Batterijoptimalisatie uitzetten",
        "Voorkomt dat Android TringTring in slaap sust en een wekker mist.",
        Icons.Rounded.BatteryChargingFull,
        true,
    ),
    OVERLAY(
        "Weergeven over andere apps",
        "Maakt de wekker en de wake-up check echt schermvullend, ook als je op dat moment je telefoon gebruikt.",
        Icons.Rounded.Layers,
        false,
    ),
    USAGE_ACCESS(
        "Gebruikstoegang",
        "Voor de slaapmeting: herkent wanneer je je telefoon voor het laatst echt gebruikte.",
        Icons.Rounded.Bedtime,
        false,
    ),
    CALENDAR(
        "Agenda",
        "Toont je eerste afspraken van de dag op het wekkerscherm.",
        Icons.Rounded.CalendarMonth,
        false,
    ),
    LOCATION(
        "Locatie (globaal)",
        "Voor het weerbericht op het wekkerscherm als je geen vaste plaats kiest.",
        Icons.Rounded.LocationOn,
        false,
    ),
    NOTIFICATION_ACCESS(
        "Toegang tot meldingen",
        "Voor 'Wekker uit Discord': leest de Discord-melding met de wekkertijden van 20:00. Alleen meldingen van Discord worden bekeken.",
        Icons.Rounded.Forum,
        false,
    );

    /** Android-runtimepermissie, als het om een gewone toestemmingsdialoog gaat. */
    val runtimePermission: String?
        get() = when (this) {
            NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
            CALENDAR -> Manifest.permission.READ_CALENDAR
            LOCATION -> Manifest.permission.ACCESS_COARSE_LOCATION
            else -> null
        }
}

object PermissionStatus {
    fun isGranted(context: Context, p: AppPermission): Boolean = when (p) {
        AppPermission.NOTIFICATIONS ->
            if (Build.VERSION.SDK_INT >= 33) {
                granted(context, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            }

        AppPermission.FULL_SCREEN ->
            if (Build.VERSION.SDK_INT >= 34) {
                context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            } else {
                true
            }

        AppPermission.EXACT_ALARMS ->
            if (Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            } else {
                true
            }

        AppPermission.BATTERY ->
            context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

        AppPermission.OVERLAY -> Settings.canDrawOverlays(context)
        AppPermission.USAGE_ACCESS -> hasUsageAccess(context)
        AppPermission.CALENDAR -> granted(context, Manifest.permission.READ_CALENDAR)
        AppPermission.LOCATION -> granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        AppPermission.NOTIFICATION_ACCESS ->
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    fun all(context: Context): Map<AppPermission, Boolean> = AppPermission.entries.associateWith { isGranted(context, it) }

    private fun granted(context: Context, perm: String) =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            granted(context, Manifest.permission.PACKAGE_USAGE_STATS)
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    /** Intent naar het juiste systeemscherm voor een speciale toegang. */
    fun settingsIntent(context: Context, p: AppPermission): Intent {
        val pkgUri = Uri.parse("package:${context.packageName}")
        return when (p) {
            AppPermission.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

            AppPermission.FULL_SCREEN ->
                if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri) else appDetails(context)

            AppPermission.EXACT_ALARMS ->
                if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri) else appDetails(context)

            AppPermission.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
            AppPermission.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            AppPermission.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri)
            AppPermission.CALENDAR, AppPermission.LOCATION -> appDetails(context)
            AppPermission.NOTIFICATION_ACCESS ->
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        android.content.ComponentName(context, com.tringtring.alarm.discord.DiscordNotificationListener::class.java)
                            .flattenToString(),
                    )
                } else {
                    Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                }
        }
    }

    fun appDetails(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** Opent het systeemscherm, met terugvallers als een fabrikant het specifieke scherm niet heeft. */
    fun openSettings(context: Context, p: AppPermission) {
        val fallbacks = buildList {
            add(settingsIntent(context, p))
            when (p) {
                AppPermission.USAGE_ACCESS -> add(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                AppPermission.BATTERY -> add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                AppPermission.OVERLAY -> add(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                AppPermission.NOTIFICATION_ACCESS -> add(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                else -> {}
            }
            add(appDetails(context))
        }
        for (intent in fallbacks) {
            try {
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // volgende proberen
            }
        }
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Statussen die automatisch ververst worden als het scherm (opnieuw) zichtbaar wordt. */
@Composable
fun rememberPermissionStates(): Map<AppPermission, Boolean> {
    val context = LocalContext.current
    var states by remember { mutableStateOf(PermissionStatus.all(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { states = PermissionStatus.all(context) }
    return states
}

/**
 * Lijst van alle machtigingen met status en een knop om ze te regelen.
 * Ververst bij terugkeer naar de app (ON_RESUME).
 */
@Composable
fun PermissionsList(
    modifier: Modifier = Modifier,
    rowModifier: @Composable (AppPermission) -> Modifier = { Modifier },
) {
    val context = LocalContext.current
    var states by remember { mutableStateOf(PermissionStatus.all(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { states = PermissionStatus.all(context) }
    var pending by remember { mutableStateOf<AppPermission?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val p = pending
        pending = null
        states = PermissionStatus.all(context)
        if (!ok && p != null) {
            val activity = context.findActivity()
            val perm = p.runtimePermission
            // Definitief geweigerd: dan kan het alleen nog via de systeeminstellingen.
            if (activity != null && perm != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)) {
                PermissionStatus.openSettings(context, p)
            }
        }
    }

    fun request(p: AppPermission) {
        val perm = p.runtimePermission
        if (perm != null) {
            pending = p
            launcher.launch(perm)
        } else {
            PermissionStatus.openSettings(context, p)
        }
    }

    Column(modifier) {
        AppPermission.entries.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            PermissionRow(p, states[p] == true, rowModifier(p)) { request(p) }
        }
    }
}

@Composable
private fun PermissionRow(p: AppPermission, granted: Boolean, modifier: Modifier, onRequest: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        IconBadge(
            p.icon,
            tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(p.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                if (!granted) {
                    Pill(
                        if (p.essential) "Belangrijk" else "Optioneel",
                        container = if (p.essential) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        content = if (p.essential) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(p.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (granted) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(end = 6.dp))
                    Text("Toegestaan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                } else {
                    FilledTonalButton(onClick = onRequest) { Text("Toestaan") }
                }
            }
        }
    }
}
