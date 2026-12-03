package com.journal.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.journal.app.data.work.SyncWorker
import com.journal.app.notify.Notifier
import com.journal.app.ui.screens.AppRoot
import com.journal.app.ui.theme.JournalTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Notifications (trade events, sessions) and location (session times for the exact place) — asked at launch */
    private val askPerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Notifier.scheduleAll(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bar = SystemBarStyle.dark(Color.parseColor("#0D0F13"))
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        SyncWorker.schedule(this)
        Notifier.scheduleAll(this)
        val need = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty() && savedInstanceState == null) askPerms.launch(need.toTypedArray())
        setContent { JournalTheme { AppRoot() } }
    }
}
