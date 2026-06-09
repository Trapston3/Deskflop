package com.deskflop.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.deskflop.app.presentation.navigation.AppNavigation
import com.deskflop.app.presentation.theme.DeskflopTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity host for the entire Deskflop Compose UI.
 *
 * Edge-to-edge rendering is enabled so the trackpad surface can extend
 * under system bars for a fully immersive experience.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            DeskflopTheme {
                AppNavigation()
            }
        }
    }
}
