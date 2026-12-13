package com.tringtring.alarm.data

import androidx.annotation.DrawableRes
import com.tringtring.alarm.R

data class BuiltinBackground(val id: String, val name: String, @DrawableRes val resId: Int, val darkText: Boolean = false)

/** Zelfgemaakte SVG-achtergronden (als vector drawables in res/drawable/bg_*.xml). */
object BuiltinBackgrounds {
    const val DEFAULT_ID = "dageraad"

    val all: List<BuiltinBackground> = listOf(
        BuiltinBackground("dageraad", "Dageraad", R.drawable.bg_dageraad),
        BuiltinBackground("bergen", "Bergen", R.drawable.bg_bergen),
        BuiltinBackground("nachthemel", "Nachthemel", R.drawable.bg_nachthemel),
        BuiltinBackground("zee", "Zee", R.drawable.bg_zee),
        BuiltinBackground("bos", "Bos", R.drawable.bg_bos),
        BuiltinBackground("aurora", "Aurora", R.drawable.bg_aurora),
        BuiltinBackground("duinen", "Duinen", R.drawable.bg_duinen),
        BuiltinBackground("geometrisch", "Geometrisch", R.drawable.bg_geometrisch),
    )

    fun byId(id: String): BuiltinBackground = all.firstOrNull { it.id == id } ?: all.first()
}
