package com.tringtring.alarm.ui.ringing

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import com.tringtring.alarm.alarm.AlarmExtras

// STUB(Agent B — wekkerscherm). De companion-functie is contract: niet wijzigen.
class WakeCheckActivity : ComponentActivity() {
    companion object {
        fun intent(context: Context, alarmId: String): Intent =
            Intent(context, WakeCheckActivity::class.java)
                .putExtra(AlarmExtras.ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
