package com.tringtring.alarm.ha

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Eigen 'slim huis'-glyph: een huisje met een gloeiende lamp erin. Bewust geen Home Assistant-logo.
 */
@Composable
fun HaHouseGlyph(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF41BDF5),
    lampColor: Color = Color(0xFFFFC56B),
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.075f
        // Huis: dak + muren met afgeronde hoeken
        val house = Path().apply {
            moveTo(w * 0.14f, h * 0.48f)
            lineTo(w * 0.5f, h * 0.14f)
            lineTo(w * 0.86f, h * 0.48f)
            moveTo(w * 0.24f, h * 0.40f)
            lineTo(w * 0.24f, h * 0.86f)
            lineTo(w * 0.76f, h * 0.86f)
            lineTo(w * 0.76f, h * 0.40f)
        }
        drawCircle(color.copy(alpha = 0.14f), radius = w * 0.48f, center = Offset(w / 2, h / 2))
        drawPath(house, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Lamp in het huis
        val c = Offset(w * 0.5f, h * 0.58f)
        val r = w * 0.095f
        drawCircle(lampColor.copy(alpha = 0.25f), r * 2.1f, c)
        drawCircle(lampColor, r, c)
        drawLine(lampColor, Offset(c.x - r * 0.55f, c.y + r * 1.45f), Offset(c.x + r * 0.55f, c.y + r * 1.45f),
            strokeWidth = stroke * 0.7f, cap = StrokeCap.Round)
        for (k in 0 until 5) {
            val a = PI + PI / 6 + k * (2 * PI / 3) / 4
            val from = Offset(c.x + cos(a).toFloat() * r * 1.55f, c.y + sin(a).toFloat() * r * 1.55f)
            val to = Offset(c.x + cos(a).toFloat() * r * 2.2f, c.y + sin(a).toFloat() * r * 2.2f)
            drawLine(lampColor, from, to, strokeWidth = stroke * 0.5f, cap = StrokeCap.Round)
        }
    }
}

/** Kleine gloeilamp; [level] (0..1) bepaalt hoe fel hij oplicht. */
@Composable
fun HaBulbGlyph(modifier: Modifier = Modifier, level: Float = 1f, color: Color = Color(0xFFFFC56B), off: Color = Color(0xFF8A86A8)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val l = level.coerceIn(0f, 1f)
        val c = Offset(w / 2, h * 0.42f)
        val r = w * 0.3f
        if (l > 0f) drawCircle(color.copy(alpha = 0.25f * l), r * 1.7f, c)
        val fill = Color(
            red = off.red + (color.red - off.red) * l,
            green = off.green + (color.green - off.green) * l,
            blue = off.blue + (color.blue - off.blue) * l,
        )
        drawCircle(fill, r, c)
        drawRoundRectBase(fill, w, h)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRoundRectBase(color: Color, w: Float, h: Float) {
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.38f, h * 0.70f),
        size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.16f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.05f),
    )
}
