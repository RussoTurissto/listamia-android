package com.listamia.app.domain

import com.listamia.app.data.TaskCategory
import com.listamia.app.data.TaskEntity
import org.junit.Assert.*
import org.junit.Test

class TaskChecklistTest {
    @Test fun roundTripAndIndependentOccurrences(){
        val first=TaskChecklist.newItem("Купить билет | Ticket")
        val second=TaskChecklist.newItem("Документы").copy(done=true)
        val data=TaskChecklist.encode(listOf(first,second))
        assertEquals(listOf(first,second),TaskChecklist.decode(data))
        assertEquals("1 из 2",TaskChecklist.summary(data))
        val series=TaskEntity("series",20000,"Серия",TaskCategory.WORK,createdAtEpochMillis=1,updatedAtEpochMillis=1,repeatRule="DAILY",checklistData=data)
        val a=Recurrence.instance(series,20000)
        val b=Recurrence.instance(series,20001)
        assertEquals("0 из 2",TaskChecklist.summary(a.checklistData))
        assertEquals("1 из 2",TaskChecklist.summary(TaskChecklist.toggle(a.checklistData,first.id,true)))
        assertEquals("0 из 2",TaskChecklist.summary(b.checklistData))
    }
    @Test fun validationRejectsMalformedData(){
        assertTrue(TaskChecklist.valid(""))
        assertFalse(TaskChecklist.valid("broken"))
        assertFalse(TaskChecklist.valid("x|1|YWJj"))
        val item=TaskChecklist.newItem("Пример")
        assertThrows(IllegalArgumentException::class.java){TaskChecklist.encode(listOf(item,item))}
        assertThrows(IllegalArgumentException::class.java){TaskChecklist.encode(listOf(item.copy(text=" ")))}
    }
}
