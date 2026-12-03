package com.listamia.app

import android.app.Application
import com.listamia.app.notifications.ReminderScheduler

class ListamiaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.initialize(this)
        com.listamia.app.sync.LanSyncRuntime.schedule(this)
        com.listamia.app.updates.UpdateEngine.schedule(this)
        com.listamia.app.backup.BackupEngine.schedule(this)
    }
}
