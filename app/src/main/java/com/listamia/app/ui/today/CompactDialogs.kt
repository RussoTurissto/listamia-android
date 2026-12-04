package com.listamia.app.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.listamia.app.data.TaskStatus

// Small, consistently drawn glyphs rather than font-dependent symbols.
@Composable
internal fun DiaryGlyph(kind: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary) {
    val glyphBackground = MaterialTheme.colorScheme.surfaceContainer
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.7.dp.toPx()
        fun line(x: Float,y: Float,x2: Float,y2: Float) =
            drawLine(tint,Offset(w*x,h*y),Offset(w*x2,h*y2),stroke,cap=StrokeCap.Round)
        fun rect(x: Float,y: Float,ww: Float,hh: Float) =
            drawRoundRect(tint,Offset(w*x,h*y),Size(w*ww,h*hh),
                cornerRadius=androidx.compose.ui.geometry.CornerRadius(w*.07f),style=Stroke(stroke))
        when(kind) {
            "bell" -> { line(.18f,.78f,.82f,.78f); line(.18f,.78f,.30f,.60f); line(.82f,.78f,.70f,.60f); line(.30f,.60f,.30f,.37f); line(.70f,.60f,.70f,.37f); line(.30f,.37f,.42f,.18f); line(.42f,.18f,.58f,.18f); line(.58f,.18f,.70f,.37f); line(.42f,.90f,.58f,.90f) }
            "refresh" -> {
                drawArc(tint,205f,145f,false,Offset(w*.15f,h*.15f),Size(w*.70f,h*.70f),style=Stroke(stroke,cap=StrokeCap.Round))
                drawArc(tint,25f,145f,false,Offset(w*.15f,h*.15f),Size(w*.70f,h*.70f),style=Stroke(stroke,cap=StrokeCap.Round))
                line(.84f,.12f,.84f,.39f); line(.57f,.39f,.84f,.39f)
                line(.16f,.88f,.16f,.61f); line(.43f,.61f,.16f,.61f)
            }
            "backup" -> {
                drawOval(tint,Offset(w*.12f,h*.12f),Size(w*.76f,h*.26f),style=Stroke(stroke))
                line(.12f,.25f,.12f,.70f); line(.88f,.25f,.88f,.70f)
                drawArc(tint,0f,180f,false,Offset(w*.12f,h*.34f),Size(w*.76f,h*.26f),style=Stroke(stroke,cap=StrokeCap.Round))
                drawArc(tint,0f,180f,false,Offset(w*.12f,h*.57f),Size(w*.76f,h*.26f),style=Stroke(stroke,cap=StrokeCap.Round))
            }
            "file" -> {
                line(.22f,.10f,.58f,.10f); line(.58f,.10f,.80f,.32f); line(.80f,.32f,.80f,.90f)
                line(.80f,.90f,.22f,.90f); line(.22f,.90f,.22f,.10f)
                line(.58f,.10f,.58f,.32f); line(.58f,.32f,.80f,.32f)
                line(.35f,.53f,.67f,.53f); line(.35f,.70f,.67f,.70f)
            }
            "folder" -> {
                line(.10f,.21f,.40f,.21f); line(.40f,.21f,.49f,.33f); line(.49f,.33f,.90f,.33f)
                line(.90f,.33f,.90f,.83f); line(.90f,.83f,.10f,.83f); line(.10f,.83f,.10f,.21f)
            }
            "history" -> {
                drawArc(tint,220f,305f,false,Offset(w*.13f,h*.13f),Size(w*.74f,h*.74f),style=Stroke(stroke,cap=StrokeCap.Round))
                line(.13f,.12f,.13f,.38f); line(.13f,.38f,.39f,.38f)
                line(.50f,.28f,.50f,.51f); line(.50f,.51f,.66f,.62f)
            }
            "restore" -> {
                drawArc(tint,210f,290f,false,Offset(w*.14f,h*.14f),Size(w*.72f,h*.72f),style=Stroke(stroke,cap=StrokeCap.Round))
                line(.13f,.13f,.13f,.39f); line(.13f,.39f,.39f,.39f)
                line(.50f,.32f,.50f,.68f); line(.36f,.54f,.50f,.68f); line(.64f,.54f,.50f,.68f)
            }
            "search" -> {
                drawCircle(tint,w*.28f,Offset(w*.42f,h*.42f),style=Stroke(stroke))
                line(.62f,.62f,.88f,.88f)
            }
            "settings" -> {
                val path=androidx.compose.ui.graphics.Path()
                for(i in 0 until 32){
                    val angle=(i*2*Math.PI/32-Math.PI/2).toFloat()
                    val r=if(i%4==1||i%4==2) .43f else .34f
                    val x=w*(.5f+r*kotlin.math.cos(angle));val y=h*(.5f+r*kotlin.math.sin(angle))
                    if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
                }
                path.close()
                drawPath(path,tint,style=Stroke(stroke,cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
                drawCircle(tint,w*.15f,style=Stroke(stroke))
            }
            "clock" -> {
                drawCircle(tint,w*.39f,style=Stroke(stroke))
                line(.50f,.24f,.50f,.50f);line(.50f,.50f,.69f,.62f)
            }
            "star" -> {
                val path=androidx.compose.ui.graphics.Path()
                for(i in 0 until 10){
                    val a=(i*Math.PI/5-Math.PI/2).toFloat()
                    val r=if(i%2==0).45f else .21f
                    val x=w*(.5f+r*kotlin.math.cos(a));val y=h*(.5f+r*kotlin.math.sin(a))
                    if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
                }
                path.close()
                drawPath(path,tint,style=Stroke(stroke,cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            "list" -> {
                for(y in listOf(.22f,.50f,.78f)){
                    drawCircle(tint,w*.045f,Offset(w*.17f,h*y))
                    line(.34f,y,.88f,y)
                }
            }
            "back" -> { line(.74f,.50f,.20f,.50f);line(.20f,.50f,.47f,.23f);line(.20f,.50f,.47f,.77f) }
            "calendar" -> { rect(.12f,.22f,.76f,.66f); line(.12f,.40f,.88f,.40f); line(.30f,.12f,.30f,.31f); line(.70f,.12f,.70f,.31f) }
            "trash" -> { line(.16f,.25f,.84f,.25f); line(.34f,.25f,.34f,.12f); line(.34f,.12f,.66f,.12f); line(.66f,.12f,.66f,.25f); rect(.25f,.25f,.50f,.65f); line(.42f,.42f,.42f,.74f); line(.58f,.42f,.58f,.74f) }
            "palette" -> { drawCircle(tint,w*.37f,style=Stroke(stroke)); listOf(.30f to .37f,.54f to .25f,.72f to .44f,.34f to .66f).forEach { (x,y) -> drawCircle(tint,w*.065f,Offset(w*x,h*y)) } }
            "notebook" -> { rect(.24f,.10f,.65f,.80f); for (y in listOf(.24f,.46f,.68f)) line(.10f,y,.34f,y); line(.43f,.38f,.75f,.38f); line(.43f,.55f,.75f,.55f) }
            "image" -> { rect(.10f,.14f,.80f,.72f); drawCircle(tint,w*.08f,Offset(w*.67f,h*.34f),style=Stroke(stroke)); line(.16f,.75f,.40f,.46f); line(.40f,.46f,.63f,.75f); line(.59f,.67f,.74f,.52f); line(.74f,.52f,.86f,.69f) }
            "pen" -> { line(.14f,.84f,.24f,.55f); line(.24f,.55f,.70f,.10f); line(.70f,.10f,.87f,.27f); line(.87f,.27f,.40f,.72f); line(.40f,.72f,.14f,.84f); line(.62f,.18f,.79f,.35f) }
            "sparkles" -> { line(.43f,.12f,.43f,.88f); line(.10f,.50f,.76f,.50f); line(.22f,.29f,.64f,.71f); line(.22f,.71f,.64f,.29f); line(.82f,.08f,.82f,.32f); line(.70f,.20f,.94f,.20f) }
            "chart" -> { line(.14f,.12f,.14f,.87f); line(.14f,.87f,.89f,.87f); line(.34f,.75f,.34f,.54f); line(.55f,.75f,.55f,.34f); line(.76f,.75f,.76f,.16f) }
            "pc-online", "pc-offline" -> {
                rect(.13f,.15f,.70f,.53f); line(.13f,.68f,.05f,.82f); line(.05f,.82f,.91f,.82f); line(.91f,.82f,.83f,.68f)
                val center=Offset(w*.83f,h*.72f)
                drawCircle(glyphBackground,w*.19f,center)
                drawCircle(tint,w*.19f,center,style=Stroke(stroke))
                if (kind=="pc-online") { line(.73f,.72f,.80f,.79f); line(.80f,.79f,.93f,.65f) }
                else { line(.76f,.65f,.90f,.79f); line(.76f,.79f,.90f,.65f) }
            }
            "warning" -> { line(.50f,.10f,.92f,.85f); line(.92f,.85f,.08f,.85f); line(.08f,.85f,.50f,.10f); line(.50f,.36f,.50f,.60f); drawCircle(tint,stroke/2,Offset(w*.50f,h*.73f)) }
            "qr" -> {
                rect(.10f,.10f,.26f,.26f); rect(.64f,.10f,.26f,.26f); rect(.10f,.64f,.26f,.26f)
                line(.64f,.64f,.90f,.64f); line(.64f,.64f,.64f,.90f); line(.80f,.80f,.90f,.80f); line(.90f,.80f,.90f,.90f)
            }
            "unlink" -> {
                line(.13f,.58f,.33f,.38f); line(.13f,.58f,.13f,.74f); line(.13f,.74f,.26f,.87f); line(.26f,.87f,.42f,.87f); line(.42f,.87f,.62f,.67f)
                line(.38f,.33f,.58f,.13f); line(.58f,.13f,.74f,.13f); line(.74f,.13f,.87f,.26f); line(.87f,.26f,.87f,.42f); line(.87f,.42f,.67f,.62f)
                line(.15f,.15f,.85f,.85f)
            }
            "close" -> { line(.22f,.22f,.78f,.78f); line(.22f,.78f,.78f,.22f) }
            "chevron" -> { line(.37f,.24f,.62f,.50f); line(.62f,.50f,.37f,.76f) }
            "PLANNED" -> drawCircle(tint,w*.35f,style=Stroke(stroke))
            "DONE" -> { line(.13f,.53f,.40f,.79f); line(.40f,.79f,.88f,.22f) }
            "NOT_DONE" -> { line(.50f,.16f,.50f,.60f); drawCircle(tint,stroke/2,Offset(w*.50f,h*.84f)) }
            "MISSED" -> line(.18f,.5f,.82f,.5f)
        }
    }
}

// Dialog shell: scroll only the body, retain actions and title independently.
@Composable
internal fun CompactDialog(onDismiss: () -> Unit, maxWidth: Dp = 340.dp,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest=onDismiss, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding().padding(horizontal=12.dp,vertical=6.dp),contentAlignment=Alignment.Center) {
            Surface(Modifier.widthIn(max=maxWidth).fillMaxWidth().testTag("compact-dialog"),
                shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.heightIn(max=maxHeight).padding(horizontal=12.dp,vertical=8.dp),
                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    header?.invoke(this)
                    Column(Modifier.fillMaxWidth().weight(1f,fill=false)
                        .verticalScroll(rememberScrollState()).testTag("dialog-scroll"),
                        verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { content() }
                    }
                    footer?.let {
                        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.fillMaxWidth().testTag("dialog-footer"),
                            verticalArrangement=Arrangement.spacedBy(0.dp),content=it)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactTitle(title: String) {
    Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
}

@Composable
internal fun CompactAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    filled: Boolean = false, danger: Boolean = false, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val tint = if(danger) scheme.error else scheme.primary
    val ink = if(!enabled) scheme.onSurface.copy(alpha=.38f) else if(filled) {
        if(danger) scheme.onError else scheme.onPrimary
    } else tint
    Box(modifier.heightIn(min=48.dp).clickable(enabled=enabled,role=Role.Button,onClick=onClick)
        .padding(vertical=4.dp),contentAlignment=Alignment.Center) {
        Box(Modifier.fillMaxWidth().clip(shape)
            .background(if(filled) tint.copy(alpha=if(enabled) 1f else .18f) else Color.Transparent)
            .then(if(!filled) Modifier.border(1.dp,scheme.outlineVariant,shape) else Modifier)
            .padding(horizontal=6.dp,vertical=6.dp).heightIn(min=28.dp),contentAlignment=Alignment.Center) {
            Text(label,color=ink,style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center)
        }
    }
}

@Composable
internal fun CompactNumber(value: String, onChange: (String)->Unit, modifier: Modifier = Modifier,
    label: String, error: Boolean = false, numeric: Boolean = true, fieldTag: String? = null) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraSmall
    Column(modifier,verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Text(label,style=MaterialTheme.typography.labelSmall,color=if(error) scheme.error else scheme.onSurfaceVariant)
        BasicTextField(value,onChange,singleLine=true,
            textStyle=MaterialTheme.typography.bodyMedium.copy(color=scheme.onSurface),
            cursorBrush=SolidColor(scheme.primary),
            keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text),
            modifier=Modifier.fillMaxWidth().then(if(fieldTag!=null) Modifier.testTag(fieldTag) else Modifier).semantics { contentDescription=label },
            decorationBox={ inner ->
                Box(Modifier.fillMaxWidth().heightIn(min=44.dp)
                    .border(1.dp,if(error) scheme.error else scheme.outline,shape)
                    .padding(horizontal=8.dp,vertical=6.dp),contentAlignment=Alignment.CenterStart){ inner() }
            })
    }
}

@Composable
internal fun CompactOption(label: String, selected: Boolean, tag: String,
    modifier: Modifier = Modifier, onClick: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(8.dp))
        .selectable(selected=selected,role=Role.RadioButton,onClick=onClick).testTag(tag)
        .padding(horizontal=4.dp,vertical=2.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(18.dp).border(1.5.dp,if(selected) colors.primary else colors.outline,RoundedCornerShape(50)),
            contentAlignment=Alignment.Center) {
            if(selected) Box(Modifier.size(9.dp).background(colors.primary,RoundedCornerShape(50)))
        }
        Text(label,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,
            fontWeight=if(selected) FontWeight.Medium else FontWeight.Normal)
    }
}

@Composable
internal fun CompactSelect(label: String, value: String, options: List<Pair<String,String>>,
    modifier: Modifier = Modifier, optionTag: (String)->String, fieldTag: String? = null, onSelect: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min=44.dp).clip(RoundedCornerShape(8.dp))
                .border(1.dp,MaterialTheme.colorScheme.outline,RoundedCornerShape(8.dp))
                .clickable(role=Role.Button){ expanded=true }.then(if(fieldTag!=null) Modifier.testTag(fieldTag) else Modifier).padding(horizontal=8.dp,vertical=4.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Text(value,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                Text("▾",color=MaterialTheme.colorScheme.primary)
            }
            DropdownMenu(expanded=expanded,onDismissRequest={ expanded=false }) {
                options.forEach { (key,name) ->
                    CompactMenuItem(text={ Text(name) },onClick={ expanded=false; onSelect(key) },
                        modifier=Modifier.testTag(optionTag(key)))
                }
            }
        }
    }
}

// Single row for every weekly selector; very narrow screens / large text use horizontal scrolling,
// rather than clipping text or wrapping Sunday. Keep 48dp minimum height.
@Composable
internal fun CompactWeekdays(selected: (Int)->Boolean, tagPrefix: String, onClick: (Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    val names=listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")
    val full=listOf("Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val font=LocalDensity.current.fontScale
        val scroll=maxWidth < (7*36).dp || font > 1.35f
        Row(if(scroll) Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth(),
            horizontalArrangement=Arrangement.spacedBy(2.dp)) {
            names.forEachIndexed { i,name ->
                val active=selected(i)
                Box((if(scroll) Modifier.width((48*font.coerceAtLeast(1f)).dp) else Modifier.weight(1f))
                    .heightIn(min=48.dp).selectable(active,role=Role.Checkbox,onClick={ onClick(i) })
                    .testTag(tagPrefix+i).semantics { contentDescription=full[i] }
                    .padding(vertical=4.dp),contentAlignment=Alignment.Center) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                        .background(if(active) colors.primary else colors.surfaceVariant)
                        .heightIn(min=32.dp).padding(horizontal=1.dp,vertical=3.dp),
                        contentAlignment=Alignment.Center) {
                        Text(name,color=if(active) colors.onPrimary else colors.onSurfaceVariant,
                            style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactDeleteDialog(title: String, message: String, confirmTag: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit, confirmLabel: String = "Удалить",
    onDeleteSeries: (() -> Unit)? = null) {
    CompactDialog(onDismiss,header={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            DiaryGlyph("trash",Modifier.size(20.dp),MaterialTheme.colorScheme.error)
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        }
    },footer={
        if(onDeleteSeries!=null) CompactAction("Удалить всю серию",onDeleteSeries,Modifier.fillMaxWidth().testTag("delete-series"),danger=true)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction(confirmLabel,onConfirm,Modifier.weight(1f).testTag(confirmTag),filled=true,danger=true)
        }
    }) {
        Text(message,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun CompactStatusDialog(current: TaskStatus, onDismiss: () -> Unit,
    label: (TaskStatus)->String, color: @Composable (TaskStatus)->Color, onSelect: (TaskStatus)->Unit) {
    CompactDialog(onDismiss,header={ CompactTitle("Статус задачи") },footer={
        CompactAction("Отмена",onDismiss,Modifier.fillMaxWidth())
    }) {
        Column {
            TaskStatus.entries.forEach { status ->
                val selected=status==current
                val tint=color(status)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if(selected) tint.copy(alpha=.12f) else Color.Transparent)
                    .selectable(selected=selected,role=Role.RadioButton,onClick={ onSelect(status) })
                    .testTag("choose-status-"+status.name).heightIn(min=48.dp).padding(horizontal=6.dp,vertical=2.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    DiaryGlyph(status.name,Modifier.size(18.dp),tint)
                    Text(label(status),Modifier.weight(1f),color=tint,style=MaterialTheme.typography.bodyMedium,
                        fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal)
                    if(selected) DiaryGlyph("DONE",Modifier.size(14.dp),tint)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompactAlertDialog(onDismissRequest: () -> Unit, title: @Composable () -> Unit,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null) {
    CompactDialog(onDismissRequest,header={
        ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontWeight=FontWeight.SemiBold)) { title() }
    },footer={
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            if (dismissButton != null && maxWidth >= 240.dp && fontScale <= 1.5f) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { dismissButton() }
                    Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { confirmButton() }
                }
            } else FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }) { text() }
}

@Composable
internal fun CompactMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    DropdownMenuItem(text={ ProvideTextStyle(MaterialTheme.typography.bodyMedium, text) },
        onClick=onClick, modifier=modifier, contentPadding=PaddingValues(horizontal=10.dp,vertical=0.dp))
}
