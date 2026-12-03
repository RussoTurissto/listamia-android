package com.listamia.app.backup

import android.content.Context
import com.listamia.app.data.*
import com.listamia.app.domain.Recurrence
import com.listamia.app.domain.TaskChecklist
import com.listamia.app.notifications.ReminderPolicy
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

internal data class DiarySnapshot(val tasks:List<TaskEntity>,val notes:List<DailyNoteEntity>,
    val attachments:List<AttachmentEntity>,val preferences:JSONObject,val categories:List<CategoryDefinition> = emptyList(),
    val templates:List<TaskTemplate> = emptyList(), val preservePlatformSettings:Boolean = false)

internal object BackupFormat {
    const val FORMAT=6
    const val MAX_META=32*1024*1024
    const val MAX_TOTAL=2L*1024*1024*1024
    const val MAX_FILES=50000
    private val keys=mapOf(
        "listamia_appearance" to mapOf(
            "theme" to "s","density" to "s","style" to "s","paper" to "s","ink" to "s","paperTexture" to "b",
            "animations" to "b","font" to "s","headingFont" to "s","header" to "s","headerHeight" to "s",
            "headingColorMode" to "s","headingColor" to "i","priorityColor" to "i","workColor" to "i",
            "personalColor" to "i","notesColor" to "i"),
        "listamia_reminders" to mapOf("tasks" to "b","priority" to "b","overdue" to "b","morning" to "b","evening" to "b",
            "taskMinute" to "i","priorityMinute" to "i","taskOffsets" to "s","priorityOffsets" to "s",
            "overdueMinute" to "i","overdueDays" to "i","overdueAnchor" to "l","morningMinute" to "i","eveningMinute" to "i","snoozeMinutes" to "i"),
        "listamia_updates" to mapOf("enabled" to "b"))
    private fun JSONObject.putNullable(key:String,value:Any?)=put(key,value ?: JSONObject.NULL)
    private fun JSONObject.str(key:String)=get(key).let{require(it is String);it}
    private fun JSONObject.num(key:String)=get(key).let{require(it is Int||it is Long);(it as Number).toLong()}
    private fun JSONObject.int(key:String)=num(key).also{require(it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong())}.toInt()
    private fun JSONObject.bool(key:String)=get(key).let{require(it is Boolean);it}
    private fun JSONObject.ns(key:String)=if(isNull(key))null else str(key)
    private fun JSONObject.ni(key:String)=if(isNull(key))null else int(key)
    private fun JSONObject.nl(key:String)=if(isNull(key))null else num(key)
    private fun date(day:Long):Long { require(LocalDate.ofEpochDay(day).year in 1..9999);return day }
    private fun minute(value:Int?)=value.also{require(it==null||it in 0..1439)}
    internal fun validId(id:String)=runCatching{UUID.fromString(id).toString()==id}.getOrDefault(false)
    private fun taskId(id:String):String {
        val base=id.substringBefore(':')
        require(validId(base))
        if(id!=base)date(id.substringAfter(':').toLong())
        return id
    }
    fun preferences(c:Context):JSONObject=JSONObject().apply {
        keys.forEach{(name,allowed)->
            val prefs=c.getSharedPreferences(name,Context.MODE_PRIVATE)
            put(name,JSONObject().apply{allowed.keys.forEach{k->prefs.all[k]?.let{put(k,it)}}})
        }
    }
    fun validatePreferences(data:JSONObject){
        require(data.keys().asSequence().all{it in keys})
        keys.forEach{(name,allowed)->
            val obj=data.getJSONObject(name)
            require(obj.keys().asSequence().all{it in allowed})
            allowed.forEach{(k,t)->if(obj.has(k)){
                when(t){"s"->{val v=obj.str(k);require(v.length<=2000);if(k.endsWith("Offsets"))require(ReminderPolicy.validOffsets(v))}
                    "i"->{val v=obj.int(k);if(k.endsWith("Minute"))require(v in 0..1439);if(k=="overdueDays")require(v in 1..7);if(k=="snoozeMinutes")require(v in ReminderPolicy.snoozeChoices)}
                    "l"->date(obj.num(k))
                    "b"->obj.bool(k)
                }
            }}
        }
    }
    fun applyPreferences(c:Context,data:JSONObject){
        validatePreferences(data)
        keys.forEach{(name,allowed)->
            val obj=data.getJSONObject(name)
            val edit=c.getSharedPreferences(name,Context.MODE_PRIVATE).edit()
            allowed.forEach{(k,t)->
                if(!obj.has(k))edit.remove(k)
                else when(t){"s"->edit.putString(k,obj.str(k));"i"->edit.putInt(k,obj.int(k));"l"->edit.putLong(k,obj.num(k));"b"->edit.putBoolean(k,obj.bool(k))}
            }
            check(edit.commit()){"Не удалось сохранить настройки"}
        }
    }
    fun encode(s:DiarySnapshot):ByteArray=JSONObject().apply{
        put("format",FORMAT)
        put("tasks",JSONArray().apply{s.tasks.forEach{t->put(JSONObject().apply{
            put("id",t.id);put("date",t.dateEpochDay);put("title",t.title);put("category",t.category.name)
            put("priority",t.priority);put("status",t.status.name);putNullable("start",t.startMinute);putNullable("end",t.endMinute)
            put("description",t.description);put("created",t.createdAtEpochMillis);put("updated",t.updatedAtEpochMillis)
            put("rule",t.repeatRule);put("interval",t.repeatInterval);put("days",t.repeatDays);putNullable("series",t.seriesId)
            putNullable("occurrence",t.occurrenceDay);put("cancelled",t.cancelled);putNullable("until",t.repeatUntilDay)
            putNullable("count",t.repeatCount);putNullable("offsets",t.reminderOffsets);putNullable("reminder",t.reminderMinute)
            put("checklist",t.checklistData);putNullable("customCategory",t.customCategoryId);put("durationDays",t.durationDays);put("moveHistory",t.moveHistory)
        })}})
        put("notes",JSONArray().apply{s.notes.forEach{n->put(JSONObject().put("date",n.dateEpochDay).put("content",n.content).put("updated",n.updatedAtEpochMillis))}})
        put("attachments",JSONArray().apply{s.attachments.forEach{a->put(JSONObject().put("id",a.id).put("owner",a.owner)
            .put("name",a.name).put("mime",a.mime).put("bytes",a.bytes).put("added",a.addedAt))}})
        put("categories",JSONArray().apply{s.categories.forEach{c->put(JSONObject().apply{
            put("id",c.id);put("title",c.title);putNullable("color",c.color);put("icon",c.icon);put("position",c.position);put("hidden",c.hidden)
        })}})
        put("templates",JSONArray().apply{s.templates.forEach{t->put(JSONObject().apply{
            put("id",t.id);put("name",t.name);put("title",t.title);put("category",t.category.name);putNullable("customCategory",t.customCategoryId)
            put("priority",t.priority);putNullable("start",t.startMinute);putNullable("end",t.endMinute);put("durationDays",t.durationDays)
            put("description",t.description);put("rule",t.repeatRule);put("interval",t.repeatInterval);put("days",t.repeatDays)
            putNullable("untilOffset",t.repeatUntilOffset);putNullable("count",t.repeatCount);putNullable("offsets",t.reminderOffsets)
            putNullable("reminder",t.reminderMinute);put("checklist",t.checklistData)
        })}})
        put("preferences",s.preferences)
    }.toString().toByteArray(Charsets.UTF_8).also{require(it.size<=MAX_META)}
    private fun <T> array(a:JSONArray,max:Int,decode:(JSONObject)->T):List<T>{
        require(a.length()<=max);return (0 until a.length()).map{decode(a.getJSONObject(it))}
    }
    fun decode(bytes:ByteArray):DiarySnapshot{
        require(bytes.size<=MAX_META)
        val j=JSONObject(bytes.toString(Charsets.UTF_8))
        val format=j.int("format")
        require(format in 1..FORMAT){"Неподдерживаемая версия резервной копии"}
        val tasks=array(j.getJSONArray("tasks"),200000){t->
            TaskEntity(id=taskId(t.str("id")),dateEpochDay=date(t.num("date")),title=t.str("title"),
                category=TaskCategory.valueOf(t.str("category")),priority=t.bool("priority"),status=TaskStatus.valueOf(t.str("status")),
                startMinute=minute(t.ni("start")),endMinute=minute(t.ni("end")),description=t.str("description"),
                createdAtEpochMillis=t.num("created"),updatedAtEpochMillis=t.num("updated"),repeatRule=t.str("rule"),
                repeatInterval=t.int("interval"),repeatDays=t.int("days"),seriesId=t.ns("series")?.let(::taskId),
                occurrenceDay=t.nl("occurrence")?.let(::date),cancelled=t.bool("cancelled"),
                repeatUntilDay=t.nl("until")?.let(::date),repeatCount=t.ni("count"),reminderOffsets=t.ns("offsets"),
                reminderMinute=minute(t.ni("reminder")),checklistData=if(format>=2)t.str("checklist") else "",customCategoryId=if(format>=3)t.ns("customCategory") else null,durationDays=if(format>=4)t.int("durationDays") else 0,moveHistory=if(format>=5)t.str("moveHistory") else "").also{
                require(com.listamia.app.domain.TaskMove.valid(it.moveHistory))
                require(it.durationDays in 0..366);date(it.endDay())
                require(TaskChecklist.valid(it.checklistData))
                require(it.title.isNotBlank()&&it.title.length<=100000&&com.listamia.app.domain.RichText.plain(it.description).length<=1000000 && it.description.length<=4000000)
                require(Recurrence.validPattern(it.repeatRule,it.repeatInterval,it.repeatDays))
                require(it.repeatCount==null||it.repeatCount in 1..99999)
                require(ReminderPolicy.validOffsets(it.reminderOffsets))
                require((it.seriesId==null)==(it.occurrenceDay==null))
            }
        }
        val categories=if(format>=3)array(j.getJSONArray("categories"),CategoryCatalog.MAX){c->
            CategoryDefinition(c.str("id"),c.str("title"),c.ni("color"),c.str("icon"),c.int("position"),c.bool("hidden"))
        }else emptyList()
        require(CategoryCatalog.valid(categories))
        val categoryIds=categories.filterNot{it.builtIn}.map{it.id}.toSet()
        require(tasks.all{it.customCategoryId==null||(it.category==TaskCategory.PERSONAL&&it.customCategoryId in categoryIds)})
        val templates=if(format>=5)array(j.getJSONArray("templates"),TaskTemplate.MAX){t->
            TaskTemplate(t.str("id"),t.str("name"),t.str("title"),TaskCategory.valueOf(t.str("category")),t.ns("customCategory"),
                t.bool("priority"),minute(t.ni("start")),minute(t.ni("end")),t.int("durationDays"),t.str("description"),t.str("rule"),
                t.int("interval"),t.int("days"),t.nl("untilOffset"),t.ni("count"),t.ns("offsets"),minute(t.ni("reminder")),t.str("checklist"))
        }else emptyList()
        require(templates.map{it.id}.toSet().size==templates.size && templates.map{it.name.lowercase(java.util.Locale.ROOT)}.toSet().size==templates.size)
        require(templates.all{it.valid()&&(it.customCategoryId==null||it.customCategoryId in categoryIds)})
        val notes=array(j.getJSONArray("notes"),200000){DailyNoteEntity(date(it.num("date")),it.str("content"),it.num("updated"))}
        val attachments=array(j.getJSONArray("attachments"),MAX_FILES){a->
            AttachmentEntity(a.str("id"),a.str("owner"),a.str("name"),a.str("mime"),a.num("bytes"),a.num("added")).also{
                require(validId(it.id)&&it.bytes in 0..AttachmentStorage.MAX_BYTES)
                require(it.name.isNotBlank()&&it.name.length<=200&&it.name.none{c->c=='/'||c=='\\'||c.isISOControl()})
                require(it.mime.length<=200&&it.mime.contains('/')&&it.mime.none(Char::isISOControl))
                when{it.owner.startsWith("day:")->date(it.owner.removePrefix("day:").toLong())
                    it.owner.startsWith("task:")->taskId(it.owner.removePrefix("task:"))
                    else->error("Неверный владелец вложения")}
            }
        }
        require(tasks.map{it.id}.toSet().size==tasks.size&&notes.map{it.dateEpochDay}.toSet().size==notes.size&&attachments.map{it.id}.toSet().size==attachments.size)
        val byId=tasks.associateBy{it.id}
        require(tasks.all{it.seriesId==null||byId[it.seriesId]?.repeatRule?.let{rule->rule!="NONE"}==true})
        require(attachments.all{!it.owner.startsWith("task:")||byId.containsKey(it.owner.removePrefix("task:"))})
        val preferences=j.getJSONObject("preferences");validatePreferences(preferences)
        return DiarySnapshot(tasks,notes,attachments,preferences,categories,templates,
            preservePlatformSettings = j.optString("source") == "windows")
    }
}
