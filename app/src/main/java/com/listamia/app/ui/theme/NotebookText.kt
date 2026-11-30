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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import kotlin.math.ceil
import com.listamia.app.R

private val Handwriting = FontFamily(Font(R.font.caveat))
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val BoldHandwriting = FontFamily(Font(R.font.caveat, weight = FontWeight.Bold,
    variationSettings = FontVariation.Settings(FontVariation.weight(700))))

// Preserve the selected hue where possible; darken or lighten only enough to reach 4.5:1.
fun readableHeadingColor(preferred: Color, background: Color): Color {
    fun ratio(c: Color): Float {
        val a = c.luminance(); val b = background.luminance()
        return (maxOf(a,b)+.05f)/(minOf(a,b)+.05f)
    }
    if (ratio(preferred)>=4.5f) return preferred
    val target = if (ratio(Color.Black) >= ratio(Color.White)) Color.Black else Color.White
    var lo = 0f; var hi = 1f
    repeat(12) { val mid = (lo+hi)/2f; if (ratio(lerp(preferred,target,mid)) >= 4.5f) hi=mid else lo=mid }
    return lerp(preferred,target,hi)
}

@Composable
fun headingColor(section: HeadingSection?): Color {
    val a = LocalAppearance.current
    val scheme = MaterialTheme.colorScheme
    val raw = when(a.headingColorMode) {
        HeadingColorMode.UNIFORM -> a.headingColor
        HeadingColorMode.IMPORTANCE -> section?.suggested ?: a.headingColor
        HeadingColorMode.INDIVIDUAL -> if (section == null) a.headingColor else a.sectionColor(section)
    }
    return readableHeadingColor(raw?.let { Color(it) } ?: scheme.onSurface, scheme.surface)
}

@Composable
fun notebookHeadingStyle(): TextStyle {
    val handwritten = LocalAppearance.current.headingFont == DiaryFont.HANDWRITTEN
    return MaterialTheme.typography.titleLarge.copy(
        fontFamily = if (handwritten) BoldHandwriting else FontFamily.Serif,
        fontWeight = FontWeight.Bold, fontSize = if (handwritten) 24.sp else 22.sp,
        lineHeight = if (handwritten) 28.sp else 27.sp)
}

@Composable
fun NotebookHeading(text: String, modifier: Modifier = Modifier, section: HeadingSection? = HeadingSection.entries.firstOrNull { it.label == text }, overrideColor:Color?=null) {
    Text(text, modifier.fillMaxWidth().notebookRows(LocalNotebookPitch.current, true),
        style = alignedStyle(notebookHeadingStyle()), color = overrideColor?:headingColor(section))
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
    val localized=base.copy(localeList=LocaleList("ru-RU,en-US"),hyphens=Hyphens.Auto,lineBreak=LineBreak.Paragraph)
    return if (handwritten) localized.copy(fontFamily = Handwriting, fontSize = fontSize * 1.25f,
        lineHeight = fontSize * 1.45f, color = notebookInk())
    else if (notebook) localized.copy(lineHeight = fontSize * 1.35f, color = notebookInk())
    else localized.copy(color = notebookInk())
}

@Composable
fun alignedStyle(style: TextStyle): TextStyle {
    val pitch = LocalNotebookPitch.current
    if (pitch <= 0) return style
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val height = remember(style, pitch, density, measurer) {
        val measured = measurer.measure("Приоритетные Уруру gjpq", style = style.copy(
            lineHeight = TextUnit.Unspecified, platformStyle = PlatformTextStyle(includeFontPadding = false)))
        val natural = measured.size.height.coerceAtLeast(1)
        with(density) { (((natural + pitch - 1) / pitch) * pitch).toFloat().toSp() }
    }
    return style.copy(lineHeight = height, platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.Both))
}

@Composable
fun NotebookMeta(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelSmall) {
    val pitch = LocalNotebookPitch.current
    Text(text, modifier.notebookRows(pitch, true), style = alignedStyle(style), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun NotebookPlaceholder(text: String, modifier: Modifier = Modifier) {
    NotebookMeta(text, modifier.fillMaxWidth(), MaterialTheme.typography.bodyMedium)
}

@Composable
fun RichNotebookText(text:String,modifier:Modifier=Modifier,style:TextStyle=MaterialTheme.typography.bodyLarge,
    maxLines:Int=Int.MAX_VALUE,overflow:TextOverflow=TextOverflow.Clip){
    val doc=remember(text){com.listamia.app.domain.RichText.decode(text)}
    Text(com.listamia.app.ui.text.richAnnotated(doc,MaterialTheme.colorScheme.tertiaryContainer,MaterialTheme.colorScheme.primary,true),
        modifier.notebookRows(LocalNotebookPitch.current,true),style=alignedStyle(notebookTextStyle(style)),
        color=notebookInk(),maxLines=maxLines,overflow=overflow)
}

@Composable
fun NotebookText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge,
    maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip, color: Color = Color.Unspecified) {
    val ink = if (color == Color.Unspecified) notebookInk() else color
    Text(text, modifier.notebookRows(LocalNotebookPitch.current, true), style = alignedStyle(notebookTextStyle(style)),
        color = ink, maxLines = maxLines, overflow = overflow)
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
    NotebookPage(modifier.fillMaxWidth()) {
        val aligned = alignedStyle(style)
        BasicTextField(value, onValueChange, modifier = Modifier.fillMaxWidth().notebookRows(LocalNotebookPitch.current, true),
            enabled = enabled, textStyle = aligned, cursorBrush = SolidColor(notebookInk()), minLines = 4,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) Text(placeholder, style = aligned.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    inner()
                }
            })
    }
}

/** Same bundled typeface and weight as the settings footer. */
@Composable
fun BrandWordmark(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary,
    fontSize: TextUnit = 24.sp, text: String = "Листамия") {
    Text(text, modifier, fontFamily = Handwriting, fontWeight = FontWeight.Bold,
        fontSize = fontSize, color = color, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        maxLines = 1, overflow = TextOverflow.Clip, softWrap = false)
}
