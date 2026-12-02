package com.listamia.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverdueNotificationTest {
    @get:Rule val rule=createEmptyComposeRule()

    @Test
    fun overdueNotificationOpensLiveReviewAndBatchUndo() = kotlinx.coroutines.runBlocking {
        val app=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        if(android.os.Build.VERSION.SDK_INT>=33) {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(app.packageName,android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val monitor=androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
        fun activities(vararg stages:androidx.test.runner.lifecycle.Stage):List<MainActivity> {
            var result=emptyList<MainActivity>()
            instrumentation.runOnMainSync {
                result=stages.flatMap{monitor.getActivitiesInStage(it)}.filterIsInstance<MainActivity>().distinct()
            }
            return result
        }
        val liveStages=arrayOf(androidx.test.runner.lifecycle.Stage.CREATED,androidx.test.runner.lifecycle.Stage.STARTED,
            androidx.test.runner.lifecycle.Stage.RESUMED,androidx.test.runner.lifecycle.Stage.PAUSED,androidx.test.runner.lifecycle.Stage.STOPPED)
        // Do not pre-launch ActivityScenario: a notification owns its launch task.
        instrumentation.runOnMainSync {
            liveStages.flatMap{monitor.getActivitiesInStage(it)}.filterIsInstance<MainActivity>().distinct().forEach{it.finish()}
        }
        rule.waitUntil(15000){activities(*liveStages).isEmpty()}
        val prefs=com.listamia.app.notifications.ReminderPreferences(app)
        val old=prefs.read()
        val settings=old.copy(overdue=true)
        val dao=com.listamia.app.data.ListamiaStore.get(app).taskDao()
        val manager=requireNotNull(app.getSystemService(android.app.NotificationManager::class.java))
        val now=java.time.LocalDateTime.now()
        val day=now.toLocalDate().toEpochDay()
        val tasks=List(2){i->com.listamia.app.data.TaskEntity("review-"+UUID.randomUUID(),day-2+i,
            "Проверка списка "+UUID.randomUUID(),com.listamia.app.data.TaskCategory.WORK,
            createdAtEpochMillis=1,updatedAtEpochMillis=1,status=com.listamia.app.data.TaskStatus.NOT_DONE)}
        val event=com.listamia.app.notifications.ReminderEvent("daily|OVERDUE|$day|test-${UUID.randomUUID()}",
            System.currentTimeMillis(),com.listamia.app.notifications.ReminderKind.OVERDUE,day)
        try {
            prefs.write(settings)
            com.listamia.app.notifications.ReminderChannels.ensure(app)
            tasks.forEach{dao.upsert(it)}
            com.listamia.app.notifications.ReminderPublisher.post(app,event,dao.all(),now,settings)
            org.junit.Assert.assertTrue("Overdue channel must be enabled",com.listamia.app.notifications.ReminderChannels.enabled(app,com.listamia.app.notifications.ReminderKind.OVERDUE))
            // NotificationManager posts asynchronously on both Android versions.
            val notification=kotlinx.coroutines.withTimeout(15000) {
                var posted=manager.activeNotifications.firstOrNull{it.tag==event.key}
                while(posted==null) {
                    kotlinx.coroutines.delay(100)
                    posted=manager.activeNotifications.firstOrNull{it.tag==event.key}
                }
                requireNotNull(posted).notification
            }
            assertEquals(com.listamia.app.notifications.ReminderKind.OVERDUE.channel,notification.channelId)
            // Cold start using the actual published PendingIntent.
            notification.contentIntent.send()
            rule.waitUntil(25000){activities(androidx.test.runner.lifecycle.Stage.RESUMED).size==1}
            val original=activities(androidx.test.runner.lifecycle.Stage.RESUMED).single()
            rule.waitUntil(25000){rule.onAllNodesWithTag("overdue-close").fetchSemanticsNodes().isNotEmpty()}
            // Warm launch through the same actual PendingIntent after closing the dialog.
            rule.onNodeWithTag("overdue-close").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(15000){rule.onAllNodesWithTag("overdue-close").fetchSemanticsNodes().isEmpty()}
            notification.contentIntent.send()
            rule.waitUntil(25000){rule.onAllNodesWithTag("overdue-close").fetchSemanticsNodes().isNotEmpty()}
            org.junit.Assert.assertSame("Notification should reuse the current activity",original,
                activities(androidx.test.runner.lifecycle.Stage.RESUMED).single())
            tasks.forEach{task->
                val tag="overdue-select-${task.id}"
                rule.waitUntil(25000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
                rule.onNodeWithTag(tag).assertIsOff()
            }
            rule.onNodeWithTag("overdue-done").assertIsNotEnabled()
            val first=rule.onNodeWithTag("overdue-select-${tasks.first().id}")
            first.performSemanticsAction(SemanticsActions.OnClick)
            first.assertIsOn()
            rule.onNodeWithTag("overdue-done").assertIsEnabled()
            first.performSemanticsAction(SemanticsActions.OnClick)
            first.assertIsOff()
            rule.onNodeWithTag("overdue-select-all").performSemanticsAction(SemanticsActions.OnClick)
            tasks.forEach{rule.onNodeWithTag("overdue-select-${it.id}").assertIsOn()}
            rule.onNodeWithTag("overdue-clear-selection").performSemanticsAction(SemanticsActions.OnClick)
            tasks.forEach{rule.onNodeWithTag("overdue-select-${it.id}").assertIsOff()}
            rule.onNodeWithTag("overdue-done").assertIsNotEnabled()
            tasks.forEach{task->
                rule.onNodeWithTag("overdue-select-${task.id}").performSemanticsAction(SemanticsActions.OnClick)
                rule.onNodeWithTag("overdue-select-${task.id}").assertIsOn()
            }
            rule.onNodeWithTag("overdue-done").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(25000){tasks.all{rule.onAllNodesWithTag("overdue-select-${it.id}").fetchSemanticsNodes().isEmpty()}}
            tasks.forEach{assertEquals(com.listamia.app.data.TaskStatus.DONE,dao.findById(it.id)?.status)}
            rule.onNodeWithTag("overdue-undo").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(25000){tasks.all{rule.onAllNodesWithTag("overdue-select-${it.id}").fetchSemanticsNodes().isNotEmpty()}}
            tasks.forEach{assertEquals(com.listamia.app.data.TaskStatus.NOT_DONE,dao.findById(it.id)?.status)}
            rule.onNodeWithTag("overdue-close").performSemanticsAction(SemanticsActions.OnClick)
            rule.waitUntil(15000){rule.onAllNodesWithTag("overdue-close").fetchSemanticsNodes().isEmpty()}
        } finally {
            try {
                instrumentation.runOnMainSync {
                    liveStages.flatMap{monitor.getActivitiesInStage(it)}.filterIsInstance<MainActivity>().distinct().forEach{it.finish()}
                }
                rule.waitUntil(15000){activities(*liveStages).isEmpty()}
            } finally {
                manager.cancel(event.key,700)
                tasks.forEach{dao.deleteById(it.id)}
                prefs.write(old)
                com.listamia.app.notifications.ReminderScheduler.reconcile(app)
            }
        }
    }

}
