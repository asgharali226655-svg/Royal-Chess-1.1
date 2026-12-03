package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.core.voice.VoiceChatManager
import com.example.navigation.RoyalChessApp
import com.example.ui.theme.RoyalChessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            )
        )
        setContent {
            RoyalChessTheme(darkTheme = false) {
                RoyalChessApp()
            }
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            VoiceChatManager.destroyEngineOnAppExit(applicationContext)
        }
        super.onDestroy()
    }
}
