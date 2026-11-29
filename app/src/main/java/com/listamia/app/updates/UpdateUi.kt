package com.listamia.app.updates

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.listamia.app.ui.today.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable internal fun UpdateSettings(){
    val c=LocalContext.current
    var enabled by remember{mutableStateOf(UpdateEngine.enabled(c))}
    val checking by UpdateEngine.checking.collectAsState()
    val status by UpdateEngine.status.collectAsState()
    var history by remember{mutableStateOf<List<UpdateRelease>?>(null)}
    var historyError by remember{mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    SettingsPanel {
        SettingsSwitch("Автоматическая проверка",enabled,"updates-auto"){enabled=it;UpdateEngine.setEnabled(c,it)}
        SettingsSeparator()
        SettingMenu("Проверить обновления",if(checking)"Проверка…" else status.ifBlank{"Текущая версия "+UpdateEngine.installedVersion(c)},"updates-check","refresh"){
            if(!checking)UpdateEngine.requestManualCheck(c)
        }
        SettingsSeparator()
        SettingMenu("История версий","Опубликованные выпуски","updates-history","history"){
            scope.launch{try{history=UpdateEngine.history()}catch(e:CancellationException){throw e}catch(e:Exception){historyError=e.localizedMessage ?: "Не удалось загрузить историю"}}
        }
    }
    history?.let{items->CompactAlertDialog(onDismissRequest={history=null},title={Text("История версий")},
        text={Column{if(items.isEmpty())Text("Пока нет опубликованных версий");items.forEach{Text(it.version,style=MaterialTheme.typography.titleMedium);Text(it.notes);HorizontalDivider()}}},
        confirmButton={TextButton(onClick={history=null}){Text("Закрыть")}})}
    historyError?.let{error->CompactAlertDialog(onDismissRequest={historyError=null},title={Text("История версий")},text={Text(error)},confirmButton={TextButton(onClick={historyError=null}){Text("Закрыть")}})}
}
@Composable internal fun UpdateOffer(){
    val release by UpdateEngine.offer.collectAsState()
    val r=release ?: return
    key(r.code){UpdateDialog(r)}
}
@Composable private fun UpdateDialog(r:UpdateRelease){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var file by remember{mutableStateOf<File?>(null)}
    var busy by remember{mutableStateOf(false)}
    var progress by remember{mutableFloatStateOf(0f)}
    var error by remember{mutableStateOf<String?>(null)}
    fun start(){
        busy=true;error=null
        scope.launch{
            try{
                val apk=file ?: UpdateEngine.download(c,r){progress=it}.also{file=it}
                UpdateEngine.install(c,apk,r)
                UpdateEngine.dismiss()
            }catch(e:CancellationException){throw e}catch(e:Exception){error=e.localizedMessage ?: "Не удалось установить обновление"}
            finally{busy=false}
        }
    }
    CompactAlertDialog(onDismissRequest={if(!busy)UpdateEngine.dismiss()},title={Text("Доступно обновление")},
        text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Версия "+UpdateEngine.installedVersion(c)+" → "+r.version)
            if(r.notes.isNotBlank()){Text("Что нового",style=MaterialTheme.typography.titleMedium);Text(r.notes)}
            if(busy){LinearProgressIndicator(progress={progress.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth());Text("Загрузка и проверка APK")}
            error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        }},
        confirmButton={CompactAction(if(file==null)"Обновить" else "Установить",::start,Modifier.fillMaxWidth(),filled=true,enabled=!busy)},
        dismissButton={TextButton(onClick={UpdateEngine.dismiss()},enabled=!busy){Text("Позже")}})
}
