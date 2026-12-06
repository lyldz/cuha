package com.lyldz.cuha

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyldz.cuha.ui.GameScreen
import com.lyldz.cuha.ui.GameUiEffect
import com.lyldz.cuha.ui.GameViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val scheme = darkColorScheme(
            primary = Color(0xFFD4AF37),
            onPrimary = Color(0xFF0A110F),
            surface = Color(0xFF0E1715),
            onSurface = Color(0xFFF3EFE6),
            background = Color(0xFF0A110F)
        )

        setContent {
            val uiState by viewModel.state.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        is GameUiEffect.LaunchIntent -> runCatching {
                            startActivity(effect.intent)
                        }
                    }
                }
            }

            MaterialTheme(colorScheme = scheme) {
                GameScreen(uiState = uiState, viewModel = viewModel)
            }
        }
    }
}
