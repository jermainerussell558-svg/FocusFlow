package com.example.focusflow.ui
import com.example.focusflow.AiConfig
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import com.example.focusflow.Lang
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private fun formatMinutes(m: Int): String =
    if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"

// Streak badges: earned once your longest streak reaches the number of days.
private data class Badge(val days: Int, @StringRes val nameRes: Int)
private val badges = listOf(Badge(3, R.string.badge_warmup), Badge(7, R.string.badge_roll), Badge(14, R.string.badge_locked), Badge(30, R.string.badge_unstop))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(vm: StatsViewModel = viewModel()) {
    val stats by vm.stats.collectAsState()
    var coachText by remember { mutableStateOf<String?>(null) }
    var coachBusy by remember { mutableStateOf(false) }
    var coachError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Only numbers are sent to the AI, never task titles.
    val summary = buildString {
        append("Focus minutes per day, oldest first: ")
        append(stats.days.joinToString(", ") { "${it.label} ${it.minutes}" })
        append(". Sessions: ${stats.sessionCount}. Tasks completed: ${stats.tasksCompleted}.")
        append(" Current streak: ${stats.streak} days. Longest streak: ${stats.longestStreak} days.")
    }

    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.statistics)) }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(stringResource(R.string.last_7_days), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(stringResource(R.string.focus_time), formatMinutes(stats.totalMinutes), Modifier.weight(1f))
                StatCard(stringResource(R.string.sessions), "${stats.sessionCount}", Modifier.weight(1f))
                StatCard(stringResource(R.string.tasks_done), "${stats.tasksCompleted}", Modifier.weight(1f))
            }

            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.focus_minutes_day), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    Spacer(Modifier.height(16.dp))
                    BarChart(stats.days)
                }
            }

            // Streak and badges
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocalFireDepartment, contentDescription = null,
                            modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                if (stats.streak > 0) stringResource(R.string.streak_days, stats.streak) else stringResource(R.string.no_streak),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                stringResource(R.string.longest_streak, stats.longestStreak),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        badges.forEach { BadgePill(stringResource(it.nameRes), it.days, stats.longestStreak >= it.days) }
                    }
                    val next = badges.firstOrNull { stats.longestStreak < it.days }
                    Text(
                        if (next == null) stringResource(R.string.all_badges)
                        else if (stats.streak == 0) stringResource(R.string.start_streak)
                        else stringResource(R.string.next_badge, next.days - stats.streak, stringResource(next.nameRes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Weekly coaching summary (AI)
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.coaching_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    coachText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    coachError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                coachBusy = true
                                coachError = null
                                try {
                                    coachText = withTimeout(AiConfig.COACH_TIMEOUT_MS) { AiAssist.coach(summary, Lang.aiInstruction(ctx)) }
                                } catch (e: Exception) {
                                    coachError = ctx.getString(R.string.coach_error, e.localizedMessage ?: "")
                                }
                                coachBusy = false
                            }
                        },
                        enabled = !coachBusy
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (coachBusy) stringResource(R.string.thinking) else if (coachText == null) stringResource(R.string.get_summary) else stringResource(R.string.refresh))
                    }
                    Text(
                        stringResource(R.string.coach_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun BadgePill(name: String, days: Int, earned: Boolean) {
    val bg = if (earned) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (earned) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val desc = stringResource(if (earned) R.string.cd_badge_earned else R.string.cd_badge_locked, name, days)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (earned) Icons.Default.EmojiEvents else Icons.Default.Lock,
            contentDescription = null, modifier = Modifier.size(16.dp), tint = fg
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.badge_days, name, days), style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

// A bar chart built from plain boxes: each bar's height is proportional to its minutes.
@Composable
private fun BarChart(days: List<DayStat>) {
    val maxMinutes = (days.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(1)
    val maxBarDp = 150f
    Row(Modifier.fillMaxWidth().height(210.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { day ->
            val barDp = (maxBarDp * day.minutes / maxMinutes).coerceAtLeast(3f)
            val color = if (day.isToday) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            val barDesc = stringResource(R.string.bar_desc, day.label, day.minutes)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = barDesc }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${day.minutes}", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.width(26.dp).height(barDp.dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(color)
                )
                Spacer(Modifier.height(4.dp))
                Text(day.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
