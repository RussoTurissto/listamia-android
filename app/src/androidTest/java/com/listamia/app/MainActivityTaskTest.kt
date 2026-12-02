package com.listamia.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTaskTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitForTitle(title: String, phase: String) {
        try {
            rule.waitUntil(25_000) { rule.onAllNodesWithTag("task-row-$title").fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            throw AssertionError("Задача не отображается: $phase", error)
        }
    }

    @Test
    fun overdueNotificationOpensLiveReviewAndBatchUndo() = kotlinx.coroutines.runBlocking {
        val app=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        if(android.os.Build.VERSION.SDK_INT>=33) {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(app.packageName,android.Manifest.permission.POST_NOTIFICATIONS)
        }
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
            val original=rule.activity
            // Send the actual published PendingIntent while the existing activity is resumed.
            rule.runOnIdle { notification.contentIntent.send() }
            rule.waitUntil(25000){rule.onAllNodesWithTag("overdue-close").fetchSemanticsNodes().isNotEmpty()}
            org.junit.Assert.assertSame("Notification should reuse the current activity",original,rule.activity)
            tasks.forEach{task->
                val tag="overdue-select-${task.id}"
                rule.waitUntil(25000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
                rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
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
            manager.cancel(event.key,700)
            tasks.forEach{dao.deleteById(it.id)}
            prefs.write(old)
            com.listamia.app.notifications.ReminderScheduler.reconcile(app)
        }
    }

    @Test
    fun createTaskAndRetainAfterRecreate() {
        val title = "Тестовая задача " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "после сохранения")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        waitForTitle(title, "после пересоздания Activity")
    }

    @Test
    fun draftFilesAreDiscardedOrCommittedWithTask() = kotlinx.coroutines.runBlocking {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = com.listamia.app.data.ListamiaStore.get(app)
        val vm = rule.runOnIdle { androidx.lifecycle.ViewModelProvider(rule.activity)[com.listamia.app.ui.today.TodayViewModel::class.java] }
        val storage = com.listamia.app.data.AttachmentStorage(app)
        val files = db.attachmentDao()
        for (save in listOf(false, true)) {
            val owner = "draft:" + UUID.randomUUID()
            val item = storage.copyStream(owner, "test.txt", "text/plain") { "voice draft".byteInputStream() }
            files.insert(item)
            try {
                org.junit.Assert.assertFalse(files.forBackup().any { it.id == item.id })
                if (save) {
                    val draft = com.listamia.app.domain.TaskDraft(null, "Черновик " + UUID.randomUUID(),
                        com.listamia.app.data.TaskCategory.WORK, java.time.LocalDate.now().toEpochDay(),
                        false, null, null, "")
                    val result = kotlinx.coroutines.CompletableDeferred<String?>()
                    vm.save(draft, null, owner) { result.complete(it) }
                    org.junit.Assert.assertNull(kotlinx.coroutines.withTimeout(15000) { result.await() })
                    val task = db.taskDao().all().single { it.title == draft.title }
                    assertEquals(item.id, files.forOwner("task:" + task.id).single().id)
                    assertEquals("voice draft", app.contentResolver.openInputStream(storage.openUri(item))!!.bufferedReader().use { it.readText() })
                } else {
                    vm.discardDraftAttachments(owner)
                    org.junit.Assert.assertTrue(runCatching { storage.openUri(item) }.isFailure)
                }
                org.junit.Assert.assertTrue(files.forOwner(owner).isEmpty())
            } finally {
                files.delete(item.id)
                storage.remove(item)
            }
        }
    }

    @Test
    fun togglingTaskStatusDoesNotShowFeedback() {
        val title = "Статус " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "перед отметкой")
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("task-saved-notice").fetchSemanticsNodes().isEmpty() }
        // Scope the status marker to this task, not tasks left over from other tests.
        rule.onNodeWithTag("status-mark-$title").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) {
            val node = rule.onAllNodesWithTag("status-mark-$title").fetchSemanticsNodes().firstOrNull()
            node?.config?.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains("Выполнена") } == true
        }
        rule.onNodeWithTag("feedback-notice").assertDoesNotExist()
        rule.onNodeWithText("Отменить").assertDoesNotExist()
        rule.onNodeWithText("Статус: Выполнена").assertDoesNotExist()
        // Undo is inside the task detail, not a notification on the diary page.
        rule.onNodeWithTag("task-row-$title").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("undo-task-status").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) {
            rule.onAllNodesWithTag("undo-task-status").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun groupMoveUndoRestoresOriginalDateAndDoesNotLoseTasks() = kotlinx.coroutines.runBlocking {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = com.listamia.app.data.ListamiaStore.get(app)
        val vm = rule.runOnIdle { androidx.lifecycle.ViewModelProvider(rule.activity)[com.listamia.app.ui.today.TodayViewModel::class.java] }
        val day = java.time.LocalDate.now().plusDays(1).toEpochDay()
        val rows = List(2) { com.listamia.app.data.TaskEntity(UUID.randomUUID().toString(), day,
            "Undo move " + UUID.randomUUID(), com.listamia.app.data.TaskCategory.WORK,
            createdAtEpochMillis = 1, updatedAtEpochMillis = 1) }
        try {
            rows.forEach { db.taskDao().upsert(it) }
            val moved = kotlinx.coroutines.CompletableDeferred<String?>()
            vm.moveTasks(rows, day + 1) { moved.complete(it) }
            org.junit.Assert.assertNull(kotlinx.coroutines.withTimeout(15000) { moved.await() })
            val token = requireNotNull(vm.taskUndo.value)
            val restored = kotlinx.coroutines.CompletableDeferred<String?>()
            vm.undoTaskAction(token) { restored.complete(it) }
            org.junit.Assert.assertNull(kotlinx.coroutines.withTimeout(15000) { restored.await() })
            for (row in rows) {
                val current = requireNotNull(db.taskDao().findById(row.id))
                assertEquals(row, current.copy(updatedAtEpochMillis = row.updatedAtEpochMillis))
            }
        } finally { rows.forEach { db.taskDao().deleteById(it.id) } }
        Unit
    }

    @Test
    fun changingDateInEditorShowsTaskOnDestination() {
        val destination = java.time.LocalDate.now().plusDays(2)
        val title = "Перенос даты " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-date").performSemanticsAction(SemanticsActions.OnClick)
        if(java.time.YearMonth.from(destination)!=java.time.YearMonth.from(java.time.LocalDate.now()))
            rule.onNodeWithTag("next-month").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("calendar-day-"+destination).performSemanticsAction(SemanticsActions.OnClick)
        val expectedDate = destination.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale("ru")))
        rule.onNodeWithTag("task-date").assertTextContains("Дата").assertTextContains(expectedDate)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "после выбора другой даты")
        rule.onNodeWithText(destination.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale("ru"))), substring = true).assertExists()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onNodeWithTag("open-calendar").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("calendar-day-" + destination).performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "после пересоздания Activity на другой дате")
    }

    @Test
    fun calendarSelectsDayAndToday() {
        val today = java.time.LocalDate.now()
        rule.onNodeWithTag("open-calendar").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("calendar-day-" + today).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("today-button").assertDoesNotExist()
        rule.onNodeWithText("Календарь").assertDoesNotExist()
        rule.onNodeWithTag("next-day").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("today-button").assertExists()
        val title = "Задача на завтра " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "на завтра")
        rule.onNodeWithTag("today-button").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("task-row-" + title).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("next-day").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "возврат на завтра")
    }

    @Test
    fun editAndDeleteTask() {
        val title = "Задача " + UUID.randomUUID()
        val updated = "Обновлена " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-personal").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "перед редактированием")

        rule.onNodeWithTag("task-row-$title").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("edit-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextClearance()
        rule.onNodeWithTag("task-title-input").performTextInput(updated)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(updated, "после редактирования")

        rule.onNodeWithTag("task-row-$updated").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("delete-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("confirm-delete-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithText(updated).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun compactRepeatMenuShowsOnlyRelevantSettings() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-interval").assertDoesNotExist()
        rule.onNodeWithTag("repeat-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-WEEKLY").assertDoesNotExist()
        rule.onNodeWithTag("repeat-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-WEEKLY").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-interval").assertExists()
        rule.onNodeWithTag("repeat-day-0").assertExists()
        rule.onNodeWithTag("repeat-done").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-menu").assertTextContains("Еженедельно")
        rule.onNodeWithTag("repeat-NONE").assertDoesNotExist()
        rule.onNodeWithTag("repeat-end-COUNT").assertDoesNotExist()
        rule.onNodeWithTag("repeat-end-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-end-COUNT").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-end-count").assertExists()
        rule.onNodeWithTag("repeat-end-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-end-NEVER").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-end-count").assertDoesNotExist()
        rule.onNodeWithTag("repeat-menu").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-NONE").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-interval").assertDoesNotExist()
        rule.onNodeWithTag("repeat-end-menu").assertDoesNotExist()
        rule.onNodeWithTag("repeat-done").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("repeat-menu").assertExists()
    }

    @Test
    fun noteAutosavesAndOpensFromSearch() {
        val note = "Текст заметки " + UUID.randomUUID()
        rule.waitUntil(15_000) {
            val node = rule.onAllNodesWithTag("open-note").fetchSemanticsNodes().firstOrNull()
            node != null && !node.config.contains(SemanticsProperties.Disabled)
        }
        rule.onNodeWithTag("open-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("note-input").performTextClearance()
        rule.onNodeWithTag("note-input").performTextInput(note)
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Сохранено автоматически").fetchSemanticsNodes().isNotEmpty() }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onNodeWithTag("note-input").assertExists()
        assertEquals(note, rule.onNodeWithTag("note-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("next-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("previous-note").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(note, rule.onNodeWithTag("note-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("close-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("open-search").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("search-input").performTextInput(note)
        val tag = "search-note-" + java.time.LocalDate.now().toEpochDay()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("note-input").assertExists()
        assertEquals(note, rule.onNodeWithTag("note-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("delete-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("confirm-delete-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Сохранено автоматически").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("", rule.onNodeWithTag("note-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("close-note").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Пока нет заметок").assertExists()
    }

    @Test
    fun searchOpensTask() {
        val title = "Поисковая задача " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "перед поиском")
        rule.onNodeWithTag("open-search").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("search-input").performTextInput(title)
        val tag = "search-task-" + title
        rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("edit-task").assertExists()
        rule.onNodeWithTag("task-attachments").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("add-attachment").assertExists()
        rule.onNodeWithTag("add-camera").assertExists()
        rule.onNodeWithTag("add-gallery").assertExists()
        rule.onNodeWithTag("close-attachments").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("edit-task").assertExists()
    }

    @Test
    fun draftSurvivesConfigurationRecreation() {
        val title = "Черновик " + UUID.randomUUID()
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput(title)
        rule.onNodeWithTag("category-work").performSemanticsAction(SemanticsActions.OnClick)
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertEquals(title, rule.onNodeWithTag("task-title-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        waitForTitle(title, "после пересоздания редактора")
    }

    @Test
    fun settingsOpenAndStatisticsChangesPeriod() {
        rule.onNodeWithTag("open-settings").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("open-statistics").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("stats-WEEK").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("stats-created").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("stats-MONTH").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("stats-created").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("close-statistics").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("open-settings").assertExists()
    }

    @Test
    fun keyboardKeepsEditorHeaderAndSaveButtonVisible() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput("набрать текст")
        rule.waitForIdle()
        rule.onNodeWithText("Новая задача").assertIsDisplayed()
        rule.onNodeWithTag("task-title-input").assertIsDisplayed()
        rule.onNodeWithTag("save-task").assertIsDisplayed()
    }

    @Test
    fun textStartsWithUppercaseIncludingPastedInput() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("task-title-input").performTextInput("купить продукты")
        assertEquals("Купить продукты", rule.onNodeWithTag("task-title-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNodeWithTag("task-title-input").performTextClearance()
        rule.onNodeWithTag("task-title-input").performTextInput("https://example.com")
        assertEquals("https://example.com", rule.onNodeWithTag("task-title-input").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test
    fun editorRejectsMissingCategoryAndTitle() {
        rule.onNodeWithTag("create-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("save-task").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText("Введите название задачи").assertExists()
        rule.onNodeWithText("Выберите категорию").assertExists()
    }
}
