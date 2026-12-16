package com.tringtring.alarm.discord

import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Een embed (kader) in een Discord-bericht. */
data class DiscordEmbed(
    val title: String? = null,
    val description: String? = null,
    val fields: List<Pair<String, String>> = emptyList(),
    val footer: String? = null,
)

/** Een Discord-bericht, alleen de delen die we nodig hebben. */
data class DiscordMessage(
    val id: String,
    val timestamp: OffsetDateTime,
    val authorName: String,
    val isBot: Boolean,
    val content: String,
    val embeds: List<DiscordEmbed>,
) {
    /** Alle tekst van het bericht (inhoud + embeds), zonder Discord-opmaak. */
    val plainText: String by lazy {
        val parts = buildList {
            add(content)
            for (e in embeds) {
                e.title?.let(::add)
                e.description?.let(::add)
                for ((name, value) in e.fields) { add(name); add(value) }
                e.footer?.let(::add)
            }
        }
        TrainMessageParser.stripMarkdown(parts.filter { it.isNotBlank() }.joinToString("\n"))
    }

    /** Leeg bericht van een bot: meestal omdat 'Message Content Intent' uit staat. */
    val looksRedacted: Boolean get() = content.isBlank() && embeds.isEmpty()
}

/** Wat er in een 'Treinreis Morgen'-bericht staat voor één persoon. */
sealed interface TrainAdvice {
    val date: LocalDate?
    val lesson: String?

    /** Wekker zetten op [time]. */
    data class WakeUp(
        val time: LocalTime,
        override val date: LocalDate?,
        override val lesson: String?,
        val departure: String?,
    ) : TrainAdvice

    /** De les is 'vakantie': geen wekker. */
    data class Holiday(override val date: LocalDate?, override val lesson: String?) : TrainAdvice

    /** Wel een treinbericht, maar zonder (leesbare) tijd voor deze persoon. */
    data class NoTimeFor(val person: String, override val date: LocalDate?, override val lesson: String?) : TrainAdvice
}

object TrainMessageParser {

    private val MONTHS = mapOf(
        "january" to 1, "januari" to 1, "jan" to 1,
        "february" to 2, "februari" to 2, "feb" to 2,
        "march" to 3, "maart" to 3, "mrt" to 3, "mar" to 3,
        "april" to 4, "apr" to 4,
        "may" to 5, "mei" to 5,
        "june" to 6, "juni" to 6, "jun" to 6,
        "july" to 7, "juli" to 7, "jul" to 7,
        "august" to 8, "augustus" to 8, "aug" to 8,
        "september" to 9, "sept" to 9, "sep" to 9,
        "october" to 10, "oktober" to 10, "okt" to 10, "oct" to 10,
        "november" to 11, "nov" to 11,
        "december" to 12, "dec" to 12,
    )

    private val DATE_REGEX = Regex(
        "(?<![\\p{L}\\d])(\\d{1,2})\\s+(" + MONTHS.keys.sortedByDescending { it.length }.joinToString("|") + ")(?![\\p{L}])",
        RegexOption.IGNORE_CASE,
    )
    private val TIMESTAMP_FORMAT =
        java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy 'om' HH:mm", java.util.Locale.forLanguageTag("nl"))
    private val DISCORD_TIMESTAMP = Regex("<t:(\\d+)(?::[a-zA-Z])?>")
    private val CUSTOM_EMOJI = Regex("<a?:([A-Za-z0-9_~]+):\\d+>")
    private val LINK = Regex("\\[([^\\]]+)]\\((?:<)?https?://[^)]*\\)")

    /** Verwijdert Discord-opmaak (**vet**, __onderstreept__, `code`, links, eigen emoji). */
    fun stripMarkdown(text: String): String {
        var s = text
        s = DISCORD_TIMESTAMP.replace(s) { m ->
            runCatching {
                TIMESTAMP_FORMAT.format(java.time.Instant.ofEpochSecond(m.groupValues[1].toLong()).atZone(ZoneId.systemDefault()))
            }.getOrDefault("")
        }
        s = CUSTOM_EMOJI.replace(s) { ":${it.groupValues[1]}:" }
        s = LINK.replace(s) { it.groupValues[1] }
        s = s.replace("**", "").replace("__", "").replace("~~", "").replace("||", "").replace("`", "")
        s = s.replace(Regex("(?m)^\\s*>+\\s?"), "")
        s = s.replace(Regex("(?m)^\\s*#{1,3}\\s+"), "")
        s = s.replace(Regex("(?<![\\p{L}\\d])\\*(?=\\S)|(?<=\\S)\\*(?![\\p{L}\\d])"), "")
        return s
    }

    /** Is dit een bericht met wekkertijden/treinreis? */
    fun isTrainMessage(message: DiscordMessage): Boolean {
        val t = message.plainText.lowercase()
        return "treinreis" in t || "wekker" in t
    }

    /**
     * Strengere herkenning voor losse meldingen: alleen het treinbericht zelf (titel 'Treinreis' of
     * het kopje 'Wekker Tijden'), niet elk chatbericht waarin 'wekker' voorkomt.
     */
    fun isWakeUpList(message: DiscordMessage): Boolean {
        val t = message.plainText.lowercase()
        return "treinreis" in t || Regex("wekker\\s*tijden").containsMatchIn(t)
    }

    /** Is de les 'vakantie'? Dan wordt er geen wekker gezet. */
    fun isHoliday(message: DiscordMessage): Boolean = "vakantie" in message.plainText.lowercase()

    /** De wekkertijd van [person] (bijv. "👤 Stijn: 09:00"), of null. */
    fun timeFor(message: DiscordMessage, person: String): LocalTime? {
        val name = Regex.escape(person.trim())
        if (name.isEmpty()) return null
        val regex = Regex(
            "(?<![\\p{L}\\d])$name(?![\\p{L}\\d])[^\\d\\n]{0,8}?(\\d{1,2})\\s*[:.hu]\\s*(\\d{2})(?!\\d)",
            RegexOption.IGNORE_CASE,
        )
        for (m in regex.findAll(message.plainText)) {
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h in 0..23 && min in 0..59) return LocalTime.of(h, min)
        }
        return null
    }

    /**
     * De datum van de les ("Wednesday 16 December", "woensdag 17 december"), met het jaar zo
     * gekozen dat de datum het dichtst bij de dag na [postedOn] ligt.
     */
    fun lessonDate(message: DiscordMessage, postedOn: LocalDate): LocalDate? {
        val m = DATE_REGEX.find(message.plainText) ?: return null
        val day = m.groupValues[1].toInt()
        val month = MONTHS[m.groupValues[2].lowercase()] ?: return null
        val expected = postedOn.plusDays(1)
        return (expected.year - 1..expected.year + 1)
            .mapNotNull { y -> runCatching { LocalDate.of(y, month, day) }.getOrNull() }
            .minByOrNull { abs(ChronoUnit.DAYS.between(expected, it)) }
    }

    /** Eerste regel van het bericht na de titel, bijv. "L.28738_WC_2.2: Technisch Beheer ...". */
    fun lesson(message: DiscordMessage): String? {
        val embed = message.embeds.firstOrNull { !it.description.isNullOrBlank() }
        val source = embed?.description ?: message.content
        return stripMarkdown(source).lines().map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.contains("treinreis", ignoreCase = true) }
            ?.take(120)
    }

    /** Vertrektijd en -station, bijv. "10:47 van Apeldoorn". */
    fun departure(message: DiscordMessage): String? =
        message.plainText.lines()
            .firstOrNull { it.contains("vertrek", ignoreCase = true) && it.contains(':') }
            ?.substringAfter(':')?.trim()?.takeIf { it.isNotEmpty() }

    fun parse(message: DiscordMessage, person: String, zone: ZoneId = ZoneId.systemDefault()): TrainAdvice {
        val postedOn = message.timestamp.atZoneSameInstant(zone).toLocalDate()
        val date = lessonDate(message, postedOn)
        val lesson = lesson(message)
        if (isHoliday(message)) return TrainAdvice.Holiday(date, lesson)
        val time = timeFor(message, person) ?: return TrainAdvice.NoTimeFor(person, date, lesson)
        return TrainAdvice.WakeUp(time, date, lesson, departure(message))
    }
}
