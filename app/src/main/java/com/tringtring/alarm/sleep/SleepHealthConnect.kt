package com.tringtring.alarm.sleep

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tringtring.alarm.appContainer
import java.time.Instant
import java.time.ZoneId

/** Status van Health Connect op dit toestel. */
enum class HealthConnectStatus { NOT_INSTALLED, UPDATE_REQUIRED, PERMISSIONS_NEEDED, ACTIVE }

/** Synchroniseert slaapsessies met Health Connect (waar Samsung Health ze vandaan kan lezen). */
object SleepHealthConnect {
    private const val TAG = "SleepHealthConnect"
    const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

    val PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
    )

    fun clientRecordId(date: String) = "tringtring-$date"

    fun sdkStatus(context: Context): Int = try {
        HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)
    } catch (e: Exception) {
        HealthConnectClient.SDK_UNAVAILABLE
    }

    private fun client(context: Context): HealthConnectClient? =
        if (sdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            try { HealthConnectClient.getOrCreate(context, PROVIDER_PACKAGE) } catch (e: Exception) { null }
        } else null

    suspend fun hasPermissions(context: Context): Boolean {
        val c = client(context) ?: return false
        return try {
            c.permissionController.getGrantedPermissions().containsAll(PERMISSIONS)
        } catch (e: Exception) {
            Log.w(TAG, "Permissies opvragen mislukt", e); false
        }
    }

    suspend fun status(context: Context): HealthConnectStatus = when (sdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE ->
            if (hasPermissions(context)) HealthConnectStatus.ACTIVE else HealthConnectStatus.PERMISSIONS_NEEDED
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
        else -> HealthConnectStatus.NOT_INSTALLED
    }

    /** Play Store-pagina van Health Connect (installeren of bijwerken). */
    fun playStoreIntent(): Intent {
        val uri = Uri.parse("market://details?id=$PROVIDER_PACKAGE&url=healthconnect%3A%2F%2Fonboarding")
        return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun playStoreWebIntent(): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PROVIDER_PACKAGE"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Health Connect-instellingen openen (om toegang te beheren). */
    fun settingsIntent(): Intent {
        val action = if (Build.VERSION.SDK_INT >= 34) "android.health.connect.action.HEALTH_HOME_SETTINGS"
        else HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS
        return Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Resultaat van een synchronisatie. */
    data class SyncResult(val written: Int, val deleted: Int, val error: String?)

    /**
     * Schrijf alle nog niet gesynchroniseerde, complete nachten naar Health Connect. Dankzij de vaste
     * clientRecordId ("tringtring-<datum>") en een oplopende versie overschrijft een nieuwe sync de oude
     * sessie in plaats van een dubbele toe te voegen.
     */
    suspend fun sync(context: Context, force: Boolean = false): SyncResult {
        val c = client(context) ?: return SyncResult(0, 0, "Health Connect is niet beschikbaar")
        if (!hasPermissions(context)) return SyncResult(0, 0, "Geen toestemming voor Health Connect")
        val data = SleepStore.read(context)
        var deleted = 0
        var written = 0
        var error: String? = null

        if (data.pendingHealthDeletes.isNotEmpty()) {
            try {
                c.deleteRecords(SleepSessionRecord::class, emptyList(), data.pendingHealthDeletes)
                deleted = data.pendingHealthDeletes.size
                val done = data.pendingHealthDeletes.toSet()
                SleepStore.update(context) { it.copy(pendingHealthDeletes = it.pendingHealthDeletes.filterNot { id -> id in done }) }
            } catch (e: Exception) {
                Log.w(TAG, "Verwijderen uit Health Connect mislukt", e)
                error = e.message ?: e.javaClass.simpleName
            }
        }

        val toWrite = data.records.filter { it.isComplete && (force || !it.syncedToHealthConnect) }
        if (toWrite.isNotEmpty()) {
            val device = Device(type = Device.TYPE_PHONE, manufacturer = Build.MANUFACTURER, model = Build.MODEL)
            val zone = ZoneId.systemDefault()
            try {
                val records = toWrite.map { r ->
                    val start = Instant.ofEpochMilli(r.sleepStart!!)
                    val end = Instant.ofEpochMilli(r.wake!!)
                    val id = clientRecordId(r.date)
                    val metadata = if (r.source == SleepSource.MANUAL) {
                        Metadata.manualEntry(clientRecordId = id, clientRecordVersion = r.updatedAt)
                    } else {
                        Metadata.autoRecorded(device = device, clientRecordId = id, clientRecordVersion = r.updatedAt)
                    }
                    SleepSessionRecord(
                        startTime = start,
                        startZoneOffset = zone.rules.getOffset(start),
                        endTime = end,
                        endZoneOffset = zone.rules.getOffset(end),
                        metadata = metadata,
                        title = "TringTring",
                        notes = when (r.source) {
                            SleepSource.MANUAL -> "Handmatig ingevoerd"
                            else -> "Laatste telefoongebruik tot echt wakker" +
                                if (r.confirmedAwake) " (bevestigd)" else ""
                        },
                    )
                }
                c.insertRecords(records)
                written = records.size
                val syncedVersions = toWrite.associate { it.date to it.updatedAt }
                SleepStore.update(context) { d ->
                    d.copy(records = d.records.map {
                        if (syncedVersions[it.date] == it.updatedAt) it.copy(syncedToHealthConnect = true) else it
                    })
                }
            } catch (e: Exception) {
                Log.w(TAG, "Schrijven naar Health Connect mislukt", e)
                error = e.message ?: e.javaClass.simpleName
            }
        }
        SleepStore.update(context) {
            it.copy(lastHealthSyncMillis = if (error == null) System.currentTimeMillis() else it.lastHealthSyncMillis, lastHealthSyncError = error)
        }
        return SyncResult(written, deleted, error)
    }
}

/** Periodieke (en eenmalige) achtergrondtaak: nachten herberekenen en eventueel naar Health Connect schrijven. */
class SleepSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            SleepTracker.refresh(applicationContext)
            val settings = applicationContext.appContainer.settings.current.sleep
            if (settings.syncHealthConnect && SleepHealthConnect.hasPermissions(applicationContext)) {
                SleepHealthConnect.sync(applicationContext)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w("SleepSyncWorker", "Slaapsynchronisatie mislukt", e)
            Result.success()
        }
    }
}
