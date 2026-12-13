package com.tringtring.alarm.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tringtring.alarm.ui.navigation.TringAppRoot
import com.tringtring.alarm.ui.theme.TringTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TringTheme {
                TringAppRoot()
            }
        }
    }
}
