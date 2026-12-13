package com.tringtring.alarm.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/**
 * Houdt bij waar elke instelling op een categoriepagina staat, zodat de zoekfunctie ernaartoe
 * kan scrollen en de instelling even kan oplichten.
 */
@Stable
class SettingAnchors {
    private val coordinates = mutableMapOf<String, LayoutCoordinates>()

    /** De instelling die nu oplicht, of null. */
    var highlighted by mutableStateOf<String?>(null)

    internal fun register(key: String, coords: LayoutCoordinates) {
        coordinates[key] = coords
    }

    /** Verticale positie van [key] binnen [container], of null als die (nog) niet bekend is. */
    fun offsetIn(container: LayoutCoordinates, key: String): Float? {
        val target = coordinates[key] ?: return null
        if (!target.isAttached || !container.isAttached) return null
        return container.localPositionOf(target, Offset.Zero).y
    }
}

val LocalSettingAnchors = staticCompositionLocalOf<SettingAnchors?> { null }

/**
 * Markeer dit element als de plek van instelling [key]. Buiten een categoriepagina (zonder
 * [LocalSettingAnchors]) doet dit niets.
 */
@Composable
fun Modifier.settingAnchor(key: String): Modifier {
    val anchors = LocalSettingAnchors.current ?: return this
    val active = anchors.highlighted == key
    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(if (active) 280 else 1100),
        label = "highlight",
    )
    val color = MaterialTheme.colorScheme.primary
    return this
        .onGloballyPositioned { anchors.register(key, it) }
        .drawWithContent {
            drawContent()
            if (alpha > 0f) {
                val radius = CornerRadius(24.dp.toPx())
                drawRoundRect(color.copy(alpha = 0.13f * alpha), cornerRadius = radius)
                drawRoundRect(color.copy(alpha = 0.9f * alpha), cornerRadius = radius, style = Stroke(2.dp.toPx()))
            }
        }
}
