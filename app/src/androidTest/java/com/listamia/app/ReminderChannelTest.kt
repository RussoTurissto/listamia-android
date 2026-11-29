package com.listamia.app

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.listamia.app.notifications.ReminderChannels
import com.listamia.app.notifications.ReminderKind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderChannelTest {
    @Test fun channelsHaveStableSeparateIdsAndPreserveActualSettings() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val manager=requireNotNull(context.getSystemService(NotificationManager::class.java))
        ReminderChannels.ensure(context)
        val kinds=ReminderKind.entries
        assertEquals(5,kinds.map { it.channel }.toSet().size)
        val first=kinds.associateWith { requireNotNull(manager.getNotificationChannel(it.channel)) }
        ReminderChannels.ensure(context)
        for(kind in kinds) {
            val before=requireNotNull(first[kind])
            val after=requireNotNull(manager.getNotificationChannel(kind.channel))
            assertEquals(before.id,after.id)
            assertEquals(before.sound,after.sound)
            assertEquals(before.shouldVibrate(),after.shouldVibrate())
            assertEquals(before.importance,after.importance)
        }
    }
}
