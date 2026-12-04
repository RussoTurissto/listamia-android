package com.listamia.app

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.backup.*
import com.listamia.app.data.*
import com.listamia.app.updates.UpdatePolicy
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupAndUpdateTest {
    @Test fun releasePolicyAcceptsOnlyNewVerifiedStableRelease() {
        fun release()=JSONObject().put("tag_name","v0.7.3").put("body","Новая версия\n<!-- Listamia-VersionCode: 19 -->")
            .put("assets",JSONArray().put(JSONObject().put("name","Listamia.apk")
                .put("browser_download_url","https://github.com/"+UpdatePolicy.REPO+"/releases/download/v0.7.3/Listamia.apk")
                .put("digest","sha256:"+"a".repeat(64)).put("size",10000000)))
        assertEquals(19L,UpdatePolicy.parse(release(),18)?.code)
        assertNull(UpdatePolicy.parse(release(),19))
        assertNull(UpdatePolicy.parse(release().put("prerelease",true),18))
        assertNull(UpdatePolicy.parse(release().put("draft",true),18))
        assertNull(UpdatePolicy.parse(release().put("body","Без кода"),18))
        assertNull(UpdatePolicy.parse(release().put("tag_name","v0.7.3-rc1"),18))
        val invalid=release()
        invalid.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://example.com/Listamia.apk")
        assertNull(UpdatePolicy.parse(invalid,18))
        val noHash=release()
        noHash.getJSONArray("assets").getJSONObject(0).remove("digest")
        assertNull(UpdatePolicy.parse(noHash,18))
    }
    @Test fun backupRoundTripPreservesTaskSeriesAndSettings(){
        val c=ApplicationProvider.getApplicationContext<Context>()
        val id=UUID.randomUUID().toString()
        val t=TaskEntity(id,20786,"Подготовить документы",TaskCategory.WORK,priority=true,status=TaskStatus.PLANNED,
            startMinute=840,endMinute=870,description="Текст",createdAtEpochMillis=1,updatedAtEpochMillis=2,
            repeatRule="DAILY",repeatInterval=2,repeatCount=12,reminderOffsets="0,15",reminderMinute=810)
        val occurrence=t.copy(id="$id:20786",seriesId=id,occurrenceDay=20786,repeatRule="NONE",repeatCount=null,status=TaskStatus.DONE)
        val a=AttachmentEntity(UUID.randomUUID().toString(),taskAttachmentOwner(occurrence.id),"Фото.jpg","image/jpeg",3,1)
        val snapshot=DiarySnapshot(listOf(t,occurrence),listOf(DailyNoteEntity(20786,"Заметка",1)),listOf(a),BackupFormat.preferences(c))
        val restored=BackupFormat.decode(BackupFormat.encode(snapshot))
        assertEquals(snapshot.tasks,restored.tasks)
        assertEquals(snapshot.notes,restored.notes)
        assertEquals(snapshot.attachments,restored.attachments)
        assertEquals(snapshot.preferences.toString(),restored.preferences.toString())
    }
    @Test fun newSnoozePreferenceAndLegacyFormatFiveAreReadable() {
        val c=ApplicationProvider.getApplicationContext<Context>()
        val prefs=BackupFormat.preferences(c)
        prefs.getJSONObject("listamia_reminders").put("snoozeMinutes",30)
        val snapshot=DiarySnapshot(emptyList(),emptyList(),emptyList(),prefs)
        val encoded=BackupFormat.encode(snapshot)
        assertEquals(30,BackupFormat.decode(encoded).preferences.getJSONObject("listamia_reminders").getInt("snoozeMinutes"))
        val old=JSONObject(encoded.toString(Charsets.UTF_8))
        old.put("format",5)
        old.getJSONObject("preferences").getJSONObject("listamia_reminders").remove("snoozeMinutes")
        assertFalse(BackupFormat.decode(old.toString().toByteArray(Charsets.UTF_8)).preferences.getJSONObject("listamia_reminders").has("snoozeMinutes"))
    }
    @Test fun categoriesAndChecklistRoundTripAndLegacyArchive(){
        val c=ApplicationProvider.getApplicationContext<Context>()
        val category=CategoryDefinition(UUID.randomUUID().toString(),"Учёба",0xFF326B45.toInt(),"notebook",2,true)
        val checklist=com.listamia.app.domain.TaskChecklist.encode(listOf(com.listamia.app.domain.TaskChecklist.newItem("Читать").copy(done=true)))
        val t=TaskEntity(UUID.randomUUID().toString(),20786,"Учиться",TaskCategory.PERSONAL,
            createdAtEpochMillis=1,updatedAtEpochMillis=2,customCategoryId=category.id,checklistData=checklist)
        val snapshot=DiarySnapshot(listOf(t),emptyList(),emptyList(),BackupFormat.preferences(c),listOf(category))
        val restored=BackupFormat.decode(BackupFormat.encode(snapshot))
        assertEquals(snapshot.tasks,restored.tasks)
        assertEquals(snapshot.categories,restored.categories)
        val legacy=org.json.JSONObject(BackupFormat.encode(snapshot).toString(Charsets.UTF_8))
        legacy.put("format",1);legacy.remove("categories")
        legacy.getJSONArray("tasks").getJSONObject(0).apply{remove("customCategory");remove("checklist")}
        val old=BackupFormat.decode(legacy.toString().toByteArray(Charsets.UTF_8))
        assertEquals(t.copy(customCategoryId=null,checklistData=""),old.tasks.single())
        assertEquals(emptyList<CategoryDefinition>(),old.categories)
    }
    @Test fun richNotesTemplatesAndMovedTasksSurviveArchive(){
        val c=ApplicationProvider.getApplicationContext<Context>()
        val category=CategoryDefinition(UUID.randomUUID().toString(),"Проекты",0xFF326B45.toInt(),"list",2)
        val rich=com.listamia.app.domain.RichText.encode(com.listamia.app.domain.RichText.toggle(
            com.listamia.app.domain.RichDocument("План проекта"),0,4,com.listamia.app.domain.InkMark.BOLD))
        val draft=com.listamia.app.domain.TaskDraft(null,"Проект",TaskCategory.PERSONAL,20786,false,1320,120,rich,
            customCategoryId=category.id,durationDays=1)
        val template=TaskTemplate.from(draft,"Мой проект")
        val task=com.listamia.app.domain.TaskMove.moved(draft.toEntity(null,1),20790,2)
        val snapshot=DiarySnapshot(listOf(task),listOf(DailyNoteEntity(20786,rich,1)),emptyList(),BackupFormat.preferences(c),listOf(category),listOf(template))
        val restored=BackupFormat.decode(BackupFormat.encode(snapshot))
        assertEquals(snapshot.tasks,restored.tasks)
        assertEquals(snapshot.notes,restored.notes)
        assertEquals(snapshot.templates,restored.templates)
        assertEquals(snapshot.categories,restored.categories)
        assertEquals("План проекта",com.listamia.app.domain.RichText.plain(restored.notes.single().content))
    }
    @Test fun exportPreviewRestoreAndRejectCorruptArchive()=runBlocking {
        val c=ApplicationProvider.getApplicationContext<Context>()
        val db=ListamiaStore.get(c)
        val id=UUID.randomUUID().toString()
        val a=AttachmentEntity(UUID.randomUUID().toString(),taskAttachmentOwner(id),"Документ.txt","text/plain",5,1)
        val directory=File(c.filesDir,"attachments").apply{mkdirs()}
        val out=File(c.cacheDir,"updates").apply{mkdirs()}
        val zip=File(out,"backup-test-"+UUID.randomUUID()+".zip")
        val bad=File(out,"corrupt-test-"+UUID.randomUUID()+".zip")
        fun uri(file:File)=FileProvider.getUriForFile(c,c.packageName+".attachments",file)
        val task=TaskEntity(id,20786,"Архивная задача",TaskCategory.PERSONAL,status=TaskStatus.DONE,createdAtEpochMillis=1,updatedAtEpochMillis=2)
        try {
            db.taskDao().upsert(task)
            File(directory,a.id).writeBytes("hello".toByteArray())
            db.attachmentDao().insert(a)
            BackupEngine.export(c,uri(zip))
            val preview=BackupEngine.preview(c,uri(zip))
            try {
                assertTrue(preview.snapshot.tasks.contains(task))
                assertArrayEquals("hello".toByteArray(),File(preview.directory,a.id).readBytes())
                val journal = db.syncJournalDao()
                journal.savePeer(SyncTaskPeer(epoch = "backup-test", cursor = 17, installation = id))
                journal.saveVersion(SyncTaskVersion(id, 17))
                journal.saveConflict(SyncTaskConflict(id, null, null, 17, false))
                journal.enable()
                db.taskDao().upsert(task.copy(title="Изменённая задача"))
                BackupEngine.restore(c,preview)
                assertEquals(task,db.taskDao().findById(id))
                assertNull(journal.peer())
                assertNull(journal.version(id))
                assertNull(journal.conflict(id))
                assertNull(journal.pending(id))
                val restored=db.attachmentDao().forOwner(taskAttachmentOwner(id)).single()
                assertEquals(a.name,restored.name)
                assertArrayEquals("hello".toByteArray(),File(directory,restored.id).readBytes())
                assertTrue(BackupEngine.safetyFile(c).isFile)
            }finally{preview.close()}
            ZipOutputStream(bad.outputStream()).use{z->
                z.putNextEntry(ZipEntry("../malicious"));z.write(byteArrayOf(1));z.closeEntry()
            }
            assertTrue(runCatching{BackupEngine.preview(c,uri(bad))}.isFailure)
            assertEquals(task,db.taskDao().findById(id))
        }finally{
            db.attachmentDao().forOwner(taskAttachmentOwner(id)).forEach{db.attachmentDao().delete(it.id);File(directory,it.id).delete()}
            db.taskDao().deleteById(id);zip.delete();bad.delete()
        }
        Unit
    }
}
