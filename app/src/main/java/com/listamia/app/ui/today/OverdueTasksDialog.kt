package com.listamia.app.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun OverdueTasksDialog(
    items:List<TaskEntity>, undo:TodayViewModel.TaskUndo?, onDismiss:()->Unit,
    onStatus:(List<TaskEntity>,TaskStatus,(String?)->Unit)->Unit,
    onMove:(List<TaskEntity>)->Unit, onEdit:(TaskEntity)->Unit,
    onUndo:(TodayViewModel.TaskUndo,(String?)->Unit)->Unit
) {
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSkip by rememberSaveable { mutableStateOf(false) }
    val selected=items.filter{it.id in ids}
    val fmt=remember { DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru-RU")) }
    LaunchedEffect(items) { ids=ArrayList(ids.filter { id -> items.any { it.id==id } }) }
    fun toggle(id:String){ids=ArrayList(if(id in ids) ids.filterNot{it==id} else ids+id)}
    fun apply(status:TaskStatus){
        busy=true;error=null
        onStatus(selected,status){message->busy=false;error=message;if(message==null)ids=arrayListOf()}
    }
    if(pendingSkip){
        CompactDialog({pendingSkip=false},header={CompactTitle("Отметить пропущенными?")},footer={
            CompactAction("Пропустить (${selected.size})",{pendingSkip=false;apply(TaskStatus.MISSED)},Modifier.fillMaxWidth(),danger=true,enabled=selected.isNotEmpty())
            CompactAction("Отмена",{pendingSkip=false},Modifier.fillMaxWidth())
        }){Text("Задачи останутся в ежедневнике со статусом «Пропущена».")}
        return
    }
    CompactDialog({if(!busy)onDismiss()},header={
        CompactTitle("Невыполненные задачи")
        Text("Всего: ${items.size} · Выбрано: ${selected.size}",style=MaterialTheme.typography.labelMedium)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            CompactAction("Выбрать все",{ids=ArrayList(items.map{it.id})},Modifier.weight(1f).testTag("overdue-select-all"),enabled=!busy&&items.isNotEmpty())
            CompactAction("Снять выбор",{ids=arrayListOf()},Modifier.weight(1f).testTag("overdue-clear-selection"),enabled=!busy&&selected.isNotEmpty())
        }
    },footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            CompactAction("Выполнено",{apply(TaskStatus.DONE)},Modifier.weight(1f).testTag("overdue-done"),filled=true,enabled=!busy&&selected.isNotEmpty())
            CompactAction("Перенести",{onMove(selected)},Modifier.weight(1f).testTag("move-overdue"),enabled=!busy&&selected.isNotEmpty())
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            CompactAction("Пропущена",{pendingSkip=true},Modifier.weight(1f).testTag("overdue-skip"),enabled=!busy&&selected.isNotEmpty())
            CompactAction("Закрыть",onDismiss,Modifier.weight(1f).testTag("overdue-close"),enabled=!busy)
        }
        if(undo!=null) CompactAction("Отменить действие",{
            busy=true;onUndo(undo){message->busy=false;error=message}
        },Modifier.fillMaxWidth().testTag("overdue-undo"),enabled=!busy)
    }){
        if(items.isEmpty()) Text("Нет невыполненных задач",Modifier.testTag("overdue-empty"))
        items.groupBy{it.dateEpochDay}.toSortedMap().forEach{(day,tasks)->
            Text(LocalDate.ofEpochDay(day).format(fmt),style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)
            tasks.forEach{task->key(task.id){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    RoundTaskSelection(task.id in ids,{toggle(task.id)},Modifier.testTag("overdue-select-${task.id}"),enabled=!busy)
                    Text(task.title,Modifier.weight(1f).clickable(enabled=!busy){toggle(task.id)},color=MaterialTheme.colorScheme.error)
                    TextButton(onClick={onEdit(task)},enabled=!busy,modifier=Modifier.testTag("overdue-edit-${task.id}")){Text("Изменить")}
                }
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            }}
        }
        error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }
}

/** Selection is separate from task status; the mark uses the diary's round outline. */
@Composable
private fun RoundTaskSelection(
    selected:Boolean, onToggle:()->Unit, modifier:Modifier=Modifier, enabled:Boolean=true
) {
    val color=MaterialTheme.colorScheme.primary.let { if(enabled) it else it.copy(alpha=.38f) }
    Box(
        modifier.size(48.dp).toggleable(value=selected,enabled=enabled,role=Role.Checkbox,
            onValueChange={onToggle()}),
        contentAlignment=Alignment.Center
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke=2.dp.toPx()
            val radius=size.minDimension*.37f
            drawCircle(color,radius=radius,style=Stroke(stroke))
            if(selected) {
                fun point(x:Float,y:Float)=Offset(size.width*x,size.height*y)
                drawLine(color,point(.29f,.50f),point(.44f,.65f),stroke,cap=StrokeCap.Round)
                drawLine(color,point(.44f,.65f),point(.71f,.35f),stroke,cap=StrokeCap.Round)
            }
        }
    }
}
