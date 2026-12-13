package com.tringtring.alarm

import android.app.Application
import android.content.Context
import com.tringtring.alarm.alarm.AlarmScheduler
import com.tringtring.alarm.alarm.Notifications
import com.tringtring.alarm.data.AlarmRepository
import com.tringtring.alarm.data.SettingsRepository
import com.tringtring.alarm.sleep.SleepTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class AppContainer(val context: Context) {
    val alarms = AlarmRepository(context)
    val settings = SettingsRepository(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

class TringApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        // Houd AlarmManager altijd gelijk met de opgeslagen wekkers.
        AlarmScheduler.syncAll(this, container.alarms.alarms.value)
        container.scope.launch {
            container.alarms.alarms.drop(1).collect { AlarmScheduler.syncAll(this@TringApp, it) }
        }
        SleepTracker.init(this)
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as TringApp).container
