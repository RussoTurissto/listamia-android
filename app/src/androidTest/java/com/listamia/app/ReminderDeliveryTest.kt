package com.listamia.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.*
import com.listamia.app.notifications.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReminderDeliveryTest {
    @Test fun scheduledReceiverPostsOneNotificationAndActionsUpdateTask() = runBlocking {
        val context=ApplicationProvider.getApplicationContext<Context>()
        if(Build.VERSION.SDK_INT>=33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName,Manifest.permission.POST_NOTIFICATIONS)
        }
        ReminderChannels.ensure(context)
        assertTrue(ReminderChannels.permitted(context))
        val manager=requireNotNull(context.getSystemService(NotificationManager::class.java))
        val db=ListamiaStore.get(context)
        val id="reminder-test-"+UUID.randomUUID()
        val task=TaskEntity(id,LocalDate.now().toEpochDay(),"Проверка напоминания",TaskCategory.WORK,
            createdAtEpochMillis=1,updatedAtEpochMillis=1,reminderOffsets="0",reminderMinute=1439)
        val settings=ReminderPreferences(context).read()
        val at=System.currentTimeMillis()+3000
        val snooze=SnoozedReminder(id,task.dateEpochDay,at,ReminderPolicy.signature(task,settings))
        fun active()=manager.activeNotifications.filter { it.tag?.startsWith("task|$id|")==true }
        suspend fun waitFor(predicate: suspend ()->Boolean) {
            repeat(150) { if(predicate()) return; delay(100) }
            assertTrue("Timed out waiting for reminder state",predicate())
        }
        try {
            db.taskDao().upsert(task)
            db.reminderDao().snooze(snooze)
            ReminderScheduler.reconcile(context)
            assertTrue(db.reminderDao().records().any { it.key=="snooze|$id|$at" && !it.delivered })
            delay((at-System.currentTimeMillis()).coerceAtLeast(0)+150)
            // Exercise the real receiver also on API 35 where the system can deny
            // exact alarms; Android 30 can fire the scheduled alarm independently.
            context.sendBroadcast(Intent(context,ReminderReceiver::class.java).setAction("com.listamia.app.REMINDER_ALARM"))
            waitFor { active().isNotEmpty() }
            assertEquals(1,active().size)
            val notification=active().single().notification
            assertEquals(ReminderKind.TASK.channel,notification.channelId)
            ReminderScheduler.reconcile(context)
            assertEquals(1,active().size)
            notification.actions[1].actionIntent.send()
            waitFor { db.reminderDao().snoozes().any { it.taskId==id && it.triggerAt>at+60_000 } }
            notification.actions[0].actionIntent.send()
            waitFor { db.taskDao().findById(id)?.status==TaskStatus.DONE }
            waitFor { active().isEmpty() && db.reminderDao().snoozes().none { it.taskId==id } }
        } finally {
            db.taskDao().deleteById(id)
            db.reminderDao().cancelSnooze(id)
            ReminderPublisher.dismissTask(context,id)
            ReminderScheduler.reconcile(context)
        }
    }
}
