package com.listamia.app.backup

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import androidx.work.*
import com.listamia.app.R
import com.listamia.app.data.*
import com.listamia.app.notifications.ReminderChannels
import com.listamia.app.notifications.ReminderScheduler
import com.listamia.app.updates.UpdateEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.*
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

internal data class BackupPreview(val directory:File,val snapshot:DiarySnapshot){
    fun close(){directory.deleteRecursively()}
}

internal object BackupEngine {
    val storageLock=Mutex()
    private val operation=Mutex()
    private const val JOB="listamia-backup"
    private const val MIME="application/zip"
    private val digestOnly = object : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }
    val restored=MutableStateFlow(0L)
    val busy=MutableStateFlow(false)
    val message=MutableStateFlow("")
    private fun prefs(c:Context)=c.getSharedPreferences("listamia_backup",Context.MODE_PRIVATE)
    fun location(c:Context)=prefs(c).getString("directory",null)?.let(Uri::parse)
    fun enabled(c:Context)=prefs(c).getBoolean("auto",false)
    fun last(c:Context)=prefs(c).getString("last","") ?: ""
    fun filename()="Listamia-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))+"-"+UUID.randomUUID().toString().take(8)+".zip"
    fun safetyFile(c:Context)=File(c.filesDir,"backup-safety/previous.zip")
    private fun attachments(c:Context)=File(c.filesDir,"attachments")
    fun chooseLocation(c:Context,uri:Uri){
        require(DocumentsContract.isTreeUri(uri))
        c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        check(prefs(c).edit().putString("directory",uri.toString()).commit())
        schedule(c)
    }
    fun setEnabled(c:Context,value:Boolean){
        require(!value||location(c)!=null){"Сначала выберите папку"}
        check(prefs(c).edit().putBoolean("auto",value).commit())
        schedule(c)
    }
    fun schedule(c:Context){
        val wm=WorkManager.getInstance(c)
        if(!enabled(c)||location(c)==null){wm.cancelUniqueWork(JOB);return}
        wm.enqueueUniquePeriodicWork(JOB,ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(24,TimeUnit.HOURS).build())
    }
    private fun sha(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).hex()
    private fun ByteArray.hex()=joinToString(""){"%02x".format(it.toInt() and 255)}
    private suspend fun transfer(input:InputStream,output:OutputStream,max:Long):Pair<Long,String>{
        val digest=MessageDigest.getInstance("SHA-256")
        val buffer=ByteArray(65536);var total=0L
        while(true){coroutineContext.ensureActive();val n=input.read(buffer);if(n<0)break
            total+=n;require(total<=max){"Превышен допустимый размер архива"}
            digest.update(buffer,0,n);output.write(buffer,0,n)}
        return total to digest.digest().hex()
    }
    private suspend fun snapshot(c:Context):DiarySnapshot{
        val db=ListamiaStore.get(c)
        return db.withTransaction{
            DiarySnapshot(db.taskDao().all(),db.dailyNoteDao().all(),db.attachmentDao().forBackup(),BackupFormat.preferences(c),db.categoryDao().all(),db.templateDao().all())
        }
    }
    // Called under storageLock: deletion or replacement of a referenced file
    // cannot interleave with the snapshot and archive write.
    private suspend fun writeArchive(c:Context,output:File){
        val s=snapshot(c)
        val metadata=BackupFormat.encode(s)
        BackupFormat.decode(metadata) // do not produce an archive we cannot read
        require(s.attachments.sumOf{it.bytes}<=BackupFormat.MAX_TOTAL)
        val manifest=JSONObject().put("format",BackupFormat.FORMAT).put("dataSha256",sha(metadata))
        val checks=JSONObject()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(output))).use{zip->
            zip.putNextEntry(ZipEntry("data.json"));zip.write(metadata);zip.closeEntry()
            for(a in s.attachments){
                val file=File(attachments(c),a.id)
                require(file.isFile&&file.length()==a.bytes){"Вложение «"+a.name+"» недоступно"}
                zip.putNextEntry(ZipEntry("files/"+a.id))
                val (size,digest)=file.inputStream().use{transfer(it,zip,a.bytes)}
                require(size==a.bytes)
                zip.closeEntry();checks.put(a.id,digest)
            }
            manifest.put("files",checks)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8));zip.closeEntry()
        }
    }
    private suspend fun localArchive(c:Context):File{
        val temp=File.createTempFile("listamia-", ".zip",c.cacheDir)
        try{storageLock.withLock{writeArchive(c,temp)};return temp}
        catch(e:Throwable){temp.delete();throw e}
    }
    private suspend fun writeTo(c:Context,file:File,uri:Uri){
        require(uri.scheme=="content")
        val expected=c.contentResolver.openOutputStream(uri,"wt")?.use{out->
            file.inputStream().use{transfer(it,out,BackupFormat.MAX_TOTAL+2L*BackupFormat.MAX_META)}
        } ?: error("Не удалось открыть выбранный файл")
        val actual=c.contentResolver.openInputStream(uri)?.use{input->transfer(input,digestOnly,expected.first)}
            ?: error("Не удалось проверить записанную копию")
        require(actual==expected){"Записанная копия повреждена"}
    }
    suspend fun export(c:Context,uri:Uri)=withContext(Dispatchers.IO){
        operation.withLock{
            val file=localArchive(c)
            try{writeTo(c,file,uri);record(c,"Копия сохранена")}finally{file.delete()}
        }
    }
    suspend fun exportSafety(c:Context,uri:Uri)=withContext(Dispatchers.IO){
        operation.withLock{val file=safetyFile(c);require(file.isFile){"Страховочная копия отсутствует"};writeTo(c,file,uri)}
    }
    suspend fun automatic(c:Context)=withContext(Dispatchers.IO){
        operation.withLock{
            val tree=location(c) ?: error("Выберите папку резервных копий")
            val root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
            val file=localArchive(c)
            var target:Uri?=null
            try{
                target=DocumentsContract.createDocument(c.contentResolver,root,MIME,filename()) ?: error("Не удалось создать файл в папке")
                writeTo(c,file,requireNotNull(target));record(c,"Автоматическая копия сохранена")
            }catch(e:Throwable){target?.let{runCatching{DocumentsContract.deleteDocument(c.contentResolver,it)}};throw e}
            finally{file.delete()}
        }
    }
    private fun record(c:Context,text:String){
        prefs(c).edit().putString("last",LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))+" — "+text).apply()
    }
    private fun bounded(input:InputStream,limit:Int):ByteArray {
        val output=ByteArrayOutputStream();val b=ByteArray(16384)
        while(true){val n=input.read(b);if(n<0)break;require(output.size()+n<=limit);output.write(b,0,n)}
        return output.toByteArray()
    }
    suspend fun preview(c:Context,uri:Uri):BackupPreview=withContext(Dispatchers.IO){
        require(uri.scheme=="content")
        val dir=File(c.cacheDir,"restore-"+UUID.randomUUID())
        check(dir.mkdir())
        try{
            val input=c.contentResolver.openInputStream(uri) ?: error("Не удалось открыть копию")
            BackupPreview(dir, readArchive(input, dir))
        }catch(e:Throwable){dir.deleteRecursively();throw e}
    }

    private suspend fun readArchive(input: InputStream, directory: File?): DiarySnapshot {
        var data:ByteArray?=null;var manifest:ByteArray?=null;var total=0L
        val digests=mutableMapOf<String,String>();val sizes=mutableMapOf<String,Long>();val seen=mutableSetOf<String>()
        ZipInputStream(BufferedInputStream(input)).use{zip->
            while(true){
                coroutineContext.ensureActive()
                val entry=zip.nextEntry ?: break
                require(!entry.isDirectory&&seen.add(entry.name)&&seen.size<=BackupFormat.MAX_FILES+2){"Некорректная структура архива"}
                when(entry.name){
                    "data.json"->data=bounded(zip,BackupFormat.MAX_META)
                    "manifest.json"->manifest=bounded(zip,BackupFormat.MAX_META)
                    else->{
                        val id=entry.name.removePrefix("files/")
                        require(entry.name=="files/"+id&&BackupFormat.validId(id)){"Недопустимое имя файла в архиве"}
                        val limit = minOf(AttachmentStorage.MAX_BYTES, BackupFormat.MAX_TOTAL-total)
                        val (size,digest) = if (directory == null) transfer(zip, digestOnly, limit)
                            else File(directory,id).outputStream().use { transfer(zip,it,limit) }
                        total+=size;sizes[id]=size;digests[id]=digest
                    }
                }
                zip.closeEntry()
            }
        }
        val bytes=requireNotNull(data){"В архиве отсутствуют данные"}
        val manifestJson=JSONObject(requireNotNull(manifest){"В архиве отсутствует контрольная информация"}.toString(Charsets.UTF_8))
        require(manifestJson.getInt("format") in 1..BackupFormat.FORMAT &&
            manifestJson.getInt("format")==JSONObject(bytes.toString(Charsets.UTF_8)).getInt("format") && manifestJson.getString("dataSha256")==sha(bytes)){"Контрольная сумма данных не совпадает"}
        val snapshot=BackupFormat.decode(bytes)
        val expected=manifestJson.getJSONObject("files")
        val ids=snapshot.attachments.map{it.id}.toSet()
        require(ids==seen.filter{it.startsWith("files/")}.map{it.removePrefix("files/")}.toSet()&&
            ids==expected.keys().asSequence().toSet()){"В архиве не хватает вложений или есть лишние файлы"}
        snapshot.attachments.forEach{a->
            require(sizes[a.id]==a.bytes&&expected.getString(a.id)==digests[a.id]){"Вложение повреждено: "+a.name}
        }
        return snapshot
    }
    // Keep the old physical files until the transaction commits. New file IDs
    // avoid overwriting an existing attachment even if the imported ID collides.
    // A verified pre-restore copy also survives a process interruption.
    suspend fun restore(c:Context,preview:BackupPreview)=withContext(Dispatchers.IO){
        operation.withLock{
            storageLock.withLock{
                ReminderScheduler.withRestoreLock{
                    val safety=safetyFile(c)
                    check(safety.parentFile?.isDirectory==true||safety.parentFile?.mkdirs()==true)
                    val temporary=File(requireNotNull(safety.parentFile),"previous.tmp")
                    try{writeArchive(c,temporary)
                        RandomAccessFile(temporary,"rw").use{it.fd.sync()}
                        // Validate both the central directory and the actual uncompressed entries.
                        ZipFile(temporary).use { archive ->
                            val snapshot = readArchive(temporary.inputStream(), null)
                            require(archive.size() == snapshot.attachments.size + 2)
                        }
                        // Same-directory rename is atomic on the private filesystem.
                        android.system.Os.rename(temporary.absolutePath,safety.absolutePath)
                    }finally{temporary.delete()}
                    val db=ListamiaStore.get(c);val old=db.attachmentDao().all()
                    val priorPrefs=BackupFormat.preferences(c)
                    val created=mutableListOf<File>()
                    var committed=false
                    try{
                        val dir=attachments(c);check(dir.isDirectory||dir.mkdirs())
                        val items=preview.snapshot.attachments.map{a->
                            val id=UUID.randomUUID().toString();val dest=File(dir,id);created+=dest
                            File(preview.directory,a.id).inputStream().use{input->
                                FileOutputStream(dest).use{out->val (size,_)=transfer(input,out,a.bytes);require(size==a.bytes);out.fd.sync()}
                            }
                            a.copy(id=id)
                        }
                        withContext(NonCancellable){
                            try{
                                db.withTransaction{
                                    val journal = db.syncJournalDao()
                                    journal.disable()
                                    journal.clearTaskChanges()
                                    journal.clearPeer()
                                    journal.clearVersions()
                                    journal.clearConflicts()
                                    db.syncNoteJournal().clear()
                                    db.syncAttachmentJournal().clear()
                                    db.attachmentDao().deleteAll();db.dailyNoteDao().deleteAll();db.taskDao().deleteAll()
                                    db.categoryDao().deleteAll();db.categoryDao().upsert(preview.snapshot.categories)
                                    db.templateDao().deleteAll();preview.snapshot.templates.forEach{db.templateDao().upsert(it)}
                                    preview.snapshot.tasks.forEach{db.taskDao().upsert(it)}
                                    preview.snapshot.notes.forEach{db.dailyNoteDao().upsert(it)}
                                    items.forEach{db.attachmentDao().insert(it)}
                                    db.reminderDao().clearAllRecords();db.reminderDao().clearAllSnoozes()
                                    if (!preview.snapshot.preservePlatformSettings) BackupFormat.applyPreferences(c,preview.snapshot.preferences)
                                }
                                committed=true
                            }catch(e:Throwable){
                                if (!preview.snapshot.preservePlatformSettings) BackupFormat.applyPreferences(c,priorPrefs)
                                throw e
                            }
                            old.forEach{if(BackupFormat.validId(it.id))File(dir,it.id).delete()}
                            runCatching {
                                val manager=c.getSystemService(NotificationManager::class.java)
                                manager?.activeNotifications?.filter{it.notification.channelId.startsWith("listamia.")&&
                                    it.notification.channelId !in listOf("listamia.update","listamia.backup.ok","listamia.backup.error")}?.forEach{manager.cancel(it.tag,it.id)}
                            }
                            runCatching { UpdateEngine.schedule(c) }
                            restored.value=restored.value+1
                        }
                    }finally{if(!committed)created.forEach{it.delete()}}
                }
            }
        }
        ReminderScheduler.kick(c)
        com.listamia.app.widget.DiaryWidget.refresh(c)
    }
    @SuppressLint("MissingPermission")
    fun notifyResult(c:Context,ok:Boolean){
        if(!ReminderChannels.permitted(c))return
        val manager=c.getSystemService(NotificationManager::class.java) ?: return
        val id=if(ok)"listamia.backup.ok" else "listamia.backup.error"
        manager.createNotificationChannel(NotificationChannel(id,if(ok)"Резервное копирование" else "Ошибки резервного копирования",
            if(ok)NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT))
        val n=NotificationCompat.Builder(c,id).setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(if(ok)"Резервная копия сохранена" else "Не удалось создать резервную копию")
            .setContentText(if(ok)"Листамия" else "Проверьте выбранную папку в настройках").setAutoCancel(true).build()
        try{NotificationManagerCompat.from(c).notify(if(ok)783 else 784,n)}catch(_:SecurityException){}
    }
}
internal class BackupWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
    override suspend fun doWork():Result{
        if(!BackupEngine.enabled(applicationContext))return Result.success()
        return try{BackupEngine.automatic(applicationContext);BackupEngine.notifyResult(applicationContext,true);Result.success()}
        catch(e:CancellationException){throw e}catch(_:Exception){
            BackupEngine.notifyResult(applicationContext,false)
            if(runAttemptCount<2)Result.retry() else Result.failure()
        }
    }
}
