package com.listamia.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.MIGRATION_9_10
import com.listamia.app.data.MIGRATION_10_11
import com.listamia.app.data.MIGRATION_11_12
import com.listamia.app.data.MIGRATION_12_13
import com.listamia.app.data.MIGRATION_13_14
import com.listamia.app.data.MIGRATION_14_15
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import com.listamia.app.data.installSyncTaskTriggers
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListamiaDatabaseTest {
    private val database: ListamiaDatabase by lazy {
        Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ListamiaDatabase::class.java,
        ).addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = installSyncTaskTriggers(db)
        }).build()
    }

    @After
    fun closeDb() {
        database.close()
    }

    @Test
    fun publishedDiarySchemaUpgradesWithoutChangingExistingEntries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "diary-upgrade-${UUID.randomUUID()}.db"
        val task = TaskEntity("migration-task", 20_000, "Старая задача", TaskCategory.WORK,
            createdAtEpochMillis = 1, updatedAtEpochMillis = 2)
        val note = DailyNoteEntity(task.dateEpochDay, "Старая заметка", 3)
        fun open() = Room.databaseBuilder(context, ListamiaDatabase::class.java, name)
            .addMigrations(MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
            .build()

        try {
            val before = open()
            try {
                before.taskDao().upsert(task)
                before.dailyNoteDao().upsert(note)
            } finally {
                before.close()
            }
            // Version 9 used these same diary tables, before the sync journal existed.
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
                for (table in listOf("sync_task_conflicts", "sync_task_versions", "sync_task_peer",
                    "sync_task_changes", "sync_journal_state", "sync_note_baselines", "sync_attachment_state")) {
                    old.execSQL("DROP TABLE $table")
                }
                old.version = 9
            }

            val after = open()
            try {
                assertEquals(task, after.taskDao().findById(task.id))
                assertEquals(listOf(note), after.dailyNoteDao().all())
                val journal = after.syncJournalDao()
                assertEquals(null, journal.peer())
                val edited = task.copy(title = "После обновления")
                after.taskDao().upsert(edited)
                assertEquals(null, journal.pending(task.id))
                journal.enable()
                after.taskDao().deleteById(task.id)
                assertEquals(true, journal.pending(task.id)?.deleted)
            } finally {
                after.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test
    fun taskJournalTracksOnlyCommittedChangesAndKeepsDeletion() = runBlocking {
        val task = TaskEntity("journal-task", 20_000, "Тест", TaskCategory.WORK,
            createdAtEpochMillis = 1, updatedAtEpochMillis = 1)
        database.taskDao().upsert(task)
        val sqlite = database.openHelper.writableDatabase
        fun changes(): List<Triple<Long, String, Int>> = sqlite.query(
            "SELECT sequence, taskId, deleted FROM sync_task_changes ORDER BY sequence",
        ).use { cursor -> buildList {
            while (cursor.moveToNext()) add(Triple(cursor.getLong(0), cursor.getString(1), cursor.getInt(2)))
        } }
        assertEquals(emptyList<Triple<Long, String, Int>>(), changes())
        sqlite.execSQL("INSERT INTO sync_journal_state VALUES(1,1)")
        database.taskDao().upsert(task.copy(title = "Сохранено"))
        val before = changes().single()
        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            runBlocking {
                database.withTransaction {
                    database.taskDao().deleteById(task.id)
                    error("Откат транзакции")
                }
            }
        }
        assertEquals(listOf(before), changes())
        database.taskDao().deleteById(task.id)
        val deleted = changes().single()
        org.junit.Assert.assertTrue(deleted.first > before.first)
        assertEquals(task.id, deleted.second)
        assertEquals(1, deleted.third)
    }

    @Test
    fun attachmentMetadataAndLocalCopy() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storage = com.listamia.app.data.AttachmentStorage(context)
        val owner = com.listamia.app.data.dayAttachmentOwner(20_000)
        val bytes = "Данные документа".toByteArray()
        val item = storage.copyStream(owner, "test.txt", "text/plain") { bytes.inputStream() }
        try {
            database.attachmentDao().insert(item)
            assertEquals(listOf(item), database.attachmentDao().forOwner(owner))
            val movedOwner = com.listamia.app.data.taskAttachmentOwner("series:20000")
            database.attachmentDao().moveOwner(owner, movedOwner)
            assertEquals(emptyList<com.listamia.app.data.AttachmentEntity>(), database.attachmentDao().forOwner(owner))
            assertEquals(listOf(item.copy(owner = movedOwner)), database.attachmentDao().forSeries("task:series"))
            val actual = context.contentResolver.openInputStream(storage.openUri(item))!!.use { it.readBytes() }
            org.junit.Assert.assertArrayEquals(bytes, actual)
            storage.remove(item)
            database.attachmentDao().delete(item.id)
            assertEquals(emptyList<com.listamia.app.data.AttachmentEntity>(), database.attachmentDao().forOwner(movedOwner))
        } finally {
            storage.remove(item)
        }
    }

    @Test
    fun cameraOutputCopiesOriginalAndRenameKeepsBytes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val directory = java.io.File(context.cacheDir, "attachment-camera").apply { mkdirs() }
        val file = java.io.File(directory, "test-" + java.util.UUID.randomUUID() + ".jpg")
        val bitmap = android.graphics.Bitmap.createBitmap(1200, 900, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        try {
            file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it)) }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".attachments", file)
            val intent = androidx.activity.result.contract.ActivityResultContracts.TakePicture().createIntent(context, uri)
            assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE, intent.action)
            assertEquals(uri, intent.getParcelableExtra<android.net.Uri>(android.provider.MediaStore.EXTRA_OUTPUT))
            val storage = com.listamia.app.data.AttachmentStorage(context)
            val item = storage.copy("day:20000", uri)
            try {
                assertEquals("image/jpeg", item.mime)
                assertEquals(file.length(), item.bytes)
                database.attachmentDao().insert(item)
                database.attachmentDao().rename(item.id, "Новое имя.jpg")
                val renamed = database.attachmentDao().forOwner(item.owner).single()
                assertEquals("Новое имя.jpg", renamed.name)
                org.junit.Assert.assertArrayEquals(file.readBytes(),
                    context.contentResolver.openInputStream(storage.openUri(renamed))!!.use { it.readBytes() })
                database.attachmentDao().delete(item.id)
            } finally { storage.remove(item) }
        } finally { bitmap.recycle(); file.delete() }
    }

    @Test
    fun savesAndRetrievesTasks() = runBlocking {
        val task = TaskEntity(
            id = "task-1",
            dateEpochDay = 20_000,
            title = "Запланировать встречу",
            category = TaskCategory.WORK,
            createdAtEpochMillis = 1,
            updatedAtEpochMillis = 1,
        )
        database.taskDao().upsert(task)
        assertNotNull(database.taskDao().findById("task-1"))
        assertEquals(listOf(task), database.taskDao().observeByDay(20_000).first())
        database.taskDao().deleteById("task-1")
        assertEquals(null, database.taskDao().findById("task-1"))
    }

    @Test
    fun migratesVersionOneWithoutDataLoss() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-" + java.util.UUID.randomUUID() + ".db"
        context.openOrCreateDatabase(name, android.content.Context.MODE_PRIVATE, null).use { legacy ->
            legacy.execSQL("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY, date_epoch_day INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, priority INTEGER NOT NULL, status TEXT NOT NULL, startMinute INTEGER, endMinute INTEGER, description TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
            legacy.execSQL("CREATE INDEX index_tasks_date_epoch_day ON tasks(date_epoch_day)")
            legacy.execSQL("CREATE TABLE daily_notes (date_epoch_day INTEGER NOT NULL PRIMARY KEY, content TEXT NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
            legacy.execSQL("INSERT INTO tasks VALUES ('old', 20000, 'Старая задача', 'WORK', 0, 'DONE', 540, 600, 'Описание', 1, 2)")
            legacy.execSQL("INSERT INTO daily_notes VALUES (20000, 'Старая заметка', 2)")
            legacy.version = 1
        }
        val migrated = Room.databaseBuilder(context, ListamiaDatabase::class.java, name)
            .addMigrations(com.listamia.app.data.MIGRATION_1_2, com.listamia.app.data.MIGRATION_2_3, com.listamia.app.data.MIGRATION_3_4, com.listamia.app.data.MIGRATION_4_5, com.listamia.app.data.MIGRATION_5_6, com.listamia.app.data.MIGRATION_6_7, com.listamia.app.data.MIGRATION_7_8, com.listamia.app.data.MIGRATION_8_9, com.listamia.app.data.MIGRATION_9_10, com.listamia.app.data.MIGRATION_10_11).build()
        try {
            val task = migrated.taskDao().findById("old")
            assertEquals("Старая задача", task?.title)
            assertEquals("NONE", task?.repeatRule)
            assertEquals("",task?.checklistData)
            assertEquals(null,task?.customCategoryId)
            assertEquals(emptyList<com.listamia.app.data.CategoryDefinition>(),migrated.categoryDao().all())
            assertEquals(com.listamia.app.data.TaskStatus.DONE, task?.status)
            assertEquals(540, task?.startMinute)
            assertEquals("Старая заметка", migrated.dailyNoteDao().observeByDay(20_000).first()?.content)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratesVersionTwoWithoutLosingData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-v2-" + java.util.UUID.randomUUID() + ".db"
        context.openOrCreateDatabase(name, android.content.Context.MODE_PRIVATE, null).use { legacy ->
            legacy.execSQL("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY, date_epoch_day INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, priority INTEGER NOT NULL, status TEXT NOT NULL, startMinute INTEGER, endMinute INTEGER, description TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL, repeatRule TEXT NOT NULL DEFAULT 'NONE', repeatInterval INTEGER NOT NULL DEFAULT 1, repeatDays INTEGER NOT NULL DEFAULT 0, seriesId TEXT, occurrenceDay INTEGER, cancelled INTEGER NOT NULL DEFAULT 0)")
            legacy.execSQL("CREATE INDEX index_tasks_date_epoch_day ON tasks(date_epoch_day)")
            legacy.execSQL("CREATE TABLE daily_notes (date_epoch_day INTEGER NOT NULL PRIMARY KEY, content TEXT NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
            legacy.execSQL("INSERT INTO tasks VALUES ('old', 20000, 'Старая задача', 'WORK', 0, 'DONE', NULL, NULL, 'Описание', 1, 2, 'DAILY', 1, 0, NULL, NULL, 0)")
            legacy.execSQL("INSERT INTO daily_notes VALUES (20000, 'Старая заметка', 2)")
            legacy.version = 2
        }
        val migrated = Room.databaseBuilder(context, ListamiaDatabase::class.java, name)
            .addMigrations(com.listamia.app.data.MIGRATION_2_3, com.listamia.app.data.MIGRATION_3_4, com.listamia.app.data.MIGRATION_4_5, com.listamia.app.data.MIGRATION_5_6, com.listamia.app.data.MIGRATION_6_7, com.listamia.app.data.MIGRATION_7_8, com.listamia.app.data.MIGRATION_8_9, com.listamia.app.data.MIGRATION_9_10, com.listamia.app.data.MIGRATION_10_11).build()
        try {
            assertEquals("DAILY", migrated.taskDao().findById("old")?.repeatRule)
            assertEquals("Старая заметка", migrated.dailyNoteDao().observeByDay(20_000).first()?.content)
            assertEquals(emptyList<com.listamia.app.data.AttachmentEntity>(), migrated.attachmentDao().observeAll().first())
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratesVersionThreeWithAttachmentsAndUnlimitedSeries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-v3-" + java.util.UUID.randomUUID() + ".db"
        context.openOrCreateDatabase(name, android.content.Context.MODE_PRIVATE, null).use { legacy ->
            legacy.execSQL("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY, date_epoch_day INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, priority INTEGER NOT NULL, status TEXT NOT NULL, startMinute INTEGER, endMinute INTEGER, description TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL, repeatRule TEXT NOT NULL DEFAULT 'NONE', repeatInterval INTEGER NOT NULL DEFAULT 1, repeatDays INTEGER NOT NULL DEFAULT 0, seriesId TEXT, occurrenceDay INTEGER, cancelled INTEGER NOT NULL DEFAULT 0)")
            legacy.execSQL("CREATE INDEX index_tasks_date_epoch_day ON tasks(date_epoch_day)")
            legacy.execSQL("CREATE TABLE daily_notes (date_epoch_day INTEGER NOT NULL PRIMARY KEY, content TEXT NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
            legacy.execSQL("CREATE TABLE attachments (id TEXT NOT NULL PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL, bytes INTEGER NOT NULL, addedAt INTEGER NOT NULL)")
            legacy.execSQL("CREATE INDEX index_attachments_owner ON attachments(owner)")
            legacy.execSQL("INSERT INTO tasks VALUES ('series', 20000, 'Серия', 'WORK', 0, 'PLANNED', NULL, NULL, '', 1, 2, 'DAILY', 1, 0, NULL, NULL, 0)")
            legacy.execSQL("INSERT INTO daily_notes VALUES (20000, 'Заметка', 2)")
            legacy.execSQL("INSERT INTO attachments VALUES ('file', 'day:20000', 'file.txt', 'text/plain', 12, 2)")
            legacy.version = 3
        }
        val migrated = Room.databaseBuilder(context, ListamiaDatabase::class.java, name)
            .addMigrations(com.listamia.app.data.MIGRATION_3_4, com.listamia.app.data.MIGRATION_4_5, com.listamia.app.data.MIGRATION_5_6, com.listamia.app.data.MIGRATION_6_7, com.listamia.app.data.MIGRATION_7_8, com.listamia.app.data.MIGRATION_8_9, com.listamia.app.data.MIGRATION_9_10, com.listamia.app.data.MIGRATION_10_11).build()
        try {
            val series = requireNotNull(migrated.taskDao().findById("series"))
            assertEquals(null, series.repeatCount)
            assertEquals(null, series.repeatUntilDay)
            assertEquals("Заметка", migrated.dailyNoteDao().observeByDay(20_000).first()?.content)
            assertEquals("file.txt", migrated.attachmentDao().forOwner("day:20000").single().name)
            migrated.taskDao().upsert(series.copy(repeatCount = 3))
            assertEquals(3, migrated.taskDao().findById("series")?.repeatCount)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratesVersionFourWithReminderDefaultsAndLedger() = runBlocking {
        val context=ApplicationProvider.getApplicationContext<android.content.Context>()
        val name="migration-v4-"+java.util.UUID.randomUUID()+".db"
        context.openOrCreateDatabase(name,android.content.Context.MODE_PRIVATE,null).use { legacy ->
            legacy.execSQL("CREATE TABLE tasks (id TEXT NOT NULL PRIMARY KEY, date_epoch_day INTEGER NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, priority INTEGER NOT NULL, status TEXT NOT NULL, startMinute INTEGER, endMinute INTEGER, description TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, updatedAtEpochMillis INTEGER NOT NULL, repeatRule TEXT NOT NULL DEFAULT 'NONE', repeatInterval INTEGER NOT NULL DEFAULT 1, repeatDays INTEGER NOT NULL DEFAULT 0, seriesId TEXT, occurrenceDay INTEGER, cancelled INTEGER NOT NULL DEFAULT 0, repeatUntilDay INTEGER, repeatCount INTEGER)")
            legacy.execSQL("CREATE INDEX index_tasks_date_epoch_day ON tasks(date_epoch_day)")
            legacy.execSQL("CREATE TABLE daily_notes (date_epoch_day INTEGER NOT NULL PRIMARY KEY, content TEXT NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
            legacy.execSQL("CREATE TABLE attachments (id TEXT NOT NULL PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL, bytes INTEGER NOT NULL, addedAt INTEGER NOT NULL)")
            legacy.execSQL("CREATE INDEX index_attachments_owner ON attachments(owner)")
            legacy.execSQL("INSERT INTO tasks VALUES ('series',20000,'Серия','WORK',1,'PLANNED',540,600,'Текст',1,2,'DAILY',1,0,NULL,NULL,0,NULL,5)")
            legacy.execSQL("INSERT INTO daily_notes VALUES (20000,'Заметка',2)")
            legacy.execSQL("INSERT INTO attachments VALUES ('file','day:20000','file.txt','text/plain',12,2)")
            legacy.version=4
        }
        val migrated=Room.databaseBuilder(context,ListamiaDatabase::class.java,name)
            .addMigrations(com.listamia.app.data.MIGRATION_4_5, com.listamia.app.data.MIGRATION_5_6, com.listamia.app.data.MIGRATION_6_7, com.listamia.app.data.MIGRATION_7_8, com.listamia.app.data.MIGRATION_8_9, com.listamia.app.data.MIGRATION_9_10, com.listamia.app.data.MIGRATION_10_11).build()
        try {
            val task=requireNotNull(migrated.taskDao().findById("series"))
            assertEquals(null,task.reminderOffsets)
            assertEquals(null,task.reminderMinute)
            assertEquals(5,task.repeatCount)
            assertEquals("Заметка",migrated.dailyNoteDao().observeByDay(20000).first()?.content)
            assertEquals("file",migrated.attachmentDao().forOwner("day:20000").single().id)
            migrated.taskDao().upsert(task.copy(reminderOffsets="0,15",reminderMinute=600))
            assertEquals("0,15",migrated.taskDao().findById("series")?.reminderOffsets)
            val record=com.listamia.app.data.ReminderRecord("unique",123,true)
            migrated.reminderDao().save(listOf(record))
            migrated.reminderDao().clearPending()
            assertEquals(listOf(record),migrated.reminderDao().records())
        } finally { migrated.close(); context.deleteDatabase(name) }
    }

    @Test
    fun categoryCatalogAndTaskReferencesPersist()=runBlocking {
        val c=com.listamia.app.data.CategoryDefinition(java.util.UUID.randomUUID().toString(),"Учёба",0xFF326B45.toInt(),"notebook",2)
        database.categoryDao().upsert(listOf(c))
        val t=TaskEntity("task-custom",20000,"Учиться",TaskCategory.PERSONAL,createdAtEpochMillis=1,updatedAtEpochMillis=1,customCategoryId=c.id)
        database.taskDao().upsert(t)
        database.categoryDao().upsert(listOf(c.copy(hidden=true,title="Обучение")))
        assertEquals(c.id,database.taskDao().findById(t.id)?.customCategoryId)
        assertEquals(c.copy(hidden=true,title="Обучение"),database.categoryDao().all().single())
    }

    @Test
    fun templatesAndMoveHistoryPersist()=runBlocking {
        val draft=com.listamia.app.domain.TaskDraft(null,"Проект",TaskCategory.WORK,20000,false,1320,120,"Описание",durationDays=1)
        val template=com.listamia.app.data.TaskTemplate.from(draft,"Шаблон")
        database.templateDao().upsert(template)
        assertEquals(template,database.templateDao().all().single())
        val moved=com.listamia.app.domain.TaskMove.moved(draft.toEntity(null,1),20004,2)
        database.taskDao().upsert(moved)
        assertEquals(moved,database.taskDao().findById(moved.id))
        assertEquals(listOf(moved),database.taskDao().observeByDay(20005).first())
        database.templateDao().delete(template.id)
        assertEquals(emptyList<com.listamia.app.data.TaskTemplate>(),database.templateDao().all())
        assertEquals(moved,database.taskDao().findById(moved.id))
    }

    @Test
    fun recurringExceptionsPersist() = runBlocking {
        val series = TaskEntity("series", 20_000, "Серия", TaskCategory.WORK,
            createdAtEpochMillis = 1, updatedAtEpochMillis = 1, repeatRule = "DAILY")
        val item = com.listamia.app.domain.Recurrence.instance(series, 20_001).copy(cancelled = true)
        database.taskDao().upsert(series)
        database.taskDao().upsert(item)
        assertEquals(item, database.taskDao().findById(item.id))
        database.taskDao().deleteSeries(series.id)
        assertEquals(emptyList<TaskEntity>(), database.taskDao().all())
    }

    @Test
    fun noteUpdatesAndDeletesByDay() = runBlocking {
        val dao = database.dailyNoteDao()
        dao.upsert(DailyNoteEntity(20_000, "Первый текст", 1))
        dao.upsert(DailyNoteEntity(20_000, "Обновлённый текст", 2))
        dao.upsert(DailyNoteEntity(20_001, "Другой день", 3))
        assertEquals(2, dao.observeAll().first().size)
        assertEquals("Обновлённый текст", dao.observeByDay(20_000).first()?.content)
        dao.deleteByDay(20_000)
        assertEquals(null, dao.observeByDay(20_000).first())
        assertEquals("Другой день", dao.observeByDay(20_001).first()?.content)
    }

    @Test
    fun savesAndRetrievesDailyNote() = runBlocking {
        val note = DailyNoteEntity(20_000, "Текст заметки", 1)
        database.dailyNoteDao().upsert(note)
        assertEquals(note, database.dailyNoteDao().observeByDay(20_000).first())
    }
}
