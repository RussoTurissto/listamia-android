package com.listamia.app.ui.theme

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Paint as BitmapPaint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.layout.LastBaseline
import kotlin.math.ceil
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.testTag
import kotlin.random.Random

// Offline photographic headers and resolution-independent paper details.
fun paperColor(choice: PaperChoice, dark: Boolean): Color {
    val light = when(choice) {
        PaperChoice.LINED -> 0xFFF9F1DE; PaperChoice.VINTAGE -> 0xFFEFE1C0
        PaperChoice.MARGIN -> 0xFFF7F1E6; PaperChoice.GRID -> 0xFFF1F2E8
        PaperChoice.DOTS -> 0xFFF8F6EE; PaperChoice.WATERCOLOR -> 0xFFF8F0DC
        PaperChoice.SPIRAL -> 0xFFF8EEDC; PaperChoice.BOTANICAL -> 0xFFF2F0EA
        PaperChoice.PARCHMENT -> 0xFFEAD7B3; PaperChoice.PLAIN -> 0xFFFBF3E3
    }
    val night = when(choice) {
        PaperChoice.LINED -> 0xFF32291F; PaperChoice.VINTAGE -> 0xFF3C2C22
        PaperChoice.MARGIN -> 0xFF30292A; PaperChoice.GRID -> 0xFF27312F
        PaperChoice.DOTS -> 0xFF30312E; PaperChoice.WATERCOLOR -> 0xFF352E25
        PaperChoice.SPIRAL -> 0xFF342C24; PaperChoice.BOTANICAL -> 0xFF2D3031
        PaperChoice.PARCHMENT -> 0xFF423126; PaperChoice.PLAIN -> 0xFF292A2B
    }
    return Color(if (dark) night else light)
}

// Old enum names remain stable so that preferences from 0.6.1 continue to load.
val PaperChoice.hasRules: Boolean get() = this !in setOf(PaperChoice.PLAIN, PaperChoice.BOTANICAL)

// Shared pixel pitch: both drawing and measurement use the same rounded value.
val LocalNotebookPitch = staticCompositionLocalOf { 0 }
val LocalNotebookInset = staticCompositionLocalOf { 0 }
data class NotebookGrid(val pitch: Int, val inset: Int)

// A ruled line must accommodate the actual font metrics, including ascenders and
// descenders of both Cyrillic and Latin. Graph paper keeps physically square cells.
@Composable
fun notebookGrid(choice: PaperChoice = LocalAppearance.current.paper): NotebookGrid {
    val density = LocalDensity.current
    if (choice == PaperChoice.GRID || choice == PaperChoice.DOTS)
        return NotebookGrid(with(density) { 8.dp.roundToPx().coerceAtLeast(1) }, 0)
    val typography = MaterialTheme.typography
    val styles = listOf(notebookHeadingStyle(), notebookTextStyle(typography.bodyLarge),
        typography.bodyMedium, typography.labelSmall, typography.bodySmall)
    val measurer = rememberTextMeasurer()
    var ascent = 0
    var descent = 0
    for (style in styles) {
        val measured = measurer.measure("Приоритетные Уруру gjpq", style = style.copy(
            lineHeight = TextUnit.Unspecified, platformStyle = PlatformTextStyle(includeFontPadding = false)))
        ascent = maxOf(ascent, ceil(measured.firstBaseline).toInt())
        descent = maxOf(descent, ceil(measured.size.height - measured.firstBaseline).toInt())
    }
    val pad = with(density) { 1.dp.roundToPx().coerceAtLeast(1) }
    val inset = descent + pad
    return NotebookGrid(maxOf(with(density) { 24.dp.roundToPx() }, ascent + inset + pad), inset)
}

@Composable
fun notebookPitch(choice: PaperChoice = LocalAppearance.current.paper): Int = notebookGrid(choice).pitch

@Composable
fun Modifier.diarySheet(choice: PaperChoice = LocalAppearance.current.paper, preview: Boolean = false): Modifier {
    val a = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val paper = paperColor(choice, dark)
    val ink = colors.onSurface
    val grid = notebookGrid(choice)
    val pitch = grid.pitch
    if (!preview && a.style != DiaryStyle.NOTEBOOK) return this
    return shadow(3.dp, RoundedCornerShape(2.dp), clip = false).clip(RoundedCornerShape(2.dp)).drawWithCache {
        val w = size.width; val h = size.height
        val edge = 7.dp.toPx().coerceAtMost(w / 5f)
        val random = Random(407 + choice.ordinal)
        val fiber = Array(950) { floatArrayOf(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat()) }
        val edgeColor = if (dark) Color.Black else Color(0xFF806D55)
        onDrawBehind {
            drawRect(paper)
            // Fine, irregular paper fibers; no fixed dot pattern or bitmap stretching.
            if (a.paperTexture) {
                for (f in fiber) {
                    val x = f[0]*w; val y = f[1]*h
                    drawLine(ink.copy(alpha = .025f + .022f*f[2]), Offset(x,y),
                        Offset(x + (f[3]-.5f)*5.dp.toPx(), y + .45.dp.toPx()), .55.dp.toPx())
                }
            }
            drawRect(Brush.horizontalGradient(listOf(edgeColor.copy(alpha=.15f),Color.Transparent), endX=edge))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent,edgeColor.copy(alpha=.12f)), startX=w-edge,endX=w))
            when(choice) {
                PaperChoice.VINTAGE -> {
                    drawRect(Brush.radialGradient(listOf(Color.Transparent,edgeColor.copy(alpha=.16f)),radius=maxOf(w,h)*.65f))
                }
                PaperChoice.MARGIN -> {
                    val x=18.dp.toPx()
                    drawLine(Color(0xFFBA6470).copy(alpha=.52f), Offset(x,0f), Offset(x,h), .85.dp.toPx())
                    drawLine(Color(0xFFBA6470).copy(alpha=.23f), Offset(x+2.dp.toPx(),0f), Offset(x+2.dp.toPx(),h), .55.dp.toPx())
                }
                PaperChoice.SPIRAL -> {
                    // Side-bound notebook: punched openings, dark recess and metallic highlights.
                    var y=26.dp.toPx()
                    val r=4.dp.toPx()
                    val ring=if(dark) Color(0xFFB4B0AA) else Color(0xFF77736C)
                    while(y<h) {
                        drawCircle(Color.Black.copy(alpha=.36f),r,Offset(8.dp.toPx(),y))
                        drawOval(Color.Black.copy(alpha=.30f),Offset(-2.dp.toPx(),y-r+1.dp.toPx()),
                            Size(15.dp.toPx(),2*r),style=Stroke(2.7.dp.toPx()))
                        drawOval(ring,Offset(-2.dp.toPx(),y-r),Size(15.dp.toPx(),2*r),style=Stroke(2.dp.toPx()))
                        drawOval(Color.White.copy(alpha=.5f),Offset(-2.dp.toPx(),y-r-.5.dp.toPx()),
                            Size(15.dp.toPx(),2*r),style=Stroke(.55.dp.toPx()))
                        y+=30.dp.toPx()
                    }
                }
                PaperChoice.BOTANICAL -> {
                    // Dense sketch paper: slight natural grain and a softly pressed edge.
                    drawRect(Brush.horizontalGradient(listOf(edgeColor.copy(alpha=.09f),Color.Transparent),endX=edge*2))
                }
                PaperChoice.PARCHMENT -> {
                    // Bound diary leaf: a gutter shadow and the thin stacked page edges.
                    drawRect(Brush.horizontalGradient(listOf(edgeColor.copy(alpha=.22f),Color.Transparent),endX=16.dp.toPx()))
                    for(i in 1..3) {
                        val x=w-i*1.25.dp.toPx()
                        drawLine(edgeColor.copy(alpha=.21f),Offset(x,0f),Offset(x,h),.55.dp.toPx())
                    }
                }
                PaperChoice.WATERCOLOR -> {
                    // Cream writing pad with subtle tear-off perforations at its upper edge.
                    val r=.7.dp.toPx()
                    var x=8.dp.toPx()
                    while(x<w-8.dp.toPx()){drawCircle(ink.copy(alpha=.20f),r,Offset(x,4.dp.toPx()));x+=4.dp.toPx()}
                }
                else -> Unit
            }
            // The entire sheet has one uninterrupted, square or ruled coordinate system.
            if (choice.hasRules) {
                val step = pitch.toFloat()
                val rule = ink.copy(alpha = if (dark) .19f else .18f)
                val left = if (choice == PaperChoice.SPIRAL || choice == PaperChoice.MARGIN) 24.dp.toPx() else 8.dp.toPx()
                val right = w - 8.dp.toPx()
                var y = step - grid.inset
                while (y < h - 1.dp.toPx()) {
                    if (choice == PaperChoice.DOTS) {
                        var x = left
                        while (x < right) { drawCircle(rule, .65.dp.toPx(), Offset(x,y)); x += step }
                    } else if (right > left) drawLine(rule, Offset(left,y), Offset(right,y), .65.dp.toPx())
                    y += step
                }
                if (choice == PaperChoice.GRID && right > left) {
                    var x = left
                    while (x < right) {
                        drawLine(rule, Offset(x,step), Offset(x,h - (h % step).let { if (it < 1f) step else it }), .65.dp.toPx())
                        x += step
                    }
                }
            }
            // Fine cut edges and a thin page thickness, kept inside this physical sheet.
            val edgeInk = if (dark) Color(0xFFB8A28C) else Color(0xFF8F806A)
            val stroke = .7.dp.toPx()
            drawLine(edgeInk.copy(alpha=.44f), Offset(0f,stroke/2), Offset(w,stroke/2), stroke)
            drawLine(edgeInk.copy(alpha=.48f), Offset(w-stroke/2,0f), Offset(w-stroke/2,h), stroke)
            drawLine(edgeInk.copy(alpha=.53f), Offset(0f,h-stroke/2), Offset(w,h-stroke/2), stroke)
            if (h>3.dp.toPx()) drawLine(edgeInk.copy(alpha=.16f), Offset(2.dp.toPx(),h-2.dp.toPx()), Offset(w-2.dp.toPx(),h-2.dp.toPx()), stroke)

        }
    }
}

// Measure natural content first, then reserve whole rows without clipping or shrinking fonts.
@Composable
fun Modifier.notebookRows(pitch: Int, alignBaseline: Boolean = false): Modifier {
    if (pitch <= 0) return this
    val inset = LocalNotebookInset.current
    return layout { measurable, constraints ->
        val child = measurable.measure(constraints.copy(minHeight = 0))
        val baseline = child[FirstBaseline]
        val target = if (baseline == androidx.compose.ui.layout.AlignmentLine.Unspecified) 0
            else ((baseline + inset + pitch - 1) / pitch) * pitch - inset
        val shift = if (alignBaseline && baseline != androidx.compose.ui.layout.AlignmentLine.Unspecified)
            (target - baseline).coerceAtLeast(0) else 0
        val desired = ((child.height + shift + pitch - 1) / pitch) * pitch
        val height = constraints.constrainHeight(desired)
        val placedY = shift.coerceAtMost((height-child.height).coerceAtLeast(0))
        val lines = mutableMapOf<androidx.compose.ui.layout.AlignmentLine, Int>()
        if (baseline != androidx.compose.ui.layout.AlignmentLine.Unspecified) lines[FirstBaseline] = baseline + placedY
        val last = child[LastBaseline]
        if (last != androidx.compose.ui.layout.AlignmentLine.Unspecified) lines[LastBaseline] = last + placedY
        layout(child.width, height, lines) { child.placeRelative(0, placedY) }
    }
}

@Composable
fun NotebookPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val a = LocalAppearance.current
    if (a.style != DiaryStyle.NOTEBOOK) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(LocalDiarySpacing.current.gap), content = content)
        return
    }
    val grid = notebookGrid()
    val pitch = if (a.paper.hasRules) grid.pitch else 0
    val bottom = if (pitch > 0) with(LocalDensity.current) { pitch.toDp() } else 12.dp
    CompositionLocalProvider(LocalNotebookPitch provides pitch, LocalNotebookInset provides grid.inset) {
        Column(modifier.diarySheet().padding(
            start = if (a.paper == PaperChoice.SPIRAL || a.paper == PaperChoice.MARGIN) 28.dp else 12.dp,
            end = 12.dp, top = if (pitch > 0) 0.dp else 8.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(if (pitch > 0) 0.dp else LocalDiarySpacing.current.gap), content = content)
    }
}

fun headerTransitionHeight(height: HeaderHeight) = when(height) {
    HeaderHeight.COMPACT -> 42.dp
    HeaderHeight.STANDARD -> 78.dp
    HeaderHeight.LARGE -> 126.dp
}

@Composable
fun DiaryHeaderPhoto(choice: HeaderChoice, modifier: Modifier = Modifier, transition: Dp, preview: Boolean = false) {
    if (choice == HeaderChoice.NONE) return
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val bitmap by produceState<Bitmap?>(null, choice, preview, context) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = if (preview) 4 else 1 }
                context.assets.open("diary_headers/" + choice.name.lowercase(java.util.Locale.ROOT) + ".webp").use {
                    BitmapFactory.decodeStream(it, null, options)
                }
            }.getOrNull()
        }
    }
    // Rasterize the crop and alpha mask once per size on a software bitmap.
    // This avoids a GPU offscreen render target on every frame (including software emulators).
    // The resulting alpha reveals the actual paper, not a painted color band.
    Box(modifier.drawWithCache {
        val source = bitmap
        if (source == null) {
            // Keep the white header text legible while the local asset is decoded.
            onDrawBehind {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF3B3129), Color.Transparent)))
            }
        } else {
        val viewW = size.width.roundToInt().coerceAtLeast(1)
        val viewH = size.height.roundToInt().coerceAtLeast(1)
        val down = minOf(1f, 1440f / maxOf(viewW, viewH))
        val outW = (viewW * down).roundToInt().coerceAtLeast(1)
        val outH = (viewH * down).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = BitmapCanvas(out)
        val paint = BitmapPaint(BitmapPaint.ANTI_ALIAS_FLAG or BitmapPaint.FILTER_BITMAP_FLAG)
        val scale = maxOf(outW.toFloat() / source.width, outH.toFloat() / source.height)
        val photoW = source.width * scale
        val photoH = source.height * scale
        val left = (outW - photoW) / 2
        val top = (outH - photoH) / 2
        canvas.drawBitmap(source, null, RectF(left, top, left + photoW, top + photoH), paint)
        val fade = (transition.toPx() * down).coerceIn(1f, outH.toFloat())
        val startFade = outH - fade
        if (!preview) {
            val shade = if (dark) 0xA6000000.toInt() else 0x8F000000.toInt()
            paint.shader = LinearGradient(0f, startFade, 0f, outH.toFloat(),
                intArrayOf(shade, 0x00000000), null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
        }
        paint.shader = LinearGradient(0f, startFade, 0f, outH.toFloat(),
            intArrayOf(0xFF000000.toInt(), 0xF7000000.toInt(), 0xB8000000.toInt(), 0x40000000, 0x06000000, 0),
            floatArrayOf(0f, .20f, .44f, .68f, .90f, 1f), Shader.TileMode.CLAMP)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
        paint.xfermode = null
        val photo = out.asImageBitmap()
        onDrawBehind {
            drawImage(photo, dstSize = IntSize(viewW, viewH))
        }
        }
    }.testTag(if (preview) "header-preview-" + choice.name else "diary-banner"))
}

@Composable
fun DiaryBanner(choice: HeaderChoice = LocalAppearance.current.header, modifier: Modifier = Modifier, preview: Boolean = false) {
    if (choice == HeaderChoice.NONE) return
    val h = if (preview) 76.dp else headerTransitionHeight(LocalAppearance.current.headerHeight)
    Box(modifier.fillMaxWidth().height(h).diarySheet(preview = true)) {
        DiaryHeaderPhoto(choice, Modifier.matchParentSize(), transition = if (preview) 30.dp else h, preview = preview)
    }
}
