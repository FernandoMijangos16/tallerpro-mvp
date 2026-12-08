package com.tallerpro.app.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta "madera": café como color principal, verde para disponible, rojo para vencido.
private val Light = lightColorScheme(
    primary = Color(0xFF8D5524), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCC2), onPrimaryContainer = Color(0xFF2E1500),
    secondary = Color(0xFF5D6B3A), onSecondary = Color.White,
    error = Color(0xFFBA1A1A), background = Color(0xFFFFFBF8), surface = Color(0xFFFFFBF8),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB77C), onPrimary = Color(0xFF4C2700),
    primaryContainer = Color(0xFF6C3B0E), onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFC3D399),
)

@Composable
fun TallerProTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
