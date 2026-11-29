package com.listamia.app.backup

import com.listamia.app.data.CategoryCatalog

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.listamia.app.ui.today.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable internal fun BackupSettings(){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val busy by BackupEngine.busy.collectAsState()
    var auto by remember{mutableStateOf(BackupEngine.enabled(c))}
    var folder by remember{mutableStateOf(BackupEngine.location(c))}
    var last by remember{mutableStateOf(BackupEngine.last(c))}
    var preview by remember{mutableStateOf<BackupPreview?>(null)}
    var error by remember{mutableStateOf<String?>(null)}
    var notice by remember{mutableStateOf<String?>(null)}
    var safety by remember{mutableStateOf(BackupEngine.safetyFile(c).isFile)}
    DisposableEffect(preview){val p=preview;onDispose{p?.close()}}
    fun run(block:suspend ()->Unit){
        if(BackupEngine.busy.value)return
        BackupEngine.busy.value=true;error=null;notice=null
        scope.launch{
            try{block();last=BackupEngine.last(c);safety=BackupEngine.safetyFile(c).isFile}
            catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.localizedMessage ?: "Не удалось выполнить операцию"}
            finally{BackupEngine.busy.value=false}
        }
    }
    val create=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->
        if(uri!=null)run{BackupEngine.export(c,uri);notice="Резервная копия сохранена"}
    }
    val exportSafety=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->
        if(uri!=null)run{BackupEngine.exportSafety(c,uri);notice="Страховочная копия сохранена"}
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)run{preview=BackupEngine.preview(c,uri)}
    }
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null)run{BackupEngine.chooseLocation(c,uri);folder=uri}
    }
    SettingsPanel{
        SettingMenu("Создать резервную копию","Сохранить задачи, заметки, вложения и настройки","backup-create","backup"){
            if(!busy)create.launch(BackupEngine.filename())
        }
        SettingsSeparator()
        SettingMenu("Восстановить из копии","Проверить архив перед заменой данных","backup-restore","restore"){
            if(!busy)open.launch(arrayOf("*/*"))
        }
        if(safety){
            SettingsSeparator()
            SettingMenu("Страховочная копия","Состояние до последнего восстановления","backup-safety","backup"){
                if(!busy)exportSafety.launch("Listamia-before-restore.zip")
            }
        }
    }
    Text("АВТОМАТИЧЕСКИЕ КОПИИ",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsPanel{
        SettingMenu("Папка хранения",folder?.lastPathSegment?.substringAfterLast(':') ?: "Не выбрана","backup-folder","folder"){
            if(!busy)choose.launch(folder)
        }
        SettingsSeparator()
        SettingsSwitch("Ежедневная копия",auto,"backup-auto"){value->
            if(!busy){
                if(value&&folder==null){notice="Сначала выберите папку хранения"}
                else run{BackupEngine.setEnabled(c,value);auto=value}
            }
        }
        SettingsSeparator()
        SettingMenu("Создать копию в выбранной папке","Выполнить сейчас","backup-now","backup"){
            if(!busy)run{BackupEngine.automatic(c);notice="Резервная копия сохранена"}
        }
    }
    if(last.isNotBlank())Text(last,style=MaterialTheme.typography.bodySmall)
    Text("Копии не зашифрованы. Выбирайте доверенное место хранения. Автоматическая копия выполняется примерно раз в сутки, когда Android позволяет фоновую работу.",style=MaterialTheme.typography.bodySmall)
    Text("На другом устройстве разрешения Android, папку автоматических копий и системные звуки нужно настроить заново.",style=MaterialTheme.typography.bodySmall)
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    notice?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
    error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    preview?.let{p->
        CompactAlertDialog(onDismissRequest={if(!busy)preview=null},title={Text("Восстановить данные?")},
            text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text("Архив проверен. Задач: "+p.snapshot.tasks.size+", заметок: "+p.snapshot.notes.size+", вложений: "+p.snapshot.attachments.size+", категорий: "+CategoryCatalog.complete(p.snapshot.categories).size+", шаблонов: "+p.snapshot.templates.size)
                Text("Текущие задачи, заметки, вложения, категории, шаблоны и переносимые настройки будут заменены данными из копии. Перед заменой будет сохранена страховочная копия.")
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
            }},
            confirmButton={CompactAction("Восстановить",{run{BackupEngine.restore(c,p);preview=null;notice="Данные восстановлены"}},Modifier.fillMaxWidth().testTag("backup-confirm-restore"),filled=true,enabled=!busy)},
            dismissButton={TextButton(onClick={preview=null},enabled=!busy){Text("Отмена")}})
    }
}
