package com.tringtring.alarm.discord

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Leest de meldingen van de Discord-app. Alleen meldingen van Discord worden bekeken; komt het
 * 'Treinreis Morgen'-bericht binnen, dan zet [DiscordAlarmSync] meteen de wekker.
 */
class DiscordNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in DISCORD_PACKAGES) return
        try {
            val text = extractText(sbn.notification)
            if (text.isNotBlank()) DiscordAlarmSync.onDiscordNotification(applicationContext, sbn.postTime, text)
        } catch (e: Exception) {
            Log.w(TAG, "Discord-melding lezen mislukt", e)
        }
    }

    override fun onListenerConnected() {
        Log.i(TAG, "Meldingen-lezer verbonden")
        // Gemist terwijl we niet verbonden waren? Kijk naar wat er nu in de meldingenbalk staat.
        runCatching {
            activeNotifications?.filter { it.packageName in DISCORD_PACKAGES }?.forEach { onNotificationPosted(it) }
        }
    }

    override fun onListenerDisconnected() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { requestRebind(ComponentName(this, DiscordNotificationListener::class.java)) }
        }
    }

    companion object {
        private const val TAG = "DiscordListener"
        val DISCORD_PACKAGES = setOf("com.discord", "com.discord.canary", "com.discord.ptb")

        /** Alle tekst uit een melding: titel, (lange) tekst, regels en chatberichten. */
        fun extractText(n: Notification): String {
            val e: Bundle = n.extras ?: return ""
            val parts = LinkedHashSet<String>()
            fun add(v: CharSequence?) {
                val s = v?.toString()?.trim()
                if (!s.isNullOrEmpty()) parts.add(s)
            }
            add(e.getCharSequence(Notification.EXTRA_TITLE))
            add(e.getCharSequence(Notification.EXTRA_TITLE_BIG))
            add(e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))
            add(e.getCharSequence(Notification.EXTRA_BIG_TEXT))
            add(e.getCharSequence(Notification.EXTRA_TEXT))
            e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }
            add(e.getCharSequence(Notification.EXTRA_SUB_TEXT))
            add(e.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
            runCatching {
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.let { style ->
                    (style.historicMessages + style.messages).forEach { m -> add(m.text) }
                }
            }
            // Dubbelingen weglaten: een korte tekst die al in een langere zit.
            val list = parts.toList()
            return list.filter { p -> list.none { other -> other !== p && other.length > p.length && other.contains(p) } }
                .joinToString("\n")
        }
    }
}
