package com.tringtring.alarm.info

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.WeatherLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Het weer van vandaag op één plek. */
@Serializable
data class WeatherNow(
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val temperature: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val maxTemp: Double? = null,
    val minTemp: Double? = null,
    /** Maximale neerslagkans vandaag in procent. */
    val precipitationProbability: Int? = null,
    val fetchedAtMillis: Long,
) {
    val kind: WeatherKind get() = WeatherKind.fromCode(weatherCode)
    val description: String get() = WeatherKind.describe(weatherCode)
}

sealed interface WeatherState {
    data object Loading : WeatherState
    /** Geen vaste locatie en geen (toegestane) apparaatlocatie. */
    data object NeedsLocation : WeatherState
    /** [stale] = uit de cache omdat ophalen mislukte (bijv. offline). */
    data class Ready(val weather: WeatherNow, val stale: Boolean) : WeatherState
    data class Failed(val message: String) : WeatherState
}

/** Soort weer, bepaalt het getekende icoon. */
enum class WeatherKind {
    CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, THUNDER;

    companion object {
        /** WMO-weercodes zoals Open-Meteo ze gebruikt. */
        fun fromCode(code: Int): WeatherKind = when (code) {
            0, 1 -> CLEAR
            2 -> PARTLY_CLOUDY
            3 -> CLOUDY
            45, 48 -> FOG
            51, 53, 55, 56, 57 -> DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> THUNDER
            else -> CLOUDY
        }

        fun describe(code: Int): String = when (code) {
            0 -> "Onbewolkt"
            1 -> "Overwegend helder"
            2 -> "Half bewolkt"
            3 -> "Bewolkt"
            45 -> "Mist"
            48 -> "Rijpmist"
            51 -> "Lichte motregen"
            53 -> "Motregen"
            55 -> "Dichte motregen"
            56, 57 -> "IJzel"
            61 -> "Lichte regen"
            63 -> "Regen"
            65 -> "Zware regen"
            66, 67 -> "Onderkoelde regen"
            71 -> "Lichte sneeuw"
            73 -> "Sneeuw"
            75 -> "Zware sneeuw"
            77 -> "Korrelsneeuw"
            80 -> "Lichte buien"
            81 -> "Regenbuien"
            82 -> "Zware buien"
            85, 86 -> "Sneeuwbuien"
            95 -> "Onweer"
            96, 99 -> "Onweer met hagel"
            else -> "Wisselend"
        }
    }
}

/** Open-Meteo (geen API-sleutel nodig): weersverwachting en plaatsen zoeken. */
object WeatherClient {
    private const val CACHE_FILE = "weather_cache.json"
    private const val FRESH_MILLIS = 15 * 60_000L

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Volatile
    private var memoryCache: WeatherNow? = null

    /**
     * Zoek plaatsen op naam (Open-Meteo geocoding). Gebruikt door de instellingen.
     * Geeft een lege lijst bij een lege zoekterm, geen resultaten of een netwerkfout.
     */
    suspend fun searchLocations(query: String): List<WeatherLocation> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        try {
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
                URLEncoder.encode(q, "UTF-8") + "&count=8&language=nl&format=json"
            val resp = json.decodeFromString(GeoResponse.serializer(), httpGet(url))
            resp.results.orEmpty().map { r ->
                val parts = buildList {
                    add(r.name)
                    r.admin1?.takeIf { it.isNotBlank() && it != r.name }?.let { add(it) }
                    r.country?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                WeatherLocation(parts.joinToString(", "), r.latitude, r.longitude)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Weersverwachting voor één locatie (gooit bij netwerk- of parseerfouten). */
    suspend fun forecast(location: WeatherLocation): WeatherNow = withContext(Dispatchers.IO) {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=" + String.format(Locale.US, "%.4f", location.latitude) +
            "&longitude=" + String.format(Locale.US, "%.4f", location.longitude) +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=1"
        val resp = json.decodeFromString(ForecastResponse.serializer(), httpGet(url))
        val current = resp.current ?: error("Geen actuele gegevens")
        WeatherNow(
            locationName = location.name,
            latitude = location.latitude,
            longitude = location.longitude,
            temperature = current.temperature ?: error("Geen temperatuur"),
            weatherCode = current.weatherCode ?: 3,
            isDay = (current.isDay ?: 1) == 1,
            maxTemp = resp.daily?.maxTemps?.firstOrNull(),
            minTemp = resp.daily?.minTemps?.firstOrNull(),
            precipitationProbability = resp.daily?.precipitation?.firstOrNull(),
            fetchedAtMillis = System.currentTimeMillis(),
        )
    }

    /**
     * Het weer voor het wekkerscherm: vaste locatie uit de instellingen, anders de laatst bekende
     * (grove) apparaatlocatie. Valt terug op de laatst opgeslagen gegevens als ophalen mislukt.
     */
    suspend fun load(context: Context, forceRefresh: Boolean = false): WeatherState {
        val app = context.applicationContext
        val location = resolveLocation(app) ?: return WeatherState.NeedsLocation
        val cached = memoryCache ?: readCache(app)?.also { memoryCache = it }
        if (!forceRefresh && cached != null && cached.isNear(location) &&
            System.currentTimeMillis() - cached.fetchedAtMillis < FRESH_MILLIS
        ) {
            return WeatherState.Ready(cached, stale = false)
        }
        return try {
            val fresh = forecast(location)
            memoryCache = fresh
            writeCache(app, fresh)
            WeatherState.Ready(fresh, stale = false)
        } catch (e: Exception) {
            if (cached != null) WeatherState.Ready(cached, stale = true)
            else WeatherState.Failed("Geen weergegevens (geen verbinding?)")
        }
    }

    private fun WeatherNow.isNear(loc: WeatherLocation): Boolean =
        kotlin.math.abs(latitude - loc.latitude) < 0.05 && kotlin.math.abs(longitude - loc.longitude) < 0.05

    // ------------------------------------------------------------------ locatie

    private suspend fun resolveLocation(context: Context): WeatherLocation? {
        context.appContainer.settings.current.weatherLocation?.let { return it }
        val loc = lastKnownLocation(context) ?: return null
        val name = withContext(Dispatchers.IO) { placeName(context, loc) } ?: "Huidige locatie"
        return WeatherLocation(name, loc.latitude, loc.longitude)
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun lastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = try { lm.getProviders(true) } catch (e: Exception) { emptyList<String>() } +
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        return providers.distinct().mapNotNull { p ->
            try {
                @Suppress("MissingPermission")
                lm.getLastKnownLocation(p)
            } catch (e: SecurityException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }.maxByOrNull { it.time }
    }

    @Suppress("DEPRECATION")
    private fun placeName(context: Context, loc: Location): String? = try {
        if (!Geocoder.isPresent()) null
        else Geocoder(context, Locale.forLanguageTag("nl-NL"))
            .getFromLocation(loc.latitude, loc.longitude, 1)
            ?.firstOrNull()
            ?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    } catch (e: Exception) {
        null
    }

    // ------------------------------------------------------------------ cache

    private fun readCache(context: Context): WeatherNow? = try {
        val f = File(context.filesDir, CACHE_FILE)
        if (f.exists()) json.decodeFromString(WeatherNow.serializer(), f.readText()) else null
    } catch (e: Exception) {
        null
    }

    private fun writeCache(context: Context, value: WeatherNow) {
        try {
            File(context.filesDir, CACHE_FILE).writeText(json.encodeToString(WeatherNow.serializer(), value))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ http

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "TringTring/1.0 (Android)")
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    @Serializable
    private data class GeoResponse(val results: List<GeoResult>? = null)

    @Serializable
    private data class GeoResult(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val country: String? = null,
        val admin1: String? = null,
    )

    @Serializable
    private data class ForecastResponse(val current: Current? = null, val daily: Daily? = null)

    @Serializable
    private data class Current(
        @SerialName("temperature_2m") val temperature: Double? = null,
        @SerialName("weather_code") val weatherCode: Int? = null,
        @SerialName("is_day") val isDay: Int? = null,
    )

    @Serializable
    private data class Daily(
        @SerialName("temperature_2m_max") val maxTemps: List<Double?>? = null,
        @SerialName("temperature_2m_min") val minTemps: List<Double?>? = null,
        @SerialName("precipitation_probability_max") val precipitation: List<Int?>? = null,
    )
}
