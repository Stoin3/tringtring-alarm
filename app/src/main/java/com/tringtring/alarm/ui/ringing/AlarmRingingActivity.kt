package com.tringtring.alarm.ui.ringing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.tringtring.alarm.alarm.AlarmController
import com.tringtring.alarm.alarm.AlarmExtras
import com.tringtring.alarm.alarm.RingingSession
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.SoundSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

/**
 * Het wekkerscherm. Normaal volgt het [AlarmController.session] en sluit het zodra die null wordt;
 * de terugknop zet de wekker niet uit. In voorbeeldmodus (vanuit de editor) toont het dezelfde UI
 * zonder service: knoppen en terug sluiten het scherm, en alleen YouTube-geluid wordt afgespeeld.
 */
class AlarmRingingActivity : ComponentActivity() {

    private var preview by mutableStateOf(false)
    private var previewSession by mutableStateOf<RingingSession?>(null)
    private var observerJob: Job? = null
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAlarmWindow()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Een afgaande wekker gaat alleen uit via de knoppen; het voorbeeld mag gewoon dicht.
                if (preview) finish()
            }
        })

        handleIntent(intent)

        setContent {
            RingingTheme {
                val live by AlarmController.session.collectAsState()
                var lastLive by remember { mutableStateOf<RingingSession?>(null) }
                LaunchedEffect(live) { if (live != null) lastLive = live }

                val isPreview = preview
                val session = if (isPreview) previewSession else (live ?: lastLive)
                if (session != null) {
                    key(session.alarm.id, session.startedAtMillis, isPreview) {
                        RingingScreen(
                            session = session,
                            preview = isPreview,
                            active = isPreview || live != null,
                            playYouTube = session.profile.sound is SoundSource.YouTube,
                            onSnooze = {
                                if (isPreview) finish() else AlarmController.snooze(this@AlarmRingingActivity)
                            },
                            onDismiss = {
                                if (isPreview) finish() else AlarmController.dismiss(this@AlarmRingingActivity)
                            },
                            onYouTubePlaying = {
                                if (!isPreview) AlarmController.reportYouTubePlaying()
                            },
                            onYouTubeFailed = {
                                if (!isPreview) AlarmController.requestFallbackSound(this@AlarmRingingActivity)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        started = true
        reportVisibility()
    }

    override fun onStop() {
        started = false
        reportVisibility()
        super.onStop()
    }

    /**
     * Laat de engine weten of het echte wekkerscherm zichtbaar is, zodat de heads-up-notificatie
     * niet over het scherm heen blijft hangen. Een voorbeeld telt niet mee.
     */
    private fun reportVisibility() {
        AlarmController.setRingingScreenVisible(this, started && !preview)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun handleIntent(intent: Intent) {
        val wantsPreview = intent.getBooleanExtra(AlarmExtras.PREVIEW, false)
        val alarmId = intent.getStringExtra(AlarmExtras.ALARM_ID)
        if (wantsPreview) {
            // Een echte wekker heeft altijd voorrang op een voorbeeld.
            if (!preview && observerJob?.isActive == true && AlarmController.session.value != null) return
            previewSession = buildPreviewSession(alarmId)
            preview = true
        } else {
            preview = false
            previewSession = null
            observeSession()
        }
        reportVisibility()
    }

    /** Sluit het scherm zodra de wekker gesnoozed of uitgezet is (sessie wordt null). */
    private fun observeSession() {
        if (observerJob?.isActive == true) return
        observerJob = lifecycleScope.launch {
            if (AlarmController.session.value == null) {
                // De service kan de sessie net na het openen van het scherm zetten.
                val started = withTimeoutOrNull(5_000) { AlarmController.session.first { it != null } }
                if (started == null) {
                    if (!preview) finish()
                    return@launch
                }
            }
            AlarmController.session.first { it == null }
            if (!preview) finish()
        }
    }

    private fun buildPreviewSession(alarmId: String?): RingingSession {
        val container = appContainer
        val settings = container.settings.current
        val alarm = alarmId?.let { container.alarms.get(it) }
        val profile = alarm?.profile(settings) ?: settings.defaults
        val now = LocalTime.now()
        return RingingSession(
            alarm = alarm ?: Alarm(id = "voorbeeld", hour = now.hour, minute = now.minute),
            profile = profile,
            snoozeCount = 0,
            startedAtMillis = System.currentTimeMillis(),
            isWakeCheckRetry = false,
        )
    }

    companion object {
        /** Intent voor een afgaande wekker (gebruikt door full-screen notificatie). */
        fun intent(context: Context, alarmId: String): Intent =
            Intent(context, AlarmRingingActivity::class.java)
                .putExtra(AlarmExtras.ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        /** Voorbeeld van het wekkerscherm vanuit de editor (geen geluid via de service, sluiten = terug). */
        fun previewIntent(context: Context, alarmId: String?): Intent =
            Intent(context, AlarmRingingActivity::class.java)
                .putExtra(AlarmExtras.ALARM_ID, alarmId)
                .putExtra(AlarmExtras.PREVIEW, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
