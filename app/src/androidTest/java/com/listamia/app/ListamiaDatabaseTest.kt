package com.listamia.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.data.DailyNoteEntity
import com.listamia.app.data.ListamiaDatabase
import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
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
        ).build()
    }

    @After
    fun closeDb() {
        database.close()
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
    fun savesAndRetrievesDailyNote() = runBlocking {
        val note = DailyNoteEntity(20_000, "Текст заметки", 1)
        database.dailyNoteDao().upsert(note)
        assertEquals(note, database.dailyNoteDao().observeByDay(20_000).first())
    }
}
