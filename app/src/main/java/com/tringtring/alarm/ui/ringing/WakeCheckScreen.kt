package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.alarm.WakeCheckSession
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Ink = Color(0xFF2A1636)

@Composable
fun WakeCheckScreen(check: WakeCheckSession?, onAwake: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(100)
        }
    }
    val deadline = check?.deadlineMillis ?: (now + 1)
    val shownAt = check?.shownAtMillis ?: now
    val total = (deadline - shownAt).coerceAtLeast(1L)
    val remaining = (deadline - now).coerceAtLeast(0L)
    val fraction = (remaining.toFloat() / total).coerceIn(0f, 1f)
    val urgent = remaining < 20_000L

    val t = rememberInfiniteTransition(label = "wakker")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(30_000, easing = LinearEasing)), label = "spin")
    val hue by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4_000), RepeatMode.Reverse), label = "hue")
    val pulse by t.animateFloat(1f, 1.06f, infiniteRepeatable(tween(if (urgent) 420 else 900), RepeatMode.Reverse), label = "pulse")
    val wobble by t.animateFloat(-3f, 3f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "wobble")

    val top = lerp(Color(0xFFFFE66D), Color(0xFFFFB86B), hue)
    val bottom = lerp(Color(0xFFFF7A90), Color(0xFFFF5FA2), hue)
    val ringColor by animateColorAsState(if (urgent) Color(0xFFE0144C) else Ink, label = "ring")

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom)))
    ) {
        // draaiende zonnestralen
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.56f)
            val len = size.height
            rotate(spin, c) {
                for (i in 0 until 16) {
                    val a1 = (i * 22.5f) * PI.toFloat() / 180f
                    val a2 = a1 + 0.13f
                    val p = Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + cos(a1) * len, c.y + sin(a1) * len)
                        lineTo(c.x + cos(a2) * len, c.y + sin(a2) * len)
                        close()
                    }
                    drawPath(p, Color.White.copy(alpha = 0.16f))
                }
            }
            // confetti-stipjes
            for (i in 0 until 26) {
                val ang = i * 2.4f + spin * PI.toFloat() / 180f * (if (i % 2 == 0) 1f else -1f)
                val r = size.minDimension * (0.36f + (i % 5) * 0.07f)
                drawCircle(
                    listOf(Color(0xFFFFFFFF), Color(0xFF8B7CFF), Color(0xFF2EC4B6), Ink)[i % 4].copy(alpha = 0.5f),
                    radius = 3f + (i % 3) * 2f,
                    center = Offset(c.x + cos(ang) * r, c.y + sin(ang) * r * 1.2f),
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SleepyFace(Modifier.size(96.dp), wobble)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ben je echt wakker?",
                    color = Ink,
                    fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 38.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Druk op de knop voordat de tijd om is, anders gaat de wekker opnieuw af.",
                    color = Ink.copy(alpha = 0.8f),
                    fontSize = 17.sp,
                    lineHeight = 23.sp,
                    textAlign = TextAlign.Center,
                )
            }

            AwakeButton(fraction, ringColor, pulse, onAwake)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val secs = (remaining + 999) / 1000
                Text(
                    "%d:%02d".format(secs / 60, secs % 60),
                    color = ringColor,
                    fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 56.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { contentDescription = "Nog $secs seconden" },
                )
                Text(
                    if (remaining == 0L) "Tijd is om..." else "tot de wekker opnieuw afgaat",
                    color = Ink.copy(alpha = 0.75f),
                    fontSize = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun AwakeButton(fraction: Float, ringColor: Color, pulse: Float, onAwake: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            drawArc(Color.White.copy(alpha = 0.45f), 0f, 360f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
            drawArc(ringColor, -90f, 360f * fraction, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Box(
            Modifier
                .size(224.dp)
                .scale(if (pressed) 0.94f else pulse)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color.White, Color(0xFFFFF4D6))))
                .border(4.dp, Ink, CircleShape)
                .clickable(interactionSource = source, indication = null) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAwake()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("Wakker!", color = Ink, fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 44.sp, fontWeight = FontWeight.Black)
        }
    }
}

/** Getekend slaperig zonnetje dat met één oog open knippert. */
@Composable
private fun SleepyFace(modifier: Modifier, wobble: Float) {
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension * 0.34f
        rotate(wobble, c) {
            for (i in 0 until 12) {
                val a = i * 30f * PI.toFloat() / 180f
                drawLine(Ink, Offset(c.x + cos(a) * r * 1.22f, c.y + sin(a) * r * 1.22f), Offset(c.x + cos(a) * r * 1.45f, c.y + sin(a) * r * 1.45f), r * 0.12f, StrokeCap.Round)
            }
            drawCircle(Color(0xFFFFD84D), r, c)
            drawCircle(Ink, r, c, style = Stroke(r * 0.09f))
            // ogen: één dicht (boogje), één open
            drawArc(Ink, 20f, 140f, false, Offset(c.x - r * 0.6f, c.y - r * 0.35f), Size(r * 0.45f, r * 0.3f), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
            drawCircle(Ink, r * 0.12f, Offset(c.x + r * 0.35f, c.y - r * 0.15f))
            drawCircle(Color.White, r * 0.04f, Offset(c.x + r * 0.38f, c.y - r * 0.2f))
            // mond: kleine geeuw
            drawOval(Ink, Offset(c.x - r * 0.14f, c.y + r * 0.25f), Size(r * 0.28f, r * 0.32f))
            // blosjes
            drawCircle(Color(0x66FF5F7A), r * 0.13f, Offset(c.x - r * 0.55f, c.y + r * 0.22f))
            drawCircle(Color(0x66FF5F7A), r * 0.13f, Offset(c.x + r * 0.6f, c.y + r * 0.22f))
        }
    }
}
