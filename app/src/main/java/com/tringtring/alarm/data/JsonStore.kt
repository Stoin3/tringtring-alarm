package com.tringtring.alarm.data

import android.content.Context
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
    classDiscriminator = "type"
}

/** Eenvoudige atomische JSON-opslag in de app-bestanden. */
class JsonStore<T>(context: Context, fileName: String, private val serializer: KSerializer<T>, private val default: () -> T) {
    private val file = File(context.filesDir, fileName)

    @Synchronized
    fun read(): T = try {
        if (file.exists()) AppJson.decodeFromString(serializer, file.readText()) else default()
    } catch (e: Exception) {
        default()
    }

    @Synchronized
    fun write(value: T) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(AppJson.encodeToString(serializer, value))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText()); tmp.delete()
        }
    }
}
