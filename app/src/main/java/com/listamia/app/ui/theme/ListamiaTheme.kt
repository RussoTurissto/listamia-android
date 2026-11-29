package com.listamia.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightPaper = Color(0xFFF8F2E6)
private val Ink = Color(0xFF332B28)
private val LightMutedInk = Color(0xFF76685D)
private val Leather = Color(0xFF734C3C)
private val LightCardPaper = Color(0xFFFFFBF3)

val Paper: Color @Composable get() = MaterialTheme.colorScheme.background
val MutedInk: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val CardPaper: Color @Composable get() = MaterialTheme.colorScheme.surface

enum class ThemeChoice { LIGHT, DARK, SYSTEM }
enum class DensityChoice { COMPACT, COMFORTABLE }
enum class DiaryStyle { CLASSIC, NOTEBOOK }
enum class PaperChoice { LINED, VINTAGE, MARGIN, GRID, DOTS, WATERCOLOR, SPIRAL, BOTANICAL, PARCHMENT, PLAIN }
enum class HeaderChoice { NONE, MOUNTAINS, LAKE, LAVENDER, SAKURA, COAST, STARS, AUTUMN, LIBRARY, JAPANESE, GOLD }
enum class HeaderHeight { COMPACT, STANDARD, LARGE }
enum class InkChoice { DEFAULT, BLUE, GREEN, BURGUNDY, VIOLET }
enum class DiaryFont { PRINT, HANDWRITTEN }
enum class HeadingColorMode { UNIFORM, IMPORTANCE, INDIVIDUAL }
enum class HeadingSection(val label: String, val suggested: Int) {
    PRIORITY("Приоритетные", 0xFFA43737.toInt()), WORK("Работа", 0xFF315C91.toInt()),
    PERSONAL("Личные", 0xFF36734C.toInt()), NOTES("Заметки дня", 0xFF79509A.toInt())
}
data class Appearance(val theme: ThemeChoice = ThemeChoice.LIGHT, val density: DensityChoice = DensityChoice.COMPACT, val style: DiaryStyle = DiaryStyle.CLASSIC, val paper: PaperChoice = PaperChoice.LINED, val ink: InkChoice = InkChoice.DEFAULT, val paperTexture: Boolean = true, val animations: Boolean = true, val font: DiaryFont = DiaryFont.PRINT, val headingFont: DiaryFont = DiaryFont.PRINT, val header: HeaderChoice = HeaderChoice.MOUNTAINS, val headerHeight: HeaderHeight = HeaderHeight.COMPACT,
    val headingColorMode: HeadingColorMode = HeadingColorMode.UNIFORM,
    val headingColor: Int? = null, val priorityColor: Int? = null, val workColor: Int? = null,
    val personalColor: Int? = null, val notesColor: Int? = null) {
    fun sectionColor(section: HeadingSection): Int? = when(section) {
        HeadingSection.PRIORITY -> priorityColor; HeadingSection.WORK -> workColor
        HeadingSection.PERSONAL -> personalColor; HeadingSection.NOTES -> notesColor
    }
    fun withSectionColor(section: HeadingSection, color: Int?): Appearance = when(section) {
        HeadingSection.PRIORITY -> copy(priorityColor = color); HeadingSection.WORK -> copy(workColor = color)
        HeadingSection.PERSONAL -> copy(personalColor = color); HeadingSection.NOTES -> copy(notesColor = color)
    }
}

val LocalAppearance = staticCompositionLocalOf { Appearance() }

data class DiarySpacing(val gap: androidx.compose.ui.unit.Dp, val card: androidx.compose.ui.unit.Dp, val horizontal: androidx.compose.ui.unit.Dp)
val LocalDiarySpacing = staticCompositionLocalOf { DiarySpacing(6.dp, 14.dp, 16.dp) }

private val ListamiaColors = lightColorScheme(
    primary = Leather,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBD8C6),
    onPrimaryContainer = Ink,
    secondary = Leather,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBD8C6),
    onSecondaryContainer = Ink,
    tertiary = LightMutedInk,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9DDD0),
    onTertiaryContainer = Ink,
    outline = LightMutedInk,
    outlineVariant = Color(0xFFD9CBBE),
    surfaceVariant = Color(0xFFF0E5D8),
    surfaceTint = Leather,
    surfaceContainer = LightCardPaper,
    surfaceContainerHigh = Color(0xFFF3E8DA),
    surfaceContainerHighest = Color(0xFFEDE0D1),
    surfaceContainerLow = LightCardPaper,
    surfaceContainerLowest = Color.White,
    background = LightPaper,
    onBackground = Ink,
    surface = LightCardPaper,
    onSurface = Ink,
    onSurfaceVariant = LightMutedInk,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE7BBA0), onPrimary = Color(0xFF38251C),
    primaryContainer = Color(0xFF604333), onPrimaryContainer = Color(0xFFFFE3CE),
    secondary = Color(0xFFD6C0AD), onSecondary = Color(0xFF362B23),
    secondaryContainer = Color(0xFF49392E), onSecondaryContainer = Color(0xFFFFE3CE),
    tertiary = Color(0xFFD7C8B0), onTertiary = Color(0xFF342D23),
    tertiaryContainer = Color(0xFF514739), onTertiaryContainer = Color(0xFFF6E6CF),
    background = Color(0xFF211C19), onBackground = Color(0xFFF2E8DC),
    surface = Color(0xFF302823), onSurface = Color(0xFFF2E8DC),
    onSurfaceVariant = Color(0xFFCDBCAF), surfaceVariant = Color(0xFF433830),
    outline = Color(0xFFAA9586), outlineVariant = Color(0xFF69594D),
    surfaceTint = Color(0xFFE7BBA0),
    surfaceContainerLowest = Color(0xFF1A1613), surfaceContainerLow = Color(0xFF29221E),
    surfaceContainer = Color(0xFF302823), surfaceContainerHigh = Color(0xFF3A302A),
    surfaceContainerHighest = Color(0xFF473A32),
)

@Composable
fun ListamiaTheme(appearance: Appearance = Appearance(), content: @Composable () -> Unit) {
    val dark = when (appearance.theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    }
    val spacing = if (appearance.density == DensityChoice.COMPACT)
        DiarySpacing(4.dp, 10.dp, 12.dp) else DiarySpacing(12.dp, 18.dp, 20.dp)
    CompositionLocalProvider(LocalDiarySpacing provides spacing, LocalAppearance provides appearance) {
        val shapes = if (appearance.style == DiaryStyle.NOTEBOOK)
            Shapes(extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(14.dp),
                medium = RoundedCornerShape(8.dp), large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(16.dp))
        else Shapes(extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(14.dp))
        val base = if (dark) DarkColors else ListamiaColors
        val paper = paperColor(appearance.paper, dark)
        val scheme = if (appearance.style == DiaryStyle.NOTEBOOK) base.copy(surface = paper, surfaceContainerLow = paper, surfaceContainer = paper) else base
        val typography = Typography().let { it.copy(labelLarge = it.labelLarge.copy(textAlign = TextAlign.Center)) }
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
    }
}
