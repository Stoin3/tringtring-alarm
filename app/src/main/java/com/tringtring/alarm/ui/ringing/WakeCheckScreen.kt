package com.tringtring.alarm.ui.ringing

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tringtring.alarm.alarm.WakeCheckSession
import com.tringtring.alarm.ui.theme.AppFonts
import kotlinx.coroutines.delay

private val Ink = Color(0xFF1E1030)
private val Urgent = Color(0xFFC8103F)

/**
 * 'Ben je wakker?': rustig, licht scherm met één enorme, onmiskenbare 'Wakker!'-knop.
 * De aftelling staat eronder, duidelijk maar ondergeschikt. Er speelt geen geluid.
 */
@Composable
fun WakeCheckScreen(check: WakeCheckSession?, onAwake: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }
    val deadline = check?.deadlineMillis ?: (now + 1)
    val shownAt = check?.shownAtMillis ?: now
    val total = (deadline - shownAt).coerceAtLeast(1L)
    val remaining = (deadline - now).coerceAtLeast(0L)
    val fraction = (remaining.toFloat() / total).coerceIn(0f, 1f)
    val urgent = remaining < 20_000L
    val accent by animateColorAsState(if (urgent) Urgent else Ink, label = "accent")

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF1C4), Color(0xFFFFD6B8))))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Ben je wakker?",
                color = Ink,
                fontFamily = AppFonts.Display,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            AwakeButton(onAwake)

            Spacer(Modifier.height(28.dp))
            val secs = (remaining + 999) / 1000
            Text(
                if (remaining == 0L) "Tijd is om" else "Nog %d:%02d".format(secs / 60, secs % 60),
                color = accent,
                fontFamily = AppFonts.Display,
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.semantics { contentDescription = "Nog $secs seconden" },
            )
            Spacer(Modifier.height(10.dp))
            CountdownBar(fraction, accent, Modifier.fillMaxWidth(0.7f).height(6.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                "Daarna gaat de wekker opnieuw af",
                color = Ink.copy(alpha = 0.7f),
                fontFamily = AppFonts.Body,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** De grote, donkere bevestigknop over de volle breedte. */
@Composable
private fun AwakeButton(onAwake: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val t = rememberInfiniteTransition(label = "wakker")
    val breathe by t.animateFloat(1f, 1.025f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "adem")
    val shape = RoundedCornerShape(36.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp)
            .scale(if (pressed) 0.96f else breathe)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2E1A4A), Ink)))
            .border(3.dp, Color.White.copy(alpha = 0.9f), shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = "Bevestig dat je wakker bent") {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onAwake()
            }
            .semantics { contentDescription = "Wakker! Tik om te bevestigen" }
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CheckGlyph(Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            "Wakker!",
            color = Color.White,
            fontFamily = AppFonts.Display,
            fontSize = 58.sp,
            lineHeight = 62.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Tik om te bevestigen",
            color = Color.White.copy(alpha = 0.85f),
            fontFamily = AppFonts.Body,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

/** Vinkje in een gele cirkel. */
@Composable
private fun CheckGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color(0xFFFFD84D), r, c)
        val p = Path().apply {
            moveTo(c.x - r * 0.42f, c.y + r * 0.02f)
            lineTo(c.x - r * 0.1f, c.y + r * 0.34f)
            lineTo(c.x + r * 0.46f, c.y - r * 0.3f)
        }
        drawPath(p, Ink, style = Stroke(width = r * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun CountdownBar(fraction: Float, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val y = size.height / 2
        drawLine(Ink.copy(alpha = 0.15f), Offset(y, y), Offset(size.width - y, y), size.height, StrokeCap.Round)
        if (fraction > 0f) {
            drawLine(color, Offset(y, y), Offset(y + (size.width - 2 * y) * fraction, y), size.height, StrokeCap.Round)
        }
    }
}
