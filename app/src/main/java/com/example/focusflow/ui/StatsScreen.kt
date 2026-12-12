package com.example.focusflow.ui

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
private data class Badge(val days: Int, val name: String)
private val badges = listOf(Badge(3, "Warm-up"), Badge(7, "On a roll"), Badge(14, "Locked in"), Badge(30, "Unstoppable"))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(vm: StatsViewModel = viewModel()) {
    val stats by vm.stats.collectAsState()
    var coachText by remember { mutableStateOf<String?>(null) }
    var coachBusy by remember { mutableStateOf(false) }
    var coachError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Only numbers are sent to the AI, never task titles.
    val summary = buildString {
        append("Focus minutes per day, oldest first: ")
        append(stats.days.joinToString(", ") { "${it.label} ${it.minutes}" })
        append(". Sessions: ${stats.sessionCount}. Tasks completed: ${stats.tasksCompleted}.")
        append(" Current streak: ${stats.streak} days. Longest streak: ${stats.longestStreak} days.")
    }

    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

    Scaffold(topBar = { TopAppBar(title = { Text("Statistics") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Last 7 days", style = MaterialTheme.typography.titleMedium)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Focus time", formatMinutes(stats.totalMinutes), Modifier.weight(1f))
                StatCard("Sessions", "${stats.sessionCount}", Modifier.weight(1f))
                StatCard("Tasks done", "${stats.tasksCompleted}", Modifier.weight(1f))
            }

            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp)) {
                    Text("Focus minutes per day", style = MaterialTheme.typography.titleSmall)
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
                                if (stats.streak > 0) "${stats.streak}-day streak" else "No streak yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Longest: ${stats.longestStreak} day(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        badges.forEach { BadgePill(it.name, it.days, stats.longestStreak >= it.days) }
                    }
                    val next = badges.firstOrNull { stats.longestStreak < it.days }
                    Text(
                        if (next == null) "Every badge earned. Keep it going."
                        else if (stats.streak == 0) "Finish a focus session today to start a streak."
                        else "${next.days - stats.streak} more day(s) in a row for \"${next.name}\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Weekly coaching summary (AI)
            Card(Modifier.fillMaxWidth(), colors = cardColors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Weekly coaching summary", style = MaterialTheme.typography.titleMedium)
                    coachText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    coachError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                coachBusy = true
                                coachError = null
                                try {
                                    coachText = withTimeout(25_000) { AiAssist.coach(summary) }
                                } catch (e: Exception) {
                                    coachError = "Could not get a summary: ${e.localizedMessage}"
                                }
                                coachBusy = false
                            }
                        },
                        enabled = !coachBusy
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (coachBusy) "Thinking..." else if (coachText == null) "Get my summary" else "Refresh")
                    }
                    Text(
                        "Only your focus numbers are sent, never task titles.",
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
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (earned) Icons.Default.EmojiEvents else Icons.Default.Lock,
            contentDescription = null, modifier = Modifier.size(16.dp), tint = fg
        )
        Spacer(Modifier.width(6.dp))
        Text("$name \u00B7 $days days", style = MaterialTheme.typography.labelLarge, color = fg)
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
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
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
