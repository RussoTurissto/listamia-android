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
