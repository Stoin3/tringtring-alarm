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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.tringtring.alarm.alarm.AlarmController
import com.tringtring.alarm.alarm.AlarmExtras
import com.tringtring.alarm.alarm.WakeCheckSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 'Ben je echt wakker?': fel, bewegend scherm met een grote 'Wakker!'-knop en een aftelling tot
 * [WakeCheckSession.deadlineMillis]. Sluit bij 'Wakker!' of zodra de check vervalt; terug doet niets.
 */
class WakeCheckActivity : ComponentActivity() {

    private var observerJob: Job? = null
    private var confirmed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAlarmWindow()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Bewust leeg: je moet echt op 'Wakker!' drukken.
            }
        })

        observe()

        setContent {
            RingingTheme {
                val live by AlarmController.wakeCheck.collectAsState()
                var last by remember { mutableStateOf<WakeCheckSession?>(null) }
                LaunchedEffect(live) { if (live != null) last = live }
                WakeCheckScreen(
                    check = live ?: last,
                    onAwake = {
                        if (!confirmed) {
                            confirmed = true
                            AlarmController.wakeCheckConfirmed(this@WakeCheckActivity)
                        }
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        observe()
    }

    override fun onStart() {
        super.onStart()
        // Het scherm is open: vervang de heads-up door een stille notificatie.
        AlarmController.setWakeCheckScreenVisible(this, true)
    }

    override fun onStop() {
        AlarmController.setWakeCheckScreenVisible(this, false)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun observe() {
        if (observerJob?.isActive == true) return
        observerJob = lifecycleScope.launch {
            if (AlarmController.wakeCheck.value == null) {
                val started = withTimeoutOrNull(5_000) { AlarmController.wakeCheck.first { it != null } }
                if (started == null) {
                    finish()
                    return@launch
                }
            }
            AlarmController.wakeCheck.first { it == null }
            finish()
        }
    }

    companion object {
        fun intent(context: Context, alarmId: String): Intent =
            Intent(context, WakeCheckActivity::class.java)
                .putExtra(AlarmExtras.ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
