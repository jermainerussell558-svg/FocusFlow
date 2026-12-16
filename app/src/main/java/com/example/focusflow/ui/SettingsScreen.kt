package com.example.focusflow.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.focusflow.guard.FocusGuard
import com.example.focusflow.guard.TimerAlarm
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// Edit these two lines before you hand the app in.
const val FEEDBACK_EMAIL = "your.email@example.com"
const val SHARE_LINK = ""        // for example a download link; leave empty to share only the text

private val backgroundChoices = listOf(
    0xFFF6F4EEL, 0xFFE3F2EEL, 0xFFE6EFFAL, 0xFFEEE9F7L, 0xFFF8E8ECL,
    0xFF1E2A35L, 0xFF0F1720L, 0xFF12241FL
)

private val fontSizes = listOf("Small" to 0.85f, "Normal" to 1.0f, "Large" to 1.15f, "Extra large" to 1.3f)

private fun sendEmail(context: Context, subject: String) {
    val info = "\n\n---\nApp: FocusFlow\nAndroid: ${Build.VERSION.RELEASE}\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}"
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, info)
    }
    try {
        context.startActivity(Intent.createChooser(intent, subject))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No email app found on this phone.", Toast.LENGTH_LONG).show()
    }
}

private fun shareApp(context: Context) {
    val text = "Try FocusFlow: a task manager and focus timer for Android with AI quick add and cloud sync." +
        if (SHARE_LINK.isNotBlank()) "\n$SHARE_LINK" else ""
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "FocusFlow")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share FocusFlow"))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !AppSettings.setBackgroundPicture(context, uri)) {
            Toast.makeText(context, "Could not use that picture.", Toast.LENGTH_LONG).show()
        }
    }

    // Re-check the permissions each time the user comes back from the phone's own settings.
    var serviceOn by remember { mutableStateOf(FocusGuard.serviceEnabled(context)) }
    var dndOn by remember { mutableStateOf(FocusGuard.hasDndAccess(context)) }
    var guardOn by remember { mutableStateOf(FocusGuard.enabled(context)) }
    var guardMute by remember { mutableStateOf(FocusGuard.mute(context)) }
    var guardApps by remember { mutableStateOf(FocusGuard.blockedApps(context)) }
    var allowSec by remember { mutableStateOf(FocusGuard.allowSeconds(context)) }
    var alarmMode by remember { mutableStateOf(TimerAlarm.mode(context)) }
    DisposableEffect(context) {
        val lifecycle = (context as? ComponentActivity)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceOn = FocusGuard.serviceEnabled(context)
                dndOn = FocusGuard.hasDndAccess(context)
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---------------- Appearance ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)

                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                            FilterChip(
                                selected = AppSettings.themeMode == value,
                                onClick = { AppSettings.setThemeMode(context, value) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Font size", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fontSizes.forEach { (label, scale) ->
                            FilterChip(
                                selected = AppSettings.fontScale == scale,
                                onClick = { AppSettings.setFontScale(context, scale) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("The quick brown fox jumps over the lazy dog.", style = MaterialTheme.typography.bodyMedium)

                    Text("Background", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // The first circle puts back the theme's own background.
                        val isDefault = AppSettings.bgColor == 0L && AppSettings.bgImage == null
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                .then(if (isDefault) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                .clickable { AppSettings.setBackgroundColor(context, 0L) },
                            contentAlignment = Alignment.Center
                        ) { Text("Auto", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
                        backgroundChoices.forEach { c ->
                            val chosen = AppSettings.bgColor == c && AppSettings.bgImage == null
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                    .clickable { AppSettings.setBackgroundColor(context, c) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Choose a picture") }
                        if (AppSettings.bgImage != null) {
                            OutlinedButton(onClick = { AppSettings.removePicture(context) }) { Text("Remove picture") }
                        }
                    }
                }
            }

            // ---------------- Notifications ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reminders and timer alerts", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Turn off to stop task reminders and focus-session alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = AppSettings.notifications,
                            onCheckedChange = { AppSettings.setNotifications(context, it) }
                        )
                    }
                    OutlinedButton(onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        context.startActivity(intent)
                    }) { Text("Open phone notification settings") }
                }
            }

            // ---------------- Timer alarm ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Timer alarm", style = MaterialTheme.typography.titleMedium)
                    Text("What happens when a focus session or break ends.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sound" to "Sound", "vibrate" to "Vibrate", "silent" to "Silent").forEach { (value, label) ->
                            FilterChip(
                                selected = alarmMode == value,
                                onClick = { alarmMode = value; TimerAlarm.setMode(context, value) },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedButton(onClick = { TimerAlarm.fire(context) }) { Text("Test the alarm") }
                    OutlinedButton(onClick = { TimerAlarm.stop() }) { Text("Stop") }
                }
            }

            // ---------------- Focus guard ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Focus guard", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Limit distracting apps during focus", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "While a focus timer runs, the apps you tick below send you back to the home screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = guardOn, onCheckedChange = { guardOn = it; FocusGuard.setEnabled(context, it) })
                    }

                    Text("Apps to limit", style = MaterialTheme.typography.labelLarge)
                    FocusGuard.presets.forEach { app ->
                        val ticked = app.packages.any { it in guardApps }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = ticked, onCheckedChange = { on ->
                                guardApps = if (on) guardApps + app.packages else guardApps - app.packages.toSet()
                                FocusGuard.setBlockedApps(context, guardApps)
                            })
                            Text(app.name)
                        }
                    }

                    Text("Allowed time per focus session", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "None", 60 to "1 min", 180 to "3 min", 300 to "5 min").forEach { (sec, label) ->
                            FilterChip(
                                selected = allowSec == sec,
                                onClick = { allowSec = sec; FocusGuard.setAllowSeconds(context, sec) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Mute phone sounds", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Uses Do Not Disturb (alarms only) during focus. This silences every app, not just the ones above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = guardMute, onCheckedChange = { guardMute = it; FocusGuard.setMute(context, it) })
                    }

                    Text("Permissions", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (serviceOn) "Accessibility service: ON" else "Accessibility service: OFF (needed to limit apps)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }) { Text("Open accessibility settings") }
                    Text(
                        if (dndOn) "Do Not Disturb access: ON" else "Do Not Disturb access: OFF (only needed to mute sounds)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }) { Text("Open Do Not Disturb access") }
                    Text(
                        "FocusFlow only sees the name of the app that opens. It never reads your screen, messages or passwords.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------------- Share and feedback ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Share and feedback", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { shareApp(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Share FocusFlow")
                    }
                    OutlinedButton(onClick = { sendEmail(context, "FocusFlow feedback") }, modifier = Modifier.fillMaxWidth()) {
                        Text("Send feedback")
                    }
                    OutlinedButton(onClick = { sendEmail(context, "FocusFlow problem report") }, modifier = Modifier.fillMaxWidth()) {
                        Text("Report a problem")
                    }
                }
            }

            // ---------------- About ----------------
            val version = remember(context) {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"
            }
            Text(
                "FocusFlow \u00B7 version $version",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
