package com.example.myqiblaprayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myqiblaprayer.ui.MyQiblaApp
import com.example.myqiblaprayer.ui.PrayerViewModel
import com.example.myqiblaprayer.ui.theme.AppThemePalette
import com.example.myqiblaprayer.ui.theme.MyQiblaPrayerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars(AppThemePalette.EMERALD_GOLD)
        setContent {
            val prayerViewModel: PrayerViewModel = viewModel()
            val state = prayerViewModel.uiState.collectAsStateWithLifecycle().value
            val palette = state.theme
            SideEffect { applySystemBars(palette) }
            MyQiblaPrayerTheme(palette) {
                MyQiblaApp(prayerViewModel = prayerViewModel)
            }
        }
    }

    private fun applySystemBars(palette: AppThemePalette) {
        val scrim = palette.background.toArgb()
        val style = if (palette.isDark) {
            SystemBarStyle.dark(scrim)
        } else {
            SystemBarStyle.light(scrim, scrim)
        }
        enableEdgeToEdge(
            statusBarStyle = style,
            navigationBarStyle = style,
        )
        window.decorView.setBackgroundColor(scrim)
    }
}
