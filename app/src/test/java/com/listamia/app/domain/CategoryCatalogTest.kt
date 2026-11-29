package com.listamia.app.domain

import com.listamia.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class CategoryCatalogTest {
    private val id=UUID.randomUUID().toString()
    private val c=CategoryDefinition(id,"Учёба",0xFF326B45.toInt(),"notebook",2,true)
    @Test fun validationAndDefaultCategories(){
        assertTrue(CategoryCatalog.valid(listOf(c)))
        assertEquals(listOf("WORK","PERSONAL",id),CategoryCatalog.complete(listOf(c)).map{it.id})
        assertFalse(CategoryCatalog.valid(listOf(c.copy(title="работа"))))
        assertFalse(CategoryCatalog.valid(listOf(c,c)))
        assertFalse(CategoryCatalog.valid(listOf(c.copy(icon="unknown"))))
    }
    @Test fun customCategoryDoesNotDuplicatePersonalTasks(){
        val date=LocalDate.of(2026,11,29)
        val now=date.atStartOfDay()
        val custom=TaskEntity("custom",date.toEpochDay(),"Учёба",TaskCategory.PERSONAL,createdAtEpochMillis=1,updatedAtEpochMillis=2,customCategoryId=id)
        val personal=custom.copy(id="personal",customCategoryId=null)
        val rows=listOf(custom,personal)
        assertEquals(listOf(custom),TaskRules.forCategory(rows,id))
        assertEquals(listOf(personal),TaskRules.forCategory(rows,"PERSONAL"))
        val summary=DiaryStatistics.calculate(rows,now,date,StatisticsPeriod.DAY)
        assertEquals(2,summary.total.total)
        assertEquals(1,summary.personal.total)
        assertEquals(1,summary.custom.getValue(id).total)
        val results=DiarySearch.find(rows,emptyList(),now,DiaryFilter(customCategoryId=id))
        assertEquals(listOf(custom),results.hits.filterIsInstance<DiaryHit.Task>().map{it.item})
        val builtIn=DiarySearch.find(rows,emptyList(),now,DiaryFilter(category=TaskCategory.PERSONAL))
        assertEquals(listOf(personal),builtIn.hits.filterIsInstance<DiaryHit.Task>().map{it.item})
    }
}
