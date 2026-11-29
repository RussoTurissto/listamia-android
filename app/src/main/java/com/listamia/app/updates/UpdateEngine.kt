package com.listamia.app.updates

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.*
import com.listamia.app.MainActivity
import com.listamia.app.R
import com.listamia.app.notifications.ReminderChannels
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.URL
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal data class UpdateRelease(val version:String,val code:Long,val url:String,val sha:String,val size:Long,val notes:String)

internal object UpdatePolicy {
    const val REPO="RussoTurissto/listamia-android"
    const val SIGNER="128732d4498d2f8bbd6c0595c3b13058f0f3ed874e002fa9d29b514dd2381961"
    private val tag=Regex("^v(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
    private val versionCode=Regex("<!--\\s*Listamia-VersionCode:\\s*([1-9][0-9]*)\\s*-->")
    fun parse(json:JSONObject,installed:Long):UpdateRelease? {
        val version=json.optString("tag_name")
        if(!tag.matches(version)||json.optBoolean("draft")||json.optBoolean("prerelease")) return null
        val body=json.optString("body")
        val code=versionCode.find(body)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        if(code<=installed||code>Int.MAX_VALUE) return null
        val assets=json.optJSONArray("assets") ?: return null
        for(i in 0 until assets.length()){
            val asset=assets.optJSONObject(i) ?: continue
            val url=asset.optString("browser_download_url")
            val digest=asset.optString("digest").lowercase()
            val size=asset.optLong("size",-1)
            if(asset.optString("name")!="Listamia.apk"||url!="https://github.com/$REPO/releases/download/$version/Listamia.apk"||
                !Regex("sha256:[a-f0-9]{64}").matches(digest)||size !in 1024L..80000000L) continue
            return UpdateRelease(version.removePrefix("v"),code,url,digest.removePrefix("sha256:"),size,
                body.replace(versionCode,"").trim().take(5000))
        }
        return null
    }
}
internal object UpdateEngine {
    const val OPEN="com.listamia.app.OPEN_UPDATE"
    private const val CHANNEL="listamia.update"
    private const val JOB="listamia_release_watch"
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val mutex=Mutex()
    val offer=MutableStateFlow<UpdateRelease?>(null)
    val status=MutableStateFlow("")
    val checking=MutableStateFlow(false)
    private fun prefs(c:Context)=c.getSharedPreferences("listamia_updates",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    fun setEnabled(c:Context,value:Boolean){ prefs(c).edit().putBoolean("enabled",value).apply();schedule(c) }
    fun schedule(c:Context){
        val wm=WorkManager.getInstance(c)
        if(!enabled(c)){wm.cancelUniqueWork(JOB);return}
        wm.enqueueUniquePeriodicWork(JOB,ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(12,TimeUnit.HOURS).setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    @Suppress("DEPRECATION")
    fun installedCode(c:Context)=PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName,0))
    @Suppress("DEPRECATION")
    fun installedVersion(c:Context)=c.packageManager.getPackageInfo(c.packageName,0).versionName.orEmpty()
    private fun trusted(url:URL)=url.protocol=="https"&&url.userInfo==null&&url.port in listOf(-1,443)&&
        url.host in listOf("api.github.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com")
    private fun connection(address:String):HttpURLConnection {
        var url=URL(address)
        repeat(6){
            require(trusted(url)){"Недопустимый адрес обновления"}
            val c=url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=20000
            c.setRequestProperty("User-Agent","Listamia-Android")
            val response=try{c.responseCode}catch(e:Exception){c.disconnect();throw e}
            if(response in 300..399){
                val location=c.getHeaderField("Location");c.disconnect()
                require(!location.isNullOrBlank());url=URL(url,location)
            }else if(response==200)return c
            else{c.disconnect();throw java.io.IOException(if(response==404)"Сервер обновлений пока не опубликовал выпуск" else "Сервер обновлений недоступен ($response)")}
        }
        error("Слишком много перенаправлений")
    }
    private suspend fun json(address:String)=withContext(Dispatchers.IO){
        val c=connection(address)
        try { c.inputStream.use { input ->
            val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(16384)
            while(true){ensureActive();val n=input.read(buffer);if(n<0)break;require(out.size()+n<=2000000);out.write(buffer,0,n)}
            out.toString("UTF-8")
        }}finally{c.disconnect()}
    }
    suspend fun fetch(c:Context):UpdateRelease?=UpdatePolicy.parse(JSONObject(json("https://api.github.com/repos/"+UpdatePolicy.REPO+"/releases/latest")),installedCode(c))
    suspend fun history():List<UpdateRelease>{
        val a=JSONArray(json("https://api.github.com/repos/"+UpdatePolicy.REPO+"/releases?per_page=20"))
        return (0 until a.length()).mapNotNull{a.optJSONObject(it)?.let{obj->UpdatePolicy.parse(obj,0)}}.sortedByDescending{it.code}
    }
    fun requestManualCheck(c:Context){scope.launch{check(c.applicationContext,true)}}
    suspend fun check(c:Context,manual:Boolean){
        if(!manual&&!enabled(c))return
        mutex.withLock {
            if(!manual&&System.currentTimeMillis()-prefs(c).getLong("lastCheck",0) in 0..1800000)return@withLock
            checking.value=true
            try{
                val r=fetch(c)
                prefs(c).edit().putLong("lastCheck",System.currentTimeMillis()).apply()
                status.value=if(r==null)"Установлена последняя версия" else "Доступна версия "+r.version
                if(r!=null){
                    announce(c,r)
                }
                if(r!=null&&(manual||prefs(c).getLong("shown",0)<r.code)){
                    prefs(c).edit().putLong("shown",r.code).apply()
                    offer.value=r
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){status.value=e.localizedMessage ?: "Не удалось проверить обновления"}
            finally{checking.value=false}
        }
    }
    fun dismiss(){offer.value=null}
    @SuppressLint("MissingPermission")
    fun announce(c:Context,r:UpdateRelease){
        if(!enabled(c)||!ReminderChannels.permitted(c)||prefs(c).getLong("announced",0)>=r.code)return
        val manager=c.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL,"Обновления приложения",NotificationManager.IMPORTANCE_DEFAULT))
        if(manager.getNotificationChannel(CHANNEL)?.importance==NotificationManager.IMPORTANCE_NONE)return
        val intent=Intent(c,MainActivity::class.java).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending=PendingIntent.getActivity(c,772,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n=NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_reminder).setContentTitle("Доступна Листамия "+r.version)
            .setContentText("Нажмите, чтобы посмотреть изменения").setContentIntent(pending).setAutoCancel(true).build()
        try{
            NotificationManagerCompat.from(c).notify(772,n)
            prefs(c).edit().putLong("announced",r.code).apply()
        }catch(_:SecurityException){}
    }
    private fun digest(data:ByteArray)=MessageDigest.getInstance("SHA-256").digest(data).joinToString(""){"%02x".format(it.toInt() and 255)}
    @Suppress("DEPRECATION")
    private fun verify(c:Context,file:File,r:UpdateRelease){
        require(file.length()==r.size){"Размер APK не совпадает"}
        val sha=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{input->val b=ByteArray(65536);while(true){val n=input.read(b);if(n<0)break;sha.update(b,0,n)}}
        require(sha.digest().joinToString(""){"%02x".format(it.toInt() and 255)}==r.sha){"Контрольная сумма APK не совпадает"}
        val flags=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive=c.packageManager.getPackageArchiveInfo(file.absolutePath,flags) ?: error("APK повреждён")
        require(archive.packageName==c.packageName&&PackageInfoCompat.getLongVersionCode(archive)==r.code&&r.code>installedCode(c)&&archive.versionName==r.version){"Неверная версия APK"}
        val signatures=if(Build.VERSION.SDK_INT>=28)archive.signingInfo?.apkContentsSigners else archive.signatures
        require(signatures!=null&&signatures.size==1&&digest(signatures[0].toByteArray())==UpdatePolicy.SIGNER){"Неверная подпись APK"}
    }
    suspend fun download(c:Context,r:UpdateRelease,onProgress:(Float)->Unit):File=withContext(Dispatchers.IO){
        val dir=File(c.cacheDir,"updates");check(dir.isDirectory||dir.mkdirs())
        val file=File(dir,"Listamia-"+r.code+".apk")
        val partial=File(dir,"Listamia-"+r.code+".part")
        if(file.isFile&&runCatching{verify(c,file,r)}.isSuccess){onProgress(1f);return@withContext file}
        file.delete();partial.delete()
        try{
            val conn=connection(r.url)
            try{conn.inputStream.use{input->partial.outputStream().use{out->
                val b=ByteArray(65536);var count=0L
                while(true){ensureActive();val n=input.read(b);if(n<0)break;count+=n;require(count<=r.size);out.write(b,0,n);onProgress(count.toFloat()/r.size)}
            }}}finally{conn.disconnect()}
            check(partial.renameTo(file))
            try { verify(c,file,r);file } catch(e:Exception){file.delete();throw e}
        }finally{partial.delete()}
    }
    suspend fun install(c:Context,file:File,r:UpdateRelease){
        withContext(Dispatchers.IO){verify(c,file,r)}
        if(!c.packageManager.canRequestPackageInstalls()){
            c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            throw IllegalStateException("Разрешите установку из этого источника, затем нажмите «Установить» ещё раз")
        }
        val uri=FileProvider.getUriForFile(c,c.packageName+".attachments",file)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
internal class UpdateWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
    override suspend fun doWork():Result {
        if(!UpdateEngine.enabled(applicationContext))return Result.success()
        return try{UpdateEngine.fetch(applicationContext)?.let{UpdateEngine.announce(applicationContext,it)};Result.success()}
        catch(e:CancellationException){throw e}catch(_:Exception){Result.retry()}
    }
}
