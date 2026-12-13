package com.tringtring.alarm.ui.ringing

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import com.tringtring.alarm.alarm.AlarmExtras

// STUB(Agent B — wekkerscherm). De companion-functies zijn contract: niet wijzigen.
class AlarmRingingActivity : ComponentActivity() {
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
