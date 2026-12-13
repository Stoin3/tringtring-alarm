package com.tringtring.alarm.alarm

import android.app.Service
import android.content.Intent
import android.os.IBinder

// STUB(Agent A — wekker-engine)
class AlarmService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
