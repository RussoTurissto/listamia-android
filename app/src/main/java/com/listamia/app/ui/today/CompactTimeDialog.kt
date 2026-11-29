package com.listamia.app.ui.today

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun CompactTimeDialog(title: String, initialMinute: Int, onDismiss: () -> Unit, onApply: (Int)->Unit) {
    var hours by rememberSaveable { mutableStateOf((initialMinute / 60).toString().padStart(2,'0')) }
    var minutes by rememberSaveable { mutableStateOf((initialMinute % 60).toString().padStart(2,'0')) }
    val h=hours.toIntOrNull()
    val m=minutes.toIntOrNull()
    val valid=h!=null && h in 0..23 && m!=null && m in 0..59
    CompactDialog(onDismiss,maxWidth=280.dp,header={ CompactTitle(title) },footer={
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("Отмена",onDismiss,Modifier.weight(1f))
            CompactAction("Готово",{ if(valid) onApply(requireNotNull(h)*60+requireNotNull(m)) },
                Modifier.weight(1f).testTag("apply-time"),filled=true,enabled=valid)
        }
    }) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            CompactNumber(hours,{ hours=it.filter(Char::isDigit).take(2) },Modifier.weight(1f),"Часы",
                error=h==null || h !in 0..23,fieldTag="time-hours")
            Text(":",Modifier.padding(bottom=14.dp),style=MaterialTheme.typography.titleMedium)
            CompactNumber(minutes,{ minutes=it.filter(Char::isDigit).take(2) },Modifier.weight(1f),"Минуты",
                error=m==null || m !in 0..59,fieldTag="time-minutes")
        }
        Text(if(valid) "24-часовой формат" else "Часы: 0–23, минуты: 0–59",
            style=MaterialTheme.typography.bodySmall,color=if(valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            CompactAction("−15 мин",{ val total=((h?:0)*60+(m?:0)-15+1440)%1440
                hours=(total/60).toString().padStart(2,'0'); minutes=(total%60).toString().padStart(2,'0') },Modifier.weight(1f),enabled=valid)
            CompactAction("+15 мин",{ val total=((h?:0)*60+(m?:0)+15)%1440
                hours=(total/60).toString().padStart(2,'0'); minutes=(total%60).toString().padStart(2,'0') },Modifier.weight(1f),enabled=valid)
        }
    }
}
