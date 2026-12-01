package com.journal.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.journal.app.data.work.SyncWorker
import com.journal.app.ui.screens.AppRoot
import com.journal.app.ui.theme.JournalTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.dark(Color.parseColor("#0D0F13"))
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        SyncWorker.schedule(this)
        setContent { JournalTheme { AppRoot() } }
    }
}
