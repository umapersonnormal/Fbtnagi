package com.camfbt.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Cores do tema escuro do CamFBT. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD1FF),
    onPrimary = Color(0xFF00344A),
    secondary = Color(0xFFFFB347),
    onSecondary = Color(0xFF3A2400),
    background = Color(0xFF0F1115),
    onBackground = Color(0xFFE3E6EC),
    surface = Color(0xFF171A21),
    onSurface = Color(0xFFE3E6EC),
    surfaceVariant = Color(0xFF222733),
    onSurfaceVariant = Color(0xFFB8BFCC),
    error = Color(0xFFFF6B6B),
)

/** Cor dos registros de aviso. */
val WarnColor = Color(0xFFFFC857)

/** Cor de "deu certo". */
val OkColor = Color(0xFF6BE38A)

/** Aplica o tema escuro em todo o app. */
@Composable
fun CamFbtTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
