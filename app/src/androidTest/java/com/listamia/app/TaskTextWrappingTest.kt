package com.listamia.app

import android.text.TextPaint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.ui.theme.wrapTaskLines
import com.listamia.app.ui.theme.legalHyphen
import com.listamia.app.ui.theme.taskInkCenterFromBaseline
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil

@RunWith(AndroidJUnit4::class)
class TaskTextWrappingTest {
    private val paint=TextPaint().apply { textSize=24f }
    private fun measure(s:String)=ceil(paint.measureText(s)).toInt()
    @Test fun fullWordIsNotHyphenatedWhenItFits() {
        val first="Подготовить документы"
        val source="$first для предстоящего совещания"
        val result=requireNotNull(wrapTaskLines(source,measure(first),measure(source),paint,::measure))
        assertEquals(first,result.first())
        assertEquals("для предстоящего совещания",result[1])
    }
    @Test fun continuationUsesFullWidthAndManualNewlineIsPreserved() {
        val first="Тест 1"
        val second="12345 67890 12345"
        val result=requireNotNull(wrapTaskLines("$first\n$second",measure(first),measure(second),paint,::measure))
        assertEquals(listOf(first,second),result)
    }
    @Test fun attachmentUsesEndOfLastLineOnly() {
        val first="Тест 1"
        val result=requireNotNull(wrapTaskLines("$first 1234",measure("$first 1234"),measure("$first 1234"),paint,::measure,24))
        assertEquals(first,result.first())
        assertEquals("1234",result.last())
        assertTrue(measure(result.last())+24<=measure("$first 1234"))
    }
    @Test fun markerInkCenterTracksFontSizeAndTypeface() {
        for (face in listOf(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.SERIF, android.graphics.Typeface.create("cursive", 0))) {
            val small = TextPaint().apply { typeface=face; textSize=16f }
            val large = TextPaint().apply { typeface=face; textSize=32f }
            val a=taskInkCenterFromBaseline(small)
            val b=taskInkCenterFromBaseline(large)
            assertTrue(a < 0f)
            assertTrue(b < a)
            assertTrue(kotlin.math.abs(b - 2*a) <= 2f)
        }
    }
    @Test fun unsafeRussianBreaksAreRejected() {
        assertFalse(legalHyphen("большой",3))
        assertFalse(legalHyphen("подъезд",3))
        assertFalse(legalHyphen("майский",2))
        assertFalse(legalHyphen("задача",5))
        assertFalse(legalHyphen("12345",2))
        assertTrue(legalHyphen("документы",4))
    }
}
