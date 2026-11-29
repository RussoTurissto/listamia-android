package com.listamia.app.ui.text

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.listamia.app.domain.*
import com.listamia.app.ui.theme.*
import com.listamia.app.ui.today.CompactDialog
import com.listamia.app.ui.today.CompactTitle
import com.listamia.app.ui.today.CompactAction

fun richAnnotated(doc:RichDocument,highlight:Color,linkColor:Color,clickable:Boolean):AnnotatedString=buildAnnotatedString{
    append(doc.text)
    doc.spans.forEach{s->
        val style=when(s.mark){
            InkMark.BOLD->SpanStyle(fontWeight=FontWeight.Bold)
            InkMark.ITALIC->SpanStyle(fontStyle=FontStyle.Italic)
            InkMark.UNDERLINE->SpanStyle(textDecoration=TextDecoration.Underline)
            InkMark.STRIKE->SpanStyle(textDecoration=TextDecoration.LineThrough)
            InkMark.HIGHLIGHT->SpanStyle(background=highlight)
            InkMark.LINK->SpanStyle(color=linkColor,textDecoration=TextDecoration.Underline)
        }
        addStyle(style,s.start,s.end)
        if(clickable&&s.mark==InkMark.LINK) addLink(LinkAnnotation.Url(s.value),s.start,s.end)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichTextEditor(value:String,onChange:(String)->Unit,enabled:Boolean,modifier:Modifier=Modifier,
    label:String="Описание",minLines:Int=3){
    val doc=remember(value){RichText.decode(value)}
    var field by rememberSaveable(stateSaver=TextFieldValue.Saver){mutableStateOf(TextFieldValue(doc.text))}
    LaunchedEffect(doc.text){
        if(field.text!=doc.text)field=TextFieldValue(doc.text,TextRange(field.selection.end.coerceIn(0,doc.text.length)))
    }
    var linkOpen by rememberSaveable{mutableStateOf(false)}
    var url by rememberSaveable{mutableStateOf("")}
    val start=field.selection.min
    val end=field.selection.max
    val selected=start<end && end<=doc.text.length && field.text==doc.text
    fun apply(next:RichDocument,selection:TextRange=field.selection){
        field=TextFieldValue(next.text,selection)
        onChange(RichText.encode(next))
    }
    val scheme=MaterialTheme.colorScheme
    val highlight=scheme.tertiaryContainer.copy(alpha=.85f)
    val linkColor=scheme.primary
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(label,style=MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(2.dp)){
            listOf(Triple("Ж",InkMark.BOLD,"Жирный"),Triple("К",InkMark.ITALIC,"Курсив"),
                Triple("Ч̲",InkMark.UNDERLINE,"Подчеркнуть"),Triple("З̶",InkMark.STRIKE,"Зачеркнуть"),
                Triple("Маркер",InkMark.HIGHLIGHT,"Выделить цветом")).forEach{(title,mark,description)->
                TextButton(onClick={apply(RichText.toggle(doc,start,end,mark))},enabled=enabled&&selected,
                    contentPadding=PaddingValues(horizontal=7.dp),modifier=Modifier.heightIn(min=40.dp).semantics{contentDescription=description}.testTag("rich-"+mark.name)){Text(title)}
            }
            TextButton(onClick={url=doc.text.substring(start,end).takeIf(RichText::safeLink).orEmpty();linkOpen=true},
                enabled=enabled&&selected,contentPadding=PaddingValues(horizontal=7.dp)){Text("Ссылка")}
            listOf("• " to "Список","1. " to "Нумерация").forEach{(prefix,description)->
                TextButton(onClick={
                    val pos=field.selection.min.coerceIn(0,doc.text.length)
                    val line=if(pos==0)0 else doc.text.lastIndexOf('\n',pos-1)+1
                    val newText=doc.text.substring(0,line)+prefix+doc.text.substring(line)
                    apply(RichText.edit(doc,newText),TextRange((pos+prefix.length).coerceAtMost(newText.length)))
                },enabled=enabled&&field.text==doc.text,contentPadding=PaddingValues(horizontal=7.dp),
                    modifier=Modifier.semantics{contentDescription=description}){Text(prefix.trim())}
            }
        }
        val transform=VisualTransformation{input->
            val decorated=if(input.text==doc.text)richAnnotated(doc,highlight,linkColor,false) else AnnotatedString(input.text)
            TransformedText(decorated,OffsetMapping.Identity)
        }
        val style=alignedStyle(notebookTextStyle(MaterialTheme.typography.bodyLarge)).copy(color=notebookInk())
        val change:(TextFieldValue)->Unit={next->
            field=next
            if(next.text!=doc.text)onChange(RichText.encode(RichText.edit(doc,next.text)))
        }
        if(LocalAppearance.current.style==DiaryStyle.NOTEBOOK){
            NotebookPage(modifier.fillMaxWidth()){
                BasicTextField(field,change,modifier=Modifier.fillMaxWidth().notebookRows(LocalNotebookPitch.current,true),
                    enabled=enabled,textStyle=style,cursorBrush=SolidColor(notebookInk()),minLines=minLines,
                    keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences),visualTransformation=transform)
            }
        }else OutlinedTextField(field,change,modifier=modifier.fillMaxWidth(),enabled=enabled,textStyle=style,
            minLines=minLines,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences),visualTransformation=transform)
        Text("Выдели текст, затем выбери оформление.",style=MaterialTheme.typography.labelSmall,color=scheme.onSurfaceVariant)
    }
    if(linkOpen)CompactDialog({linkOpen=false},header={CompactTitle("Ссылка")},footer={
        CompactAction("Применить",{
            apply(RichText.toggle(doc,start,end,InkMark.LINK,url.trim()));linkOpen=false
        },Modifier.fillMaxWidth(),filled=true,enabled=selected&&RichText.safeLink(url.trim()))
    }){
        OutlinedTextField(url,{url=it.take(2048)},label={Text("https://")},singleLine=true,modifier=Modifier.fillMaxWidth())
    }
}
