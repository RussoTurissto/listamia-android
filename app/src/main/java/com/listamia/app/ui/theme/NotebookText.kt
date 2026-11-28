package com.listamia.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.listamia.app.R

private val Handwriting = FontFamily(Font(R.font.caveat))
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val BoldHandwriting = FontFamily(Font(R.font.caveat, weight = FontWeight.Bold,
    variationSettings = FontVariation.Settings(FontVariation.weight(700))))

@Composable
fun NotebookHeading(text: String, modifier: Modifier = Modifier) {
    val handwritten = LocalAppearance.current.headingFont == DiaryFont.HANDWRITTEN
    Text(text, modifier, style = MaterialTheme.typography.titleLarge,
        fontFamily = if (handwritten) BoldHandwriting else FontFamily.Serif,
        fontWeight = FontWeight.Bold, fontSize = if (handwritten) 26.sp else 22.sp,
        lineHeight = if (handwritten) 32.sp else 28.sp, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun notebookInk(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (LocalAppearance.current.ink) {
        InkChoice.DEFAULT -> MaterialTheme.colorScheme.onSurface
        InkChoice.BLUE -> if (dark) Color(0xFFB2D3FF) else Color(0xFF234F83)
        InkChoice.GREEN -> if (dark) Color(0xFFB0E0B9) else Color(0xFF28603A)
        InkChoice.BURGUNDY -> if (dark) Color(0xFFF5B2C7) else Color(0xFF852B49)
        InkChoice.VIOLET -> if (dark) Color(0xFFD6BFFF) else Color(0xFF65408C)
    }
}

@Composable
fun notebookTextStyle(base: TextStyle): TextStyle {
    val handwritten = LocalAppearance.current.font == DiaryFont.HANDWRITTEN
    val notebook = LocalAppearance.current.style == DiaryStyle.NOTEBOOK
    val fontSize = if (base.fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) 16.sp else base.fontSize
    return if (handwritten) base.copy(fontFamily = Handwriting, fontSize = fontSize * 1.25f,
        lineHeight = fontSize * 1.65f, color = notebookInk())
    else if (notebook) base.copy(lineHeight = fontSize * 1.5f, color = notebookInk())
    else base.copy(color = notebookInk())
}

@Composable
private fun Modifier.paperRules(fillBlankLines: Boolean = false, layout: () -> TextLayoutResult?): Modifier {
    val appearance = LocalAppearance.current
    if (appearance.style != DiaryStyle.NOTEBOOK) return this
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    return drawBehind {
        if (appearance.paperTexture) {
            val step = 9.dp.toPx().coerceAtLeast(1f)
            var y = step / 2
            while (y < size.height) {
                var x = if ((y / step).toInt() % 2 == 0) step / 2 else step
                while (x < size.width) {
                    drawCircle(color.copy(alpha = 0.055f), 0.55.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        val result = layout()
        if (appearance.paper !in setOf(PaperChoice.PLAIN, PaperChoice.WATERCOLOR, PaperChoice.BOTANICAL, PaperChoice.PARCHMENT) && result != null) {
            // Use measured line bottoms, below descenders, rather than fixed pixels.
            val rule = color.copy(alpha = 0.22f)
            val step = (if (result.lineCount > 1) result.getLineBottom(1) - result.getLineBottom(0)
                else if (result.lineCount == 1) result.getLineBottom(0) - result.getLineTop(0)
                else 24.dp.toPx()).coerceAtLeast(8.dp.toPx())
            fun horizontal(y: Float) {
                if (y in 0f..size.height) {
                    if (appearance.paper == PaperChoice.DOTS) {
                        var x = 3.dp.toPx()
                        while (x < size.width) { drawCircle(rule, 0.9.dp.toPx(), Offset(x,y)); x += 7.dp.toPx() }
                    } else drawLine(rule, Offset(0f, y), Offset(size.width, y), 0.7.dp.toPx())
                }
            }
            for (i in 0 until result.lineCount) horizontal(result.getLineBottom(i) - 0.5.dp.toPx())
            if (fillBlankLines && result.lineCount > 0) {
                var y = result.getLineBottom(result.lineCount - 1) - 0.5.dp.toPx() + step
                while (y < size.height) { horizontal(y); y += step }
            }
            if (appearance.paper == PaperChoice.GRID) {
                var x = step
                while (x < size.width) {
                    drawLine(color.copy(alpha = 0.11f), Offset(x, 0f), Offset(x, size.height), 0.7.dp.toPx())
                    x += step
                }
            }
        }
    }
}

@Composable
fun NotebookText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge,
    maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(text, modifier.paperRules { layout }, style = notebookTextStyle(style),
        maxLines = maxLines, overflow = overflow, onTextLayout = { layout = it })
}

@Composable
fun NotebookNoteField(value: String, onValueChange: (String) -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val style = notebookTextStyle(MaterialTheme.typography.bodyLarge)
    val placeholder = "Запиши мысли, идеи или итоги дня…"
    if (LocalAppearance.current.style != DiaryStyle.NOTEBOOK) {
        OutlinedTextField(value, onValueChange, modifier = modifier, enabled = enabled, textStyle = style,
            minLines = 4, placeholder = { Text(placeholder) })
        return
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface) {
        BasicTextField(value, onValueChange, modifier = modifier.diarySheet().padding(12.dp), enabled = enabled,
            textStyle = style, cursorBrush = SolidColor(notebookInk()), minLines = 4,
            onTextLayout = { layout = it },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().paperRules(fillBlankLines = true) { layout }) {
                    if (value.isEmpty()) Text(placeholder, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    inner()
                }
            })
    }
}
