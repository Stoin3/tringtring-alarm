package com.tringtring.alarm.data

import androidx.annotation.RawRes
import com.tringtring.alarm.R

data class BuiltinSound(val id: String, val name: String, val description: String, @RawRes val resId: Int)

/** Zelfgemaakte wekkergeluiden (gegenereerd, zie tools/generate_sounds.py). Bestanden loopen naadloos. */
object BuiltinSounds {
    const val DEFAULT_ID = "ochtendgloren"

    val all: List<BuiltinSound> = listOf(
        BuiltinSound("ochtendgloren", "Ochtendgloren", "Zachte, opbouwende akkoorden", R.raw.snd_ochtendgloren),
        BuiltinSound("vogelzang", "Vogelzang", "Getjilp van synthetische vogels", R.raw.snd_vogelzang),
        BuiltinSound("marimba", "Marimba", "Vrolijke houten melodie", R.raw.snd_marimba),
        BuiltinSound("klokkenspel", "Klokkenspel", "Heldere belletjes", R.raw.snd_klokkenspel),
        BuiltinSound("retro", "Retro piep", "Klassieke digitale wekker", R.raw.snd_retro),
        BuiltinSound("golven", "Golven", "Rustgevende zee met een melodie", R.raw.snd_golven),
        BuiltinSound("fanfare", "Fanfare", "Opgewekte koperblazers", R.raw.snd_fanfare),
        BuiltinSound("tringtring", "TringTring", "De ouderwetse telefoonbel", R.raw.snd_tringtring),
    )

    fun byId(id: String): BuiltinSound = all.firstOrNull { it.id == id } ?: all.first()
}
