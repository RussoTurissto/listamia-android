package com.listamia.app.ui.task

import com.listamia.app.ui.RoundCheckbox
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.listamia.app.domain.TaskChecklist
import com.listamia.app.ui.today.CompactAction
import com.listamia.app.ui.today.CompactDialog
import com.listamia.app.ui.today.CompactTitle
import com.listamia.app.ui.today.DiaryGlyph
import com.listamia.app.ui.theme.notebookTextStyle

@Composable
internal fun ChecklistEditorDialog(initial:String,allowCompletion:Boolean,onDismiss:()->Unit,onApply:(String)->Unit){
    var data by rememberSaveable(initial){mutableStateOf(initial)}
    var input by rememberSaveable{mutableStateOf("")}
    var editing by rememberSaveable{mutableStateOf<String?>(null)}
    val items=remember(data){TaskChecklist.decode(data)}
    val valid=input.isNotBlank() && input.length<=TaskChecklist.MAX_TEXT && input.none{it.isISOControl()} &&
        (editing!=null||items.size<TaskChecklist.MAX_ITEMS)
    fun addOrEdit(){
        if(!valid)return
        val id=editing
        data=TaskChecklist.encode(if(id==null)items+TaskChecklist.newItem(input) else items.map{if(it.id==id)it.copy(text=input.trim())else it})
        input="";editing=null
    }
    CompactDialog(onDismiss,header={CompactTitle("Подзадачи")},footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction("Применить",{
                if(valid)addOrEdit()
                onApply(data)
            },Modifier.weight(1f).testTag("apply-checklist"),filled=true,enabled=input.isBlank()||valid)
        }
    }){
        if(items.isNotEmpty()){
            Text("Выполнено "+TaskChecklist.summary(data),style=MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(progress={items.count{it.done}.toFloat()/items.size},modifier=Modifier.fillMaxWidth())
        }
        if(!allowCompletion)Text("У каждого повторения будет свой прогресс.",style=MaterialTheme.typography.bodySmall)
        items.forEach{item->key(item.id){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                if(allowCompletion)RoundCheckbox(item.done,{data=TaskChecklist.toggle(data,item.id,it)},Modifier.testTag("checklist-edit-check-"+item.id))
                else DiaryGlyph("list",Modifier.size(20.dp))
                Text(item.text,Modifier.weight(1f).clickable{editing=item.id;input=item.text}.padding(vertical=8.dp,horizontal=4.dp),
                    style=notebookTextStyle(MaterialTheme.typography.bodyMedium),
                    textDecoration=if(item.done && allowCompletion)TextDecoration.LineThrough else TextDecoration.None)
                IconButton(onClick={
                    data=TaskChecklist.encode(items.filterNot{it.id==item.id})
                    if(editing==item.id){editing=null;input=""}
                },modifier=Modifier.semantics{contentDescription="Удалить подзадачу "+item.text}){
                    DiaryGlyph("trash",Modifier.size(20.dp),MaterialTheme.colorScheme.error)
                }
            }
        }}
        OutlinedTextField(input,{input=it.take(TaskChecklist.MAX_TEXT).filterNot(Char::isISOControl)},singleLine=true,
            label={Text(if(editing==null)"Новая подзадача" else "Изменить подзадачу")},
            modifier=Modifier.fillMaxWidth().testTag("checklist-input"))
        CompactAction(if(editing==null)"Добавить" else "Сохранить изменение",::addOrEdit,
            Modifier.fillMaxWidth().testTag("add-checklist-item"),enabled=valid)
        if(editing!=null)CompactAction("Отменить изменение",{editing=null;input=""},Modifier.fillMaxWidth())
    }
}
