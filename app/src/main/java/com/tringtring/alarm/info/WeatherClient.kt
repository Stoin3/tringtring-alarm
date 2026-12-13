package com.tringtring.alarm.info

import com.tringtring.alarm.data.WeatherLocation

// STUB(Agent B — wekkerscherm/info)
object WeatherClient {
    /** Zoek plaatsen op naam (Open-Meteo geocoding). Gebruikt door de instellingen. */
    suspend fun searchLocations(query: String): List<WeatherLocation> = emptyList()
}
