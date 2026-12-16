package com.example.focusflow.ui
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(vm: TimerViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val sessions by vm.sessions.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }

    // Today's totals, from the saved focus sessions.
    val startOfDay = remember {
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val today = sessions.filter { it.startedAt >= startOfDay }
    val todayMinutes = today.sumOf { it.durationSeconds } / 60

    val phaseTotal = (if (state.phase == Phase.FOCUS) state.focusMinutes else state.breakMinutes) * 60
    val fraction = if (phaseTotal == 0) 0f
                   else (1f - state.remainingSeconds.toFloat() / phaseTotal).coerceIn(0f, 1f)
    val selectedTitle = tasks.firstOrNull { it.id == state.taskId }?.title ?: stringResource(R.string.no_task_selected)

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.focus_timer)) }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                if (state.phase == Phase.FOCUS) stringResource(R.string.focus_word) else stringResource(R.string.break_word),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },   // TalkBack announces the change
                style = MaterialTheme.typography.titleLarge
            )
            val timeSpoken = stringResource(R.string.cd_time_left, state.remainingSeconds / 60, state.remainingSeconds % 60)
            Text(
                "%02d:%02d".format(state.remainingSeconds / 60, state.remainingSeconds % 60),
                modifier = Modifier.semantics { contentDescription = timeSpoken },
                style = MaterialTheme.typography.displayLarge
            )

            // Simple progress bar: a grey track with a coloured bar on top.
            val progressDesc = stringResource(R.string.cd_progress)
            Box(
                Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .semantics { contentDescription = progressDesc; progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            // Choose which task this session is for.
            Box {
                OutlinedButton(onClick = { menuOpen = true }, enabled = !state.running) {
                    Text(selectedTitle)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.no_task)) },
                        onClick = { vm.selectTask(null); menuOpen = false }
                    )
                    tasks.forEach { task ->
                        DropdownMenuItem(
                            text = { Text(task.title) },
                            onClick = { vm.selectTask(task.id); menuOpen = false }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.start() }, enabled = !state.running) { Text(stringResource(R.string.start)) }
                OutlinedButton(onClick = { vm.reset() }) { Text(stringResource(R.string.reset)) }
            }

            DurationRow(stringResource(R.string.focus_word), state.focusMinutes, !state.running,
                onMinus = { vm.adjustFocus(-1) }, onPlus = { vm.adjustFocus(1) })
            DurationRow(stringResource(R.string.break_word), state.breakMinutes, !state.running,
                onMinus = { vm.adjustBreak(-1) }, onPlus = { vm.adjustBreak(1) })

            Text(
                stringResource(R.string.today_summary, today.size, todayMinutes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DurationRow(
    label: String, minutes: Int, enabled: Boolean, onMinus: () -> Unit, onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.duration_row, label, minutes), style = MaterialTheme.typography.bodyLarge)
        val lessDesc = stringResource(R.string.cd_decrease, label)
        val moreDesc = stringResource(R.string.cd_increase, label)
        OutlinedButton(onClick = onMinus, enabled = enabled, modifier = Modifier.minTouch().semantics { contentDescription = lessDesc }) { Text("\u2212") }
        OutlinedButton(onClick = onPlus, enabled = enabled, modifier = Modifier.minTouch().semantics { contentDescription = moreDesc }) { Text("+") }
    }
}
