package com.listamia.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_notes")
data class DailyNoteEntity(
    @PrimaryKey @ColumnInfo(name = "date_epoch_day") val dateEpochDay: Long,
    val content: String = "",
    val updatedAtEpochMillis: Long,
)
