package com.listamia.app.ui.task

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.data.TaskTemplate
import com.listamia.app.domain.TaskDraft
import com.listamia.app.ui.today.CompactAction
import com.listamia.app.ui.today.CompactDialog
import com.listamia.app.ui.today.CompactTitle
import com.listamia.app.ui.today.CompactDeleteDialog

@Composable
internal fun TemplateDialog(items:List<TaskTemplate>,draft:TaskDraft,canApply:Boolean,onDismiss:()->Unit,
    onApply:(TaskTemplate)->Unit,onSave:(TaskDraft,String,(String?)->Unit)->Unit,onDelete:(String,(String?)->Unit)->Unit){
    var name by rememberSaveable{mutableStateOf("")}
    var removing by rememberSaveable{mutableStateOf<String?>(null)}
    var pending by rememberSaveable{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var error by rememberSaveable{mutableStateOf<String?>(null)}
    CompactDialog({if(!busy)onDismiss()},header={CompactTitle("Шаблоны задач")},footer={
        CompactAction("Закрыть",onDismiss,Modifier.fillMaxWidth(),enabled=!busy)
    }){
        if(items.isEmpty())Text("Пока нет шаблонов",style=MaterialTheme.typography.bodySmall)
        items.forEach{template->key(template.id){
            Text(template.name,style=MaterialTheme.typography.titleSmall)
            Text(template.title,style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                if(canApply)CompactAction("Использовать",{pending=template.id},Modifier.weight(2f).testTag("apply-template-"+template.id),enabled=!busy)
                CompactAction("Удалить",{removing=template.id},Modifier.weight(1f),danger=true,enabled=!busy)
            }
            HorizontalDivider()
        }}
        Text("Сохранить параметры текущей задачи",style=MaterialTheme.typography.titleSmall)
        OutlinedTextField(name,{name=it.take(80).filterNot(Char::isISOControl)},label={Text("Название шаблона")},singleLine=true,
            modifier=Modifier.fillMaxWidth().testTag("template-name"))
        Text("Сохраняются параметры, описание и подзадачи без отметок выполнения. Вложения не копируются.",style=MaterialTheme.typography.bodySmall)
        CompactAction("Сохранить шаблон",{
            busy=true;onSave(draft,name){message->busy=false;error=message;if(message==null)name=""}
        },Modifier.fillMaxWidth().testTag("save-template"),filled=true,enabled=!busy&&name.isNotBlank()&&draft.validate().isEmpty()&&items.size<TaskTemplate.MAX)
        if(error!=null)Text(error.orEmpty(),color=MaterialTheme.colorScheme.error)
    }
    pending?.let{id->CompactDialog({pending=null},header={CompactTitle("Применить шаблон?")},footer={
        CompactAction("Заменить поля",{
            items.firstOrNull{it.id==id}?.let(onApply);pending=null
        },Modifier.fillMaxWidth(),filled=true)
        CompactAction("Отмена",{pending=null},Modifier.fillMaxWidth())
    }){Text("Параметры текущей новой задачи будут заменены. Дата останется выбранной.")}}
    removing?.let{id->CompactDeleteDialog("Удалить шаблон?","Созданные из него задачи останутся без изменений.","confirm-delete-template",
        onDismiss={removing=null},onConfirm={removing=null;busy=true;onDelete(id){busy=false;error=it}})}
}
