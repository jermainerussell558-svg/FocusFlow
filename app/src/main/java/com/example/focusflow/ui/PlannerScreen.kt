package com.example.focusflow.ui
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun clock(minutes: Int): String =
    LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

private fun clockMs(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(onBack: () -> Unit, vm: PlannerViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var startMin by rememberSaveable { mutableStateOf(9 * 60) }
    var endMin by rememberSaveable { mutableStateOf(17 * 60) }
    var picking by remember { mutableStateOf<String?>(null) }          // "start" or "end"
    var dayText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }   // the day being planned
    var pickingDay by remember { mutableStateOf(false) }
    val day = LocalDate.parse(dayText)
    val today = LocalDate.now()
    val dayLabel = when (day) {
        today -> stringResource(R.string.today)
        today.plusDays(1) -> stringResource(R.string.tomorrow)
        else -> day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    }
    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.plan_my_day)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back)) }
            }
        )
    }) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth(), colors = cardColors) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.day_to_plan), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = day == today, onClick = { dayText = today.toString(); vm.clear() }, label = { Text(stringResource(R.string.today)) })
                            FilterChip(selected = day == today.plusDays(1), onClick = { dayText = today.plusDays(1).toString(); vm.clear() }, label = { Text(stringResource(R.string.tomorrow)) })
                            FilterChip(
                                selected = day != today && day != today.plusDays(1),
                                onClick = { pickingDay = true },
                                label = { Text(if (day != today && day != today.plusDays(1)) dayLabel else stringResource(R.string.pick_a_date)) }
                            )
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), colors = cardColors) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.working_window), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { picking = "start" }) { Text(stringResource(R.string.start_clock, clock(startMin))) }
                            OutlinedButton(onClick = { picking = "end" }) { Text(stringResource(R.string.end_clock, clock(endMin))) }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), colors = cardColors) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.planned_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                        }
                        Text(
                            if (state.blocks.isNotEmpty()) stringResource(R.string.planned_count, state.dueCount)
                            else stringResource(R.string.planned_help),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item {
                Button(onClick = { vm.generate(day, startMin, endMin) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.busy) stringResource(R.string.planning) else stringResource(R.string.plan_day, dayLabel))
                }
            }
            if (state.busy) item { CircularProgressIndicator() }
            state.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            state.message?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium) } }

            itemsIndexed(state.blocks) { i, block ->
                val isFocus = block.type == "focus"
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isFocus) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isFocus) Checkbox(checked = block.picked, onCheckedChange = { vm.toggle(i) }, modifier = Modifier.semantics { contentDescription = block.title ?: "" })
                        else Spacer(Modifier.width(48.dp))
                        Column {
                            Text(
                                "${clockMs(block.start)} \u2013 ${clockMs(block.end)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (isFocus) (block.title ?: stringResource(R.string.focus_word)) else stringResource(R.string.break_word),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            block.reason?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            state.note?.let { note ->
                item {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }

    if (pickingDay) {
        val utcToday = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= utcToday   // no days in the past
            }
        )
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        dayText = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        vm.clear()
                    }
                    pickingDay = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text(stringResource(R.string.cancel)) } }
        ) { DatePicker(state = dateState) }
    }

    picking?.let { which ->
        val initial = if (which == "start") startMin else endMin
        val timeState = rememberTimePickerState(initialHour = initial / 60, initialMinute = initial % 60, is24Hour = false)
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { picking = null },
            title = { Text(if (which == "start") stringResource(R.string.start_of_day) else stringResource(R.string.end_of_day)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val minutes = timeState.hour * 60 + timeState.minute
                    if (which == "start") startMin = minutes else endMin = minutes
                    picking = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
