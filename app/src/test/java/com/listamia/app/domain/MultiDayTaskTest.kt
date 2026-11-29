package com.listamia.app.domain
import com.listamia.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class MultiDayTaskTest{
    @Test fun overnightAndCalendar(){
        val day=LocalDate.of(2026,11,29)
        val task=TaskEntity("trip",day.toEpochDay(),"Поездка",TaskCategory.WORK,startMinute=1320,endMinute=120,createdAtEpochMillis=1,updatedAtEpochMillis=1,durationDays=1)
        assertTrue(TaskValidator.check(task.title,task.category,task.dateEpochDay,1320,120,1).isEmpty())
        val next=day.plusDays(1)
        assertEquals(TaskStatus.PLANNED,Recurrence.tasksOn(listOf(task),next,next.atTime(1,0)).single().status)
        assertEquals(TaskStatus.NOT_DONE,Recurrence.tasksOn(listOf(task),next,next.atTime(3,0)).single().status)
        assertTrue(Recurrence.tasksOn(listOf(task),next.plusDays(1),next.atTime(3,0)).isEmpty())
        assertTrue(Recurrence.overdue(listOf(task),next.atTime(1,0)).isEmpty())
        assertEquals(1,DiaryStatistics.calculate(listOf(task),next.atStartOfDay(),day,StatisticsPeriod.MONTH).total.total)
        val found=DiarySearch.find(listOf(task),emptyList(),next.atStartOfDay(),DiaryFilter(from=next,to=next))
        assertEquals(task.id,(found.hits.single() as DiaryHit.Task).item.id)
    }
    @Test fun recurringSpansHaveStableIds(){
        val day=LocalDate.of(2026,11,29)
        val series=TaskEntity("series",day.toEpochDay(),"Серия",TaskCategory.PERSONAL,createdAtEpochMillis=1,updatedAtEpochMillis=1,repeatRule="DAILY",durationDays=1)
        val rows=Recurrence.tasksOn(listOf(series),day.plusDays(1),day.atStartOfDay())
        assertEquals(2,rows.size)
        assertEquals(2,rows.map{it.id}.toSet().size)
    }
}
