package com.tringtring.alarm.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer

/** Resultaat van opslaan: welke bestaande wekkers zijn overschreven (zelfde tijd + dag). */
data class SaveResult(val saved: Alarm, val overwritten: List<Alarm>)

class AlarmRepository(context: Context) {
    private val store = JsonStore(context, "alarms.json", ListSerializer(Alarm.serializer())) { emptyList() }
    private val _alarms = MutableStateFlow(store.read())
    val alarms: StateFlow<List<Alarm>> = _alarms.asStateFlow()

    fun get(id: String): Alarm? = _alarms.value.firstOrNull { it.id == id }

    /**
     * Voeg toe of werk bij. Bestaat er al een andere wekker op dezelfde tijd en (een van) dezelfde dag(en),
     * dan wordt die overschreven: hij wordt verwijderd en vervangen door [alarm].
     */
    @Synchronized
    fun save(alarm: Alarm): SaveResult {
        val current = _alarms.value
        val overwritten = current.filter { AlarmTime.conflicts(alarm, it) }
        val remaining = current.filter { it.id != alarm.id && overwritten.none { o -> o.id == it.id } }
        val newList = (remaining + alarm).sortedWith(compareBy({ it.hour }, { it.minute }))
        persist(newList)
        return SaveResult(alarm, overwritten)
    }

    /** Voeg toe of werk bij zonder bestaande wekkers op dezelfde tijd te overschrijven (automatische wekkers). */
    @Synchronized
    fun insert(alarm: Alarm) {
        val newList = (_alarms.value.filter { it.id != alarm.id } + alarm).sortedWith(compareBy({ it.hour }, { it.minute }))
        persist(newList)
    }

    /** Wekkers die zouden worden overschreven als [alarm] wordt opgeslagen. */
    fun conflictsFor(alarm: Alarm): List<Alarm> = _alarms.value.filter { AlarmTime.conflicts(alarm, it) }

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean) {
        persist(_alarms.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    @Synchronized
    fun delete(id: String) {
        persist(_alarms.value.filter { it.id != id })
    }

    private fun persist(list: List<Alarm>) {
        store.write(list)
        _alarms.value = list
    }
}

class SettingsRepository(context: Context) {
    private val store = JsonStore(context, "settings.json", GlobalSettings.serializer()) { GlobalSettings() }
    private val _settings = MutableStateFlow(store.read())
    val settings: StateFlow<GlobalSettings> = _settings.asStateFlow()

    val current: GlobalSettings get() = _settings.value

    @Synchronized
    fun update(transform: (GlobalSettings) -> GlobalSettings) {
        _settings.update(transform)
        store.write(_settings.value)
    }
}
