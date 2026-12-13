package com.tringtring.alarm.ui.ringing

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Vensterinstellingen voor wekker- en wake-up-schermen: tonen boven het vergrendelscherm,
 * scherm aanzetten en aanhouden, edge-to-edge en immersive (systeembalken verborgen).
 */
internal fun ComponentActivity.setupAlarmWindow() {
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    enableEdgeToEdge()
    hideSystemBars()
}

internal fun ComponentActivity.hideSystemBars() {
    WindowCompat.getInsetsController(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
internal fun RingingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFFC26B),
            onPrimary = Color(0xFF2A1636),
            secondary = Color(0xFF8B7CFF),
            background = Color(0xFF14122B),
            surface = Color(0xFF1E1B4B),
        ),
        typography = com.tringtring.alarm.ui.theme.TringTypography,
        content = content,
    )
}
