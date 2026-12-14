package com.tringtring.alarm.ha

import com.tringtring.alarm.data.HomeAssistantConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Een lamp in Home Assistant. */
data class HaLight(
    val entityId: String,
    val friendlyName: String,
    /** "on", "off" of "unavailable". */
    val state: String,
    val supportedColorModes: List<String>,
) {
    val isAvailable: Boolean get() = state != "unavailable" && state != "unknown"
    /** Lampen met alleen color mode "onoff" kunnen niet dimmen. */
    val isDimmable: Boolean get() = supportedColorModes.isEmpty() || supportedColorModes.any { it != "onoff" }
}

/** Toestand van een lamp zoals Home Assistant die meldt. [brightness] is 0..255 of null. */
data class HaLightState(
    val entityId: String,
    val state: String,
    val brightness: Int?,
    val supportedColorModes: List<String>,
) {
    val isOn: Boolean get() = state == "on"
    val isAvailable: Boolean get() = state != "unavailable" && state != "unknown"
    val isDimmable: Boolean get() = supportedColorModes.isEmpty() || supportedColorModes.any { it != "onoff" }
    val brightnessPct: Int? get() = brightness?.let { Math.round(it * 100f / 255f) }

    /** Korte beschrijving voor de log, bijv. "on 16% (41)" of "off". */
    fun describe(): String = when {
        isOn && brightness != null -> "on ${brightnessPct}% ($brightness)"
        isOn -> "on (felheid onbekend)"
        else -> state
    }
}

/** Resultaat van de verbindingstest. */
data class HaInfo(val message: String, val version: String?, val locationName: String?)

/** Fout met een begrijpelijke Nederlandse uitleg. */
class HaException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Minimale Home Assistant REST-client (HttpURLConnection + kotlinx.serialization).
 * Alle calls draaien op [Dispatchers.IO] en gooien [HaException] bij fouten.
 */
class HomeAssistantClient(baseUrl: String, private val token: String) {
    val baseUrl: String = normalizeBaseUrl(baseUrl)

    constructor(config: HomeAssistantConfig) : this(config.baseUrl, config.token)

    companion object {
        private const val TIMEOUT_MS = 8_000
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** "homeassistant.local:8123/" -> "http://homeassistant.local:8123" */
        fun normalizeBaseUrl(raw: String): String {
            var s = raw.trim()
            if (s.isEmpty()) return s
            if (!s.contains("://")) s = "http://$s"
            s = s.trimEnd('/')
            if (s.endsWith("/api")) s = s.removeSuffix("/api").trimEnd('/')
            return s
        }
    }

    /** Test de verbinding: GET /api/ en daarna /api/config voor versie en locatienaam. */
    suspend fun testConnection(): HaInfo = withContext(Dispatchers.IO) {
        val root = request("GET", "/api/")
        val message = try {
            json.parseToJsonElement(root).jsonObject["message"]?.jsonPrimitive?.contentOrNull
        } catch (e: Exception) {
            null
        } ?: throw HaException("Dit lijkt geen Home Assistant te zijn: onverwacht antwoord van /api/.")
        val config = try {
            json.parseToJsonElement(request("GET", "/api/config")).jsonObject
        } catch (e: Exception) {
            null
        }
        HaInfo(
            message = message,
            version = config?.get("version")?.jsonPrimitive?.contentOrNull,
            locationName = config?.get("location_name")?.jsonPrimitive?.contentOrNull,
        )
    }

    /** Alle light.* entiteiten, gesorteerd op naam. */
    suspend fun lights(): List<HaLight> = withContext(Dispatchers.IO) {
        val body = request("GET", "/api/states")
        val arr = try {
            json.parseToJsonElement(body).jsonArray
        } catch (e: Exception) {
            throw HaException("Kon de lijst met apparaten niet lezen.", e)
        }
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["entity_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!id.startsWith("light.")) return@mapNotNull null
            val attrs = obj["attributes"] as? JsonObject
            val name = (attrs?.get("friendly_name") as? JsonPrimitive)?.contentOrNull ?: id
            val modes = (attrs?.get("supported_color_modes") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
            HaLight(id, name, obj["state"]?.jsonPrimitive?.contentOrNull ?: "unknown", modes)
        }.sortedBy { it.friendlyName.lowercase() }
    }

    /**
     * light.turn_on met felheid in procent. [transitionSeconds] == null (of <= 0): geen `transition` meesturen
     * (veel integraties gaan de mist in met een transitie als de lamp nog uit staat).
     * Geeft de door Home Assistant gemelde gewijzigde toestanden terug (kan leeg zijn).
     */
    suspend fun turnOn(entityIds: List<String>, brightnessPct: Int, transitionSeconds: Double? = null): List<HaLightState> {
        if (entityIds.isEmpty()) return emptyList()
        val body = buildJsonObject {
            putJsonArray("entity_id") { entityIds.forEach { add(JsonPrimitive(it)) } }
            put("brightness_pct", brightnessPct.coerceIn(1, 100))
            if (transitionSeconds != null && transitionSeconds > 0.0) {
                put("transition", (transitionSeconds * 10).toLong() / 10.0)
            }
        }
        val response = withContext(Dispatchers.IO) { request("POST", "/api/services/light/turn_on", body.toString()) }
        return try {
            json.parseToJsonElement(response).jsonArray.mapNotNull { (it as? JsonObject)?.let(::parseState) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Huidige toestand van één lamp: GET /api/states/<entity_id>. */
    suspend fun lightState(entityId: String): HaLightState = withContext(Dispatchers.IO) {
        val body = request("GET", "/api/states/$entityId")
        try {
            parseState(json.parseToJsonElement(body).jsonObject)
        } catch (e: Exception) {
            null
        } ?: throw HaException("Kon de toestand van $entityId niet lezen.")
    }

    private fun parseState(obj: JsonObject): HaLightState? {
        val id = (obj["entity_id"] as? JsonPrimitive)?.contentOrNull ?: return null
        val attrs = obj["attributes"] as? JsonObject
        val brightness = (attrs?.get("brightness") as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt()
        val modes = (attrs?.get("supported_color_modes") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        return HaLightState(id, (obj["state"] as? JsonPrimitive)?.contentOrNull ?: "unknown", brightness, modes)
    }

    suspend fun turnOff(entityIds: List<String>, transitionSeconds: Double = 1.0) {
        if (entityIds.isEmpty()) return
        val body = buildJsonObject {
            putJsonArray("entity_id") { entityIds.forEach { add(JsonPrimitive(it)) } }
            put("transition", transitionSeconds)
        }
        withContext(Dispatchers.IO) { request("POST", "/api/services/light/turn_off", body.toString()) }
    }

    private fun request(method: String, path: String, body: String? = null): String {
        if (baseUrl.isBlank()) throw HaException("Vul eerst het adres van Home Assistant in.")
        if (token.isBlank()) throw HaException("Vul eerst een toegangstoken in.")
        val url = try {
            URL(baseUrl + path)
        } catch (e: MalformedURLException) {
            throw HaException("Ongeldig adres. Gebruik bijvoorbeeld http://homeassistant.local:8123", e)
        }
        if (url.protocol != "http" && url.protocol != "https") {
            throw HaException("Ongeldig adres: gebruik http:// of https://")
        }
        val conn = try {
            url.openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw translate(e)
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.useCaches = false
            conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code in 200..299) {
                return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            }
            val err = try {
                conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (_: Exception) {
                null
            }
            throw HaException(httpMessage(code, err))
        } catch (e: HaException) {
            throw e
        } catch (e: Exception) {
            throw translate(e)
        } finally {
            conn.disconnect()
        }
    }

    private fun httpMessage(code: Int, body: String?): String = when (code) {
        401 -> "Toegang geweigerd (401): het token is ongeldig of verlopen. Maak een nieuw langlevend toegangstoken aan."
        403 -> "Toegang geweigerd (403). Controleer of het token bij een gebruiker met voldoende rechten hoort."
        404 -> "Niet gevonden (404). Klopt het adres? Gebruik het adres van Home Assistant zelf, zonder /lovelace of andere paden."
        400 -> "Home Assistant weigerde het verzoek (400)" + (body?.take(120)?.let { ": $it" } ?: ".")
        405 -> "Methode niet toegestaan (405). Klopt het adres?"
        in 500..599 -> "Home Assistant gaf een serverfout ($code). Probeer het later opnieuw."
        else -> "Onverwacht antwoord van Home Assistant ($code)."
    }

    private fun translate(e: Exception): HaException = when (e) {
        is UnknownHostException -> HaException(
            "Adres niet gevonden. Controleer de URL en of je telefoon op hetzelfde (wifi-)netwerk zit als Home Assistant.", e)
        is SocketTimeoutException -> HaException("Time-out: Home Assistant reageert niet binnen 8 seconden.", e)
        is ConnectException, is NoRouteToHostException -> HaException(
            "Kan geen verbinding maken met $baseUrl. Draait Home Assistant en klopt de poort (meestal 8123)?", e)
        is SSLException -> HaException(
            "Beveiligde verbinding (https) mislukt. Controleer het certificaat of gebruik http:// in je thuisnetwerk.", e)
        is MalformedURLException -> HaException("Ongeldig adres. Gebruik bijvoorbeeld http://homeassistant.local:8123", e)
        is SecurityException -> HaException("Geen toestemming voor internettoegang.", e)
        else -> HaException("Verbinding mislukt: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
