package com.tringtring.alarm.discord

import com.tringtring.alarm.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.OffsetDateTime
import javax.net.ssl.SSLException

/** Fout bij het ophalen, met een Nederlandse uitleg in [message]. [retryable] = later opnieuw proberen heeft zin. */
class DiscordException(message: String, val retryable: Boolean, cause: Throwable? = null) : Exception(message, cause)

/** Leest berichten uit een Discord-kanaal met een bot-token (REST API v10). */
class DiscordClient(botToken: String) {
    private val token = botToken.trim().removePrefix("Bot ").removePrefix("bot ").trim()
    private val json = Json { ignoreUnknownKeys = true }

    /** De laatste [limit] berichten van [channelId], nieuwste eerst. */
    suspend fun latestMessages(channelId: String, limit: Int = 25): List<DiscordMessage> = withContext(Dispatchers.IO) {
        val id = channelId.trim()
        if (token.isEmpty()) throw DiscordException("Geen bot-token ingevuld", retryable = false)
        if (!id.all { it.isDigit() } || id.isEmpty()) throw DiscordException("Kanaal-id moet alleen uit cijfers bestaan", retryable = false)
        val body = get("https://discord.com/api/v10/channels/$id/messages?limit=${limit.coerceIn(1, 100)}")
        val array = try {
            json.parseToJsonElement(body).jsonArray
        } catch (e: Exception) {
            throw DiscordException("Onverwacht antwoord van Discord", retryable = true, cause = e)
        }
        array.mapNotNull { runCatching { parseMessage(it.jsonObject) }.getOrNull() }
    }

    private fun get(url: String): String {
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bot $token")
                setRequestProperty("User-Agent", "DiscordBot (https://github.com/stoin3/tringtring-alarm, ${BuildConfig.VERSION_NAME})")
                setRequestProperty("Accept", "application/json")
            }
        } catch (e: IOException) {
            throw DiscordException("Kon geen verbinding maken met Discord", retryable = true, cause = e)
        }
        try {
            val code = conn.responseCode
            if (code in 200..299) return conn.inputStream.bufferedReader().use { it.readText() }
            val err = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            throw when (code) {
                401 -> DiscordException("Bot-token ongeldig (401). Controleer het token in de instellingen.", retryable = false)
                403 -> DiscordException(
                    "De bot mag dit kanaal niet lezen (403). Geef hem 'Kanaal bekijken' en 'Berichtgeschiedenis lezen'.",
                    retryable = false,
                )
                404 -> DiscordException("Kanaal niet gevonden (404). Controleer het kanaal-id.", retryable = false)
                429 -> DiscordException("Discord vraagt even te wachten (429)", retryable = true)
                in 500..599 -> DiscordException("Discord heeft een storing ($code)", retryable = true)
                else -> DiscordException("Discord gaf fout $code ${err.take(120)}".trim(), retryable = true)
            }
        } catch (e: DiscordException) {
            throw e
        } catch (e: UnknownHostException) {
            throw DiscordException("Geen internet (Discord niet bereikbaar)", retryable = true, cause = e)
        } catch (e: SocketTimeoutException) {
            throw DiscordException("Discord reageerde niet op tijd", retryable = true, cause = e)
        } catch (e: SSLException) {
            throw DiscordException("Beveiligde verbinding met Discord mislukt", retryable = true, cause = e)
        } catch (e: IOException) {
            throw DiscordException("Verbinding met Discord mislukt: ${e.message ?: e.javaClass.simpleName}", retryable = true, cause = e)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private fun JsonElement?.str(): String? = (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

        internal fun parseMessage(o: JsonObject): DiscordMessage {
            val author = o["author"] as? JsonObject
            val embeds = (o["embeds"] as? JsonArray).orEmpty().mapNotNull { el ->
                val e = el as? JsonObject ?: return@mapNotNull null
                DiscordEmbed(
                    title = e["title"].str(),
                    description = e["description"].str(),
                    fields = (e["fields"] as? JsonArray).orEmpty().mapNotNull { f ->
                        val fo = f as? JsonObject ?: return@mapNotNull null
                        (fo["name"].str().orEmpty()) to (fo["value"].str().orEmpty())
                    },
                    footer = (e["footer"] as? JsonObject)?.get("text").str(),
                )
            }
            return DiscordMessage(
                id = o["id"].str().orEmpty(),
                timestamp = OffsetDateTime.parse(o["timestamp"]!!.jsonPrimitive.content),
                authorName = author?.get("global_name").str() ?: author?.get("username").str().orEmpty(),
                isBot = (author?.get("bot") as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull == true || o["webhook_id"] != null,
                content = o["content"].str().orEmpty(),
                embeds = embeds,
            )
        }
    }
}
