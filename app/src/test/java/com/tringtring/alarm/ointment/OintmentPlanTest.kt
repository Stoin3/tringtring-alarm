package com.tringtring.alarm.ointment

import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.OintmentSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class OintmentPlanTest {
    private val start = LocalDate.of(2026, 12, 28)
    private val base = OintmentSettings(enabled = true, startDate = start.toString())

    private fun pattern(s: OintmentSettings, from: Long, days: Int) =
        (0 until days).joinToString("") { OintmentPlan.dayFor(s, start.plusDays(from + it))!!.ointment.name.take(1) }

    @Test fun `eerst om de dag, daarna vier keer per week`() {
        assertEquals("TDTDTDTDTDTDTD", pattern(base, 0, 14))
        assertEquals("TDTDTDD", pattern(base, 14, 7))
        assertEquals("TDTDTDD", pattern(base, 21, 7))
        assertEquals("DTDTDTD", pattern(base.copy(startWithDermovate = true), 14, 7))
    }

    @Test fun `elke week precies het ingestelde aantal, zonder dubbele dag bij de overgang`() {
        for (n in 1..4) for (weeks in 0..5) for (first in listOf(true, false)) {
            val s = base.copy(dermovateDaysPerWeek = n, alternateWeeks = weeks, startWithDermovate = first)
            val from = weeks * 7L
            for (w in 0L..3L) assertEquals(n, pattern(s, from + w * 7, 7).count { it == 'D' })
            if (weeks > 0) assertFalse(pattern(s, from - 1, 2) == "DD")
        }
    }

    @Test fun `fasewissel en overlegmoment`() {
        fun day(i: Long) = OintmentPlan.dayFor(base, start.plusDays(i))!!
        assertFalse(day(13).tapering)
        assertTrue(day(14).phaseStart && day(14).tapering)
        assertFalse(day(15).phaseStart)
        assertFalse(day(27).reviewDue)
        assertTrue(day(28).reviewDue)
    }

    @Test fun `uit of nog niet begonnen geeft niets`() {
        assertNull(OintmentPlan.dayFor(base.copy(enabled = false), start))
        assertNull(OintmentPlan.dayFor(base, start.minusDays(1)))
    }

    @Test fun `na middernacht hoort nog bij de avond ervoor`() {
        assertEquals(start, OintmentPlan.today(start.plusDays(1).atTime(0, 30)))
        assertEquals(start.plusDays(1), OintmentPlan.today(start.plusDays(1).atTime(4, 0)))
        assertEquals(start.plusDays(1).atTime(4, 0), OintmentPlan.nextDayStart(start.plusDays(1).atTime(0, 30)))
        assertTrue(OintmentPlan.isEvening(start.atTime(23, 0)))
        assertTrue(OintmentPlan.isEvening(start.atTime(1, 0)))
        assertFalse(OintmentPlan.isEvening(start.atTime(14, 0)))
    }

    @Test fun `volgende reminder ligt altijd in de toekomst`() {
        val at: LocalDateTime = start.atTime(22, 0)
        assertEquals(at, OintmentPlan.nextReminder(base, start.atTime(21, 0)))
        assertEquals(at.plusDays(1), OintmentPlan.nextReminder(base, at))
    }

    @Test fun `alleen aanzetten of wijzigen telt als wekker zetten`() {
        val a = Alarm(id = "a", hour = 7, minute = 0)
        val off = a.copy(enabled = false)
        assertTrue(OintmentReminder.alarmWasSet(emptyList(), listOf(a)))
        assertTrue(OintmentReminder.alarmWasSet(listOf(off), listOf(a)))
        assertTrue(OintmentReminder.alarmWasSet(listOf(a), listOf(a.copy(hour = 8))))
        assertFalse(OintmentReminder.alarmWasSet(listOf(a), listOf(off)))
        assertFalse(OintmentReminder.alarmWasSet(listOf(a), emptyList()))
    }
}
