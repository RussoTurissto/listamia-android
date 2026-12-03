package com.listamia.app

import android.os.Bundle
import android.content.Intent
import com.listamia.app.notifications.ReminderPublisher
import com.listamia.app.notifications.ReminderScheduler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.listamia.app.ui.theme.ListamiaTheme
import com.listamia.app.ui.theme.AppearanceStore
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.MaterialTheme
import androidx.core.view.WindowCompat
import com.listamia.app.backup.BackupEngine
import com.listamia.app.updates.UpdateEngine
import com.listamia.app.updates.UpdateOffer
import com.listamia.app.ui.today.TodayScreen
import com.listamia.app.ui.today.TodayViewModel

class MainActivity : ComponentActivity() {
    private lateinit var todayViewModel: TodayViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        todayViewModel = ViewModelProvider(this)[TodayViewModel::class.java]
        handleReminder(intent)
        enableEdgeToEdge()
        setContent {
            val store = remember { AppearanceStore(this) }
            var appearance by remember { mutableStateOf(store.read()) }
            val generation by BackupEngine.restored.collectAsState()
            LaunchedEffect(generation) { if(generation>0) {appearance=store.read();todayViewModel.onBackupRestored()} }
            ListamiaTheme(appearance) {
                val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightNavigationBars = light
                    }
                }
                LaunchedEffect(Unit) { UpdateEngine.check(this@MainActivity, manual = intent?.action == UpdateEngine.OPEN) }
                TodayScreen(viewModel = todayViewModel, appearance = appearance, onAppearanceChange = {
                    store.write(it)
                    appearance = it
                }, onStatusBarLight = { lightStatus ->
                    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = lightStatus
                })
                UpdateOffer()
            }
        }
    }

    private fun handleReminder(intent: Intent?) {
        if(intent?.action==ReminderPublisher.OPEN_OVERDUE) {
            todayViewModel.openOverdueReminder()
            intent.action=null
            return
        }
        if(intent?.action!=ReminderPublisher.OPEN) return
        val day=intent.getLongExtra("day",Long.MIN_VALUE)
        if(runCatching { java.time.LocalDate.ofEpochDay(day) }.isSuccess) todayViewModel.openReminder(intent.getStringExtra("taskId"),day)
        intent.action=null
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminder(intent)
        if(intent.action==UpdateEngine.OPEN) UpdateEngine.requestManualCheck(this)
    }
    override fun onResume() {
        super.onResume()
        if (::todayViewModel.isInitialized) todayViewModel.refreshOverdue()
        ReminderScheduler.kick(this)
    }
}
