package com.tareas.diarias.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2E5E8C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4F8),
    onPrimaryContainer = Color(0xFF0B2740),
    secondary = Color(0xFF4F6B5C),
    secondaryContainer = Color(0xFFD5EADB),
    onSecondaryContainer = Color(0xFF10261A),
    tertiary = Color(0xFFB0643A),
    tertiaryContainer = Color(0xFFFFE0CF),
    onTertiaryContainer = Color(0xFF3A1A06),
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F3F8),
    surfaceContainer = Color(0xFFEAEEF4),
    surfaceContainerHigh = Color(0xFFE3E8EF),
    surfaceContainerHighest = Color(0xFFDDE3EA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9CC7F0),
    onPrimary = Color(0xFF00325A),
    primaryContainer = Color(0xFF1B4A73),
    onPrimaryContainer = Color(0xFFD3E4F8),
    secondary = Color(0xFFB4CDBE),
    secondaryContainer = Color(0xFF374E41),
    onSecondaryContainer = Color(0xFFD5EADB),
    tertiary = Color(0xFFFFB68F),
    tertiaryContainer = Color(0xFF6E3A17),
    onTertiaryContainer = Color(0xFFFFE0CF),
    background = Color(0xFF111418),
    surface = Color(0xFF111418),
    surfaceContainerLowest = Color(0xFF0C0F12),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF272A2F),
    surfaceContainerHighest = Color(0xFF32353A),
)

@Composable
fun TareasTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}

/** Colores para tareas e integrantes. */
val PALETTE = listOf(
    Color(0xFF2E7BCF), // azul
    Color(0xFF2E9E6B), // verde
    Color(0xFFE08A1E), // naranja
    Color(0xFFD64560), // rojo
    Color(0xFF8E5BD0), // violeta
    Color(0xFF1FA3A8), // turquesa
    Color(0xFFC9A400), // mostaza
    Color(0xFFD45FA8), // rosa
    Color(0xFF6D7B8A), // gris
    Color(0xFF8A5A3C), // marrón
)

fun paletteColor(i: Int): Color = PALETTE[Math.floorMod(i, PALETTE.size)]
