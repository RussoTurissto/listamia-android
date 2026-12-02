package com.listamia.app.notifications

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.listamia.app.MainActivity
import com.listamia.app.R
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.domain.Recurrence
import java.time.LocalDate
import java.time.LocalDateTime

internal object ReminderPublisher {
    private const val NOTIFICATION_ID=700
    const val OPEN="com.listamia.app.OPEN_REMINDER"
    const val OPEN_OVERDUE="com.listamia.app.OPEN_OVERDUE"
    private fun action(context: Context,event: ReminderEvent,action: String,signature: String,snoozeMinutes: Int = 10): PendingIntent =
        PendingIntent.getBroadcast(context,0,Intent(context,ReminderReceiver::class.java).setAction(action)
            .setData(Uri.Builder().scheme("listamia").authority("reminder").appendPath(event.key).appendPath(action).build())
            .putExtra("taskId",event.task?.id).putExtra("day",event.day).putExtra("signature",signature).putExtra("snoozeMinutes",snoozeMinutes),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun open(context: Context,event: ReminderEvent): PendingIntent =
        PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).setAction(if(event.kind==ReminderKind.OVERDUE) OPEN_OVERDUE else OPEN)
            .setData(Uri.Builder().scheme("listamia").authority("open").appendPath(event.key).build())
            .putExtra("taskId",event.task?.id).putExtra("day",event.day)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun tag(event: ReminderEvent) = event.task?.let { "task|${it.id}|${event.key}" } ?: event.key

    @SuppressLint("MissingPermission")
    fun post(context: Context,event: ReminderEvent,rows: List<TaskEntity>,now: LocalDateTime,settings: ReminderSettings) {
        if(!ReminderChannels.enabled(context,event.kind)) return
        val task=event.task
        val day=LocalDate.ofEpochDay(event.day)
        val builder=NotificationCompat.Builder(context,event.kind.channel)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentIntent(open(context,event)).setAutoCancel(true)
            .setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setWhen(event.at)
            .setPriority(if(event.kind.high) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        if(task!=null) {
            val time=task.startMinute?.let { "%02d:%02d".format(java.util.Locale.ROOT,it/60,it%60) }
            val details=listOfNotNull(day.toString(),time,task.description.takeIf { it.isNotBlank() }).joinToString(" · ")
            val signature=ReminderPolicy.signature(task,settings)
            builder.addExtras(Bundle().apply { putString("listamia.task",task.id); putLong("listamia.day",event.day); putString("listamia.signature",signature) })
                .setContentTitle(task.title).setContentText(details)
                .setStyle(NotificationCompat.BigTextStyle().bigText(details))
                .addAction(0,"Выполнено",action(context,event,"com.listamia.app.REMINDER_DONE",signature))
                .addAction(0,"Отложить на ${ReminderPolicy.safeSnoozeMinutes(settings.snoozeMinutes)} мин",action(context,event,"com.listamia.app.REMINDER_SNOOZE",signature,settings.snoozeMinutes))
        } else {
            val tasks=if(event.kind==ReminderKind.OVERDUE) Recurrence.unfinished(rows,now) else Recurrence.tasksOn(rows,day,now)
            if(tasks.isEmpty()) return
            val done=tasks.count { it.status==TaskStatus.DONE }
            val text=when(event.kind) {
                ReminderKind.EVENING -> "Выполнено: $done из ${tasks.size}"
                ReminderKind.OVERDUE -> "Невыполненных задач: ${tasks.size}"
                else -> "Задач на день: ${tasks.size}"
            }
            val style=NotificationCompat.InboxStyle().setSummaryText(text)
            tasks.take(5).forEach { style.addLine(it.title) }
            builder.setContentTitle(event.kind.label).setContentText(text).setStyle(style)
        }
        requireNotNull(context.getSystemService(NotificationManager::class.java)).notify(tag(event),NOTIFICATION_ID,builder.build())
    }
    fun dismissTask(context: Context,id: String) {
        val manager=requireNotNull(context.getSystemService(NotificationManager::class.java))
        manager.activeNotifications.filter { it.tag?.startsWith("task|$id|")==true }.forEach { manager.cancel(it.tag,it.id) }
    }
    fun removeInvalid(context: Context,rows: List<TaskEntity>,settings: ReminderSettings) {
        val manager=requireNotNull(context.getSystemService(NotificationManager::class.java))
        for(note in manager.activeNotifications) {
            val tag=note.tag ?: continue
            if(!tag.startsWith("task|")) {
                if(tag.startsWith("daily|")) {
                    val kind=ReminderKind.entries.firstOrNull { it.name==tag.split("|").getOrNull(1) }
                    if(kind!=null && (!settings.enabled(kind) || !ReminderChannels.enabled(context,kind) ||
                        (kind==ReminderKind.OVERDUE && Recurrence.unfinished(rows,LocalDateTime.now()).isEmpty()))) manager.cancel(note.tag,note.id)
                }
                continue
            }
            val extras=note.notification.extras
            val id=extras.getString("listamia.task") ?: continue
            val date=extras.getLong("listamia.day",Long.MIN_VALUE)
            val task=ReminderPolicy.resolve(rows,id,date,LocalDateTime.now())
            if(task==null || !ReminderPolicy.active(task) || !settings.enabled(ReminderPolicy.kind(task)) ||
                ReminderPolicy.selectedOffsets(task,settings).isEmpty() ||
                extras.getString("listamia.signature")!=ReminderPolicy.signature(task,settings) ||
                !ReminderChannels.enabled(context,ReminderPolicy.kind(task))) manager.cancel(note.tag,note.id)
        }
    }
}
