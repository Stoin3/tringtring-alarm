package com.tringtring.alarm.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.tringtring.alarm.ui.navigation.TringAppRoot
import com.tringtring.alarm.ui.theme.TringTheme
import com.tringtring.alarm.ui.theme.applyThemeToWindow
import com.tringtring.alarm.ui.theme.currentAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Meteen de juiste systeembalken en achtergrond voor het gekozen thema; TringTheme houdt
        // dit daarna live bij als het thema verandert.
        applyThemeToWindow(currentAppTheme())
        super.onCreate(savedInstanceState)
        setContent {
            TringTheme {
                TringAppRoot()
            }
        }
    }
}
