package com.listamia.app.data

import androidx.room.*
import com.listamia.app.domain.TaskDraft
import com.listamia.app.domain.TaskChecklist
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName="task_templates")
data class TaskTemplate(
    @PrimaryKey val id:String,
    val name:String,
    val title:String,
    val category:TaskCategory,
    val customCategoryId:String?,
    val priority:Boolean,
    val startMinute:Int?,
    val endMinute:Int?,
    val durationDays:Int,
    val description:String,
    val repeatRule:String,
    val repeatInterval:Int,
    val repeatDays:Int,
    val repeatUntilOffset:Long?,
    val repeatCount:Int?,
    val reminderOffsets:String?,
    val reminderMinute:Int?,
    val checklistData:String,
){
    fun draftFor(day:Long)=TaskDraft(null,title,category,day,priority,startMinute,endMinute,description,
        repeatRule=repeatRule,repeatInterval=repeatInterval,repeatDays=repeatDays,
        repeatUntilDay=repeatUntilOffset?.let{day+it},repeatCount=repeatCount,
        reminderOffsets=reminderOffsets,reminderMinute=reminderMinute,
        checklistData=TaskChecklist.reset(checklistData),customCategoryId=customCategoryId,durationDays=durationDays)
    companion object {
        const val MAX=100
        fun from(draft:TaskDraft,name:String):TaskTemplate{
            require(draft.validate().isEmpty()){"Сначала заполните корректные параметры задачи"}
            return TaskTemplate(UUID.randomUUID().toString(),name.trim(),draft.title.trim(),requireNotNull(draft.category),
                draft.customCategoryId,draft.priority,draft.startMinute,draft.endMinute,draft.durationDays,draft.description,
                draft.repeatRule,draft.repeatInterval,draft.repeatDays,draft.repeatUntilDay?.minus(draft.dateEpochDay),
                draft.repeatCount,draft.reminderOffsets,draft.reminderMinute,TaskChecklist.reset(draft.checklistData)).also{
                require(it.valid()){"Проверьте название шаблона"}
            }
        }
    }
    fun valid():Boolean=runCatching{
        CategoryCatalog.validId(id)&&name==name.trim()&&name.length in 1..80&&name.none{it.isISOControl()} &&
        (repeatUntilOffset==null||repeatUntilOffset in 0..3650000L) &&
        title.length<=100000&&description.length<=4000000&&
        draftFor(20000).validate().filterNot{it.message=="Проверьте интервал, дни и окончание повторения" && repeatRule!="NONE" && repeatUntilOffset!=null}.isEmpty() &&
        com.listamia.app.domain.Recurrence.validPattern(repeatRule,repeatInterval,repeatDays) &&
        com.listamia.app.notifications.ReminderPolicy.validOffsets(reminderOffsets) &&
        (reminderMinute==null||reminderMinute in 0..1439) &&
        (repeatCount==null||repeatCount in 1..99999) &&
        (repeatUntilOffset==null||repeatCount==null)&&
        (repeatRule!="NONE"||repeatUntilOffset==null&&repeatCount==null)&&
        durationDays in 0..366 && TaskChecklist.reset(checklistData)==checklistData
    }.getOrDefault(false)
}
@Dao
interface TemplateDao {
    @Query("SELECT * FROM task_templates ORDER BY name COLLATE NOCASE,id")
    fun observeAll():Flow<List<TaskTemplate>>
    @Query("SELECT * FROM task_templates ORDER BY name COLLATE NOCASE,id")
    suspend fun all():List<TaskTemplate>
    @Insert(onConflict=OnConflictStrategy.REPLACE)
    suspend fun upsert(template:TaskTemplate)
    @Query("DELETE FROM task_templates WHERE id=:id")
    suspend fun delete(id:String)
    @Query("DELETE FROM task_templates")
    suspend fun deleteAll()
}
