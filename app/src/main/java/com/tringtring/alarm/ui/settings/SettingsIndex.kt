package com.tringtring.alarm.ui.settings

import com.tringtring.alarm.ui.components.ProfileField
import com.tringtring.alarm.ui.permissions.AppPermission
import java.text.Normalizer
import java.util.Locale

/** Sleutels (ankers) van afzonderlijke instellingen, om naartoe te scrollen vanuit de zoekfunctie. */
object SettingKeys {
    fun field(f: ProfileField) = "field_${f.name.lowercase(Locale.ROOT)}"
    fun permission(p: AppPermission) = "perm_${p.name.lowercase(Locale.ROOT)}"

    const val HOME_ASSISTANT = "home_assistant"
    const val MORNING_REMINDERS = "morning_reminders"
    const val EVENING_REMINDERS = "evening_reminders"
    const val DISCORD = "discord_sync"
    const val WEATHER = "weather_location"
    const val BIRTH_DATE = "birth_date"
    const val SLEEP_TRACKING = "sleep_tracking"
    const val SLEEP_MIN_USAGE = "sleep_min_usage"
    const val HEALTH_CONNECT = "health_connect"
    const val THEME = "theme"
    const val VERSION = "version"
    const val INTRO = "intro"

    /** Het profielveld bij een sleutel, of null. */
    fun profileField(key: String?): ProfileField? = ProfileField.entries.firstOrNull { field(it) == key }
}

/** Eén doorzoekbare instelling. */
data class SettingEntry(
    val key: String,
    val title: String,
    val category: SettingsCategory,
    /** Korte uitleg onder de titel in de zoekresultaten. */
    val hint: String,
    /** Synoniemen en verwante woorden (Nederlands, plus gangbare Engelse termen). */
    val keywords: List<String> = emptyList(),
) {
    internal val normTitle = SettingsIndex.normalize(title)
    internal val normCategory = SettingsIndex.normalize(category.title)
    internal val normKeywords = keywords.map(SettingsIndex::normalize)
}

/** Statische index van alle instellingen met eenvoudige, fouttolerante zoekfunctie. */
object SettingsIndex {
    private val marks = "\\p{Mn}+".toRegex()
    private val separators = "[^a-z0-9]+".toRegex()

    /** Kleine letters, zonder accenten (é -> e), en alleen letters/cijfers met enkele spaties. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(marks, "")
            .replace(separators, " ")
            .trim()

    val entries: List<SettingEntry> = buildList {
        // Wekkergeluid
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.SOUND), "Geluid", SettingsCategory.SOUND,
                "Ingebouwd geluid, eigen mp3 of YouTube",
                listOf(
                    "wekkergeluid", "beltoon", "ringtone", "toon", "muziek", "liedje", "nummer", "mp3", "audio",
                    "bestand", "youtube", "video", "melodie", "alarmgeluid", "vogels", "vogelzang", "golven", "fanfare",
                    "marimba", "klokkenspel", "retro", "geluidje", "song",
                ),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.VOLUME), "Volume", SettingsCategory.SOUND,
                "Hoe hard de wekker uiteindelijk klinkt",
                listOf("geluidssterkte", "luider", "harder", "zachter", "stiller", "luid", "hard", "zacht", "volume", "decibel"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.FADE_IN), "Fade-in duur", SettingsCategory.SOUND,
                "Volume langzaam laten oplopen",
                listOf(
                    "fade", "fadein", "langzaam", "geleidelijk", "opbouwen", "aanzwellen", "crescendo", "rustig wakker",
                    "zacht beginnen", "luider worden", "harder worden",
                ),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.VIBRATE), "Trillen", SettingsCategory.SOUND,
                "Telefoon laten trillen als de wekker afgaat",
                listOf("trilling", "vibratie", "vibreren", "tril", "vibrate", "buzz"),
            ),
        )

        // Snooze
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.SNOOZE_MINUTES), "Snooze-duur", SettingsCategory.SNOOZE,
                "Hoe lang de wekker wacht na snoozen",
                listOf("snooze", "sluimer", "sluimeren", "uitstellen", "later", "nog even", "minuten", "wachttijd", "dutje"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.MAX_SNOOZES), "Maximaal aantal snoozes", SettingsCategory.SNOOZE,
                "Hoe vaak je mag snoozen",
                listOf("snooze", "sluimer", "limiet", "hoe vaak", "onbeperkt", "aantal", "keer", "maximum"),
            ),
        )

        // Wake-up check
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.WAKE_CHECK), "Wake-up check", SettingsCategory.WAKE_CHECK,
                "Controleert of je echt wakker bent na het uitzetten",
                listOf(
                    "wakker", "controle", "controleren", "check", "ben je wakker", "verslapen", "opnieuw afgaan",
                    "in slaap vallen", "wakeup", "wake up", "bevestigen",
                ),
            ),
        )

        // Wekkerscherm
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.BACKGROUND), "Achtergrond", SettingsCategory.ALARM_SCREEN,
                "Afbeelding achter het wekkerscherm",
                listOf("wallpaper", "achtergrondafbeelding", "afbeelding", "foto", "plaatje", "galerij", "beeld", "scherm"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.INFO_WIDGETS), "Info op het wekkerscherm", SettingsCategory.ALARM_SCREEN,
                "Tijd, datum, weer, agenda, horoscoop en slaap",
                listOf(
                    "widgets", "blokken", "informatie", "klok", "tijd", "datum", "weer", "weerbericht", "agenda",
                    "afspraken", "kalender", "horoscoop", "slaap", "volgorde",
                ),
            ),
        )

        // Lampen & Home Assistant
        add(
            SettingEntry(
                SettingKeys.HOME_ASSISTANT, "Home Assistant koppelen", SettingsCategory.LIGHTS,
                "Adres en toegangstoken van je Home Assistant",
                listOf(
                    "home assistant", "homeassistant", "hass", "ha", "token", "toegangstoken", "url", "adres", "server",
                    "verbinding", "koppeling", "smart home", "domotica", "slim huis",
                ),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.field(ProfileField.LIGHTS), "Lampen langzaam aan", SettingsCategory.LIGHTS,
                "Standaardlampen, felheid, vertraging en fade-duur",
                listOf(
                    "lamp", "lampen", "licht", "verlichting", "felheid", "helderheid", "brightness", "dimmen", "dimmer",
                    "hue", "wake up light", "lichtwekker", "zonsopgang", "fade", "vertraging",
                ),
            ),
        )

        // Reminders
        val reminderWords = listOf("reminder", "reminders", "herinnering", "herinneren", "bericht", "melding", "onthouden", "vergeten", "notitie")
        add(
            SettingEntry(
                SettingKeys.EVENING_REMINDERS, "Avondreminders", SettingsCategory.REMINDERS,
                "Bericht zodra je 's avonds een wekker aanzet",
                reminderWords + listOf("avond", "naar bed", "slapen gaan"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.MORNING_REMINDERS, "Ochtendreminders", SettingsCategory.REMINDERS,
                "Bericht 5 minuten nadat je wekker is afgegaan",
                reminderWords + listOf("ochtend", "opstaan", "medicijnen"),
            ),
        )

        // Wekker uit Discord
        add(
            SettingEntry(
                SettingKeys.DISCORD, "Wekker automatisch uit Discord", SettingsCategory.DISCORD,
                "Wekkertijd uit het dagelijkse 'Treinreis Morgen'-bericht",
                listOf(
                    "discord", "bot", "token", "kanaal", "channel", "trein", "treinreis", "ns", "automatisch",
                    "school", "les", "rooster", "vakantie", "wekkertijd",
                ),
            ),
        )

        // Weer & horoscoop
        add(
            SettingEntry(
                SettingKeys.WEATHER, "Weerlocatie", SettingsCategory.WEATHER,
                "Apparaatlocatie of een vaste plaats",
                listOf("weer", "weerbericht", "locatie", "plaats", "stad", "woonplaats", "gps", "temperatuur", "regen"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.BIRTH_DATE, "Geboortedatum", SettingsCategory.WEATHER,
                "Voor je dagelijkse horoscoop",
                listOf("horoscoop", "sterrenbeeld", "verjaardag", "jarig", "geboorte", "astrologie", "dierenriem", "zodiac"),
            ),
        )

        // Slaap
        add(
            SettingEntry(
                SettingKeys.SLEEP_TRACKING, "Slaap bijhouden", SettingsCategory.SLEEP,
                "Slaap schatten via je telefoongebruik",
                listOf("slaap", "slapen", "tracking", "meten", "slaapmeting", "schermgebruik", "gebruikstoegang", "nacht"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.SLEEP_MIN_USAGE, "Minimale gebruiksduur", SettingsCategory.SLEEP,
                "Kort op je telefoon kijken telt niet als wakker",
                listOf("drempel", "seconden", "even kijken", "gebruik", "schermtijd", "wakker", "slaap"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.HEALTH_CONNECT, "Synchroniseren met Health Connect", SettingsCategory.SLEEP,
                "Slaap opslaan in Health Connect en Samsung Health",
                listOf("health", "health connect", "samsung", "samsung health", "google fit", "gezondheid", "sync", "synchroniseren", "delen"),
            ),
        )

        // Uiterlijk
        add(
            SettingEntry(
                SettingKeys.THEME, "Thema", SettingsCategory.APPEARANCE,
                "Kleuren van de app",
                listOf(
                    "kleur", "kleuren", "donker", "licht", "dark mode", "donkere modus", "lichte modus", "nachtmodus",
                    "amoled", "oled", "zwart", "uiterlijk", "stijl", "design", "nacht", "zonsopgang", "oceaan", "bos",
                    "lavendel", "systeem", "batterij",
                ),
            ),
        )

        // Machtigingen
        AppPermission.entries.forEach { p ->
            add(
                SettingEntry(
                    SettingKeys.permission(p), p.title, SettingsCategory.PERMISSIONS, p.description,
                    listOf("machtiging", "toestemming", "permissie", "toegang", "rechten") + permissionKeywords(p),
                ),
            )
        }

        // Over
        add(
            SettingEntry(
                SettingKeys.VERSION, "Versie", SettingsCategory.ABOUT,
                "Over TringTring",
                listOf("over", "app", "info", "versienummer", "tringtring", "about"),
            ),
        )
        add(
            SettingEntry(
                SettingKeys.INTRO, "Introductie opnieuw bekijken", SettingsCategory.ABOUT,
                "De rondleiding van de eerste start",
                listOf("introductie", "intro", "uitleg", "rondleiding", "onboarding", "welkom", "tutorial", "help", "hulp"),
            ),
        )
    }

    private fun permissionKeywords(p: AppPermission): List<String> = when (p) {
        AppPermission.NOTIFICATIONS -> listOf("melding", "meldingen", "notificatie", "notificaties", "notification")
        AppPermission.FULL_SCREEN -> listOf("melding", "volledig scherm", "vergrendelscherm", "schermvullend", "fullscreen", "lockscreen")
        AppPermission.EXACT_ALARMS -> listOf("exact", "op tijd", "precies", "wekker", "alarm", "te laat")
        AppPermission.BATTERY -> listOf(
            "batterij", "accu", "energie", "stroom", "optimalisatie", "batterijbesparing", "slaapstand",
            "samsung", "apparaatonderhoud", "app slaapt", "battery",
        )
        AppPermission.OVERLAY -> listOf("overlay", "over andere apps", "bovenop", "schermvullend", "weergeven")
        AppPermission.USAGE_ACCESS -> listOf("gebruikstoegang", "slaap", "slaapmeting", "gebruik", "usage")
        AppPermission.CALENDAR -> listOf("agenda", "kalender", "afspraken", "calendar")
        AppPermission.LOCATION -> listOf("locatie", "gps", "plaats", "weer", "location")
        AppPermission.NOTIFICATION_ACCESS -> listOf("meldingen lezen", "toegang tot meldingen", "discord", "notification listener", "trein")
    }

    /**
     * Zoek in de index. Elk woord uit de zoekopdracht moet ergens voorkomen (titel, categorie of
     * trefwoorden); resultaten met een treffer in de titel komen bovenaan.
     */
    fun search(query: String): List<SettingEntry> {
        val tokens = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return entries.mapIndexedNotNull { index, entry ->
            var total = 0
            for (t in tokens) {
                val s = score(entry, t) ?: return@mapIndexedNotNull null
                total += s
            }
            // Bij gelijke score wint de instelling waarvan ook de categorie past ("horoscoop" -> Geboortedatum).
            val categoryMisses = tokens.count { t -> entry.normCategory.split(' ').none { it.startsWith(t) } }
            Ranked(entry, total, categoryMisses, index)
        }
            .sortedWith(compareBy({ it.score }, { it.categoryMisses }, { it.index }))
            .map { it.entry }
    }

    private class Ranked(val entry: SettingEntry, val score: Int, val categoryMisses: Int, val index: Int)

    /** Lagere score = betere treffer; null = geen treffer. */
    private fun score(entry: SettingEntry, token: String): Int? {
        val title = entry.normTitle
        return when {
            title.startsWith(token) -> 0
            title.split(' ').any { it.startsWith(token) } -> 1
            title.contains(token) -> 2
            entry.normKeywords.any { kw -> kw == token || kw.split(' ').any { it.startsWith(token) } } -> 3
            entry.normCategory.split(' ').any { it.startsWith(token) } -> 4
            entry.normKeywords.any { it.contains(token) } -> 5
            entry.normCategory.contains(token) -> 6
            else -> null
        }
    }
}
