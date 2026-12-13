package com.tringtring.alarm.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tringtring.alarm.ui.theme.AppTheme
import com.tringtring.alarm.ui.theme.AppThemes
import com.tringtring.alarm.ui.theme.ThemeOption

/**
 * Raster met voorbeeldtegels van alle thema's. Een tegel is een miniatuur van het wekkeroverzicht
 * in de kleuren van dat thema; de gekozen tegel krijgt een rand en een vinkje.
 */
@Composable
fun ThemePicker(selectedId: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val columns = 3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppThemes.options.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { option ->
                    ThemeTile(
                        option = option,
                        selected = option.id == selectedId,
                        onClick = { onSelect(option.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        val current = AppThemes.options.firstOrNull { it.id == selectedId } ?: AppThemes.options.first()
        Text(
            "${current.name}: ${current.description}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ThemeTile(option: ThemeOption, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val borderWidth by animateDpAsState(if (selected) 3.dp else 1.dp, label = "tileBorder")
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.62f)
                .clip(shape)
                .border(
                    borderWidth,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape,
                ),
        ) {
            ThemeMockup(option, Modifier.fillMaxSize())
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp),
                ) {
                    Icon(Icons.Rounded.Check, "Gekozen", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(3.dp))
                }
            }
        }
        Text(
            option.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
        )
    }
}

/** Miniatuur van de app in de kleuren van [option]. 'Systeem' toont diagonaal licht en donker. */
@Composable
fun ThemeMockup(option: ThemeOption, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (option.id == AppThemes.SYSTEEM) {
            drawMockup(AppThemes.Nacht)
            val light = Path().apply {
                moveTo(size.width, size.height * 0.18f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                lineTo(0f, size.height * 0.82f)
                close()
            }
            clipPath(light) { drawMockup(AppThemes.Zonsopgang) }
            drawLine(
                AppThemes.Zonsopgang.palette.sun,
                Offset(0f, size.height * 0.82f), Offset(size.width, size.height * 0.18f),
                strokeWidth = 1.5.dp.toPx(),
            )
        } else {
            drawMockup(AppThemes.byId(option.id) ?: AppThemes.Nacht)
        }
    }
}

private fun DrawScope.drawMockup(theme: AppTheme) {
    val cs = theme.colorScheme
    val pal = theme.palette
    val w = size.width
    val h = size.height
    val r = CornerRadius(w * 0.07f)
    drawRect(cs.background)

    // statusbalk en titel
    drawRoundRect(cs.onSurface.copy(alpha = 0.25f), Offset(w * 0.08f, h * 0.035f), Size(w * 0.18f, h * 0.018f), CornerRadius(h))
    drawRoundRect(cs.onSurface.copy(alpha = 0.75f), Offset(w * 0.08f, h * 0.08f), Size(w * 0.42f, h * 0.03f), CornerRadius(h))

    // 'volgende wekker'-kop
    val heroTl = Offset(w * 0.07f, h * 0.14f)
    val heroSize = Size(w * 0.86f, h * 0.22f)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.linearGradient(pal.heroGradient, heroTl, Offset(heroTl.x + heroSize.width, heroTl.y + heroSize.height)),
        heroTl, heroSize, CornerRadius(w * 0.09f),
    )
    drawRoundRect(pal.heroContent.copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.17f), Size(w * 0.3f, h * 0.017f), CornerRadius(h))
    drawRoundRect(pal.heroContent, Offset(w * 0.14f, h * 0.21f), Size(w * 0.46f, h * 0.06f), CornerRadius(h * 0.02f))
    drawRoundRect(pal.heroAccent, Offset(w * 0.14f, h * 0.3f), Size(w * 0.38f, h * 0.018f), CornerRadius(h))

    // twee wekkerkaarten
    for (i in 0..1) {
        val top = h * (0.4f + i * 0.155f)
        val on = i == 0
        drawRoundRect(
            if (on) cs.surfaceContainerHigh else cs.surfaceContainerLow,
            Offset(w * 0.07f, top), Size(w * 0.86f, h * 0.135f), r,
        )
        drawRoundRect(
            (if (on) cs.onSurface else cs.onSurfaceVariant).copy(alpha = if (on) 0.9f else 0.5f),
            Offset(w * 0.14f, top + h * 0.03f), Size(w * 0.34f, h * 0.045f), CornerRadius(h * 0.015f),
        )
        drawRoundRect(
            if (on) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.4f),
            Offset(w * 0.14f, top + h * 0.093f), Size(w * 0.26f, h * 0.014f), CornerRadius(h),
        )
        // schakelaar
        val trackTl = Offset(w * 0.66f, top + h * 0.05f)
        val trackSize = Size(w * 0.2f, h * 0.04f)
        if (on) {
            drawRoundRect(cs.primary, trackTl, trackSize, CornerRadius(h))
            drawCircle(cs.onPrimary, trackSize.height * 0.36f, Offset(trackTl.x + trackSize.width - trackSize.height * 0.5f, trackTl.y + trackSize.height / 2))
        } else {
            drawRoundRect(cs.surfaceContainerHighest, trackTl, trackSize, CornerRadius(h))
            drawRoundRect(cs.outline, trackTl, trackSize, CornerRadius(h), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
            drawCircle(cs.outline, trackSize.height * 0.26f, Offset(trackTl.x + trackSize.height * 0.5f, trackTl.y + trackSize.height / 2))
        }
    }

    // knop 'nieuwe wekker'
    drawRoundRect(cs.primary, Offset(w * 0.62f, h * 0.73f), Size(w * 0.3f, h * 0.075f), CornerRadius(w * 0.06f))
    drawLine(cs.onPrimary, Offset(w * 0.77f - w * 0.035f, h * 0.7675f), Offset(w * 0.77f + w * 0.035f, h * 0.7675f), w * 0.018f, StrokeCap.Round)
    drawLine(cs.onPrimary, Offset(w * 0.77f, h * 0.7675f - w * 0.035f), Offset(w * 0.77f, h * 0.7675f + w * 0.035f), w * 0.018f, StrokeCap.Round)

    // navigatiebalk
    val navTop = h * 0.87f
    drawRect(cs.surfaceContainer, Offset(0f, navTop), Size(w, h - navTop))
    for (i in 0..2) {
        val cx = w * (0.2f + i * 0.3f)
        val cy = navTop + (h - navTop) * 0.45f
        if (i == 0) {
            drawRoundRect(cs.primaryContainer, Offset(cx - w * 0.09f, cy - h * 0.022f), Size(w * 0.18f, h * 0.044f), CornerRadius(h))
            drawCircle(cs.onPrimaryContainer, w * 0.025f, Offset(cx, cy))
        } else {
            drawCircle(cs.onSurfaceVariant.copy(alpha = 0.7f), w * 0.025f, Offset(cx, cy))
        }
    }

    // klein zonnetje als merkaccent in de kop
    drawCircle(pal.sun.copy(alpha = 0.35f), w * 0.07f, Offset(w * 0.82f, h * 0.2f))
    drawCircle(pal.sun, w * 0.04f, Offset(w * 0.82f, h * 0.2f))
}
