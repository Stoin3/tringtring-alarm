package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Compacte, vrolijke snoozeknop met minuten en resterende snoozes. */
@Composable
fun SnoozeButton(minutes: Int, snoozesLeft: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(30.dp)
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .scale(if (pressed) 0.97f else 1f)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFFFC26B), Color(0xFFFF8A80), Color(0xFFE86AA6))))
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape)
            .clickable(interactionSource = source, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZzzGlyph(Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Snooze", color = Color(0xFF2A1636), fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                when (snoozesLeft) {
                    null -> "onbeperkt snoozen"
                    1 -> "nog 1 keer"
                    else -> "nog $snoozesLeft keer"
                },
                color = Color(0xCC2A1636),
                fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Body,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text("$minutes min", color = Color(0xFF2A1636), fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Getekende "Zzz". */
@Composable
private fun ZzzGlyph(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "zzz")
    val float by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800), RepeatMode.Reverse), label = "f")
    Canvas(modifier) {
        val u = size.minDimension / 40f
        fun z(x: Float, y: Float, s: Float, a: Float) {
            val p = Path().apply {
                moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s)
            }
            drawPath(p, Color(0xFF2A1636).copy(alpha = a), style = Stroke(width = 3.2f * u * (s / (14f * u)).coerceAtLeast(0.6f), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        z(4f * u, 20f * u - float * 2f * u, 14f * u, 1f)
        z(20f * u, 10f * u - float * 3f * u, 10f * u, 0.8f)
        z(31f * u, 3f * u - float * 3f * u, 7f * u, 0.6f)
    }
}

/**
 * Schuif-om-uit-te-zetten: de wekker gaat pas uit als de knop helemaal naar rechts is geschoven,
 * zodat hij niet per ongeluk wordt uitgezet. Voor toegankelijkheid is er ook een aangepaste actie.
 */
@Composable
fun SlideToDismiss(onDismiss: () -> Unit, modifier: Modifier = Modifier, label: String = "Schuif om uit te zetten") {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offset = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(34.dp)
    val t = rememberInfiniteTransition(label = "schuif")
    val shimmer by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "shimmer")
    val nudge by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400), RepeatMode.Reverse), label = "nudge")

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(shape)
            .background(Color(0x4D0A0818))
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.1f))), shape)
            .semantics {
                contentDescription = "Wekker uitzetten: schuif naar rechts"
                customActions = listOf(CustomAccessibilityAction("Wekker uitzetten") { onDismiss(); true })
            },
    ) {
        val thumb = 52.dp
        val pad = 5.dp
        val maxPx = with(density) { (maxWidth - thumb - pad * 2).toPx() }.coerceAtLeast(1f)
        val progress = (offset.value / maxPx).coerceIn(0f, 1f)

        // gevuld spoor achter de knop
        Box(
            Modifier
                .fillMaxHeight()
                .width(with(density) { (offset.value + (thumb + pad * 2).toPx()).toDp() })
                .background(Brush.horizontalGradient(listOf(Color(0x5566E0FF), Color(0x998B7CFF))))
        )
        // tekst met glinstering
        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(start = thumb + pad * 3, end = 16.dp)
                .graphicsLayer { alpha = 1f - progress * 1.4f },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                label,
                color = Color.White,
                fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Body,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            Chevrons(shimmer, Modifier.size(width = 30.dp, height = 16.dp))
        }
        // de knop
        Box(
            Modifier
                .padding(pad)
                .offset { IntOffset((offset.value + if (!done && offset.value == 0f) nudge * 6f * density.density else 0f).roundToInt(), 0) }
                .size(thumb)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color.White, Color(0xFFE8E4FF))))
                .pointerInput(maxPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offset.value > maxPx * 0.85f) {
                                    offset.animateTo(maxPx, tween(120))
                                    if (!done) {
                                        done = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDismiss()
                                    }
                                } else {
                                    offset.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f))
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
                    ) { change, dx ->
                        if (done) return@detectHorizontalDragGestures
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + dx).coerceIn(0f, maxPx)) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("Uit", color = Color(0xFF3A2A6B), fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Display, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Chevrons(phase: Float, modifier: Modifier) {
    Canvas(modifier) {
        val h = size.height
        for (i in 0 until 3) {
            val x = i * h * 0.6f
            val a = (1f - ((phase * 3f - i).let { if (it < 0) it + 3f else it } % 3f) / 3f).coerceIn(0.2f, 1f)
            val p = Path().apply {
                moveTo(x, h * 0.15f); lineTo(x + h * 0.35f, h * 0.5f); lineTo(x, h * 0.85f)
            }
            drawPath(p, Color.White.copy(alpha = a), style = Stroke(width = h * 0.14f, cap = StrokeCap.Round))
        }
    }
}

/** Kleine pil met tekst, bijv. "Voorbeeld" of de wake-up-check melding. */
@Composable
fun InfoPill(text: String, modifier: Modifier = Modifier, color: Color = Color.White.copy(alpha = 0.18f), textColor: Color = Color.White) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text, color = textColor, fontFamily = com.tringtring.alarm.ui.theme.AppFonts.Body, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
