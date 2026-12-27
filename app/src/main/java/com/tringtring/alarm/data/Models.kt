package com.tringtring.alarm.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

/** Dagen van de week (ISO: maandag = 1). */
@Serializable
enum class Weekday(val iso: Int, val short: String, val long: String) {
    MON(1, "ma", "maandag"),
    TUE(2, "di", "dinsdag"),
    WED(3, "wo", "woensdag"),
    THU(4, "do", "donderdag"),
    FRI(5, "vr", "vrijdag"),
    SAT(6, "za", "zaterdag"),
    SUN(7, "zo", "zondag");

    companion object {
        fun fromIso(iso: Int): Weekday = entries.first { it.iso == iso }
        val WORKDAYS = setOf(MON, TUE, WED, THU, FRI)
        val WEEKEND = setOf(SAT, SUN)
    }
}

/** Waar het wekkergeluid vandaan komt. */
@Serializable
sealed interface SoundSource {
    /** Een van de ingebouwde geluiden, zie [BuiltinSounds]. */
    @Serializable
    @SerialName("builtin")
    data class Builtin(val id: String) : SoundSource

    /** Eigen mp3/audiobestand, gekozen via de documentkiezer (persistable content:// uri). */
    @Serializable
    @SerialName("file")
    data class LocalFile(val uri: String, val displayName: String) : SoundSource

    /** YouTube-link; wordt afgespeeld in het wekkerscherm. */
    @Serializable
    @SerialName("youtube")
    data class YouTube(val url: String, val title: String? = null) : SoundSource
}

/** Achtergrond van het wekkerscherm. */
@Serializable
sealed interface BackgroundSource {
    /** Ingebouwde SVG/vector achtergrond, zie [BuiltinBackgrounds]. */
    @Serializable
    @SerialName("builtin")
    data class Builtin(val id: String) : BackgroundSource

    /** Eigen afbeelding uit de galerij (persistable content:// uri). */
    @Serializable
    @SerialName("image")
    data class CustomImage(val uri: String) : BackgroundSource
}

/** Info-blokken die de gebruiker op het wekkerscherm kan tonen. */
@Serializable
enum class InfoWidget(val label: String) {
    CLOCK("Tijd"),
    DATE("Datum"),
    WEATHER("Weer"),
    AGENDA("Agenda"),
    HOROSCOPE("Horoscoop"),
    SLEEP("Slaap afgelopen nacht"),
}

@Serializable
data class WakeCheckSettings(
    val enabled: Boolean = false,
    /** Minuten na het uitzetten van de wekker waarna de controle verschijnt. */
    val delayMinutes: Int = 5,
    /** Tijd om op 'Wakker!' te drukken voordat de wekker opnieuw afgaat. */
    val responseWindowSeconds: Int = 120,
)

@Serializable
data class LightSettings(
    val enabled: Boolean = false,
    /** Home Assistant entity ids, bijv. "light.slaapkamer". */
    val entityIds: List<String> = emptyList(),
    /** Maximale felheid waar naartoe gefade wordt (1..100). */
    val targetBrightnessPct: Int = 70,
    /** Wachttijd na het afgaan van de wekker voordat de lampen beginnen. */
    val delaySeconds: Int = 0,
    /** Duur van de fade van 1% naar [targetBrightnessPct]. */
    val fadeSeconds: Int = 600,
)

/**
 * Een volledige set wekker-instellingen. De globale instellingen bevatten er één
 * ([GlobalSettings.defaults]); per wekker kan elk veld overschreven worden via [AlarmOverrides].
 */
@Serializable
data class AlarmProfile(
    val sound: SoundSource = SoundSource.Builtin(BuiltinSounds.DEFAULT_ID),
    /** Eindvolume in procent (1..100). */
    val volumePct: Int = 80,
    /** Tijd waarin het volume van stil naar [volumePct] klimt. 0 = direct vol. */
    val fadeInSeconds: Int = 60,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 9,
    /** Hoe vaak gesnoozed mag worden. 0 = geen snooze, -1 = onbeperkt. */
    val maxSnoozes: Int = 3,
    val wakeCheck: WakeCheckSettings = WakeCheckSettings(),
    val background: BackgroundSource = BackgroundSource.Builtin(BuiltinBackgrounds.DEFAULT_ID),
    val infoWidgets: List<InfoWidget> = listOf(InfoWidget.CLOCK, InfoWidget.DATE, InfoWidget.WEATHER, InfoWidget.AGENDA),
    val lights: LightSettings = LightSettings(),
)

/** Per-wekker afwijkingen. `null` = gebruik de globale standaard. */
@Serializable
data class AlarmOverrides(
    val sound: SoundSource? = null,
    val volumePct: Int? = null,
    val fadeInSeconds: Int? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val maxSnoozes: Int? = null,
    val wakeCheck: WakeCheckSettings? = null,
    val background: BackgroundSource? = null,
    val infoWidgets: List<InfoWidget>? = null,
    val lights: LightSettings? = null,
) {
    fun resolve(global: AlarmProfile): AlarmProfile = AlarmProfile(
        sound = sound ?: global.sound,
        volumePct = volumePct ?: global.volumePct,
        fadeInSeconds = fadeInSeconds ?: global.fadeInSeconds,
        vibrate = vibrate ?: global.vibrate,
        snoozeMinutes = snoozeMinutes ?: global.snoozeMinutes,
        maxSnoozes = maxSnoozes ?: global.maxSnoozes,
        wakeCheck = wakeCheck ?: global.wakeCheck,
        background = background ?: global.background,
        infoWidgets = infoWidgets ?: global.infoWidgets,
        lights = lights ?: global.lights,
    )

    val isEmpty: Boolean get() = this == AlarmOverrides()

    /** Aantal velden dat afwijkt van de standaard. */
    val count: Int
        get() = listOf(sound, volumePct, fadeInSeconds, vibrate, snoozeMinutes, maxSnoozes, wakeCheck, background, infoWidgets, lights)
            .count { it != null }
}

@Serializable
data class Alarm(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int,
    val minute: Int,
    val label: String = "",
    /** Herhaaldagen. Leeg = eenmalig (eerstvolgende keer dat de tijd langskomt). */
    val days: Set<Weekday> = emptySet(),
    val enabled: Boolean = true,
    val overrides: AlarmOverrides = AlarmOverrides(),
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * Alleen voor eenmalige wekkers: vaste datum (ISO yyyy-MM-dd) waarop hij afgaat. null = de
     * eerstvolgende keer dat de tijd langskomt.
     */
    val date: String? = null,
    /** Wie de wekker heeft gemaakt: null = de gebruiker, [SOURCE_DISCORD] = automatisch uit Discord. */
    val source: String? = null,
) {
    val isAutomatic: Boolean get() = source == SOURCE_DISCORD

    companion object {
        const val SOURCE_DISCORD = "discord"
    }

    val isRepeating: Boolean get() = days.isNotEmpty()
    val timeText: String get() = "%02d:%02d".format(hour, minute)
    fun profile(global: GlobalSettings): AlarmProfile = overrides.resolve(global.defaults)
}

@Serializable
data class HomeAssistantConfig(
    /** bijv. "http://homeassistant.local:8123" */
    val baseUrl: String = "",
    /** Long-lived access token uit het HA-profiel. */
    val token: String = "",
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank() && token.isNotBlank()
}

/**
 * Wekkertijd automatisch overnemen uit het dagelijkse 'Treinreis Morgen'-bericht in Discord.
 * Standaard leest TringTring de Discord-melding op de telefoon (toegang tot meldingen); een
 * bot-token is optioneel en dient alleen als reserve.
 */
@Serializable
data class DiscordSyncConfig(
    val enabled: Boolean = false,
    /** Naam waarvan de wekkertijd wordt gebruikt, bijv. "Stijn: 09:00". */
    val personName: String = "Stijn",
    /** Optioneel: token van een Discord-bot die het kanaal mag lezen (reserve als de melding niet komt). */
    val botToken: String = "",
    val channelId: String = DEFAULT_CHANNEL_ID,
) {
    val hasBot: Boolean get() = botToken.isNotBlank() && channelId.isNotBlank()

    companion object {
        const val DEFAULT_CHANNEL_ID = "1422249353455734896"
    }
}

@Serializable
data class WeatherLocation(val name: String, val latitude: Double, val longitude: Double)

@Serializable
data class SleepSettings(
    /** Slaap bijhouden via schermgebruik (vereist 'Gebruikstoegang'). */
    val trackingEnabled: Boolean = true,
    /** Slaapsessies naar Health Connect schrijven (Samsung Health leest Health Connect). */
    val syncHealthConnect: Boolean = false,
    /** Schermsessies korter dan dit tellen niet als 'echt' gebruik (even op de klok kijken). */
    val minRealUsageSeconds: Int = 90,
)

@Serializable
data class GlobalSettings(
    val defaults: AlarmProfile = AlarmProfile(),
    val homeAssistant: HomeAssistantConfig = HomeAssistantConfig(),
    val discord: DiscordSyncConfig = DiscordSyncConfig(),
    /** Geboortedatum als ISO yyyy-MM-dd, voor de horoscoop. */
    val birthDate: String? = null,
    /** Vaste locatie voor het weer. null = apparaatlocatie gebruiken. */
    val weatherLocation: WeatherLocation? = null,
    val sleep: SleepSettings = SleepSettings(),
    val reminders: ReminderSettings = ReminderSettings(),
    val onboardingDone: Boolean = false,
    /** Gekozen app-thema (id uit ui/theme/AppThemes). */
    val themeId: String = "nacht",
)
