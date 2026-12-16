package com.example.focusflow.ui
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import com.example.focusflow.Lang
import com.example.focusflow.findActivity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role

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

private val fontSizes = listOf(R.string.fs_small to 0.85f, R.string.fs_normal to 1.0f, R.string.fs_large to 1.15f, R.string.fs_xl to 1.3f)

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
        Toast.makeText(context, context.getString(R.string.no_email_app), Toast.LENGTH_LONG).show()
    }
}

private fun shareApp(context: Context) {
    val text = context.getString(R.string.share_text) +
        if (SHARE_LINK.isNotBlank()) "\n$SHARE_LINK" else ""
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "FocusFlow")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_app)))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val nameNotif = stringResource(R.string.reminders_alerts)
    val nameFlash = stringResource(R.string.alarm_flash)
    val nameGuard = stringResource(R.string.guard_limit)
    val nameMute = stringResource(R.string.mute_sounds)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !AppSettings.setBackgroundPicture(context, uri)) {
            Toast.makeText(context, context.getString(R.string.picture_error), Toast.LENGTH_LONG).show()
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
    var flashOn by remember { mutableStateOf(TimerAlarm.flashEnabled(context)) }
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

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings)) }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---------------- Appearance ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())

                    Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to stringResource(R.string.theme_system), "light" to stringResource(R.string.theme_light), "dark" to stringResource(R.string.theme_dark)).forEach { (value, label) ->
                            FilterChip(
                                selected = AppSettings.themeMode == value,
                                onClick = { AppSettings.setThemeMode(context, value) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text(stringResource(R.string.font_size), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fontSizes.forEach { (label, scale) ->
                            FilterChip(
                                selected = AppSettings.fontScale == scale,
                                onClick = { AppSettings.setFontScale(context, scale) },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                    Text(stringResource(R.string.font_sample), style = MaterialTheme.typography.bodyMedium)

                    Text(stringResource(R.string.background), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // The first circle puts back the theme's own background.
                        val isDefault = AppSettings.bgColor == 0L && AppSettings.bgImage == null
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                                .then(if (isDefault) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                .semantics { selected = isDefault; role = Role.Button }
                                .clickable { AppSettings.setBackgroundColor(context, 0L) },
                            contentAlignment = Alignment.Center
                        ) { Text(stringResource(R.string.auto), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
                        backgroundChoices.forEachIndexed { idx, c ->
                            val colourName = stringResource(R.string.cd_bg_colour, idx + 1)
                            val chosen = AppSettings.bgColor == c && AppSettings.bgImage == null
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(Color(c))
                                    .semantics { contentDescription = colourName; selected = chosen; role = Role.Button }
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                    .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                    .clickable { AppSettings.setBackgroundColor(context, c) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(stringResource(R.string.choose_picture)) }
                        if (AppSettings.bgImage != null) {
                            OutlinedButton(onClick = { AppSettings.removePicture(context) }) { Text(stringResource(R.string.remove_picture)) }
                        }
                    }
                }
            }

            // ---------------- Language ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    val currentLang = Lang.saved(context)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = currentLang == "system",
                            onClick = { if (currentLang != "system") context.findActivity()?.let { Lang.set(it, "system") } },
                            label = { Text(stringResource(R.string.language_system)) }
                        )
                        Lang.options.forEach { option ->
                            FilterChip(
                                selected = currentLang == option.code,
                                onClick = { if (currentLang != option.code) context.findActivity()?.let { Lang.set(it, option.code) } },
                                label = { Text(option.nativeName) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.language_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------------- Notifications ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.notifications), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.reminders_alerts), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.reminders_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            modifier = Modifier.semantics { contentDescription = nameNotif },
                            checked = AppSettings.notifications,
                            onCheckedChange = { AppSettings.setNotifications(context, it) }
                        )
                    }
                    OutlinedButton(onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        context.startActivity(intent)
                    }) { Text(stringResource(R.string.open_notif_settings)) }
                }
            }

            // ---------------- Timer alarm ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.timer_alarm), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    Text(stringResource(R.string.alarm_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sound" to stringResource(R.string.alarm_sound), "vibrate" to stringResource(R.string.alarm_vibrate), "silent" to stringResource(R.string.alarm_silent)).forEach { (value, label) ->
                            FilterChip(
                                selected = alarmMode == value,
                                onClick = { alarmMode = value; TimerAlarm.setMode(context, value) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.alarm_flash), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.alarm_flash_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            modifier = Modifier.semantics { contentDescription = nameFlash },
                            checked = flashOn,
                            onCheckedChange = { flashOn = it; TimerAlarm.setFlash(context, it) }
                        )
                    }
                    OutlinedButton(onClick = { TimerAlarm.fire(context) }) { Text(stringResource(R.string.test_alarm)) }
                    OutlinedButton(onClick = { TimerAlarm.stop() }) { Text(stringResource(R.string.stop)) }
                }
            }

            // ---------------- Focus guard ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.focus_guard), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.guard_limit), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.guard_limit_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(modifier = Modifier.semantics { contentDescription = nameGuard }, checked = guardOn, onCheckedChange = { guardOn = it; FocusGuard.setEnabled(context, it) })
                    }

                    Text(stringResource(R.string.apps_to_limit), style = MaterialTheme.typography.labelLarge)
                    FocusGuard.presets.forEach { app ->
                        val ticked = app.packages.any { it in guardApps }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(modifier = Modifier.semantics { contentDescription = app.name }, checked = ticked, onCheckedChange = { on ->
                                guardApps = if (on) guardApps + app.packages else guardApps - app.packages.toSet()
                                FocusGuard.setBlockedApps(context, guardApps)
                            })
                            Text(app.name)
                        }
                    }

                    Text(stringResource(R.string.allowed_time), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to stringResource(R.string.allow_none), 60 to stringResource(R.string.minutes_short, 1), 180 to stringResource(R.string.minutes_short, 3), 300 to stringResource(R.string.minutes_short, 5)).forEach { (sec, label) ->
                            FilterChip(
                                selected = allowSec == sec,
                                onClick = { allowSec = sec; FocusGuard.setAllowSeconds(context, sec) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.mute_sounds), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.mute_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(modifier = Modifier.semantics { contentDescription = nameMute }, checked = guardMute, onCheckedChange = { guardMute = it; FocusGuard.setMute(context, it) })
                    }

                    Text(stringResource(R.string.permissions), style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (serviceOn) stringResource(R.string.acc_on) else stringResource(R.string.acc_off),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }) { Text(stringResource(R.string.open_acc)) }
                    Text(
                        if (dndOn) stringResource(R.string.dnd_on) else stringResource(R.string.dnd_off),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }) { Text(stringResource(R.string.open_dnd)) }
                    Text(
                        stringResource(R.string.guard_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------------- Share and feedback ----------------
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.share_feedback), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    OutlinedButton(onClick = { shareApp(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.share_app))
                    }
                    OutlinedButton(onClick = { sendEmail(context, context.getString(R.string.feedback_subject)) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.send_feedback))
                    }
                    OutlinedButton(onClick = { sendEmail(context, context.getString(R.string.problem_subject)) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.report_problem))
                    }
                }
            }

            // ---------------- About ----------------
            val version = remember(context) {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"
            }
            Text(
                stringResource(R.string.version_line, version),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
