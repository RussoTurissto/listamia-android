package com.listamia.app.domain

import com.listamia.app.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class UnfinishedTasksTest {
    private val now=LocalDateTime.of(2026,12,2,12,0)
    private val day=now.toLocalDate().toEpochDay()
    private fun task(id:String,date:Long=day,status:TaskStatus=TaskStatus.PLANNED,start:Int?=null,priority:Boolean=false)=
        TaskEntity(id,date,id,TaskCategory.WORK,priority=priority,status=status,startMinute=start,
            createdAtEpochMillis=1,updatedAtEpochMillis=1)

    @Test fun liveReviewAndTodayWidgetHaveDifferentScopes() {
        val rows=listOf(task("yesterday",day-1),task("expired",start=600),task("manual",status=TaskStatus.NOT_DONE),
            task("priority",start=800,priority=true),task("normal",start=900),
            task("done",status=TaskStatus.DONE),task("skipped",status=TaskStatus.MISSED),task("future",day+1))
        assertEquals(listOf("yesterday","expired","manual"),Recurrence.unfinished(rows,now).map{it.id})
        assertEquals(listOf("expired","manual","priority","normal"),Recurrence.widgetToday(rows,now).map{it.id})
    }
    @Test fun repeatedOccurrencesAndMultiDayAreNotDuplicated() {
        val series=task("series",day-2,start=600).copy(repeatRule="DAILY")
        val pastDone=Recurrence.instance(series,day-1).copy(status=TaskStatus.DONE)
        val multi=task("multi",day-1).copy(durationDays=2)
        val rows=listOf(series,pastDone,multi)
        assertEquals(listOf("series:${day-2}","series:$day"),Recurrence.unfinished(rows,now).map{it.id})
        assertEquals(setOf("series:$day","multi"),Recurrence.widgetToday(rows,now).map{it.id}.toSet())
    }
}
