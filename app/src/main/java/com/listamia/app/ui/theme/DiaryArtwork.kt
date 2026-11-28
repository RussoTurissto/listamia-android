package com.listamia.app.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.testTag
import kotlin.random.Random

// Original resolution-independent artwork. No network, bitmap decoding or large image cache.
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

@Composable
fun Modifier.diarySheet(choice: PaperChoice = LocalAppearance.current.paper, preview: Boolean = false): Modifier {
    val a = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val paper = paperColor(choice, dark)
    val ink = colors.onSurface
    if (!preview && a.style != DiaryStyle.NOTEBOOK) return this
    return drawWithCache {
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
            if(preview && choice.hasRules) {
                val step=14.dp.toPx(); val rule=ink.copy(alpha=.24f)
                var y=step
                while(y<h) {
                    if(choice==PaperChoice.DOTS) {
                        var x=24.dp.toPx()
                        while(x<w-edge){drawCircle(rule,.8.dp.toPx(),Offset(x,y));x+=step}
                    } else drawLine(rule,Offset(24.dp.toPx(),y),Offset(w-edge,y),.7.dp.toPx())
                    y+=step
                }
                if(choice==PaperChoice.GRID) {
                    var x=24.dp.toPx()
                    while(x<w-edge){drawLine(rule,Offset(x,0f),Offset(x,h),.7.dp.toPx());x+=step}
                }
            }
        }
    }
}

@Composable
fun Modifier.blankNotebookRules(fromY: () -> Float): Modifier {
    val a = LocalAppearance.current
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    if (a.style != DiaryStyle.NOTEBOOK || !a.paper.hasRules) return this
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return drawBehind {
        val left = (if (a.paper == PaperChoice.MARGIN || a.paper == PaperChoice.SPIRAL) 28.dp else 16.dp).toPx()
        val right = size.width - 16.dp.toPx()
        val step = 25.dp.toPx() * fontScale.coerceAtLeast(1f)
        val start = fromY().coerceAtLeast(0f)
        if (right > left && start > 0f) {
            var y = start + step
            while (y < size.height) {
                if (a.paper == PaperChoice.DOTS) {
                    var x = left
                    while (x < right) { drawCircle(ink.copy(alpha=.18f), .8.dp.toPx(), Offset(x,y)); x += 8.dp.toPx() }
                } else drawLine(ink.copy(alpha=.17f), Offset(left,y),Offset(right,y),.65.dp.toPx())
                y += step
            }
            if (a.paper == PaperChoice.GRID && start < size.height) {
                var x = left
                while (x < right) {
                    drawLine(ink.copy(alpha=.10f),Offset(x,start),Offset(x,size.height),.65.dp.toPx())
                    x += step
                }
            }
        }
    }
}

fun headerTransitionHeight(height: HeaderHeight) = when(height) {
    HeaderHeight.COMPACT -> 52.dp
    HeaderHeight.STANDARD -> 88.dp
    HeaderHeight.LARGE -> 136.dp
}

@Composable
fun DiaryHeaderPhoto(choice: HeaderChoice, modifier: Modifier = Modifier, transition: Dp, preview: Boolean = false) {
    if (choice == HeaderChoice.NONE) return
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val bitmap = remember(choice, preview, context) {
        val options = BitmapFactory.Options().apply { inSampleSize = if (preview) 4 else 1 }
        // Assets are generated from licensed photos before packaging; a missing file is a build error.
        context.assets.open("diary_headers/" + choice.name.lowercase(java.util.Locale.ROOT) + ".webp").use {
            requireNotNull(BitmapFactory.decodeStream(it, null, options)).asImageBitmap()
        }
    }
    // Mask the image and its shading as one layer: the actual paper texture shows through,
    // rather than painting an artificial white/cream band over the bottom.
    Box(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = transition.toPx().coerceIn(1f, size.height.coerceAtLeast(1f))
            val start = size.height - fade
            drawRect(Brush.verticalGradient(
                0f to Color.Black,
                .20f to Color.Black.copy(alpha = .97f),
                .44f to Color.Black.copy(alpha = .72f),
                .68f to Color.Black.copy(alpha = .25f),
                .90f to Color.Black.copy(alpha = .025f),
                1f to Color.Transparent,
                startY = start, endY = size.height
            ), blendMode = BlendMode.DstIn)
        }.testTag(if (preview) "header-preview-" + choice.name else "diary-banner")) {
        Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize())
        if (!preview) Canvas(Modifier.matchParentSize()) {
            val topEnd = (size.height - transition.toPx()).coerceAtLeast(1f)
            val shade = if (dark) .65f else .56f
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = shade), Color.Black.copy(alpha = shade)),
                endY = topEnd), size = Size(size.width, topEnd))
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = shade), Color.Transparent),
                startY = topEnd, endY = size.height), topLeft = Offset(0f, topEnd),
                size = Size(size.width, (size.height-topEnd).coerceAtLeast(0f)))
        }
    }
}

@Composable
fun DiaryBanner(choice: HeaderChoice = LocalAppearance.current.header, modifier: Modifier = Modifier, preview: Boolean = false) {
    if (choice == HeaderChoice.NONE) return
    val h = if (preview) 76.dp else headerTransitionHeight(LocalAppearance.current.headerHeight)
    Box(modifier.fillMaxWidth().height(h).diarySheet(preview = true)) {
        DiaryHeaderPhoto(choice, Modifier.matchParentSize(), transition = if (preview) 30.dp else h, preview = preview)
    }
}
