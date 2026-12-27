package com.tringtring.alarm.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Groepen op het instellingenoverzicht. */
enum class CategoryGroup(val title: String) {
    ALARMS("Wekkers"),
    PERSONAL("Persoonlijk"),
    APP("App"),
}

/** Welke kleurrol een categorie-icoon krijgt. */
enum class CategoryTint { PRIMARY, SECONDARY, TERTIARY }

/** Een pagina met instellingen. [id] wordt gebruikt in de navigatieroute `settings/{id}`. */
enum class SettingsCategory(
    val id: String,
    val title: String,
    val group: CategoryGroup,
    val tint: CategoryTint,
) {
    SOUND("geluid", "Wekkergeluid", CategoryGroup.ALARMS, CategoryTint.PRIMARY),
    SNOOZE("snooze", "Snooze", CategoryGroup.ALARMS, CategoryTint.SECONDARY),
    WAKE_CHECK("wakeupcheck", "Wake-up check", CategoryGroup.ALARMS, CategoryTint.TERTIARY),
    ALARM_SCREEN("wekkerscherm", "Wekkerscherm", CategoryGroup.ALARMS, CategoryTint.SECONDARY),
    LIGHTS("lampen", "Lampen & Home Assistant", CategoryGroup.ALARMS, CategoryTint.PRIMARY),
    REMINDERS("reminders", "Reminders", CategoryGroup.ALARMS, CategoryTint.SECONDARY),
    DISCORD("discord", "Wekker uit Discord", CategoryGroup.ALARMS, CategoryTint.TERTIARY),
    WEATHER("weer", "Weer & horoscoop", CategoryGroup.PERSONAL, CategoryTint.TERTIARY),
    SLEEP("slaap", "Slaap", CategoryGroup.PERSONAL, CategoryTint.SECONDARY),
    APPEARANCE("uiterlijk", "Uiterlijk", CategoryGroup.PERSONAL, CategoryTint.PRIMARY),
    PERMISSIONS("machtigingen", "Machtigingen", CategoryGroup.APP, CategoryTint.TERTIARY),
    ABOUT("over", "Over", CategoryGroup.APP, CategoryTint.SECONDARY);

    companion object {
        fun byId(id: String?): SettingsCategory? = entries.firstOrNull { it.id == id }
    }
}

@Composable
fun SettingsCategory.tintColor(): Color = when (tint) {
    CategoryTint.PRIMARY -> MaterialTheme.colorScheme.primary
    CategoryTint.SECONDARY -> MaterialTheme.colorScheme.secondary
    CategoryTint.TERTIARY -> MaterialTheme.colorScheme.tertiary
}

/** Eigen getekend icoon van een categorie, op een getinte afgeronde tegel. */
@Composable
fun CategoryGlyph(category: SettingsCategory, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val tint = category.tintColor()
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .padding(size * 0.2f)
                .size(size * 0.6f)
                // Offscreen zodat 'uitsparingen' (BlendMode.Clear) de tegel laten doorschijnen.
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            val u = this.size.minDimension / 24f
            drawCategoryGlyph(category, u, tint)
        }
    }
}

private fun p(u: Float, x: Float, y: Float) = Offset(x * u, y * u)

/** Teken het icoon in een raster van 24 x 24 eenheden van [u] pixels. */
private fun DrawScope.drawCategoryGlyph(category: SettingsCategory, u: Float, tint: Color) {
    val soft = tint.copy(alpha = 0.55f)
    when (category) {
        SettingsCategory.SOUND -> {
            // belletje met geluidsgolven
            val bell = Path().apply {
                moveTo(4.5f * u, 17f * u)
                lineTo(19.5f * u, 17f * u)
                cubicTo(17.6f * u, 15.4f * u, 17.4f * u, 13.4f * u, 17.4f * u, 11f * u)
                cubicTo(17.4f * u, 7.6f * u, 15f * u, 5.2f * u, 12f * u, 5.2f * u)
                cubicTo(9f * u, 5.2f * u, 6.6f * u, 7.6f * u, 6.6f * u, 11f * u)
                cubicTo(6.6f * u, 13.4f * u, 6.4f * u, 15.4f * u, 4.5f * u, 17f * u)
                close()
            }
            drawPath(bell, tint)
            drawCircle(tint, 1.8f * u, p(u, 12f, 19.4f))
            drawCircle(tint, 1.2f * u, p(u, 12f, 4.2f))
            for (start in listOf(-48f, 188f)) {
                drawArc(
                    soft, start, 40f, false,
                    topLeft = p(u, 1f, 0f), size = Size(22f * u, 22f * u),
                    style = Stroke(1.6f * u, cap = StrokeCap.Round),
                )
            }
        }

        SettingsCategory.SNOOZE -> {
            // wekkertje met een 'z'
            drawCircle(tint, 7.5f * u, p(u, 11f, 13.5f), style = Stroke(2.2f * u))
            drawLine(tint, p(u, 11f, 13.5f), p(u, 11f, 9.8f), 2f * u, StrokeCap.Round)
            drawLine(tint, p(u, 11f, 13.5f), p(u, 13.6f, 15f), 2f * u, StrokeCap.Round)
            drawLine(tint, p(u, 5f, 4.6f), p(u, 3f, 6.6f), 2f * u, StrokeCap.Round)
            val z = Path().apply {
                moveTo(16.5f * u, 2.5f * u); lineTo(21.5f * u, 2.5f * u); lineTo(16.5f * u, 7.5f * u); lineTo(21.5f * u, 7.5f * u)
            }
            drawPath(z, soft, style = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        SettingsCategory.WAKE_CHECK -> {
            // zon met een vinkje
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawLine(
                    soft,
                    Offset(12f * u + 8.4f * u * cos(a).toFloat(), 12f * u + 8.4f * u * sin(a).toFloat()),
                    Offset(12f * u + 10.8f * u * cos(a).toFloat(), 12f * u + 10.8f * u * sin(a).toFloat()),
                    1.8f * u, StrokeCap.Round,
                )
            }
            drawCircle(tint, 6.6f * u, p(u, 12f, 12f))
            val check = Path().apply {
                moveTo(9f * u, 12.2f * u); lineTo(11.2f * u, 14.4f * u); lineTo(15.2f * u, 10f * u)
            }
            drawPath(check, Color.Black, style = Stroke(1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
        }

        SettingsCategory.ALARM_SCREEN -> {
            // telefoon met zonsopgang
            drawRoundRect(tint, p(u, 6.5f, 2f), Size(11f * u, 20f * u), CornerRadius(2.6f * u), style = Stroke(1.9f * u))
            drawLine(tint, p(u, 9.6f, 7.5f), p(u, 14.4f, 7.5f), 2.2f * u, StrokeCap.Round)
            drawLine(soft, p(u, 10.6f, 10.5f), p(u, 13.4f, 10.5f), 1.4f * u, StrokeCap.Round)
            drawArc(tint, 180f, 180f, true, topLeft = p(u, 9.2f, 13.8f), size = Size(5.6f * u, 5.6f * u))
            drawLine(soft, p(u, 8.6f, 17.2f), p(u, 15.4f, 17.2f), 1.2f * u, StrokeCap.Round)
        }

        SettingsCategory.LIGHTS -> {
            // gloeilamp met stralen
            for (deg in listOf(-150f, -120f, -90f, -60f, -30f)) {
                val a = Math.toRadians(deg.toDouble())
                drawLine(
                    soft,
                    Offset(12f * u + 8.6f * u * cos(a).toFloat(), 10f * u + 8.6f * u * sin(a).toFloat()),
                    Offset(12f * u + 10.8f * u * cos(a).toFloat(), 10f * u + 10.8f * u * sin(a).toFloat()),
                    1.6f * u, StrokeCap.Round,
                )
            }
            val bulb = Path().apply {
                addOval(Rect(p(u, 12f, 10f), 6.2f * u))
                addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(9f * u, 12f * u, 15f * u, 17.5f * u), CornerRadius(1.4f * u)))
            }
            drawPath(bulb, tint)
            drawLine(tint, p(u, 9.8f, 19.4f), p(u, 14.2f, 19.4f), 1.8f * u, StrokeCap.Round)
            drawLine(tint, p(u, 10.8f, 21.8f), p(u, 13.2f, 21.8f), 1.6f * u, StrokeCap.Round)
            drawLine(Color.Black, p(u, 10.4f, 15.4f), p(u, 13.6f, 15.4f), 1.1f * u, StrokeCap.Round, blendMode = BlendMode.Clear)
        }

        SettingsCategory.REMINDERS -> {
            // briefje met afvinklijst
            drawRoundRect(tint, p(u, 4f, 2.5f), Size(16f * u, 19f * u), CornerRadius(3.2f * u))
            for (y in listOf(7.5f, 12f, 16.5f)) {
                drawCircle(Color.Black, 1.2f * u, p(u, 8f, y), blendMode = BlendMode.Clear)
                drawLine(Color.Black, p(u, 11.2f, y), p(u, 16.4f, y), 1.6f * u, StrokeCap.Round, blendMode = BlendMode.Clear)
            }
        }

        SettingsCategory.DISCORD -> {
            // tekstballon met een klokje erin
            val bubble = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(2.5f * u, 3f * u, 21.5f * u, 17.5f * u), CornerRadius(4.6f * u)))
                moveTo(6.5f * u, 16f * u); lineTo(5.6f * u, 21.5f * u); lineTo(11.5f * u, 16.5f * u); close()
            }
            drawPath(bubble, tint)
            drawCircle(Color.Black, 5.2f * u, p(u, 12f, 10.25f), style = Stroke(1.7f * u), blendMode = BlendMode.Clear)
            drawLine(Color.Black, p(u, 12f, 10.25f), p(u, 12f, 7.4f), 1.6f * u, StrokeCap.Round, blendMode = BlendMode.Clear)
            drawLine(Color.Black, p(u, 12f, 10.25f), p(u, 14.2f, 11.5f), 1.6f * u, StrokeCap.Round, blendMode = BlendMode.Clear)
        }

        SettingsCategory.WEATHER -> {
            // wolk met een sterretje
            val cloud = Path().apply {
                addOval(Rect(p(u, 8.4f, 14.6f), 4.4f * u))
                addOval(Rect(p(u, 14f, 12.4f), 5.6f * u))
                addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(4f * u, 14.4f * u, 20.6f * u, 19.6f * u), CornerRadius(2.6f * u)))
            }
            drawPath(cloud, tint)
            val c = p(u, 19.4f, 4.6f)
            val r = 3.4f * u
            val star = Path().apply {
                moveTo(c.x, c.y - r)
                quadraticTo(c.x, c.y, c.x + r, c.y)
                quadraticTo(c.x, c.y, c.x, c.y + r)
                quadraticTo(c.x, c.y, c.x - r, c.y)
                quadraticTo(c.x, c.y, c.x, c.y - r)
                close()
            }
            drawPath(star, soft)
        }

        SettingsCategory.SLEEP -> {
            // maansikkel met sterren
            val moon = Path().apply { addOval(Rect(p(u, 11f, 13f), 8.5f * u)) }
            val bite = Path().apply { addOval(Rect(p(u, 15.4f, 9f), 7.4f * u)) }
            drawPath(Path().apply { op(moon, bite, PathOperation.Difference) }, tint)
            drawCircle(soft, 1.3f * u, p(u, 19.5f, 15.5f))
            drawCircle(soft, 0.9f * u, p(u, 16.5f, 20f))
        }

        SettingsCategory.APPEARANCE -> {
            // schilderspalet
            val palette = Path().apply {
                moveTo(12f * u, 2.6f * u)
                cubicTo(17.8f * u, 2.6f * u, 21.6f * u, 6.6f * u, 21.6f * u, 11.4f * u)
                cubicTo(21.6f * u, 14.8f * u, 19.2f * u, 15.4f * u, 17.4f * u, 15f * u)
                cubicTo(15.4f * u, 14.6f * u, 14.2f * u, 16.4f * u, 15f * u, 18.2f * u)
                cubicTo(15.8f * u, 20.2f * u, 14.4f * u, 21.4f * u, 12f * u, 21.4f * u)
                cubicTo(6.6f * u, 21.4f * u, 2.4f * u, 17.2f * u, 2.4f * u, 12f * u)
                cubicTo(2.4f * u, 6.8f * u, 6.6f * u, 2.6f * u, 12f * u, 2.6f * u)
                close()
            }
            drawPath(palette, tint)
            for ((x, y) in listOf(7.4f to 10.6f, 10.4f to 6.8f, 15f to 7.2f, 7.6f to 15.4f)) {
                drawCircle(Color.Black, 1.75f * u, p(u, x, y), blendMode = BlendMode.Clear)
            }
        }

        SettingsCategory.PERMISSIONS -> {
            // schild met vinkje
            val shield = Path().apply {
                moveTo(12f * u, 2f * u)
                cubicTo(14.6f * u, 3.8f * u, 17f * u, 4.6f * u, 20f * u, 4.8f * u)
                cubicTo(20f * u, 13.2f * u, 17.4f * u, 18.6f * u, 12f * u, 22f * u)
                cubicTo(6.6f * u, 18.6f * u, 4f * u, 13.2f * u, 4f * u, 4.8f * u)
                cubicTo(7f * u, 4.6f * u, 9.4f * u, 3.8f * u, 12f * u, 2f * u)
                close()
            }
            drawPath(shield, tint)
            val check = Path().apply {
                moveTo(8.6f * u, 12f * u); lineTo(11.2f * u, 14.6f * u); lineTo(15.6f * u, 9.6f * u)
            }
            drawPath(check, Color.Black, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
        }

        SettingsCategory.ABOUT -> {
            drawCircle(tint, 10f * u, p(u, 12f, 12f))
            drawCircle(Color.Black, 1.6f * u, p(u, 12f, 7.4f), blendMode = BlendMode.Clear)
            drawLine(Color.Black, p(u, 12f, 11f), p(u, 12f, 17.2f), 2.4f * u, StrokeCap.Round, blendMode = BlendMode.Clear)
        }
    }
}
