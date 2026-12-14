package com.tringtring.alarm.alarm

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.AlarmProfile
import com.tringtring.alarm.ha.LightFadeController
import com.tringtring.alarm.sleep.SleepTracker
import com.tringtring.alarm.ui.ringing.WakeCheckActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Centrale toestand van de wekker-engine. Het wekkerscherm observeert [session] en sluit zichzelf
 * zodra die null wordt; het wake-up-check-scherm observeert [wakeCheck].
 */
object AlarmController {
    private const val TAG = "AlarmController"
    private const val DEFAULT_RESPONSE_WINDOW_SECONDS = 120
    private const val MIN_WAKE_CHECK_DELAY_MILLIS = 5_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _session = MutableStateFlow<RingingSession?>(null)
    /** De wekker die nu afgaat (null = geen). Het wekkerscherm observeert dit. */
    val session: StateFlow<RingingSession?> = _session

    private val _wakeCheck = MutableStateFlow<WakeCheckSession?>(null)
    /** De openstaande wake-up check (null = geen). */
    val wakeCheck: StateFlow<WakeCheckSession?> = _wakeCheck

    /** true zodra het wekkerscherm voor de huidige sessie YouTube-geluid heeft gemeld. */
    @Volatile
    internal var youTubeConfirmed = false
        private set

    /** true terwijl het wekkerscherm (geen voorbeeld) zichtbaar is: de notificatie is dan stil en laag. */
    @Volatile
    internal var ringingScreenVisible = false
        private set

    /** true terwijl het 'Ben je wakker?'-scherm zichtbaar is. */
    @Volatile
    internal var wakeCheckScreenVisible = false
        private set

    /**
     * Het wekkerscherm meldt of het zichtbaar is. Zichtbaar: de notificatie wordt (met hetzelfde id)
     * vervangen door een stille versie zonder full-screen intent, zodat de heads-up verdwijnt.
     * Niet meer zichtbaar terwijl de wekker nog afgaat: de full-screen versie komt terug (zonder
     * opnieuw te alarmeren). Aanroepen op de main thread.
     */
    fun setRingingScreenVisible(context: Context, visible: Boolean) {
        if (ringingScreenVisible == visible) return
        ringingScreenVisible = visible
        val ctx = context.applicationContext
        if (AlarmService.instance?.refreshRingingNotification() == true) return
        // Noodpad zonder foreground service: de notificatie is los gepost.
        _session.value?.let { Notifications.showRingingFallback(ctx, it) }
    }

    /** Idem voor het 'Ben je wakker?'-scherm. Aanroepen op de main thread. */
    fun setWakeCheckScreenVisible(context: Context, visible: Boolean) {
        if (wakeCheckScreenVisible == visible) return
        wakeCheckScreenVisible = visible
        val check = _wakeCheck.value ?: return
        Notifications.showWakeCheck(context.applicationContext, check.alarmId, check.deadlineMillis, screenVisible = visible)
    }

    /** Snooze de huidige wekker (als dat nog mag). */
    fun snooze(context: Context) {
        val ctx = context.applicationContext
        val s = _session.value ?: return
        if (!s.canSnooze) return
        val at = System.currentTimeMillis() + s.profile.snoozeMinutes.coerceAtLeast(1) * 60_000L
        AlarmScheduler.scheduleSnooze(ctx, s.alarm.id, s.snoozeCount + 1, at)
        _session.compareAndSet(s, null)
        AlarmService.stopRinging(ctx)
        Notifications.showSnoozed(ctx, s.alarm, at)
    }

    /** Zet de huidige wekker uit. Plant de wake-up check in als die aanstaat. */
    fun dismiss(context: Context) {
        val ctx = context.applicationContext
        val s = _session.value ?: return
        _session.compareAndSet(s, null)
        AlarmService.stopRinging(ctx)
        finishDismiss(ctx, s.alarm.id, s.profile)
    }

    /** Het wekkerscherm meldt dat de YouTube-speler daadwerkelijk geluid maakt. */
    fun reportYouTubePlaying() {
        youTubeConfirmed = true
        // Kan vanaf een JavaScript-interface-thread komen.
        mainHandler.post { AlarmService.instance?.onYouTubePlaying() }
    }

    /** Het wekkerscherm meldt dat YouTube niet werkt: speel het ingebouwde reservegeluid af. */
    fun requestFallbackSound(context: Context) {
        mainHandler.post { AlarmService.instance?.playFallbackSound(fromTimeout = false) }
    }

    /** Gebruiker heeft op 'Wakker!' gedrukt. */
    fun wakeCheckConfirmed(context: Context) {
        val ctx = context.applicationContext
        _wakeCheck.value = null
        AlarmScheduler.cancelWakeCheck(ctx)
        Notifications.cancelWakeCheck(ctx)
        runCatching { SleepTracker.onWakeConfirmed(ctx, System.currentTimeMillis()) }
            .onFailure { Log.w(TAG, "SleepTracker.onWakeConfirmed mislukt", it) }
    }

    // --- Intern (service en receivers) ---

    internal fun onRingingStarted(session: RingingSession) {
        youTubeConfirmed = false
        _session.value = session
    }

    internal fun onRingingStopped(session: RingingSession) {
        _session.compareAndSet(session, null)
    }

    /** Niemand reageerde: stop zonder wake-up check. */
    internal fun autoStop(context: Context, session: RingingSession) {
        val ctx = context.applicationContext
        _session.compareAndSet(session, null)
        AlarmService.stopRinging(ctx)
        Notifications.showAutoStopped(ctx, session.alarm)
    }

    /** 'Uit' op de gesnoozed-notificatie: de snooze vervalt en de wekker telt als uitgezet. */
    internal fun dismissSnoozed(context: Context, alarmId: String) {
        val ctx = context.applicationContext
        val hadSnooze = AlarmScheduler.pendingSnoozes(ctx).any { it.alarmId == alarmId }
        AlarmScheduler.cancelSnooze(ctx, alarmId)
        Notifications.cancelSnoozed(ctx, alarmId)
        if (!hadSnooze) return
        val container = ctx.appContainer
        val alarm = container.alarms.get(alarmId) ?: return
        finishDismiss(ctx, alarmId, alarm.profile(container.settings.current))
    }

    private fun finishDismiss(ctx: Context, alarmId: String, profile: AlarmProfile) {
        val now = System.currentTimeMillis()
        AlarmScheduler.cancelSnooze(ctx, alarmId)
        Notifications.cancelSnoozed(ctx, alarmId)
        // Uitgezet voordat de lampvertraging voorbij is: lampen blijven uit.
        runCatching { LightFadeController.cancelIfWaiting(ctx) }
            .onFailure { Log.w(TAG, "LightFadeController.cancelIfWaiting mislukt", it) }
        runCatching { SleepTracker.onAlarmDismissed(ctx, alarmId, now) }
            .onFailure { Log.w(TAG, "SleepTracker.onAlarmDismissed mislukt", it) }
        if (profile.wakeCheck.enabled) {
            val delay = (profile.wakeCheck.delayMinutes * 60_000L).coerceAtLeast(MIN_WAKE_CHECK_DELAY_MILLIS)
            AlarmScheduler.scheduleWakeCheck(ctx, alarmId, now + delay)
        }
    }

    /** WAKE_CHECK_SHOW: toon 'Ben je wakker?' (zonder geluid of trilling) en plan de time-out. */
    internal fun showWakeCheck(context: Context, alarmId: String) {
        val ctx = context.applicationContext
        val container = ctx.appContainer
        val alarm = container.alarms.get(alarmId)
        if (alarm == null) {
            clearWakeCheck(ctx)
            return
        }
        val profile = alarm.profile(container.settings.current)
        val window = profile.wakeCheck.responseWindowSeconds.takeIf { it > 0 } ?: DEFAULT_RESPONSE_WINDOW_SECONDS
        val now = System.currentTimeMillis()
        val deadline = now + window * 1000L

        AlarmScheduler.scheduleWakeCheckTimeout(ctx, alarmId, now, deadline)
        _wakeCheck.value = WakeCheckSession(alarmId, now, deadline)
        Notifications.showWakeCheck(ctx, alarmId, deadline, screenVisible = wakeCheckScreenVisible)
        if (Settings.canDrawOverlays(ctx)) {
            runCatching { ctx.startActivity(WakeCheckActivity.intent(ctx, alarmId)) }
                .onFailure { Log.w(TAG, "Wake-up check direct openen mislukt", it) }
        }
    }

    /** WAKE_CHECK_TIMEOUT: niet bevestigd, dus de wekker gaat opnieuw af. */
    internal fun onWakeCheckTimeout(context: Context, alarmId: String) {
        val ctx = context.applicationContext
        val active = EngineState.activeWakeCheck(ctx)
        if (active == null || active.alarmId != alarmId) return
        clearWakeCheck(ctx)
        if (ctx.appContainer.alarms.get(alarmId) == null) return
        AlarmService.startRinging(ctx, alarmId, snoozeCount = 0, wakeCheckRetry = true, firstRing = false)
    }

    /** Verwijder een wake-up check zonder bevestiging (geen SleepTracker-melding). */
    internal fun clearWakeCheck(context: Context) {
        _wakeCheck.value = null
        AlarmScheduler.cancelWakeCheck(context)
        Notifications.cancelWakeCheck(context)
    }

    /** Herstel de in-memory toestand na een nieuwe processtart. */
    internal fun restore(context: Context) {
        val active = EngineState.activeWakeCheck(context) ?: return
        if (_wakeCheck.value == null) {
            _wakeCheck.value = WakeCheckSession(active.alarmId, active.shownAtMillis, active.deadlineMillis)
        }
    }
}
