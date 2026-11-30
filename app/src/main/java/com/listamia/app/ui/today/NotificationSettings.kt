package com.listamia.app.ui.today

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.listamia.app.notifications.*
import java.time.LocalDate
import java.util.Locale

private fun clockText(minute: Int)=String.format(Locale.ROOT,"%02d:%02d",minute/60,minute%60)
private fun leadLabel(minute: Int)=when(minute) {
    0 -> "В указанное время"; 60 -> "За час"; 1440 -> "За сутки"; else -> "За $minute мин."
}
internal fun reminderSummary(offsets: String?,minute: Int?): String =
    when {
        offsets==null && minute==null -> "По умолчанию"
        offsets=="" -> "Отключены"
        else -> (if(offsets==null) "По умолчанию" else ReminderPolicy.offsets(offsets).joinToString(", "){ leadLabel(it) })+
            (minute?.let { " · "+clockText(it) } ?: "")
    }
@Composable
private fun PermissionNotice(onChanged: ()->Unit = {}) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(ReminderChannels.permitted(context)) }
    var exact by remember { mutableStateOf(ReminderScheduler.exactAllowed(context)) }
    fun refresh() { allowed=ReminderChannels.permitted(context); exact=ReminderScheduler.exactAllowed(context); onChanged(); ReminderScheduler.kick(context) }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME) refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if(!allowed) {
        Text("Разрешите уведомления, чтобы получать напоминания.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        CompactAction("Разрешить уведомления",{
            if(Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else context.startActivity(ReminderChannels.settingsIntent(context))
        },Modifier.fillMaxWidth().testTag("notification-permission"))
        TextButton(onClick={ context.startActivity(ReminderChannels.settingsIntent(context)) }) { Text("Настройки уведомлений Android") }
    }
    if(!exact && Build.VERSION.SDK_INT>=31) {
        Text("Без разрешения на точное время напоминания могут задерживаться.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        CompactAction("Разрешить точные напоминания",{
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+context.packageName))) }
                .onFailure { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+context.packageName))) }
        },Modifier.fillMaxWidth().testTag("exact-reminder-permission"))
    }
}

@Composable
internal fun NotificationSettingsContent() {
    val context=LocalContext.current
    val store=remember { ReminderPreferences(context) }
    var value by remember { mutableStateOf(store.read()) }
    var active by rememberSaveable { mutableStateOf<String?>(null) }
    fun change(next: ReminderSettings) { store.write(next); value=next; ReminderScheduler.kick(context) }
    PermissionNotice { value=store.read() }
    SettingsPanel {
        ReminderKind.entries.forEachIndexed { index,kind ->
            if(index>0) SettingsSeparator()
            SettingMenu(kind.label,if(value.enabled(kind)) "Включены" else "Выключены","notification-"+kind.name) { active=kind.name }
        }
        SettingsSeparator()
        SettingMenu("Отложить напоминание","На ${value.snoozeMinutes} мин.","notification-snooze") { active="SNOOZE" }
        SettingsSeparator()
        SettingMenu("Звуки и вибрация","Системные настройки каналов","notification-sounds") { active="SOUNDS" }
    }
    val selected=active ?: return
    if(selected=="SNOOZE") {
        CompactDialog({active=null},header={CompactTitle("Отложить напоминание")},footer={
            CompactAction("Готово",{active=null},Modifier.fillMaxWidth(),filled=true)
        }) {
            CompactSelect("Интервал","${value.snoozeMinutes} мин.",ReminderPolicy.snoozeChoices.map { it.toString() to "$it мин." },
                Modifier.fillMaxWidth(),optionTag={"snooze-minutes-"+it}) { change(value.copy(snoozeMinutes=it.toInt())) }
            Text("Этот интервал используется при нажатии «Отложить» в новом уведомлении.",style=MaterialTheme.typography.bodySmall)
        }
        return
    }
    if(selected=="SOUNDS") {
        CompactDialog({ active=null },header={ CompactTitle("Звуки и вибрация") },footer={
            CompactAction("Готово",{ active=null },Modifier.fillMaxWidth(),filled=true)
        }) {
            Text("Мелодия, вибрация и важность задаются отдельно для каждого канала.",style=MaterialTheme.typography.bodySmall)
            ReminderKind.entries.forEach { kind ->
                SettingMenu(kind.label,"Настройки Android","channel-"+kind.name) { context.startActivity(ReminderChannels.settingsIntent(context,kind)) }
            }
        }
        return
    }
    val kind=ReminderKind.valueOf(selected)
    val minute=when(kind) {
        ReminderKind.TASK -> value.taskMinute; ReminderKind.PRIORITY -> value.priorityMinute
        ReminderKind.OVERDUE -> value.overdueMinute; ReminderKind.MORNING -> value.morningMinute
        ReminderKind.EVENING -> value.eveningMinute
    }
    var timeOpen by rememberSaveable(kind) { mutableStateOf(false) }
    var leadsOpen by rememberSaveable(kind) { mutableStateOf(false) }
    if(timeOpen) {
        CompactTimeDialog("Время напоминания",minute,{timeOpen=false}) { next ->
            change(when(kind) {
                ReminderKind.TASK -> value.copy(taskMinute=next); ReminderKind.PRIORITY -> value.copy(priorityMinute=next)
                ReminderKind.OVERDUE -> value.copy(overdueMinute=next); ReminderKind.MORNING -> value.copy(morningMinute=next)
                ReminderKind.EVENING -> value.copy(eveningMinute=next)
            }); timeOpen=false
        }
    } else if(leadsOpen) {
        LeadDialog(if(kind==ReminderKind.TASK) value.taskOffsets else value.priorityOffsets,{leadsOpen=false}) { next ->
            change(if(kind==ReminderKind.TASK) value.copy(taskOffsets=next) else value.copy(priorityOffsets=next)); leadsOpen=false
        }
    } else CompactDialog({active=null},header={ CompactTitle(kind.label) },footer={
        CompactAction("Готово",{active=null},Modifier.fillMaxWidth(),filled=true)
    }) {
        SettingsSwitch("Получать уведомления",value.enabled(kind),"notification-enabled-"+kind.name) { enabled ->
            change(when(kind) {
                ReminderKind.TASK -> value.copy(tasks=enabled); ReminderKind.PRIORITY -> value.copy(priority=enabled)
                ReminderKind.OVERDUE -> value.copy(overdue=enabled,overdueAnchor=LocalDate.now().toEpochDay())
                ReminderKind.MORNING -> value.copy(morning=enabled); ReminderKind.EVENING -> value.copy(evening=enabled)
            })
        }
        val taskKind=kind==ReminderKind.TASK || kind==ReminderKind.PRIORITY
        SettingMenu(if(taskKind) "Время задач без времени" else "Время получения",clockText(minute),"notification-time-"+kind.name) { timeOpen=true }
        if(taskKind) SettingMenu("Напоминать",ReminderPolicy.offsets(if(kind==ReminderKind.TASK) value.taskOffsets else value.priorityOffsets)
            .joinToString(", "){leadLabel(it)},"notification-leads-"+kind.name) { leadsOpen=true }
        if(kind==ReminderKind.OVERDUE) CompactSelect("Периодичность",
            "Каждые ${value.overdueDays} дн.",listOf(1,2,3,7).map { it.toString() to if(it==1) "Ежедневно" else "Каждые $it дн." },
            Modifier.fillMaxWidth(),optionTag={"overdue-period-"+it}) {
            change(value.copy(overdueDays=it.toInt(),overdueAnchor=LocalDate.now().toEpochDay()))
        }
        SettingMenu("Звук и вибрация","Настройки Android","notification-channel-"+kind.name) { context.startActivity(ReminderChannels.settingsIntent(context,kind)) }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadChoices(selected: List<Int>,onChange:(List<Int>)->Unit) {
    var custom by rememberSaveable { mutableStateOf("") }
    val presets=listOf(0,5,10,15,30,60,1440)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        (presets+selected).distinct().sorted().forEach { n ->
            FilterChip(n in selected,{onChange(if(n in selected) selected-n else if(selected.size<10) (selected+n).sorted() else selected)},
                label={Text(leadLabel(n))},modifier=Modifier.testTag("lead-"+n))
        }
    }
    val n=custom.toIntOrNull()
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=androidx.compose.ui.Alignment.Bottom) {
        CompactNumber(custom,{custom=it.filter(Char::isDigit).take(4)},Modifier.weight(1f),"Другой интервал (мин.)",
            error=custom.isNotEmpty() && (n==null || n !in 0..1440))
        CompactAction("Добавить",{
            if(n!=null && n in 0..1440 && selected.size<10) { onChange((selected+n).distinct().sorted()); custom="" }
        },Modifier.weight(.65f),enabled=n!=null && n in 0..1440 && n !in selected && selected.size<10)
    }
}
@Composable
private fun LeadDialog(initial: String,onDismiss:()->Unit,onApply:(String)->Unit) {
    var selected by rememberSaveable { mutableStateOf(ArrayList(ReminderPolicy.offsets(initial))) }
    CompactDialog(onDismiss,header={ CompactTitle("Когда напоминать") },footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction("Готово",{onApply(selected.joinToString(","))},Modifier.weight(1f),filled=true,enabled=selected.isNotEmpty())
        }
    }) { LeadChoices(selected){selected=ArrayList(it)} }
}
@Composable
internal fun TaskReminderDialog(initialOffsets:String?,initialMinute:Int?,priority:Boolean,startMinute:Int?,
    onDismiss:()->Unit,onApply:(String?,Int?)->Unit) {
    val context=LocalContext.current
    val defaults=remember { ReminderPreferences(context).read() }
    var mode by rememberSaveable { mutableStateOf(if(initialOffsets==null) "DEFAULT" else if(initialOffsets.isEmpty()) "OFF" else "CUSTOM") }
    var selected by rememberSaveable { mutableStateOf(ArrayList(ReminderPolicy.offsets(initialOffsets?.takeIf{it.isNotEmpty()}
        ?: if(priority) defaults.priorityOffsets else defaults.taskOffsets))) }
    var minute by rememberSaveable { mutableStateOf(initialMinute) }
    var timeOpen by rememberSaveable { mutableStateOf(false) }
    val base=startMinute ?: if(priority) defaults.priorityMinute else defaults.taskMinute
    if(timeOpen) CompactTimeDialog("Время напоминания",minute ?: base,{timeOpen=false}) { minute=it; timeOpen=false }
    else CompactDialog(onDismiss,header={CompactTitle("Напоминания о задаче")},footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction("Применить",{onApply(when(mode) {"OFF"->"";"CUSTOM"->selected.joinToString(",");else->null},minute.takeIf{mode!="OFF"})},
                Modifier.weight(1f).testTag("apply-task-reminders"),filled=true,enabled=mode!="CUSTOM" || selected.isNotEmpty())
        }
    }) {
        CompactSelect("Режим",when(mode){"OFF"->"Без напоминаний";"CUSTOM"->"Индивидуально";else->"По умолчанию"},
            listOf("DEFAULT" to "По умолчанию","OFF" to "Без напоминаний","CUSTOM" to "Индивидуально"),
            Modifier.fillMaxWidth(),optionTag={"task-reminder-"+it},fieldTag="task-reminder-mode"){mode=it}
        if(mode!="OFF") {
            SettingMenu("Время",clockText(minute ?: base),"task-reminder-time") {timeOpen=true}
            if(minute!=null) TextButton(onClick={minute=null}){Text("Использовать время задачи")}
            if(mode=="CUSTOM") LeadChoices(selected){selected=ArrayList(it)}
            else Text("Интервалы из общих настроек.",style=MaterialTheme.typography.bodySmall)
            if(!defaults.enabled(if(priority) ReminderKind.PRIORITY else ReminderKind.TASK))
                Text("Этот тип уведомлений выключен в настройках.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
            PermissionNotice()
        }
    }
}
