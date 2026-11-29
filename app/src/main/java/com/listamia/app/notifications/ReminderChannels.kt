package com.listamia.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal object ReminderChannels {
    fun ensure(context: Context) {
        val manager=requireNotNull(context.getSystemService(NotificationManager::class.java))
        for(kind in ReminderKind.entries) {
            // Never recreate a channel with different signal settings. Android owns
            // the actual sound/vibration after creation, including user overrides.
            if(manager.getNotificationChannel(kind.channel)!=null) continue
            val channel=NotificationChannel(kind.channel,kind.label,
                if(kind.high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT)
            channel.description=when(kind) {
                ReminderKind.TASK -> "Напоминания о запланированных задачах"
                ReminderKind.PRIORITY -> "Напоминания о важных задачах"
                ReminderKind.OVERDUE -> "Список невыполненных задач"
                ReminderKind.MORNING -> "Планы на день"
                ReminderKind.EVENING -> "Итоги дня"
            }
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            channel.enableVibration(kind.high)
            manager.createNotificationChannel(channel)
        }
    }
    fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT<33 || ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    fun enabled(context: Context, kind: ReminderKind): Boolean =
        permitted(context) && requireNotNull(context.getSystemService(NotificationManager::class.java))
            .getNotificationChannel(kind.channel)?.importance?.let { it!=NotificationManager.IMPORTANCE_NONE }==true
    fun settingsIntent(context: Context,kind: ReminderKind?=null): Intent {
        ensure(context)
        return Intent(if(kind==null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
            .apply { if(kind!=null) putExtra(Settings.EXTRA_CHANNEL_ID,kind.channel) }
    }
}
