package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.MainScreen
import com.example.ui.theme.ControlDeVentasTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsForLanguage
import com.example.ui.viewmodel.SalesViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        setContent {
            val salesViewModel: SalesViewModel = viewModel()
            val uiState by salesViewModel.uiState.collectAsStateWithLifecycle()
            val isDarkTheme = uiState.isDarkTheme
            val appStrings = stringsForLanguage(uiState.language)

            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.BLACK),
                        navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            Color.parseColor("#F4F6F9"),
                            Color.parseColor("#E2E8F0")
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            Color.parseColor("#F4F6F9"),
                            Color.parseColor("#E2E8F0")
                        )
                    )
                }
            }

            ControlDeVentasTheme(darkTheme = isDarkTheme) {
                val baseDensity = LocalDensity.current
                val scaledDensity = Density(
                    density = baseDensity.density * uiState.uiScale,
                    fontScale = baseDensity.fontScale * uiState.uiScale
                )
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalAppStrings provides appStrings
                ) {
                    MainScreen(viewModel = salesViewModel)
                }
            }
        }
    }
}
