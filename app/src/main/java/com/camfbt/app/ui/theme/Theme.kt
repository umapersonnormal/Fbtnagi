package com.camfbt.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Tema minimalista: preto, branco e cinzas. Cor só quando significa algo
 * (verde = enviando, vermelho = erro, âmbar = aviso; azul/laranja = lados do corpo).
 */

/** Fundo. */
val Ink = Color(0xFF0A0A0A)

/** Superfícies discretas (campo de texto, área da câmera). */
val Surface1 = Color(0xFF131313)

/** Superfície selecionada (opção escolhida). */
val Surface2 = Color(0xFF1F1F1F)

/** Linha fina de separação e contornos. */
val Hairline = Color(0xFF2A2A2A)

/** Texto principal. */
val Paper = Color(0xFFEDEDED)

/** Texto secundário. */
val Muted = Color(0xFF8C8C8C)

/** Texto apagado / desativado. */
val Faint = Color(0xFF555555)

/** Estado "funcionando / enviando". */
val OkColor = Color(0xFF7BD88F)

/** Avisos. */
val WarnColor = Color(0xFFE0B354)

/** Erros. */
val ErrorColor = Color(0xFFFF6B5B)

private val Colors = darkColorScheme(
    primary = Paper,
    onPrimary = Ink,
    primaryContainer = Surface2,
    onPrimaryContainer = Paper,
    secondary = Paper,
    onSecondary = Ink,
    secondaryContainer = Surface2,
    onSecondaryContainer = Paper,
    tertiary = Paper,
    onTertiary = Ink,
    background = Ink,
    onBackground = Paper,
    surface = Ink,
    onSurface = Paper,
    surfaceVariant = Surface1,
    onSurfaceVariant = Muted,
    surfaceContainer = Surface1,
    surfaceContainerLow = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface2,
    outline = Hairline,
    outlineVariant = Hairline,
    error = ErrorColor,
    onError = Ink,
    inverseSurface = Paper,
    inverseOnSurface = Ink,
)

private val Base = Typography()

private val AppTypography = Base.copy(
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = (-0.2).sp),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.Medium),
    bodyLarge = Base.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = Base.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = Base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelSmall = Base.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Medium),
)

/** Estilo dos números ao vivo (FPS, latência...): monoespaçado, para não "pular" quando muda. */
val NumberStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Normal, color = Paper)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

/** Aplica o tema em todo o app. */
@Composable
fun CamFbtTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, shapes = AppShapes, content = content)
}
