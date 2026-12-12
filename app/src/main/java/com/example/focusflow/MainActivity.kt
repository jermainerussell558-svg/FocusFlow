package com.example.focusflow

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.focusflow.sync.SyncManager
import com.example.focusflow.ui.AccountScreen
import com.example.focusflow.ui.FocusFlowAppTheme
import com.example.focusflow.ui.StatsScreen
import com.example.focusflow.ui.TaskListScreen
import com.example.focusflow.ui.TimerScreen

enum class Tab(val label: String) { TASKS("Tasks"), FOCUS("Focus"), STATS("Stats"), ACCOUNT("Account") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SyncManager.requestSync(applicationContext)   // pull and push when the app opens
        setContent {
            FocusFlowAppTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    NotificationPermissionRequest()
                    var tab by rememberSaveable { mutableStateOf(Tab.TASKS) }
                    Scaffold(
                        // Each screen already handles the top inset, so don't apply it twice.
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            NavigationBar {
                                Tab.entries.forEach { t ->
                                    NavigationBarItem(
                                        selected = tab == t,
                                        onClick = { tab = t },
                                        icon = {},
                                        label = { Text(t.label) }
                                    )
                                }
                            }
                        }
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            when (tab) {
                                Tab.TASKS -> TaskListScreen()
                                Tab.FOCUS -> TimerScreen()
                                Tab.STATS -> StatsScreen()
                                Tab.ACCOUNT -> AccountScreen()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
