package com.listamia.app.notifications

import android.content.Context
import java.time.LocalDate

internal class ReminderPreferences(context: Context) {
    private val prefs=context.applicationContext.getSharedPreferences("listamia_reminders",Context.MODE_PRIVATE)
    fun read()=ReminderSettings(
        tasks=prefs.getBoolean("tasks",true),priority=prefs.getBoolean("priority",true),
        overdue=prefs.getBoolean("overdue",false),morning=prefs.getBoolean("morning",false),evening=prefs.getBoolean("evening",false),
        taskMinute=prefs.getInt("taskMinute",540).coerceIn(0,1439),
        priorityMinute=prefs.getInt("priorityMinute",540).coerceIn(0,1439),
        taskOffsets=prefs.getString("taskOffsets","0") ?: "0",
        priorityOffsets=prefs.getString("priorityOffsets","0") ?: "0",
        overdueMinute=prefs.getInt("overdueMinute",600).coerceIn(0,1439),
        overdueDays=prefs.getInt("overdueDays",1).coerceIn(1,7),
        overdueAnchor=prefs.getLong("overdueAnchor",LocalDate.now().toEpochDay()),
        morningMinute=prefs.getInt("morningMinute",540).coerceIn(0,1439),
        eveningMinute=prefs.getInt("eveningMinute",1200).coerceIn(0,1439),
        snoozeMinutes=ReminderPolicy.safeSnoozeMinutes(prefs.getInt("snoozeMinutes",10)))
    fun write(value: ReminderSettings) {
        check(prefs.edit().putBoolean("tasks",value.tasks).putBoolean("priority",value.priority)
            .putBoolean("overdue",value.overdue).putBoolean("morning",value.morning).putBoolean("evening",value.evening)
            .putInt("taskMinute",value.taskMinute).putInt("priorityMinute",value.priorityMinute)
            .putString("taskOffsets",value.taskOffsets).putString("priorityOffsets",value.priorityOffsets)
            .putInt("overdueMinute",value.overdueMinute).putInt("overdueDays",value.overdueDays).putLong("overdueAnchor",value.overdueAnchor)
            .putInt("morningMinute",value.morningMinute).putInt("eveningMinute",value.eveningMinute)
            .putInt("snoozeMinutes",ReminderPolicy.safeSnoozeMinutes(value.snoozeMinutes)).commit())
    }
}
