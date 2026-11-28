package com.listamia.app.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.7.dp.toPx()
        fun line(x: Float,y: Float,x2: Float,y2: Float) =
            drawLine(tint,Offset(w*x,h*y),Offset(w*x2,h*y2),stroke,cap=StrokeCap.Round)
        fun rect(x: Float,y: Float,ww: Float,hh: Float) =
            drawRoundRect(tint,Offset(w*x,h*y),Size(w*ww,h*hh),
                cornerRadius=androidx.compose.ui.geometry.CornerRadius(w*.07f),style=Stroke(stroke))
        when(kind) {
            "calendar" -> { rect(.12f,.22f,.76f,.66f); line(.12f,.40f,.88f,.40f); line(.30f,.12f,.30f,.31f); line(.70f,.12f,.70f,.31f) }
            "trash" -> { line(.16f,.25f,.84f,.25f); line(.34f,.25f,.34f,.12f); line(.34f,.12f,.66f,.12f); line(.66f,.12f,.66f,.25f); rect(.25f,.25f,.50f,.65f); line(.42f,.42f,.42f,.74f); line(.58f,.42f,.58f,.74f) }
            "palette" -> { drawCircle(tint,w*.37f,style=Stroke(stroke)); listOf(.30f to .37f,.54f to .25f,.72f to .44f,.34f to .66f).forEach { (x,y) -> drawCircle(tint,w*.065f,Offset(w*x,h*y)) } }
            "notebook" -> { rect(.24f,.10f,.65f,.80f); for (y in listOf(.24f,.46f,.68f)) line(.10f,y,.34f,y); line(.43f,.38f,.75f,.38f); line(.43f,.55f,.75f,.55f) }
            "image" -> { rect(.10f,.14f,.80f,.72f); drawCircle(tint,w*.08f,Offset(w*.67f,h*.34f),style=Stroke(stroke)); line(.16f,.75f,.40f,.46f); line(.40f,.46f,.63f,.75f); line(.59f,.67f,.74f,.52f); line(.74f,.52f,.86f,.69f) }
            "pen" -> { line(.14f,.84f,.24f,.55f); line(.24f,.55f,.70f,.10f); line(.70f,.10f,.87f,.27f); line(.87f,.27f,.40f,.72f); line(.40f,.72f,.14f,.84f); line(.62f,.18f,.79f,.35f) }
            "sparkles" -> { line(.43f,.12f,.43f,.88f); line(.10f,.50f,.76f,.50f); line(.22f,.29f,.64f,.71f); line(.22f,.71f,.64f,.29f); line(.82f,.08f,.82f,.32f); line(.70f,.20f,.94f,.20f) }
            "chart" -> { line(.14f,.12f,.14f,.87f); line(.14f,.87f,.89f,.87f); line(.34f,.75f,.34f,.54f); line(.55f,.75f,.55f,.34f); line(.76f,.75f,.76f,.16f) }
            "close" -> { line(.22f,.22f,.78f,.78f); line(.22f,.78f,.78f,.22f) }
            "chevron" -> { line(.37f,.24f,.62f,.50f); line(.62f,.50f,.37f,.76f) }
            "PLANNED" -> drawCircle(tint,w*.35f,style=Stroke(stroke))
            "DONE" -> { line(.13f,.53f,.40f,.79f); line(.40f,.79f,.88f,.22f) }
            "NOT_DONE" -> { line(.50f,.16f,.50f,.60f); drawCircle(tint,stroke/2,Offset(w*.50f,h*.84f)) }
            "MISSED" -> line(.18f,.5f,.82f,.5f)
        }
    }
}

@Composable
internal fun CompactDialog(onDismiss: () -> Unit, maxWidth: Dp = 340.dp, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest=onDismiss, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        // Scroll only when the available window or increased font requires it.
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal=16.dp, vertical=10.dp),
            contentAlignment=Alignment.Center) {
            Surface(Modifier.widthIn(max=maxWidth).fillMaxWidth().testTag("compact-dialog"),
                shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation=2.dp) {
                Column(Modifier.heightIn(max=maxHeight).verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
            }
        }
    }
}

@Composable
internal fun CompactDeleteDialog(title: String, message: String, confirmTag: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit, confirmLabel: String = "Удалить",
    onDeleteSeries: (() -> Unit)? = null) {
    CompactDialog(onDismiss) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            DiaryGlyph("trash",Modifier.size(22.dp),MaterialTheme.colorScheme.error)
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        }
        Text(message,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if (onDeleteSeries != null) OutlinedButton(onClick=onDeleteSeries,
            modifier=Modifier.fillMaxWidth().testTag("delete-series")) {
            Text("Удалить всю серию",color=MaterialTheme.colorScheme.error,textAlign=TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),
            verticalAlignment=Alignment.CenterVertically) {
            OutlinedButton(onClick=onDismiss,modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(horizontal=6.dp,vertical=8.dp)) { Text("Отмена",textAlign=TextAlign.Center) }
            Button(onClick=onConfirm,modifier=Modifier.weight(1f).testTag(confirmTag),
                colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,
                    contentColor=MaterialTheme.colorScheme.onError),
                contentPadding=PaddingValues(horizontal=6.dp,vertical=8.dp)) { Text(confirmLabel,textAlign=TextAlign.Center) }
        }
    }
}

@Composable
internal fun CompactStatusDialog(current: TaskStatus, onDismiss: () -> Unit,
    label: (TaskStatus)->String, color: @Composable (TaskStatus)->Color, onSelect: (TaskStatus)->Unit) {
    CompactDialog(onDismiss) {
        Text("Статус задачи",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        Column(verticalArrangement=Arrangement.spacedBy(0.dp)) {
            TaskStatus.entries.forEach { status ->
                val selected = status == current
                val tint = color(status)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if(selected) tint.copy(alpha=.12f) else Color.Transparent)
                    .selectable(selected=selected, role=Role.RadioButton, onClick={ onSelect(status) })
                    .testTag("choose-status-"+status.name)
                    .heightIn(min=48.dp).padding(horizontal=10.dp,vertical=4.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    DiaryGlyph(status.name,Modifier.size(20.dp),tint)
                    Text(label(status),Modifier.weight(1f),color=tint,
                        fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal)
                    if(selected) DiaryGlyph("DONE",Modifier.size(15.dp),tint)
                }
            }
        }
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        TextButton(onClick=onDismiss,modifier=Modifier.align(Alignment.CenterHorizontally),
            contentPadding=PaddingValues(horizontal=12.dp,vertical=0.dp)) { Text("Отмена") }
    }
}

@Composable
internal fun CompactAlertDialog(onDismissRequest: () -> Unit, title: @Composable () -> Unit,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null) {
    Dialog(onDismissRequest=onDismissRequest, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal=16.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
            Surface(Modifier.widthIn(max=340.dp).fillMaxWidth().testTag("compact-dialog"),
                shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh,tonalElevation=2.dp) {
                Column(Modifier.heightIn(max=maxHeight).padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontWeight=FontWeight.SemiBold)) { title() }
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                    }
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.End) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    DropdownMenuItem(text={ ProvideTextStyle(MaterialTheme.typography.bodyMedium, text) },
        onClick=onClick, modifier=modifier, contentPadding=PaddingValues(horizontal=12.dp,vertical=0.dp))
}
