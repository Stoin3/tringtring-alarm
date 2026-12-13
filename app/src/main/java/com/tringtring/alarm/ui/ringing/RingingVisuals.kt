package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
                        0f to Color(0x66000000),
                        0.35f to Color(0x26000000),
                        0.6f to Color(0x1A000000),
                        1f to Color(0x8C000000),
                    )
                )
        )
    }
}

/**
 * Getekende wekkerbel die heen en weer slingert, met uitdijende pulserende ringen eromheen.
 */
@Composable
fun RingingBell(modifier: Modifier = Modifier, ringing: Boolean = true) {
    val t = rememberInfiniteTransition(label = "bel")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "pulse")
    val swing by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1_600
                0f at 0
                -16f at 90
                14f at 190
                -12f at 290
                10f at 390
                -6f at 490
                4f at 590
                0f at 700
                0f at 1_600
            }
        ),
        label = "swing",
    )
    val angle = if (ringing) swing else 0f

    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        // pulserende ringen
        if (ringing) {
            for (i in 0 until 3) {
                val p = (pulse + i / 3f) % 1f
                drawCircle(
                    color = Color.White.copy(alpha = (1f - p) * 0.45f),
                    radius = r * (0.52f + p * 0.48f),
                    center = c,
                    style = Stroke(width = r * 0.035f * (1.6f - p)),
                )
            }
        }
        drawCircle(
            Brush.radialGradient(listOf(Color(0x66FFD36E), Color(0x00FFD36E)), c, r * 0.62f),
            r * 0.62f, c,
        )
        // bel op een 100x100 raster rond het midden
        val s = r * 0.62f / 50f
        translate(c.x - 50f * s, c.y - 50f * s) {
            scale(s, s, pivot = Offset.Zero) {
                rotate(angle, pivot = Offset(50f, 14f)) {
                    // klepel
                    val clapperX = 50f - angle * 0.6f
                    drawCircle(Color(0xFFB8741F), 7.5f, Offset(clapperX, 82f))
                    drawCircle(Color(0xFFFFE3A0), 2.5f, Offset(clapperX - 2f, 80f))
                    // lijf
                    val body = Path().apply {
                        moveTo(50f, 16f)
                        cubicTo(30f, 16f, 25f, 32f, 24f, 50f)
                        cubicTo(23f, 62f, 18f, 68f, 12f, 72f)
                        quadraticTo(9f, 75f, 13f, 77f)
                        lineTo(87f, 77f)
                        quadraticTo(91f, 75f, 88f, 72f)
                        cubicTo(82f, 68f, 77f, 62f, 76f, 50f)
                        cubicTo(75f, 32f, 70f, 16f, 50f, 16f)
                        close()
                    }
                    drawPath(body, Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB347), Color(0xFFE5862B)), Offset(20f, 16f), Offset(80f, 80f)))
                    // rand onder
                    drawRoundRect(Color(0xFFD9761F), Offset(10f, 72f), Size(80f, 7f), CornerRadius(3.5f))
                    // glans
                    val shine = Path().apply {
                        moveTo(36f, 26f)
                        cubicTo(31f, 34f, 30f, 44f, 30f, 54f)
                    }
                    drawPath(shine, Color.White.copy(alpha = 0.7f), style = Stroke(5f, cap = StrokeCap.Round))
                    drawCircle(Color.White.copy(alpha = 0.7f), 2.6f, Offset(31f, 62f))
                    // knopje bovenop
                    drawCircle(Color(0xFFE5862B), 6f, Offset(50f, 12f))
                    drawCircle(Color(0xFFFFE08A), 2.5f, Offset(48.5f, 10.5f))
                }
                // geluidsboogjes
                if (ringing) {
                    val a = 0.4f + 0.6f * (1f - pulse)
                    for (k in 0..1) {
                        val rx = 18f + k * 10f
                        val ry = 22f + k * 10f
                        val col = Color.White.copy(alpha = a * (1f - k * 0.4f))
                        drawArc(col, -35f, 70f, false, Offset(76f - rx, 48f - ry), Size(rx * 2, ry * 2), style = Stroke(4f, cap = StrokeCap.Round))
                        drawArc(col, 145f, 70f, false, Offset(24f - rx, 48f - ry), Size(rx * 2, ry * 2), style = Stroke(4f, cap = StrokeCap.Round))
                    }
                }
            }
        }
    }
}
