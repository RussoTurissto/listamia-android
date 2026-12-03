package com.listamia.app.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.room.withTransaction
import androidx.work.*
import com.listamia.app.data.*
import java.time.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object ReminderScheduler {
    private val lock=Mutex()
    suspend fun <T> withRestoreLock(block:suspend ()->T):T = lock.withLock { block() }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private const val PERIODIC="listamia-reminder-repair"
    private const val REFRESH="listamia-reminder-refresh"
    private fun alarm(context: Context)=PendingIntent.getBroadcast(context,0,
        Intent(context,ReminderReceiver::class.java).setAction("com.listamia.app.REMINDER_ALARM"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun exactAllowed(context: Context)=Build.VERSION.SDK_INT<31 ||
        requireNotNull(context.getSystemService(AlarmManager::class.java)).canScheduleExactAlarms()
    fun initialize(context: Context) {
        ReminderChannels.ensure(context)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderRepairWorker>(30,TimeUnit.MINUTES).build())
    }
    fun kick(context: Context) {
        val app=context.applicationContext
        request(app)
        scope.launch { try { reconcile(app) } catch(e: Exception) { Log.w("ListamiaReminders","Immediate refresh failed",e) } }
    }
    fun request(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(REFRESH,ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<ReminderRepairWorker>().build())
    }
    @SuppressLint("ScheduleExactAlarm")
    private fun arm(context: Context,at: Long?) {
        val manager=requireNotNull(context.getSystemService(AlarmManager::class.java))
        val pending=alarm(context)
        if(at==null) { manager.cancel(pending); return }
        val time=maxOf(at,System.currentTimeMillis()+100)
        if(exactAllowed(context)) {
            try { manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,pending); return }
            catch(_: SecurityException) { /* permission changed between check and set */ }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,time,pending)
    }

    // All reconciliation paths (alarm, worker, edits, boot) share one mutex.
    // Previously planned due events only: newly created/edited overdue events
    // cannot accidentally turn into an immediate alert at midnight.
    suspend fun reconcile(context: Context) = lock.withLock {
        val db=ListamiaStore.get(context)
        val dao=db.reminderDao()
        ReminderChannels.ensure(context)
        val now=System.currentTimeMillis()
        val zone=ZoneId.systemDefault()
        val settings=ReminderPreferences(context).read()
        val rows=db.taskDao().all()
        val snoozes=dao.snoozes()
        val events=ReminderPolicy.events(rows,settings,now,zone,snoozes)
        val prior=dao.records().associateBy { it.key }
        val permitted=ReminderChannels.permitted(context)
        // Remove invalid snoozes, including tasks edited, deleted or completed.
        snoozes.filter { snooze -> events.none { it.snooze && it.task?.id==snooze.taskId } }
            .forEach { dao.cancelSnooze(it.taskId) }
        for(group in events.groupBy(ReminderPolicy::deliverySlot).values) {
            val due=group.filter { ReminderPolicy.due(it,prior[it.key],now) }
            if(due.isEmpty()) continue
            val alreadyDelivered=group.any { prior[it.key]?.let { record -> record.delivered && record.triggerAt==it.at } == true }
            // Re-read actual tasks immediately before posting; only one notification per delivery slot.
            db.withTransaction {
                val actualRows=db.taskDao().all()
                val actualSettings=ReminderPreferences(context).read()
                val actualEvents=ReminderPolicy.events(actualRows,actualSettings,now,zone,dao.snoozes())
                    .associateBy { it.key }
                val actual=due.firstNotNullOfOrNull { event -> actualEvents[event.key]?.takeIf { it.at==event.at } }
                if(!alreadyDelivered && actual!=null && permitted && ReminderChannels.enabled(context,actual.kind)) {
                    try { ReminderPublisher.post(context,actual,actualRows,Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime(),actualSettings) }
                    catch(e: SecurityException) { Log.w("ListamiaReminders","Notification permission changed",e) }
                }
                dao.save(due.map { ReminderRecord(it.key,it.at,true) })
                due.filter { it.snooze }.forEach { event -> event.task?.let { dao.cancelSnooze(it.id) } }
            }
        }
        val future=events.filter { it.at>now && prior[it.key]?.delivered!=true && permitted &&
            ReminderChannels.enabled(context,it.kind) }
        db.withTransaction {
            dao.clearPending()
            dao.save(future.map { ReminderRecord(it.key,it.at,false) })
            dao.purge(now-45L*24*60*60*1000)
        }
        // Periodic work handles distant occurrences and permission changes; the
        // exact alarm is always the earliest real event, never a repeating midnight alarm.
        val widgetAt=if(com.listamia.app.widget.DiaryWidget.hasWidgets(context)) {
            com.listamia.app.widget.DiaryWidget.refresh(context)
            com.listamia.app.widget.DiaryWidget.nextRefresh(rows,Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime(),zone,now)
        } else null
        arm(context,listOfNotNull(future.firstOrNull()?.at,widgetAt).minOrNull())
        ReminderPublisher.removeInvalid(context,db.taskDao().all(),settings)
    }

    suspend fun action(context: Context,intent: Intent) {
        lock.withLock {
            val id=intent.getStringExtra("taskId") ?: return@withLock
            val day=intent.getLongExtra("day",Long.MIN_VALUE)
            if(day==Long.MIN_VALUE) return@withLock
            val db=ListamiaStore.get(context)
            val settings=ReminderPreferences(context).read()
            val task=db.withTransaction {
                val item=ReminderPolicy.resolve(db.taskDao().all(),id,day,LocalDateTime.now())
                    ?.takeIf(ReminderPolicy::active) ?: return@withTransaction null
                if(intent.getStringExtra("signature")!=ReminderPolicy.signature(item,settings)) return@withTransaction null
                when(intent.action) {
                    "com.listamia.app.REMINDER_DONE" -> {
                        db.taskDao().upsert(item.copy(status=TaskStatus.DONE,updatedAtEpochMillis=System.currentTimeMillis()))
                        db.reminderDao().cancelSnooze(id)
                    }
                    "com.listamia.app.REMINDER_SNOOZE" -> {
                        val at=ReminderPolicy.snoozeAt(System.currentTimeMillis(),intent.getIntExtra("snoozeMinutes",10))
                        db.reminderDao().snooze(SnoozedReminder(id,day,at,ReminderPolicy.signature(item,settings)))
                        db.reminderDao().save(listOf(ReminderRecord("snooze|$id|$at",at,false)))
                    }
                    else -> return@withTransaction null
                }
                item
            }
            if(task!=null) ReminderPublisher.dismissTask(context,id)
        }
        reconcile(context)
    }
}

class ReminderRepairWorker(context: Context,params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = try {
        ReminderScheduler.reconcile(applicationContext)
        Result.success()
    } catch(e: kotlinx.coroutines.CancellationException) { throw e }
      catch(e: Exception) { Log.w("ListamiaReminders","Schedule refresh failed",e); Result.retry() }
}
