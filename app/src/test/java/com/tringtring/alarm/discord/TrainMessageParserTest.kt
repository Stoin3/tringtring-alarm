package com.tringtring.alarm.discord

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TrainMessageParserTest {
    private val zone = ZoneId.of("Europe/Amsterdam")

    /** Zoals de NS-bot het stuurt (embed), zie screenshot. */
    private val apiJson = """
        [{
          "id": "1450000000000000001",
          "content": "",
          "timestamp": "2026-12-15T19:00:00.512000+00:00",
          "author": {"id": "1", "username": "Ns", "bot": true},
          "embeds": [{
            "type": "rich",
            "title": "Treinreis Morgen",
            "color": 65280,
            "description": "**L.28738_WC_2.2: Technisch Beheer & Monitoring., G5.33**\nWednesday 16 December om 11:45\n\n**Reisadvies:**\n🚆 Trein: Intercity\n🕐 Vertrek: 10:47 van Apeldoorn\n🏁 Aankomst: 11:43 in Enschede\n⏱️ Reistijd: 56 minuten\n\n---\n⏰ **Wekker Tijden:**\n👤 **Stijn**: 09:00\n👤 **Floris**: 09:30\n\n📅 [Voeg treinreis toe aan agenda](https://example.com/ics)"
          }]
        }]
    """.trimIndent()

    private fun message(description: String, title: String = "Treinreis Morgen") = DiscordClient.parseMessage(
        Json.parseToJsonElement(apiJson).jsonArray[0].jsonObject,
    ).copy(embeds = listOf(DiscordEmbed(title = title, description = description)))

    @Test
    fun parsesScreenshotMessage() {
        val msg = DiscordClient.parseMessage(Json.parseToJsonElement(apiJson).jsonArray[0].jsonObject)
        assertTrue(msg.isBot)
        assertTrue(TrainMessageParser.isTrainMessage(msg))
        val advice = TrainMessageParser.parse(msg, "Stijn", zone)
        advice as TrainAdvice.WakeUp
        assertEquals(LocalTime.of(9, 0), advice.time)
        assertEquals(LocalDate.of(2026, 12, 16), advice.date)
        assertEquals("L.28738_WC_2.2: Technisch Beheer & Monitoring., G5.33", advice.lesson)
        assertEquals("10:47 van Apeldoorn", advice.departure)
        assertEquals("Technisch Beheer & Monitoring", DiscordAlarmSync.shortLesson(advice.lesson!!))
    }

    @Test
    fun picksTimeOfRightPerson() {
        val msg = DiscordClient.parseMessage(Json.parseToJsonElement(apiJson).jsonArray[0].jsonObject)
        assertEquals(LocalTime.of(9, 30), TrainMessageParser.timeFor(msg, "Floris"))
        assertEquals(LocalTime.of(9, 0), TrainMessageParser.timeFor(msg, "stijn"))
        assertNull(TrainMessageParser.timeFor(msg, "Stij"))
    }

    @Test
    fun holidayGivesNoAlarm() {
        val msg = message("**Vakantie**\nThursday 24 December\n\n⏰ **Wekker Tijden:**\n👤 **Stijn**: 09:00")
        val advice = TrainMessageParser.parse(msg, "Stijn", zone)
        assertTrue(advice is TrainAdvice.Holiday)
        assertEquals(LocalDate.of(2026, 12, 24), advice.date)
    }

    @Test
    fun holidayInLessonCode() {
        val msg = message("**L.12345: Kerstvakantie**\nMonday 28 December")
        assertTrue(TrainMessageParser.parse(msg, "Stijn", zone) is TrainAdvice.Holiday)
    }

    @Test
    fun missingPerson() {
        val msg = message("**L.1: Les**\nWednesday 16 December\n👤 **Floris**: 09:30")
        assertTrue(TrainMessageParser.parse(msg, "Stijn", zone) is TrainAdvice.NoTimeFor)
    }

    @Test
    fun yearRollsOver() {
        val msg = message("**L.1: Les**\nFriday 1 January om 08:30\n👤 **Stijn**: 7.15").copy(
            timestamp = java.time.OffsetDateTime.parse("2026-12-31T19:00:00+00:00"),
        )
        val advice = TrainMessageParser.parse(msg, "Stijn", zone) as TrainAdvice.WakeUp
        assertEquals(LocalDate.of(2027, 1, 1), advice.date)
        assertEquals(LocalTime.of(7, 15), advice.time)
    }

    @Test
    fun dutchDate() {
        val msg = message("**L.1: Les**\ndonderdag 17 december om 09:00\n👤 Stijn: 07:45")
        val advice = TrainMessageParser.parse(msg, "Stijn", zone) as TrainAdvice.WakeUp
        assertEquals(LocalDate.of(2026, 12, 17), advice.date)
        assertEquals(LocalTime.of(7, 45), advice.time)
    }

    /** Zoals de tekst uit een Android-melding van Discord eruit kan zien (zonder opmaak). */
    @Test
    fun parsesNotificationText() {
        val text = "Ns (#treinreis, Server)\nTreinreis Morgen\nL.28738_WC_2.2: Technisch Beheer & Monitoring., G5.33\n" +
            "Wednesday 16 December om 11:45\nReisadvies:\n🚆 Trein: Intercity\n🕐 Vertrek: 10:47 van Apeldoorn\n" +
            "⏰ Wekker Tijden:\n👤 Stijn: 09:00\n👤 Floris: 09:30"
        val msg = DiscordMessage(
            id = "n", timestamp = java.time.OffsetDateTime.parse("2026-12-15T20:00:03+01:00"),
            authorName = "", isBot = true, content = text, embeds = emptyList(),
        )
        assertTrue(TrainMessageParser.isWakeUpList(msg))
        val advice = TrainMessageParser.parse(msg, "Stijn", zone) as TrainAdvice.WakeUp
        assertEquals(LocalTime.of(9, 0), advice.time)
        assertEquals(LocalDate.of(2026, 12, 16), advice.date)
    }

    @Test
    fun ordinaryChatIsNotTrainMessage() {
        val msg = DiscordMessage(
            id = "n", timestamp = java.time.OffsetDateTime.parse("2026-12-15T20:05:00+01:00"),
            authorName = "", isBot = false, content = "Floris\nhoe laat gaat je wekker morgen? Stijn 08:00?", embeds = emptyList(),
        )
        assertTrue(!TrainMessageParser.isWakeUpList(msg))
    }
}
