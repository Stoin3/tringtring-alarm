package com.tringtring.alarm.ui.home

import com.tringtring.alarm.data.Alarm

/**
 * Zoeken in wekkers op naam (label, hoofdletterongevoelig) of op tijd.
 *
 * Ondersteunde tijdnotaties (prefix-matching op uur/minuut):
 *  - "7"     -> 07:xx          "1" -> 01:xx en 10:xx..19:xx
 *  - "07"    -> 07:xx          "19" -> 19:xx
 *  - "073"   -> 07:3x          "730" -> 07:30
 *  - "0730"  -> 07:30
 *  - "7:30", "07.30", "7 30", "7h30", "7u30" -> 07:30
 *  - "19:"   -> 19:xx          "7:3" -> 07:30..07:39
 */
object AlarmSearch {
    private val separated = Regex("""^(\d{1,2})\s*[:.hHuU ]\s*(\d{0,2})$""")
    private val digitsOnly = Regex("""^\d{1,4}$""")

    fun filter(alarms: List<Alarm>, query: String): List<Alarm> {
        val q = query.trim()
        if (q.isEmpty()) return alarms
        return alarms.filter { matches(it, q) }
    }

    fun matches(alarm: Alarm, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        if (alarm.label.contains(q, ignoreCase = true)) return true
        return matchesTime(alarm.hour, alarm.minute, q)
    }

    fun matchesTime(hour: Int, minute: Int, query: String): Boolean {
        val q = query.trim()
        separated.matchEntire(q)?.let { m ->
            val h = m.groupValues[1].toInt()
            val minPrefix = m.groupValues[2]
            return h == hour && "%02d".format(minute).startsWith(minPrefix)
        }
        if (!digitsOnly.matches(q)) return false
        val padded = "%02d%02d".format(hour, minute) // 0730
        val unpadded = "%d%02d".format(hour, minute) // 730
        return when (q.length) {
            1, 3 -> unpadded.startsWith(q) || padded.startsWith(q)
            else -> padded.startsWith(q)
        }
    }
}
