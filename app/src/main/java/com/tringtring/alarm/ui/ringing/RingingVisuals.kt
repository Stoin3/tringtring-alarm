package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil3.compose.AsyncImage
import com.tringtring.alarm.data.BackgroundSource
import com.tringtring.alarm.data.BuiltinBackgrounds

/**
 * Volledige achtergrond van het wekkerscherm: ingebouwde vector-art of een eigen foto
 * (bij een fout de standaardachtergrond), met een langzame zoom en een scrim voor leesbaarheid.
 */
@Composable
fun RingingBackground(source: BackgroundSource, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "achtergrond")
    val zoom = t.animateFloat(1f, 1.07f, infiniteRepeatable(tween(18_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "zoom")
    Box(modifier.fillMaxSize().background(Color(0xFF14122B))) {
        // De zoom wordt alleen in de tekenfase gelezen: geen recompositie per frame.
        val layer = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val z = if (animate) zoom.value else 1f
                scaleX = z
                scaleY = z
            }
        val fallback = painterResource(BuiltinBackgrounds.byId(BuiltinBackgrounds.DEFAULT_ID).resId)
        when (source) {
            is BackgroundSource.Builtin -> Image(
                painter = painterResource(BuiltinBackgrounds.byId(source.id).resId),
                contentDescription = null,
                modifier = layer,
                contentScale = ContentScale.Crop,
            )
            is BackgroundSource.CustomImage -> AsyncImage(
                model = source.uri,
                contentDescription = null,
                modifier = layer,
                contentScale = ContentScale.Crop,
                error = fallback,
                fallback = fallback,
            )
        }
        // Scrim: donkerder boven (klok) en onder (knoppen), het midden blijft zichtbaar.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x73000000),
                        0.35f to Color(0x33000000),
                        0.6f to Color(0x1A000000),
                        1f to Color(0x8C000000),
                    )
                )
        )
    }
}
