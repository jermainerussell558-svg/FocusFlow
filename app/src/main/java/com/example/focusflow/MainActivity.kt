package com.example.focusflow
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.focusflow.guard.TimerAlarm
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import com.example.focusflow.sync.SyncManager
import com.example.focusflow.ui.AccountScreen
import com.example.focusflow.ui.AppSettings
import com.example.focusflow.ui.FocusFlowAppTheme
import com.example.focusflow.ui.SettingsScreen
import com.example.focusflow.ui.StatsScreen
import com.example.focusflow.ui.TaskListScreen
import com.example.focusflow.ui.TimerScreen

enum class Tab(@StringRes val labelRes: Int) {
    TASKS(R.string.tab_tasks), FOCUS(R.string.tab_focus), STATS(R.string.tab_stats),
    ACCOUNT(R.string.tab_account), SETTINGS(R.string.tab_settings)
}

private fun iconFor(tab: Tab): ImageVector = when (tab) {
    Tab.TASKS -> Icons.Default.Checklist
    Tab.FOCUS -> Icons.Default.Timer
    Tab.STATS -> Icons.Default.BarChart
    Tab.ACCOUNT -> Icons.Default.Person
    Tab.SETTINGS -> Icons.Default.Settings
}

class MainActivity : ComponentActivity() {
    // Applies the language chosen in Settings (and its left-to-right or right-to-left direction).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.load(applicationContext)
        SyncManager.requestSync(applicationContext)   // pull and push when the app opens

        setContent {
            val dark = when (AppSettings.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            // The font size setting multiplies the phone's own font size.
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, base.fontScale * AppSettings.fontScale)
            ) {
                FocusFlowAppTheme(
                    darkTheme = dark,
                    background = AppSettings.bgColor.takeIf { it != 0L }?.let { Color(it) },
                    transparentBackground = AppSettings.bgImage != null
                ) {
                    Box(Modifier.fillMaxSize()) {
                        BackgroundImage()
                        Surface(color = MaterialTheme.colorScheme.background) {
                            NotificationPermissionRequest()
                            var tab by rememberSaveable { mutableStateOf(Tab.TASKS) }
                            Scaffold(
                                // Each screen already handles the top inset, so don't apply it twice.
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                bottomBar = {
                                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                        Tab.entries.forEach { t ->
                                            NavigationBarItem(
                                                selected = tab == t,
                                                onClick = { tab = t },
                                                icon = { Icon(iconFor(t), contentDescription = null) },        // the label below is already read out
                                                label = { Text(stringResource(t.labelRes)) }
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
                                        Tab.SETTINGS -> SettingsScreen()
                                    }
                                }
                            }
                        }
                        AlarmFlashOverlay()
                    }
                }
            }
        }
    }
}

// While the timer alarm rings: a slow, soft colour pulse over the whole screen (about once a second,
// well inside the safe limit for flashing), plus a Stop button that works from any tab.
@Composable
private fun AlarmFlashOverlay() {
    val ringing by TimerAlarm.ringing.collectAsState()
    val on by TimerAlarm.flashOn.collectAsState()
    val alpha by animateFloatAsState(if (ringing && on) 0.30f else 0f, tween(350), label = "alarmFlash")
    if (alpha > 0f) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = alpha)))
    }
    if (ringing) {
        val label = stringResource(R.string.cd_flash_alarm)
        Box(
            Modifier.fillMaxSize().padding(bottom = 120.dp).semantics { liveRegion = LiveRegionMode.Assertive; contentDescription = label },
            contentAlignment = Alignment.BottomCenter
        ) {
            Button(
                onClick = { TimerAlarm.stop() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text(stringResource(R.string.stop_alarm)) }
        }
    }
}

// A chosen background picture, with a soft veil so the text stays easy to read.
@Composable
private fun BackgroundImage() {
    val path = AppSettings.bgImage ?: return
    val bitmap: ImageBitmap = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() } ?: return
    Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)))
}

// Android 13+ asks the user for permission before an app can show notifications.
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
