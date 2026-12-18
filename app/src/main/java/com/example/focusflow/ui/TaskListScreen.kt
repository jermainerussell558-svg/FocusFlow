package com.example.focusflow.ui
import com.example.focusflow.AiConfig
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.focusflow.data.Task
import com.example.focusflow.data.TaskLabel
import com.example.focusflow.data.labelList
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.OutlinedButton
import com.example.focusflow.data.Subtask
import com.example.focusflow.data.subtaskList
import com.example.focusflow.data.toJsonString
import kotlinx.coroutines.withTimeout
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

private val weightNames = listOf(R.string.weight_low, R.string.weight_normal, R.string.weight_high, R.string.weight_urgent)

// 8 colours to choose from when making a label.
private val labelPalette = listOf(
    0xFFD93025, 0xFFE8710A, 0xFFF9AB00, 0xFF188038,
    0xFF1A73E8, 0xFF9334E6, 0xFFD01884, 0xFF5F6368
)

// dueDate is an exact moment (date + time) in epoch milliseconds.
private fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault()))

// The date picker works in UTC midnight; these two helpers convert to and from our exact moment.
private fun combineDateAndTime(dateUtcMillis: Long, hour: Int, minute: Int): Long =
    Instant.ofEpochMilli(dateUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        .atTime(hour, minute)
        .atZone(ZoneId.systemDefault())
        .toInstant().toEpochMilli()

private fun toPickerDate(dueMillis: Long): Long =
    Instant.ofEpochMilli(dueMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun isOverdue(task: Task): Boolean =
    !task.isDone && task.dueDate != null && task.dueDate < System.currentTimeMillis()

// The Tasks tab can show the list, the Archive, the Recycle bin or the daily planner.
enum class TasksPage { LIST, ARCHIVE, BIN, PLANNER }

@Composable
fun TaskListScreen(vm: TaskViewModel = viewModel()) {
    var page by rememberSaveable { mutableStateOf(TasksPage.LIST) }
    BackHandler(enabled = page != TasksPage.LIST) { page = TasksPage.LIST }
    when (page) {
        TasksPage.LIST -> TaskListContent(vm) { page = it }
        TasksPage.ARCHIVE -> ArchiveScreen(onBack = { page = TasksPage.LIST }, vm = vm)
        TasksPage.BIN -> RecycleBinScreen(onBack = { page = TasksPage.LIST }, vm = vm)
        TasksPage.PLANNER -> PlannerScreen(onBack = { page = TasksPage.LIST })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskListContent(vm: TaskViewModel, onOpen: (TasksPage) -> Unit) {
    val ctx = LocalContext.current
    val tasks by vm.tasks.collectAsState()
    val labels by vm.labels.collectAsState()
    val filter by vm.filter.collectAsState()
    val labelFilter by vm.labelFilter.collectAsState()
    var editing by remember { mutableStateOf<Task?>(null) }   // null = adding a new task
    var showDialog by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var showLabels by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val colorOf = labels.associate { it.name to Color(it.color) }
    val query by vm.query.collectAsState()
    val sort by vm.sort.collectAsState()
    val view by vm.view.collectAsState()
    val selectedIds by vm.selected.collectAsState()
    BackHandler(enabled = selectedIds.isNotEmpty()) { vm.clearSelection() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selectedIds.isNotEmpty()) {
                SelectionBar(
                    count = selectedIds.size, labels = labels,
                    onClose = { vm.clearSelection() }, onSelectAll = { vm.selectAll() },
                    onComplete = { vm.completeSelected() }, onArchive = { vm.archiveSelected() },
                    onDelete = { vm.deleteSelected() }, onLabel = { vm.labelSelected(it) }
                )
            } else TopAppBar(
                title = { Text("FocusFlow") },
                actions = {
                    IconButton(onClick = { showAi = true }) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = stringResource(R.string.cd_ai_quick_add))
                    }
                    IconButton(onClick = { showLabels = true }) {
                        Icon(Icons.AutoMirrored.Filled.Label, contentDescription = stringResource(R.string.cd_manage_labels))
                    }
                    IconButton(onClick = { onOpen(TasksPage.PLANNER) }) {
                        Icon(Icons.Default.DateRange, contentDescription = stringResource(R.string.plan_my_day))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_archive)) },
                                leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                onClick = { menuOpen = false; onOpen(TasksPage.ARCHIVE) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.recycle_bin)) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                onClick = { menuOpen = false; onOpen(TasksPage.BIN) }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_task))
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Search box
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                placeholder = { Text(stringResource(R.string.search_tasks)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
            SortViewBar(sort = sort, view = view, onSort = { vm.setSort(it) }, onView = { vm.setView(it) })
            // Status chips: All / Active / Done
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(TaskFilter.entries.toList()) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { vm.setFilter(f) },
                        label = { Text(stringResource(f.labelRes)) }
                    )
                }
            }
            // Label chips: tap one to show only that label
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(labels, key = { it.name }) { l ->
                    FilterChip(
                        selected = labelFilter == l.name,
                        onClick = { vm.setLabelFilter(if (labelFilter == l.name) null else l.name) },
                        label = { Text(l.name) },
                        leadingIcon = {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(l.color)))
                        }
                    )
                }
            }

            if (tasks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.empty_tasks))
                }
            } else {
                val item: @Composable (Task) -> Unit = { task ->
                    TaskItem(
                        mode = view, task = task, colorOf = colorOf,
                        selected = task.id in selectedIds, selecting = selectedIds.isNotEmpty(),
                        onClick = {
                            if (selectedIds.isNotEmpty()) vm.toggleSelect(task.id)
                            else { editing = task; showDialog = true }
                        },
                        onLongClick = { vm.toggleSelect(task.id) },
                        onToggle = { vm.toggleDone(task) },
                        onToggleSub = { vm.toggleSubtask(task, it) },
                        onArchive = {
                            vm.archive(task)
                            scope.launch {
                                val result = snackbar.showSnackbar(ctx.getString(R.string.snack_archived), actionLabel = ctx.getString(R.string.undo))
                                if (result == SnackbarResult.ActionPerformed) vm.unarchive(task)
                            }
                        },
                        onDelete = {
                            vm.delete(task)
                            scope.launch {
                                val result = snackbar.showSnackbar(ctx.getString(R.string.snack_deleted), actionLabel = ctx.getString(R.string.undo))
                                if (result == SnackbarResult.ActionPerformed) vm.restore(task)
                            }
                        }
                    )
                }
                if (view == ViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) { items(tasks, key = { it.id }) { task -> item(task) } }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) { items(tasks, key = { it.id }) { task -> item(task) } }
                }
            }
        }
    }

    if (showAi) {
        AiQuickAddDialog(
            labelNames = labels.map { it.name },
            onDismiss = { showAi = false },
            onConfirm = { parsed ->
                parsed.forEach {
                    vm.save(Task(title = it.title, labels = it.labels.joinToString("|"), dueDate = it.dueMillis))
                }
                showAi = false
            }
        )
    }

    if (showLabels) {
        LabelManagerDialog(
            labels = labels,
            onDismiss = { showLabels = false },
            onAdd = { name, color, weight -> vm.addLabel(name, color, weight) },
            onDelete = { vm.deleteLabel(it) }
        )
    }

    if (showDialog) {
        TaskDialog(
            initial = editing,
            labels = labels,
            onDismiss = { showDialog = false },
            onSave = { title, chosen, due, steps ->
                val joined = chosen.joinToString("|")
                val stepsJson = steps.toJsonString()
                val base = editing
                vm.save(
                    base?.copy(title = title, labels = joined, dueDate = due, subtasks = stepsJson)
                        ?: Task(title = title, labels = joined, dueDate = due, subtasks = stepsJson)
                )
                showDialog = false
            }
        )
    }
}

// A small coloured pill showing a label, like an email label.
@Composable
private fun LabelPill(name: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskCard(
    task: Task, colorOf: Map<String, Color>,
    onToggle: () -> Unit, onToggleSub: (Int) -> Unit, onEdit: () -> Unit,
    onArchive: () -> Unit, onDelete: () -> Unit
) {
    val overdue = isOverdue(task)
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable { onEdit() }
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = task.isDone, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else null
                )
                val names = task.labelList().filter { it in colorOf }
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) { names.forEach { LabelPill(it, colorOf.getValue(it)) } }
                }
                val steps = task.subtaskList()
                if (steps.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    steps.forEachIndexed { i, step ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggleSub(i) }.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (step.done) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                step.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (step.done) TextDecoration.LineThrough else null,
                                color = if (step.done) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                task.dueDate?.let { due ->
                    Spacer(Modifier.height(6.dp))
                    val tint = if (overdue) MaterialTheme.colorScheme.error
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(14.dp), tint = tint)
                        Spacer(Modifier.width(4.dp))
                        Text(formatDateTime(due), style = MaterialTheme.typography.labelSmall, color = tint)
                    }
                }
            }
            IconButton(onClick = onArchive) {
                Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.cd_archive_task))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_task))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskDialog(
    initial: Task?, labels: List<TaskLabel>,
    onDismiss: () -> Unit, onSave: (String, List<String>, Long?, List<Subtask>) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var chosen by remember { mutableStateOf(initial?.labelList()?.toSet() ?: emptySet()) }
    var due by remember { mutableStateOf(initial?.dueDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<Long?>(null) }   // UTC midnight from the date picker
    var steps by remember { mutableStateOf(initial?.subtaskList() ?: emptyList()) }
    var newStep by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    val aiScope = rememberCoroutineScope()
    val ctx = LocalContext.current

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.new_task) else stringResource(R.string.edit_task)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.title)) },
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.labels), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    labels.forEach { l ->
                        FilterChip(
                            selected = l.name in chosen,
                            onClick = { chosen = if (l.name in chosen) chosen - l.name else chosen + l.name },
                            label = { Text(l.name) },
                            leadingIcon = {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(l.color)))
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(due?.let { formatDateTime(it) } ?: stringResource(R.string.set_due))
                    }
                    if (due != null) {
                        TextButton(onClick = { due = null }) { Text(stringResource(R.string.clear)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.steps), style = MaterialTheme.typography.labelLarge)
                steps.forEachIndexed { i, step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(step.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { steps = steps.filterIndexed { k, _ -> k != i } }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_remove_step))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newStep,
                        onValueChange = { newStep = it },
                        placeholder = { Text(stringResource(R.string.add_step)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { steps = steps + Subtask(newStep.trim()); newStep = "" },
                        enabled = newStep.isNotBlank()
                    ) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_step)) }
                }
                OutlinedButton(
                    onClick = {
                        aiScope.launch {
                            aiBusy = true
                            aiError = null
                            try {
                                val made = withTimeout(AiConfig.TASK_TIMEOUT_MS) { AiAssist.breakdown(title.trim()) }
                                steps = steps + made.map { Subtask(it) }
                            } catch (e: Exception) {
                                aiError = ctx.getString(R.string.ai_break_error, e.localizedMessage ?: "")
                            }
                            aiBusy = false
                        }
                    },
                    enabled = title.isNotBlank() && !aiBusy
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (aiBusy) stringResource(R.string.thinking) else stringResource(R.string.ai_breakdown))
                }
                aiError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title.trim(), chosen.toList(), due, steps) },
                enabled = title.isNotBlank()
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )

    // Step 1: pick the date.
    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = due?.let { toPickerDate(it) })
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickedDate = dateState.selectedDateMillis
                    showDatePicker = false
                    if (pickedDate != null) showTimePicker = true   // then ask for the time
                }) { Text(stringResource(R.string.next)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.cancel)) } }
        ) { DatePicker(state = dateState) }
    }

    // Step 2: pick the time.
    if (showTimePicker) {
        val existing = due?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
        val timeState = rememberTimePickerState(
            initialHour = existing?.hour ?: 9,
            initialMinute = existing?.minute ?: 0,
            is24Hour = false
        )
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.select_time)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    pickedDate?.let { due = combineDateAndTime(it, timeState.hour, timeState.minute) }
                    showTimePicker = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

// Create and delete labels. The importance decides how high a labelled task sorts.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelManagerDialog(
    labels: List<TaskLabel>,
    onDismiss: () -> Unit,
    onAdd: (String, Long, Int) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(labelPalette[4]) }
    var weight by remember { mutableStateOf(1) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.labels)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                labels.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(l.color)))
                        Spacer(Modifier.width(10.dp))
                        Text("${l.name} (${stringResource(weightNames[l.weight.coerceIn(0, 3)])})", Modifier.weight(1f))
                        IconButton(onClick = { onDelete(l.name) }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_label, l.name))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.new_label), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    labelPalette.forEach { c ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                                .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { color = c }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.importance), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    weightNames.forEachIndexed { w, label ->
                        FilterChip(selected = weight == w, onClick = { weight = w }, label = { Text(stringResource(label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onAdd(name.trim(), color, weight); name = "" },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(R.string.add_label)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } }
    )
}
