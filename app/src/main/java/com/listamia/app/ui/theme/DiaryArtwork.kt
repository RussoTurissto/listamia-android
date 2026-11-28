package com.listamia.app.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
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
        PaperChoice.DOTS -> 0xFFF8F6EE; PaperChoice.WATERCOLOR -> 0xFFF3EAF0
        PaperChoice.SPIRAL -> 0xFFF8EEDC; PaperChoice.BOTANICAL -> 0xFFEAF0DF
        PaperChoice.PARCHMENT -> 0xFFEAD7B3; PaperChoice.PLAIN -> 0xFFFAF8F4
    }
    val night = when(choice) {
        PaperChoice.LINED -> 0xFF32291F; PaperChoice.VINTAGE -> 0xFF3C2C22
        PaperChoice.MARGIN -> 0xFF30292A; PaperChoice.GRID -> 0xFF27312F
        PaperChoice.DOTS -> 0xFF30312E; PaperChoice.WATERCOLOR -> 0xFF342A38
        PaperChoice.SPIRAL -> 0xFF342C24; PaperChoice.BOTANICAL -> 0xFF29332A
        PaperChoice.PARCHMENT -> 0xFF423126; PaperChoice.PLAIN -> 0xFF292A2B
    }
    return Color(if (dark) night else light)
}

@Composable
fun Modifier.diarySheet(choice: PaperChoice = LocalAppearance.current.paper, preview: Boolean = false): Modifier {
    val a = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .5f
    val paper = paperColor(choice, dark)
    val ink = colors.onSurface
    if (!preview && a.style != DiaryStyle.NOTEBOOK) return this
    return drawBehind {
        drawRect(paper)
        val w = size.width; val h = size.height
        val edge = 9.dp.toPx()
        drawRect(Brush.horizontalGradient(listOf(ink.copy(alpha=.09f), Color.Transparent), endX=edge))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, ink.copy(alpha=.07f)), startX=(w-edge).coerceAtLeast(0f), endX=w))
        if (a.paperTexture) {
            val random = Random(407 + choice.ordinal)
            repeat(180) {
                drawCircle(ink.copy(alpha = .035f), (random.nextFloat()+.3f)*.8.dp.toPx(),
                    Offset(random.nextFloat()*w,random.nextFloat()*h))
            }
        }
        when(choice) {
            PaperChoice.VINTAGE, PaperChoice.PARCHMENT -> {
                drawRect(Brush.radialGradient(listOf(Color.Transparent, ink.copy(alpha=.12f)), radius=maxOf(w,h)*.7f))
                if(choice == PaperChoice.PARCHMENT) drawRect(ink.copy(alpha=.17f), Offset(edge,edge), Size((w-2*edge).coerceAtLeast(0f),(h-2*edge).coerceAtLeast(0f)),style=Stroke(.7.dp.toPx()))
            }
            PaperChoice.MARGIN -> drawLine(Color(0xFFB66770).copy(alpha=.4f),Offset(edge,0f),Offset(edge,h),1.dp.toPx())
            PaperChoice.SPIRAL -> {
                val r=3.dp.toPx()
                var y=20.dp.toPx()
                while(y<h) {
                    drawCircle(ink.copy(alpha=.30f),r,Offset(edge*.55f,y))
                    drawOval(Color(0xFFC7A76A),Offset(0f,y-r),Size(edge*1.45f,r*2),style=Stroke(1.6.dp.toPx()))
                    y+=32.dp.toPx()
                }
            }
            PaperChoice.WATERCOLOR -> {
                val wash=if(dark) Color(0xFF9C80AD) else Color(0xFFAD8FC1)
                drawCircle(Brush.radialGradient(listOf(wash.copy(alpha=.18f),Color.Transparent),center=Offset(w*.05f,h*.08f),radius=w*.55f), w*.55f,Offset(w*.05f,h*.08f))
                drawCircle(Brush.radialGradient(listOf(wash.copy(alpha=.12f),Color.Transparent),center=Offset(w*.95f,h*.95f),radius=w*.5f), w*.5f,Offset(w*.95f,h*.95f))
            }
            PaperChoice.BOTANICAL -> {
                val leaf=Color(0xFF79976A).copy(alpha=.28f)
                for(i in 0..7) {
                    val y=14.dp.toPx()+i*9.dp.toPx()
                    drawOval(leaf,Offset(w-edge*1.4f,y),Size(edge*.7f,edge*1.3f))
                }
                drawLine(leaf,Offset(w-edge*.8f,0f),Offset(w-edge*.8f,84.dp.toPx()),1.dp.toPx())
            }
            else -> Unit
        }
        if(preview && choice in setOf(PaperChoice.LINED,PaperChoice.VINTAGE,PaperChoice.MARGIN,PaperChoice.GRID,PaperChoice.DOTS,PaperChoice.SPIRAL)) {
            val step=14.dp.toPx()
            val rule=ink.copy(alpha=.19f)
            var y=step
            while(y<h) {
                if(choice==PaperChoice.DOTS) {
                    var x=edge*2
                    while(x<w-edge){drawCircle(rule, .8.dp.toPx(),Offset(x,y));x+=step}
                } else drawLine(rule,Offset(edge*2,y),Offset(w-edge,y),.7.dp.toPx())
                y+=step
            }
            if(choice==PaperChoice.GRID) {
                var x=edge*2
                while(x<w-edge){drawLine(rule,Offset(x,0f),Offset(x,h),.7.dp.toPx());x+=step}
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
