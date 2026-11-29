package com.listamia.app.domain
import com.listamia.app.data.*
import org.junit.Assert.*
import org.junit.Test
class TemplateAndMoveTest{
    @Test fun templateDoesNotCopyCompletionAndRetainsRelativeSchedule(){
        val checklist=TaskChecklist.encode(listOf(TaskChecklist.newItem("Шаг").copy(done=true)))
        val draft=TaskDraft(null,"Проект",TaskCategory.WORK,20000,true,1320,120,"Описание",repeatRule="DAILY",repeatUntilDay=20005,
            reminderOffsets="15",checklistData=checklist,durationDays=1)
        val template=TaskTemplate.from(draft,"Проект")
        val created=template.draftFor(20010)
        assertNull(created.id);assertEquals(20015L,created.repeatUntilDay)
        assertEquals(1,created.durationDays)
        assertEquals("0 из 1",TaskChecklist.summary(created.checklistData))
        assertEquals("15",created.reminderOffsets)
        assertTrue(created.validate().isEmpty())
    }
    @Test fun movedOccurrenceKeepsIdentityAndHistory(){
        val series=TaskEntity("series",20000,"Серия",TaskCategory.WORK,createdAtEpochMillis=1,updatedAtEpochMillis=1,repeatRule="DAILY",durationDays=1)
        val item=Recurrence.instance(series,20000).copy(status=TaskStatus.NOT_DONE)
        val moved=TaskMove.moved(item,20005,123)
        assertEquals(item.id,moved.id);assertEquals(item.occurrenceDay,moved.occurrenceDay);assertEquals(20006L,moved.endDay())
        assertEquals(TaskStatus.PLANNED,moved.status)
        assertEquals(listOf(MoveEntry(20000,20005,123)),TaskMove.decode(moved.moveHistory))
        assertEquals(moved,TaskMove.moved(moved,20005,124))
        assertThrows(IllegalArgumentException::class.java){TaskMove.moved(item.copy(status=TaskStatus.DONE),20005,124)}
    }
}
