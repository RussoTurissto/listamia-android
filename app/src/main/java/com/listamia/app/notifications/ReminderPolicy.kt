package com.listamia.app.notifications

import com.listamia.app.data.TaskEntity
import com.listamia.app.data.TaskStatus
import com.listamia.app.data.SnoozedReminder
import com.listamia.app.data.ReminderRecord
import com.listamia.app.domain.Recurrence
import java.time.*

internal enum class ReminderKind(val channel: String, val label: String, val high: Boolean = false) {
    TASK("listamia.task", "Напоминания о задачах", true),
    PRIORITY("listamia.priority", "Приоритетные задачи", true),
    OVERDUE("listamia.overdue", "Просроченные задачи"),
    MORNING("listamia.morning", "Утренняя сводка"),
    EVENING("listamia.evening", "Вечерняя сводка")
}
internal data class ReminderSettings(
    val tasks: Boolean = true, val priority: Boolean = true, val overdue: Boolean = false,
    val morning: Boolean = false, val evening: Boolean = false,
    val taskMinute: Int = 540, val priorityMinute: Int = 540,
    val taskOffsets: String = "0", val priorityOffsets: String = "0",
    val overdueMinute: Int = 600, val overdueDays: Int = 1, val overdueAnchor: Long = 0,
    val morningMinute: Int = 540, val eveningMinute: Int = 1200,
    val snoozeMinutes: Int = 10
) {
    fun enabled(kind: ReminderKind) = when(kind) {
        ReminderKind.TASK -> tasks; ReminderKind.PRIORITY -> priority; ReminderKind.OVERDUE -> overdue
        ReminderKind.MORNING -> morning; ReminderKind.EVENING -> evening
    }
}
internal data class ReminderEvent(val key: String, val at: Long, val kind: ReminderKind,
    val day: Long, val task: TaskEntity? = null, val snooze: Boolean = false)

internal object ReminderPolicy {
    const val GRACE = 60L * 60 * 1000
    const val HORIZON = 8L
    val snoozeChoices = listOf(5, 10, 15, 30, 60, 120)
    fun safeSnoozeMinutes(value: Int): Int = value.takeIf { it in snoozeChoices } ?: 10
    fun snoozeAt(now: Long, minutes: Int): Long = now + safeSnoozeMinutes(minutes) * 60_000L
    fun validOffsets(value: String?): Boolean {
        if(value.isNullOrEmpty()) return true
        val parts=value.split(",")
        return parts.size<=10 && parts.all { it.toIntOrNull()?.let { n -> n in 0..1440 } == true } && parts.map { it.toIntOrNull() }.distinct().size==parts.size
    }
    fun due(event: ReminderEvent, record: ReminderRecord?, now: Long): Boolean =
        event.at<=now && event.at>=now-GRACE && record!=null && record.key==event.key && !record.delivered && record.triggerAt==event.at
    // Different leads can resolve to the same instant during a DST gap.
    // Keep individual persistent identities, but publish at most one alert per task and instant.
    fun deliverySlot(event: ReminderEvent): String =
        event.task?.let { "${it.id}|${event.day}|${event.at}|${event.kind.name}" } ?: event.key
    fun offsets(value: String): List<Int> = value.split(",").mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 0..1440 } }.distinct().sorted()
    fun kind(task: TaskEntity) = if(task.priority) ReminderKind.PRIORITY else ReminderKind.TASK
    fun baseMinute(task: TaskEntity, settings: ReminderSettings) =
        task.reminderMinute ?: task.startMinute ?: if(task.priority) settings.priorityMinute else settings.taskMinute
    fun selectedOffsets(task: TaskEntity, settings: ReminderSettings) =
        task.reminderOffsets ?: if(task.priority) settings.priorityOffsets else settings.taskOffsets
    fun active(task: TaskEntity) = !task.cancelled && task.status in setOf(TaskStatus.PLANNED,TaskStatus.NOT_DONE)
    fun signature(task: TaskEntity, settings: ReminderSettings) =
        "${task.dateEpochDay}|${task.startMinute}|${task.endMinute}|${baseMinute(task,settings)}|${selectedOffsets(task,settings)}|${task.priority}"
    // Convert the wall clock only once. atZone picks the earlier offset in the
    // autumn overlap and shifts forward across a nonexistent spring time.
    fun instant(day: LocalDate, minute: Int, zone: ZoneId): Long =
        day.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()
    fun resolve(rows: List<TaskEntity>, id: String, day: Long, now: LocalDateTime): TaskEntity? =
        runCatching { LocalDate.ofEpochDay(day) }.getOrNull()?.let { date ->
            Recurrence.tasksOn(rows,date,now).firstOrNull { it.id==id }
        }
    fun events(rows: List<TaskEntity>, settings: ReminderSettings, now: Long, zone: ZoneId,
        snoozes: List<SnoozedReminder> = emptyList()): List<ReminderEvent> {
        val local=Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        val today=local.toLocalDate()
        val result=mutableListOf<ReminderEvent>()
        for(i in -1L..HORIZON+1) {
            val date=today.plusDays(i)
            val day=date.toEpochDay()
            Recurrence.tasksOn(rows,date,local).filter{it.dateEpochDay==day&&active(it)}.forEach { task ->
                val kind=kind(task)
                if(!settings.enabled(kind)) return@forEach
                val base=baseMinute(task,settings)
                if(base !in 0..1439) return@forEach
                offsets(selectedOffsets(task,settings)).forEach { lead ->
                    val at=date.atStartOfDay().plusMinutes(base.toLong()-lead).atZone(zone).toInstant().toEpochMilli()
                    if(at>=task.createdAtEpochMillis && at>=now-GRACE)
                        result+=ReminderEvent("task|${task.id}|$day|$base|$lead",at,kind,day,task)
                }
            }
            fun daily(kind: ReminderKind, minute: Int) {
                if(!settings.enabled(kind)) return
                if(kind==ReminderKind.OVERDUE && Math.floorMod(day-settings.overdueAnchor,settings.overdueDays.coerceIn(1,7).toLong())!=0L) return
                val at=instant(date,minute,zone)
                if(at>=now-GRACE) result+=ReminderEvent("daily|${kind.name}|$day|$minute",at,kind,day)
            }
            daily(ReminderKind.MORNING,settings.morningMinute)
            daily(ReminderKind.EVENING,settings.eveningMinute)
            daily(ReminderKind.OVERDUE,settings.overdueMinute)
        }
        snoozes.forEach { item ->
            val task=resolve(rows,item.taskId,item.day,local)
            if(task!=null && active(task) && settings.enabled(kind(task)) &&
                selectedOffsets(task,settings).isNotEmpty() && signature(task,settings)==item.signature && item.triggerAt>=now-GRACE)
                result+=ReminderEvent("snooze|${item.taskId}|${item.triggerAt}",item.triggerAt,kind(task),item.day,task,true)
        }
        return result.distinctBy { it.key }.sortedWith(compareBy({it.at},{it.key}))
    }
}
