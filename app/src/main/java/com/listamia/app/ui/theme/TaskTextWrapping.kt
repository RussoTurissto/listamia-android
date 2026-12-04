package com.listamia.app.ui.theme

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.graphics.text.MeasuredText
import android.icu.text.BreakIterator
import android.os.Build
import android.text.TextPaint
import androidx.annotation.RequiresApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnitType
import java.util.Locale

internal fun hyphenPaint(style: TextStyle, typeface: Typeface, density: Density): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface=typeface
        textSize=with(density) { style.fontSize.toPx() }
        letterSpacing=when(style.letterSpacing.type) {
            TextUnitType.Em -> style.letterSpacing.value
            TextUnitType.Sp -> with(density) { style.letterSpacing.toPx() } / textSize
            else -> 0f
        }
        fontFeatureSettings=style.fontFeatureSettings
    }

/** Optical centre of representative uppercase/lowercase Cyrillic ink, relative to baseline.
 * Uses the resolved typeface and scaled text size, not a hard-coded dp offset. */
internal fun taskInkCenterFromBaseline(paint: TextPaint): Float {
    val bounds = android.graphics.Rect()
    paint.getTextBounds("Нх", 0, 2, bounds)
    return if (bounds.isEmpty) (paint.ascent() + paint.descent()) / 2f
        else (bounds.top + bounds.bottom) / 2f
}

private val russian=Regex("[А-Яа-яЁё]+")
private val english=Regex("[A-Za-z]+")
private val vowels="аеёиоуыэюя"
private fun language(word: String): Locale? = when {
    word.length<5 || word.all(Char::isUpperCase) -> null
    russian.matches(word) -> Locale("ru","RU")
    english.matches(word) -> Locale.US
    else -> null
}

internal fun legalHyphen(word: String, index: Int): Boolean {
    if(index<2 || index>word.length-2 || language(word)==null) return false
    if(russian.matches(word)) {
        val a=word.substring(0,index).lowercase(Locale.ROOT)
        val b=word.substring(index).lowercase(Locale.ROOT)
        if(b.first() in "ьъй" || a.none { it in vowels } || b.none { it in vowels }) return false
    }
    return true
}

/** Ask Android's language-specific hyphenation dictionaries. Only accept a
 *  genuine hyphenation result, never a forced emergency break from the engine.
 *  The result is then measured again with the actual Compose text style.
 */
@RequiresApi(29)
private fun dictionaryBreak(word: String,locale: Locale,paint: TextPaint,firstWidth: Int,fullWidth: Int): Int? {
    val localized=TextPaint(paint).apply { textLocale=locale }
    @Suppress("DEPRECATION")
    val measured=MeasuredText.Builder(word.toCharArray())
        .appendStyleRun(localized,word.length,false).setComputeHyphenation(true).build()
    val breaker=LineBreaker.Builder().setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(LineBreaker.HYPHENATION_FREQUENCY_FULL).build()
    val constraints=LineBreaker.ParagraphConstraints().apply {
        setWidth(fullWidth.toFloat())
        setIndent(firstWidth.toFloat(),1)
    }
    val result=breaker.computeLineBreaks(measured,constraints,0)
    if(result.lineCount<2 || result.getEndLineHyphenEdit(0)!=Paint.END_HYPHEN_EDIT_INSERT_HYPHEN) return null
    return result.getLineBreakOffset(0).takeIf { legalHyphen(word,it) }
}

private fun hyphenate(word: String,prefix: String,width: Int,fullWidth: Int,paint: TextPaint,
    measure:(String)->Int): Int? {
    val locale=language(word) ?: return null
    if(Build.VERSION.SDK_INT<29) return null
    var space=(width-measure(prefix)).coerceAtLeast(0)
    if(space<=0) return null
    // Usually one dictionary lookup is enough. If glyph shaping at the join
    // changes the actual width, reduce the budget and ask the engine again.
    repeat(4) {
        val split=dictionaryBreak(word,locale,paint,space,fullWidth) ?: return null
        if(measure(prefix+word.substring(0,split)+"-")<=width) return split
        space-=maxOf(1,measure(prefix+word.substring(0,split)+"-")-width)
        if(space<=0) return null
    }
    return null
}

/** Greedy line layout: a complete fitting word is never shortened.
 *  BreakIterator respects punctuation and standard line boundaries. Only the
 *  first physical line has a smaller width. Source characters are unchanged;
 *  display-only hyphens/newlines never reach persistence or accessibility text.
 *  null means the first line needs the whole width (time moves below).
 */
internal fun wrapTaskLines(source: String,firstWidth: Int,fullWidth: Int,paint: TextPaint,
    measure: (String)->Int, trailingWidth: Int = 0): List<String>? {
    val output=mutableListOf<String>()
    val lines=source.replace("\r\n","\n").replace('\r','\n').split('\n')
    for((paragraphIndex,paragraph) in lines.withIndex()) {
        val finalParagraph=paragraphIndex==lines.lastIndex
        fun fits(text: String,end: Int,width: Int): Boolean =
            measure(text)+(if(finalParagraph && end==paragraph.length) trailingWidth else 0)<=width
        if(paragraph.isEmpty()) { output+=""; continue }
        var offset=0
        val boundaries=BreakIterator.getLineInstance(Locale("ru","RU")).apply { setText(paragraph) }
        val graphemes=BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(paragraph) }
        while(offset<paragraph.length) {
            val width=if(output.isEmpty()) firstWidth else fullWidth
            var last=offset
            var next=boundaries.following(offset)
            while(next!=BreakIterator.DONE && fits(paragraph.substring(offset,next).trimEnd(),next,width)) {
                last=next
                next=boundaries.next()
            }
            if(last==paragraph.length) {
                output+=paragraph.substring(offset,last).trimEnd()
                break
            }
            if(next!=BreakIterator.DONE) {
                val prefix=paragraph.substring(offset,last)
                val word=paragraph.substring(last,next).trimEnd()
                // Prefix may end in a real space. Do not add a new space.
                val letters=word.takeWhile(Char::isLetter)
                val cut=if(letters.length==word.length || word.drop(letters.length).all { it in ".,!?;:»”)" })
                    hyphenate(letters,prefix,width,fullWidth,paint,measure) else null
                if(cut!=null) {
                    output+=prefix+word.substring(0,cut)+"-"
                    offset=last+cut
                    continue
                }
            }
            if(last>offset) {
                output+=paragraph.substring(offset,last).trimEnd()
                offset=last
                while(offset<paragraph.length && paragraph[offset].isWhitespace()) offset++
                continue
            }
            // No legal word break fits. If time occupies the first line, let
            // the title have full width rather than force a premature split.
            if(output.isEmpty() && firstWidth<fullWidth) return null
            // Emergency break for long identifiers, URLs or nonsense strings.
            // Respect complete graphemes, do not invent a linguistic hyphen.
            var end=graphemes.following(offset)
            var fit=offset
            while(end!=BreakIterator.DONE && fits(paragraph.substring(offset,end),end,width)) {
                fit=end
                end=graphemes.next()
            }
            if(fit==offset) fit=graphemes.following(offset).takeIf { it!=BreakIterator.DONE } ?: paragraph.length
            output+=paragraph.substring(offset,fit)
            offset=fit
        }
    }
    if(trailingWidth>0 && output.isNotEmpty()) {
        val width=if(output.size==1) firstWidth else fullWidth
        if(measure(output.last())+trailingWidth>width) output+=""
    }
    return output.ifEmpty { listOf("") }
}
