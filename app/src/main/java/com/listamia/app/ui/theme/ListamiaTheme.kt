package com.listamia.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Paper = Color(0xFFF8F2E6)
val Ink = Color(0xFF332B28)
val MutedInk = Color(0xFF76685D)
val Leather = Color(0xFF734C3C)
val CardPaper = Color(0xFFFFFBF3)

private val ListamiaColors = lightColorScheme(
    primary = Leather,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBD8C6),
    onPrimaryContainer = Ink,
    secondary = Leather,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBD8C6),
    onSecondaryContainer = Ink,
    tertiary = MutedInk,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9DDD0),
    onTertiaryContainer = Ink,
    outline = MutedInk,
    outlineVariant = Color(0xFFD9CBBE),
    surfaceVariant = Color(0xFFF0E5D8),
    surfaceTint = Leather,
    surfaceContainer = CardPaper,
    surfaceContainerHigh = Color(0xFFF3E8DA),
    surfaceContainerHighest = Color(0xFFEDE0D1),
    surfaceContainerLow = CardPaper,
    surfaceContainerLowest = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = CardPaper,
    onSurface = Ink,
    onSurfaceVariant = MutedInk,
)

@Composable
fun ListamiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ListamiaColors,
        content = content,
    )
}
