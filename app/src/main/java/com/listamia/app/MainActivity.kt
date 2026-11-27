package com.listamia.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.listamia.app.ui.theme.ListamiaTheme
import com.listamia.app.ui.today.TodayScreen
import com.listamia.app.ui.today.TodayViewModel

class MainActivity : ComponentActivity() {
    private lateinit var todayViewModel: TodayViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        todayViewModel = ViewModelProvider(this)[TodayViewModel::class.java]
        enableEdgeToEdge()
        setContent {
            ListamiaTheme {
                TodayScreen(viewModel = todayViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::todayViewModel.isInitialized) todayViewModel.refreshOverdue()
    }
}
