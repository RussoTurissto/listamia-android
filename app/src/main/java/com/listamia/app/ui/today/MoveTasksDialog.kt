package com.listamia.app.ui.today

import com.listamia.app.ui.RoundCheckbox
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
internal fun MoveTasksDialog(items:List<TaskEntity>,onDismiss:()->Unit,onMove:(List<TaskEntity>,Long,(String?)->Unit)->Unit){
    val today=LocalDate.now()
    var ids by rememberSaveable{mutableStateOf(ArrayList(items.map{it.id}))}
    var target by rememberSaveable{mutableStateOf(today.toEpochDay())}
    var calendar by rememberSaveable{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var error by rememberSaveable{mutableStateOf<String?>(null)}
    val fmt=DateTimeFormatter.ofPattern("dd.MM.yyyy")
    if(calendar){
        CalendarDialog(LocalDate.ofEpochDay(target),emptyList(),LocalDateTime.now(),onSelect={target=it.toEpochDay();calendar=false},
            onClose={calendar=false},minDate=today,showTaskLegend=false)
        return
    }
    CompactDialog({if(!busy)onDismiss()},header={CompactTitle(if(items.size==1)"Перенести задачу" else "Перенести задачи")},footer={
        CompactAction("Перенести (${ids.size})",{
            busy=true;onMove(items.filter{it.id in ids},target){message->
                busy=false;error=message;if(message==null)onDismiss()
            }
        },Modifier.fillMaxWidth().testTag("confirm-move"),filled=true,enabled=!busy&&ids.isNotEmpty()&&items.any{it.id in ids&&it.dateEpochDay!=target})
        CompactAction("Отмена",onDismiss,Modifier.fillMaxWidth(),enabled=!busy)
    }){
        if(items.size>1){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                CompactAction("Все",{ids=ArrayList(items.map{it.id})},Modifier.weight(1f),enabled=!busy)
                CompactAction("Снять выбор",{ids=arrayListOf()},Modifier.weight(1f),enabled=!busy)
            }
        }
        items.forEach{task->key(task.id){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                if(items.size>1)RoundCheckbox(task.id in ids,{checked->ids=ArrayList(if(checked)ids+task.id else ids.filterNot{it==task.id})},enabled=!busy)
                Column(Modifier.weight(1f)){
                    Text(task.title)
                    Text(LocalDate.ofEpochDay(task.dateEpochDay).format(fmt),style=MaterialTheme.typography.labelSmall)
                }
            }
        }}
        Text("Новая дата",style=MaterialTheme.typography.titleSmall)
        listOf(today to "Сегодня",today.plusDays(1) to "Завтра",today.plusWeeks(1) to "Через неделю").forEach{(date,label)->
            CompactAction(label+(if(target==date.toEpochDay())" ✓" else ""),{target=date.toEpochDay()},Modifier.fillMaxWidth(),enabled=!busy)
        }
        CompactAction("Выбрать дату · "+LocalDate.ofEpochDay(target).format(fmt),{calendar=true},Modifier.fillMaxWidth().testTag("move-date"),enabled=!busy)
        Text("Задача вернётся в запланированные. Время, длительность, вложения и прогресс сохранятся; история переносов доступна в карточке.",style=MaterialTheme.typography.bodySmall)
        error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }
}
