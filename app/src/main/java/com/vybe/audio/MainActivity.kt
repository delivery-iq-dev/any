package com.vybe.audio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import com.vybe.audio.core.designsystem.ArtworkColorExtractor
import com.vybe.audio.core.designsystem.VybeTheme
import com.vybe.audio.core.model.VybeThemeMode
import com.vybe.audio.ui.VybeAppShell
import com.vybe.audio.ui.VybeViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val viewModel: VybeViewModel = hiltViewModel()
            val prefs by viewModel.preferences.collectAsState()
            val playback by viewModel.playbackState.collectAsState()

            var dominantColor by remember { mutableStateOf<Color?>(null) }
            LaunchedEffect(playback.currentTrack?.artworkUri, prefs.themeMode) {
                dominantColor = if (prefs.themeMode == VybeThemeMode.DYNAMIC_ARTWORK) {
                    ArtworkColorExtractor.extractDominantColor(this@MainActivity, playback.currentTrack?.artworkUri)
                } else null
            }

            VybeTheme(
                themeMode = prefs.themeMode,
                customTheme = prefs.customTheme,
                dynamicDominantColor = dominantColor,
                animationDurationMs = (350 * prefs.animationIntensity.durationScale).toInt().coerceAtLeast(80)
            ) {
                VybeAppShell(
                    viewModel = viewModel,
                    dynamicAmbientColor = dominantColor
                )
            }
        }
    }
}
