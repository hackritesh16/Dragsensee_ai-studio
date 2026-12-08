package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.core.firebase.configureAppCheck
import com.example.ui.navigation.DragSenseAppRoot
import com.example.ui.theme.DragSenseTheme
import com.example.ui.theme.VoidObsidian

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable full edge-to-edge dark aurora system bars
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // STEP 3: Mount auth-gated Compose UI
        setContent {
            DragSenseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = VoidObsidian
                ) {
                    DragSenseAppRoot()
                }
            }
        }
    }
}
