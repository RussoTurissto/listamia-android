package com.listamia.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.listamia.app.data.ListamiaStore
import com.listamia.app.notifications.ReminderScheduler
import com.listamia.app.widget.DiaryWidget
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Serializes background work with interactive exchange and conflict resolution. */
internal object LanSyncRuntime {
    val mutex = Mutex()
    val foreground = AtomicBoolean(false)
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private fun preferences(context: Context) = context.getSharedPreferences("lan_sync_status", Context.MODE_PRIVATE)
    fun lastExchange(context: Context) = preferences(context).getLong("last_exchange", 0L)
    fun recordExchange(context: Context): Long = System.currentTimeMillis().also {
        preferences(context).edit().putLong("last_exchange", it).apply()
    }
    fun clearLastExchange(context: Context) { preferences(context).edit().remove("last_exchange").apply() }
    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("listamia-lan-periodic",
            ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<LanSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints).build())
    }
    fun request(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork("listamia-lan-resume",
            ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<LanSyncWorker>().setConstraints(constraints).build())
    }
}

class LanSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        LanSyncRuntime.mutex.withLock {
            fun paused() = isStopped || LanSyncRuntime.foreground.get()
            if (paused()) return@withLock Result.success()
            try {
                val connection = LanPairingStorage(applicationContext).active() ?: return@withLock Result.success()
                val database = ListamiaStore.get(applicationContext)
                if (database.syncJournalDao().peer() == null) return@withLock Result.success()
                connection.checkConnection()
                val catalog = DiaryCatalogSync(database).synchronize(connection, ::paused)
                val tasks = DiaryTaskSync(database) {
                    ReminderScheduler.kick(applicationContext)
                    DiaryWidget.refresh(applicationContext)
                }.synchronize(connection, ::paused)
                val notes = DiaryNoteSync(database).synchronize(connection, ::paused)
                val files = DiaryAttachmentSync(database, File(applicationContext.filesDir, "attachments"))
                    .synchronize(connection, ::paused)
                if (!paused() && catalog == true && tasks != null && notes != null && files != null)
                    LanSyncRuntime.recordExchange(applicationContext)
                Result.success()
            } catch (_: LanUnpairedException) {
                Result.success()
            } catch (_: GeneralSecurityException) {
                Result.success()
            } catch (_: javax.net.ssl.SSLException) {
                Result.success()
            } catch (_: IllegalArgumentException) {
                Result.failure()
            } catch (_: IOException) {
                if (paused()) Result.success() else Result.retry()
            } catch (_: android.database.sqlite.SQLiteException) {
                Result.retry()
            }
        }
    }
}
