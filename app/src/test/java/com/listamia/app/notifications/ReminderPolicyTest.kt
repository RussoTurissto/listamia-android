package com.listamia.app.notifications

import com.listamia.app.data.*
import com.listamia.app.domain.Recurrence
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ReminderPolicyTest {
    private val zone=ZoneId.of("Europe/Amsterdam")
    private val day=LocalDate.of(2026,11,29)
    private fun at(date:LocalDate=day,minute:Int=0,zoneId:ZoneId=zone)=ReminderPolicy.instant(date,minute,zoneId)
    private fun task(date:LocalDate=day,minute:Int?=null)=TaskEntity("task",date.toEpochDay(),"Задача",TaskCategory.WORK,
        startMinute=minute,createdAtEpochMillis=1,updatedAtEpochMillis=1)
    private fun plan(task:TaskEntity,now:Long=at(),settings:ReminderSettings=ReminderSettings(),zoneId:ZoneId=zone)=
        ReminderPolicy.events(listOf(task),settings,now,zoneId)
    @Test fun defaultNineNeverAtMidnight() {
        val event=plan(task()).single()
        assertEquals(at(minute=540),event.at)
        val record=ReminderRecord(event.key,event.at,false)
        assertFalse(ReminderPolicy.due(event,record,at()))
        assertTrue(ReminderPolicy.due(event,record,at(minute=540)))
        assertFalse(ReminderPolicy.due(event,record.copy(delivered=true),at(minute=540)))
        assertFalse(ReminderPolicy.due(event,null,at(minute=540)))
        assertFalse(ReminderPolicy.due(event,record,at(minute=601)))
    }
    @Test fun leadAcrossMidnightAndDstUsesLocalWallClock() {
        val spring=LocalDate.of(2026,3,29)
        val events=plan(task(spring,540).copy(reminderOffsets="0,1440"),at(spring.minusDays(2)))
        assertEquals(listOf(at(spring.minusDays(1),540),at(spring,540)),events.map { it.at })
        val night=plan(task(day,10).copy(reminderOffsets="0,30"),at(day.minusDays(1),1300))
        assertEquals(listOf(at(day.minusDays(1),1420),at(day,10)),night.map { it.at })
    }
    @Test fun movedTaskAndChangedTimeCannotUseOldRecord() {
        val original=plan(task(minute=540)).single()
        val record=ReminderRecord(original.key,original.at,false)
        val moved=plan(task(day.plusDays(1),540)).single()
        val changed=plan(task(minute=600)).single()
        assertNotEquals(original.key,moved.key)
        assertNotEquals(original.key,changed.key)
        assertFalse(ReminderPolicy.due(changed,record,changed.at))
    }
    @Test fun timezoneChangePreservesLocalTimeAndDeliveredIdentity() {
        val original=plan(task()).single()
        val other=ZoneId.of("Asia/Tokyo")
        val changed=plan(task(),at(day,0,other),zoneId=other).single()
        assertEquals(original.key,changed.key)
        assertEquals(at(day,540,other),changed.at)
        assertFalse(ReminderPolicy.due(changed,ReminderRecord(original.key,original.at,false),changed.at))
    }
    @Test fun weeklyOverridesAndCountAreHonored() {
        val series=task(minute=540).copy(repeatRule="DAILY",repeatCount=3)
        val done=Recurrence.instance(series,day.plusDays(1).toEpochDay()).copy(status=TaskStatus.DONE)
        val moved=Recurrence.instance(series,day.plusDays(2).toEpochDay()).copy(dateEpochDay=day.plusDays(4).toEpochDay(),startMinute=600)
        val events=ReminderPolicy.events(listOf(series,done,moved),ReminderSettings(),at(),zone)
        assertEquals(listOf(at(day,540),at(day.plusDays(4),600)),events.map { it.at })
    }
    @Test fun channelsAndIndividualSettings() {
        val priority=task(minute=540).copy(priority=true,reminderMinute=660,reminderOffsets="0,5,15")
        assertEquals(listOf(at(minute=645),at(minute=655),at(minute=660)),plan(priority).map { it.at })
        assertTrue(plan(priority).all { it.kind==ReminderKind.PRIORITY })
        assertTrue(plan(priority,settings=ReminderSettings(priority=false)).isEmpty())
        assertTrue(plan(priority.copy(status=TaskStatus.DONE)).isEmpty())
        assertTrue(plan(priority.copy(reminderOffsets="")).isEmpty())
        assertFalse(ReminderPolicy.validOffsets("0,00"))
        assertFalse(ReminderPolicy.validOffsets("1441"))
    }
    @Test fun snoozeSurvivesReconciliationButNotReschedulingOrCompletion() {
        val task=task(minute=540)
        val settings=ReminderSettings()
        val snooze=SnoozedReminder(task.id,task.dateEpochDay,at(minute=550),ReminderPolicy.signature(task,settings))
        fun events(t:TaskEntity)=ReminderPolicy.events(listOf(t),settings,at(minute=541),zone,listOf(snooze))
        assertEquals(snooze.triggerAt,events(task).single { it.snooze }.at)
        assertTrue(events(task.copy(startMinute=600)).none { it.snooze })
        assertTrue(events(task.copy(status=TaskStatus.DONE)).none { it.snooze })
    }
    @Test fun daylightSavingGapCanShareDeliverySlotWithoutMergingIdentities() {
        val spring=LocalDate.of(2026,3,29)
        val events=plan(task(spring,180).copy(reminderOffsets="0,60"),at(spring))
        assertEquals(2,events.size)
        assertEquals(events[0].at,events[1].at)
        assertNotEquals(events[0].key,events[1].key)
        assertEquals(1,events.map(ReminderPolicy::deliverySlot).distinct().size)
    }
    @Test fun configuredSnoozeUsesElapsedMinutesAndSafeDefault() {
        val now=at(minute=540)
        assertEquals(now+30*60_000L,ReminderPolicy.snoozeAt(now,30))
        assertEquals(now+10*60_000L,ReminderPolicy.snoozeAt(now,-1))
        assertEquals(10,ReminderSettings().snoozeMinutes)
    }
    @Test fun separateDailySummariesKeepTheirTime() {
        val settings=ReminderSettings(tasks=false,priority=false,morning=true,evening=true,overdue=true,overdueDays=2,overdueAnchor=day.toEpochDay())
        val events=ReminderPolicy.events(emptyList(),settings,at(),zone)
        val today=events.filter{it.day==day.toEpochDay()}
        assertEquals(listOf(at(minute=540),at(minute=600),at(minute=1200)),today.map { it.at })
        assertTrue(events.none { it.kind==ReminderKind.OVERDUE && it.day==day.plusDays(1).toEpochDay() })
    }
}
