package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.app.configureAppCheck
import com.example.ui.StudioScreen
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.ZhernusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls
        configureAppCheck(this, intent)

        // STEP 2: Enable dark edge-to-edge broadcast studio chrome
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(StudioObsidian.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color(0xFF0D131F).toArgb())
        )

        // STEP 3: Mount RTL Kurdish Sorani Studio UI
        setContent {
            ZhernusTheme {
                StudioScreen()
            }
        }
    }
}
