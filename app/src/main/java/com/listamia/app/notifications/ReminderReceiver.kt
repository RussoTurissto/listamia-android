package com.listamia.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.*

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        val result=goAsync()
        val app=context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if(intent.action=="com.listamia.app.REMINDER_ALARM") ReminderScheduler.reconcile(app)
                else ReminderScheduler.action(app,intent)
            } catch(e: Exception) {
                Log.w("ListamiaReminders","Reminder receiver failed",e)
                ReminderScheduler.request(app)
            } finally { result.finish() }
        }
    }
}
class ReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context,intent: Intent) {
        if(intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")) return
        val result=goAsync()
        val app=context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try { ReminderScheduler.initialize(app); ReminderScheduler.reconcile(app) }
            catch(e: Exception) { Log.w("ListamiaReminders","Restore failed",e); ReminderScheduler.request(app) }
            finally { result.finish() }
        }
    }
}
