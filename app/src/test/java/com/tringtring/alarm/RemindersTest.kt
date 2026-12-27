package com.tringtring.alarm

import com.tringtring.alarm.data.AppJson
import com.tringtring.alarm.data.GlobalSettings
import com.tringtring.alarm.data.Reminder
import com.tringtring.alarm.data.ReminderKind.EVENING
import com.tringtring.alarm.data.ReminderKind.MORNING
import com.tringtring.alarm.data.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class RemindersTest {
    @Test
    fun `avond loopt van 18 uur tot 4 uur`() {
        for (t in listOf("18:00", "23:59", "00:00", "03:59")) assertTrue(t, ReminderSettings.isEvening(LocalTime.parse(t)))
        for (t in listOf("04:00", "07:00", "12:00", "17:59")) assertFalse(t, ReminderSettings.isEvening(LocalTime.parse(t)))
    }

    @Test
    fun `toevoegen, uitzetten en verwijderen raakt alleen de eigen soort`() {
        val r = Reminder(id = "a", text = "Tas inpakken")
        var s = ReminderSettings().with(EVENING, r).with(MORNING, Reminder(id = "b", text = "Medicijnen"))
        assertEquals(listOf(r), s.active(EVENING))
        s = s.with(EVENING, r.copy(enabled = false))
        assertEquals(1, s.evening.size)
        assertTrue(s.active(EVENING).isEmpty())
        s = s.without(EVENING, "a")
        assertTrue(s.evening.isEmpty())
        assertEquals(1, s.active(MORNING).size)
    }

    @Test
    fun `instellingen van een oudere versie blijven leesbaar`() {
        val old = AppJson.decodeFromString(GlobalSettings.serializer(), """{"themeId":"bos","onboardingDone":true}""")
        assertEquals("bos", old.themeId)
        assertEquals(ReminderSettings(), old.reminders)
    }
}
