package com.listamia.app.ui.theme

import androidx.compose.foundation.Canvas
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

@Composable
fun DiaryBanner(choice: HeaderChoice = LocalAppearance.current.header, modifier: Modifier = Modifier, preview: Boolean = false) {
    if(choice == HeaderChoice.NONE) return
    val a=LocalAppearance.current
    val background=MaterialTheme.colorScheme.background
    val dark=background.luminance()<.5f
    val target=if(a.style==DiaryStyle.NOTEBOOK) paperColor(a.paper,dark) else background
    val height=if(preview) 66.dp else when(a.headerHeight){HeaderHeight.COMPACT->62.dp;HeaderHeight.STANDARD->100.dp;HeaderHeight.LARGE->152.dp}
    Canvas(modifier.fillMaxWidth().height(height).testTag(if(preview) "header-preview-"+choice.name else "diary-banner")) {
        val w=size.width; val h=size.height
        val rng=Random(choice.ordinal*71)
        fun c(day:Long,night:Long)=Color(if(dark) night else day)
        fun p(x:Float,y:Float)=Offset(w*x,h*y)
        fun shape(color:Color,vararg points:Pair<Float,Float>) {
            val path=Path(); points.forEachIndexed{i,v->if(i==0)path.moveTo(w*v.first,h*v.second) else path.lineTo(w*v.first,h*v.second)};path.close();drawPath(path,color)
        }
        val sky=when(choice){
            HeaderChoice.LAVENDER->c(0xFFD6C8EB,0xFF332A50)
            HeaderChoice.SAKURA->c(0xFFF3D5D9,0xFF442A40)
            HeaderChoice.COAST->c(0xFFB6DEE7,0xFF193D55)
            HeaderChoice.STARS->c(0xFF536F9E,0xFF11192F)
            HeaderChoice.AUTUMN->c(0xFFE7BE7C,0xFF55352C)
            HeaderChoice.LIBRARY->c(0xFFAD815D,0xFF2B2020)
            HeaderChoice.JAPANESE->c(0xFFEDD9BD,0xFF343E43)
            HeaderChoice.GOLD->c(0xFFB39166,0xFF352A24)
            else->c(0xFFB9D4DD,0xFF253F53)
        }
        drawRect(Brush.verticalGradient(listOf(sky,target)))
        val sun=c(0xFFFFE6AF,0xFFE8E2CB)
        when(choice) {
            HeaderChoice.MOUNTAINS -> {
                drawCircle(sun,h*.16f,p(.78f,.24f))
                shape(c(0xFF97ACAE,0xFF4A586A),0f to .78f,.19f to .14f,.34f to .61f,.54f to .05f,.8f to .64f,.94f to .24f,1f to .7f,1f to 1f,0f to 1f)
                shape(c(0xFFE8E8DD,0xFFB4BBC1),.19f to .14f,.13f to .34f,.2f to .29f,.25f to .39f)
                shape(c(0xFFE7E9DF,0xFFB4BBC1),.54f to .05f,.44f to .32f,.54f to .25f,.65f to .34f)
                shape(c(0xFF62877C,0xFF29463F),0f to .69f,.21f to .5f,.5f to .78f,.73f to .49f,1f to .7f,1f to 1f,0f to 1f)
            }
            HeaderChoice.LAKE -> {
                drawCircle(sun,h*.14f,p(.72f,.26f))
                drawRect(Brush.verticalGradient(listOf(c(0xFF739EAA,0xFF32556B),target)),Offset(0f,h*.47f),Size(w,h*.53f))
                for(i in 0..23){val x=i/23f;val top=.11f+rng.nextFloat()*.34f;val end=.50f+rng.nextFloat()*.12f
                    shape(c(0xFF4F7866,0xFF24483E),x-.025f to end,x to top,x+.025f to end)
                    drawLine(c(0xFFF4E3BB,0xFF7798A5).copy(alpha=.4f),p(x,.67f),p(x+.04f,.67f),1.dp.toPx())
                }
            }
            HeaderChoice.LAVENDER -> {
                drawCircle(sun,h*.13f,p(.76f,.22f))
                for(i in 0..44){val x=i/44f;val y=.33f+rng.nextFloat()*.39f
                    drawLine(c(0xFF738E62,0xFF7B9B72),p(x,1f),p(x+.012f,y),1.dp.toPx())
                    for(j in 0..4)drawOval(c(0xFF9678C4,0xFFAA8BD1),p(x+.005f,y+j*.035f),Size(h*.05f,h*.075f))
                }
            }
            HeaderChoice.SAKURA -> {
                drawLine(c(0xFF89675B,0xFFAD837D),p(0f,.16f),p(.85f,.72f),h*.045f)
                drawLine(c(0xFF89675B,0xFFAD837D),p(.2f,.29f),p(.75f,.08f),h*.025f)
                repeat(62){val x=rng.nextFloat();val y=.1f+rng.nextFloat()*.68f
                    val col=c(0xFFF6AFC2,0xFFCB809F); for(j in 0..4){val angle=j*1.2566;drawCircle(col.copy(alpha=.8f),h*.026f,Offset(w*x+kotlin.math.cos(angle).toFloat()*h*.027f,h*y+kotlin.math.sin(angle).toFloat()*h*.027f))}
                }
            }
            HeaderChoice.COAST -> {
                drawCircle(sun,h*.15f,p(.74f,.25f))
                drawRect(c(0xFF438FAD,0xFF235A70),Offset(0f,h*.47f),Size(w,h*.53f))
                for(i in 0..5){val y=.53f+i*.09f;val path=Path();path.moveTo(0f,h*y);path.quadraticTo(w*.25f,h*(y-.09f),w*.5f,h*y);path.quadraticTo(w*.75f,h*(y+.09f),w,h*y);drawPath(path,c(0xFFDAF1ED,0xFF7CA7B4).copy(alpha=.65f),style=Stroke(1.dp.toPx()))}
            }
            HeaderChoice.STARS -> {
                repeat(80){drawCircle(sun.copy(alpha=.3f+rng.nextFloat()*.6f),(.4f+rng.nextFloat()*1.2f).dp.toPx(),p(rng.nextFloat(),rng.nextFloat()*.75f))}
                drawCircle(sun,h*.17f,p(.77f,.31f));drawCircle(sky,h*.145f,p(.80f,.25f))
                shape(c(0xFF384D70,0xFF253041),0f to .8f,.26f to .52f,.48f to .79f,.76f to .56f,1f to .8f,1f to 1f,0f to 1f)
            }
            HeaderChoice.AUTUMN -> {
                for(i in 0..11){val x=i/11f; val y=.24f+rng.nextFloat()*.22f
                    drawLine(c(0xFF755B48,0xFF99735B),p(x,.95f),p(x,y),h*.028f)
                    val colors=listOf(c(0xFFB96D39,0xFFB66A42),c(0xFFD9A343,0xFFC49847),c(0xFFAC5544,0xFF9A554D))
                    repeat(5){drawCircle(colors[(i+it)%3],h*(.10f+rng.nextFloat()*.09f),p(x+(rng.nextFloat()-.5f)*.07f,y+(rng.nextFloat()-.5f)*.22f))}
                }
            }
            HeaderChoice.LIBRARY -> {
                val colors=listOf(c(0xFF744846,0xFF8E514A),c(0xFF527465,0xFF4C756A),c(0xFF465B79,0xFF4D6481),c(0xFFB08C55,0xFF9F7848))
                for(i in 0..18){val x=i/19f;val y=.12f+rng.nextFloat()*.35f;val bw=w/20f
                    drawRect(colors[i%4],p(x,y),Size(bw,h*(.8f-y)));drawRect(sun.copy(alpha=.55f),p(x,y+.09f),Size(bw,h*.035f));drawRect(sun.copy(alpha=.5f),p(x,.72f),Size(bw,h*.025f))}
                drawRect(c(0xFF775239,0xFF654635),Offset(0f,h*.80f),Size(w,h*.10f))
            }
            HeaderChoice.JAPANESE -> {
                drawCircle(c(0xFFBE645B,0xFFD58B81),h*.17f,p(.76f,.25f))
                shape(c(0xFF7E8C88,0xFF778887),0f to .92f,.43f to .18f,.83f to .89f,1f to 1f,0f to 1f)
                shape(c(0xFFF5F1E6,0xFFBDC7C3),.43f to .18f,.32f to .4f,.43f to .35f,.54f to .42f)
                for(i in 0..7)drawLine(c(0xFF687D81,0xFF637F87).copy(alpha=.4f),p(.04f+i*.12f,.78f),p(.12f+i*.12f,.78f),1.dp.toPx())
            }
            HeaderChoice.GOLD -> {
                val gold=c(0xFFF7DA91,0xFFD7AD65)
                for(i in 0..10){val x=i/10f
                    val path=Path();path.moveTo(w*x,h*.10f);path.cubicTo(w*(x+.07f),h*.38f,w*(x-.07f),h*.54f,w*x,h*.76f);drawPath(path,gold,style=Stroke(1.dp.toPx()))
                    drawOval(gold.copy(alpha=.75f),p(x-.013f,.39f),Size(w*.026f,h*.15f),style=Stroke(.8.dp.toPx()))
                }
                drawLine(gold,p(.03f,.11f),p(.97f,.11f),1.dp.toPx())
            }
            HeaderChoice.NONE -> Unit
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,target),startY=h*.45f,endY=h))
    }
}
