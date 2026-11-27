package com.listamia.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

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
    entities = [TaskEntity::class, DailyNoteEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(TaskConverters::class)
abstract class ListamiaDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun dailyNoteDao(): DailyNoteDao
}
