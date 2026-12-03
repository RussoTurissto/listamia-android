package com.listamia.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class TaskConverters {
    @TypeConverter
    fun fromCategory(value: TaskCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): TaskCategory = TaskCategory.valueOf(value)

    @TypeConverter
    fun fromStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): TaskStatus = TaskStatus.valueOf(value)
}

@Database(
    entities = [TaskEntity::class, DailyNoteEntity::class, AttachmentEntity::class, ReminderRecord::class, SnoozedReminder::class, CategoryDefinition::class, TaskTemplate::class, SyncJournalState::class, SyncTaskChange::class, SyncTaskPeer::class, SyncTaskVersion::class, SyncTaskConflict::class, SyncNoteBaseline::class, SyncAttachmentState::class],
    version = 15,
    exportSchema = false,
)
@TypeConverters(TaskConverters::class)
abstract class ListamiaDatabase : RoomDatabase() {
    abstract fun templateDao(): TemplateDao
    abstract fun categoryDao(): CategoryDao
    abstract fun taskDao(): TaskDao
    abstract fun dailyNoteDao(): DailyNoteDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun reminderDao(): ReminderDao
    abstract fun syncJournalDao(): SyncJournalDao
    abstract fun syncNoteJournal(): SyncNoteJournal
    abstract fun syncAttachmentJournal(): SyncAttachmentJournal
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatRule TEXT NOT NULL DEFAULT 'NONE'")
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatInterval INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatDays INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE tasks ADD COLUMN seriesId TEXT")
        db.execSQL("ALTER TABLE tasks ADD COLUMN occurrenceDay INTEGER")
        db.execSQL("ALTER TABLE tasks ADD COLUMN cancelled INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS attachments (id TEXT NOT NULL PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL, bytes INTEGER NOT NULL, addedAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_attachments_owner ON attachments(owner)")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatUntilDay INTEGER")
        db.execSQL("ALTER TABLE tasks ADD COLUMN repeatCount INTEGER")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminderOffsets TEXT")
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminderMinute INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS reminder_records (`key` TEXT NOT NULL PRIMARY KEY, triggerAt INTEGER NOT NULL, delivered INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS snoozed_reminders (taskId TEXT NOT NULL PRIMARY KEY, day INTEGER NOT NULL, triggerAt INTEGER NOT NULL, signature TEXT NOT NULL)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN checklistData TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN customCategoryId TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS task_categories (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, color INTEGER, icon TEXT NOT NULL, position INTEGER NOT NULL, hidden INTEGER NOT NULL)")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN durationDays INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tasks ADD COLUMN moveHistory TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS task_templates (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, customCategoryId TEXT, priority INTEGER NOT NULL, startMinute INTEGER, endMinute INTEGER, durationDays INTEGER NOT NULL, description TEXT NOT NULL, repeatRule TEXT NOT NULL, repeatInterval INTEGER NOT NULL, repeatDays INTEGER NOT NULL, repeatUntilOffset INTEGER, repeatCount INTEGER, reminderOffsets TEXT, reminderMinute INTEGER, checklistData TEXT NOT NULL)")
    }
}

val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_journal_state (id INTEGER NOT NULL PRIMARY KEY, enabled INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_task_changes (sequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, taskId TEXT NOT NULL, deleted INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sync_task_changes_taskId ON sync_task_changes(taskId)")
        installSyncTaskTriggers(db)
    }
}

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_task_peer (id INTEGER NOT NULL PRIMARY KEY, epoch TEXT NOT NULL, cursor INTEGER NOT NULL, installation TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_task_versions (taskId TEXT NOT NULL PRIMARY KEY, revision INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_task_conflicts (taskId TEXT NOT NULL PRIMARY KEY, local TEXT, remote TEXT, revision INTEGER NOT NULL, blocked INTEGER NOT NULL)")
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_task_peer ADD COLUMN noteCursor INTEGER NOT NULL DEFAULT 0")
        db.execSQL("""CREATE TABLE IF NOT EXISTS sync_note_baselines (
            day INTEGER NOT NULL PRIMARY KEY, revision INTEGER NOT NULL, content TEXT,
            conflictRevision INTEGER, conflictContent TEXT, conflictHasAttachments INTEGER NOT NULL)""")
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_task_peer ADD COLUMN catalogBase TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_attachment_state (id TEXT NOT NULL PRIMARY KEY, retired INTEGER NOT NULL)")
        installSyncAttachmentTrigger(db)
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_attachment_state ADD COLUMN syncedName TEXT")
        db.execSQL("ALTER TABLE sync_attachment_state ADD COLUMN remoteName TEXT")
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_attachment_state ADD COLUMN deletionReview TEXT")
        db.execSQL("ALTER TABLE sync_attachment_state ADD COLUMN deletionReviewed INTEGER NOT NULL DEFAULT 0")
    }
}

internal fun RoomDatabase.Builder<ListamiaDatabase>.addDiaryMigrations(): RoomDatabase.Builder<ListamiaDatabase> =
    addMigrations(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
        MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
        MIGRATION_13_14, MIGRATION_14_15,
    )

object ListamiaStore {
    @Volatile private var instance: ListamiaDatabase? = null
    fun get(context: android.content.Context): ListamiaDatabase = instance ?: synchronized(this) {
        instance ?: androidx.room.Room.databaseBuilder(context.applicationContext, ListamiaDatabase::class.java, "listamia.db")
            .addDiaryMigrations()
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    installSyncTaskTriggers(db)
                    installSyncAttachmentTrigger(db)
                }
            }).build()
            .also { instance = it }
    }
}
