package com.example.focusflow.ui
import androidx.compose.ui.res.stringResource
import com.example.focusflow.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.focusflow.data.Task
import com.example.focusflow.data.TaskLabel
import com.example.focusflow.data.labelList
import com.example.focusflow.data.subtaskList
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun fmt(ms: Long, pattern: String): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

@Composable
private fun dueLabel(ms: Long, pattern: String, overdue: Boolean): String =
    if (overdue) stringResource(R.string.overdue_prefix, fmt(ms, pattern)) else fmt(ms, pattern)

@Composable
private fun Pill(name: String, color: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

// The tick box normally; a selection circle while you are picking several tasks.
@Composable
private fun LeadControl(title: String, selecting: Boolean, selected: Boolean, done: Boolean, onToggle: () -> Unit) {
    if (selecting) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (selected) stringResource(R.string.cd_selected) else stringResource(R.string.cd_not_selected),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    } else {
        Checkbox(checked = done, onCheckedChange = { onToggle() }, modifier = Modifier.semantics { contentDescription = title })
    }
}

// One task, drawn as a list row, a grid tile or a detailed card.
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TaskItem(
    mode: ViewMode, task: Task, colorOf: Map<String, Color>,
    selected: Boolean, selecting: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit,
    onToggle: () -> Unit, onToggleSub: (Int) -> Unit, onArchive: () -> Unit, onDelete: () -> Unit
) {
    val overdue = !task.isDone && task.dueDate != null && task.dueDate < System.currentTimeMillis()
    val names = task.labelList().filter { it in colorOf }
    val steps = task.subtaskList()
    val tint = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val outer = if (mode == ViewMode.GRID) Modifier else Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
    val strike = if (task.isDone) TextDecoration.LineThrough else null

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth().then(outer).semantics { this.selected = selected }.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        when (mode) {
            // ---- List: one compact line per task ----
            ViewMode.LIST -> Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                LeadControl(task.title, selecting, selected, task.isDone, onToggle)
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textDecoration = strike)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        names.take(4).forEach { Box(Modifier.size(8.dp).clip(CircleShape).background(colorOf.getValue(it))) }
                        if (names.isNotEmpty()) {
                            Text(names.take(3).joinToString(", "), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        task.dueDate?.let { Text(dueLabel(it, "MMM d, h:mm a", overdue), style = MaterialTheme.typography.labelSmall, color = tint) }
                        if (steps.isNotEmpty()) {
                            Text(stringResource(R.string.steps_progress, steps.count { it.done }, steps.size), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!selecting) {
                    IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.cd_archive_task)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_task)) }
                }
            }

            // ---- Grid: a small tile ----
            ViewMode.GRID -> Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    LeadControl(task.title, selecting, selected, task.isDone, onToggle)
                    Text(task.title, Modifier.weight(1f).padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, textDecoration = strike)
                }
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        names.forEach { Pill(it, colorOf.getValue(it)) }
                    }
                }
                task.dueDate?.let {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(14.dp), tint = tint)
                        Spacer(Modifier.width(4.dp))
                        Text(dueLabel(it, "MMM d, h:mm a", overdue), style = MaterialTheme.typography.labelSmall, color = tint)
                    }
                }
                if (steps.isNotEmpty()) {
                    Text(stringResource(R.string.steps_progress, steps.count { it.done }, steps.size), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!selecting) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.cd_archive_task)) }
                        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_task)) }
                    }
                }
            }

            // ---- Detail: everything about the task ----
            ViewMode.DETAIL -> Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LeadControl(task.title, selecting, selected, task.isDone, onToggle)
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge, textDecoration = strike)
                    if (names.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            names.forEach { Pill(it, colorOf.getValue(it)) }
                        }
                    }
                    if (steps.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        steps.forEachIndexed { i, step ->
                            val stepState = if (step.done) stringResource(R.string.cd_task_done) else stringResource(R.string.cd_task_open)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .semantics(mergeDescendants = true) { role = Role.Checkbox; stateDescription = stepState }
                                    .combinedClickable(onClick = { if (!selecting) onToggleSub(i) else onClick() }, onLongClick = onLongClick)
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (step.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(step.title, style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = if (step.done) TextDecoration.LineThrough else null,
                                    color = if (step.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    task.dueDate?.let {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(14.dp), tint = tint)
                            Spacer(Modifier.width(4.dp))
                            Text(dueLabel(it, "MMM d, yyyy h:mm a", overdue), style = MaterialTheme.typography.labelSmall, color = tint)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.created_modified, fmt(task.createdAt, "MMM d"), fmt(task.updatedAt, "MMM d, h:mm a")),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!selecting) {
                    IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.cd_archive_task)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_task)) }
                }
            }
        }
    }
}

// The sort menu and the three view buttons.
@Composable
fun SortViewBar(sort: SortMode, view: ViewMode, onSort: (SortMode) -> Unit, onView: (ViewMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.minTouch()) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(sort.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                SortMode.entries.forEach { m ->
                    DropdownMenuItem(
                        text = { Text(stringResource(m.labelRes)) },
                        leadingIcon = { if (m == sort) Icon(Icons.Default.Done, contentDescription = null) else Spacer(Modifier.size(24.dp)) },
                        onClick = { open = false; onSort(m) }
                    )
                }
            }
        }
        val on = MaterialTheme.colorScheme.primary
        val off = MaterialTheme.colorScheme.onSurfaceVariant
        IconButton(onClick = { onView(ViewMode.LIST) }, modifier = Modifier.semantics { this.selected = view == ViewMode.LIST }) {
            Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = stringResource(R.string.cd_list_view), tint = if (view == ViewMode.LIST) on else off)
        }
        IconButton(onClick = { onView(ViewMode.GRID) }, modifier = Modifier.semantics { this.selected = view == ViewMode.GRID }) {
            Icon(Icons.Default.GridView, contentDescription = stringResource(R.string.cd_grid_view), tint = if (view == ViewMode.GRID) on else off)
        }
        IconButton(onClick = { onView(ViewMode.DETAIL) }, modifier = Modifier.semantics { this.selected = view == ViewMode.DETAIL }) {
            Icon(Icons.Default.ViewAgenda, contentDescription = stringResource(R.string.cd_detail_view), tint = if (view == ViewMode.DETAIL) on else off)
        }
    }
}

// Replaces the top bar while you are selecting several tasks.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    count: Int, labels: List<TaskLabel>,
    onClose: () -> Unit, onSelectAll: () -> Unit, onComplete: () -> Unit,
    onArchive: () -> Unit, onDelete: () -> Unit, onLabel: (String) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(stringResource(R.string.selected_count, count)) },
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_cancel_selection)) } },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.cd_select_all)) }
            IconButton(onClick = onComplete) { Icon(Icons.Default.Done, contentDescription = stringResource(R.string.cd_mark_done)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.AutoMirrored.Filled.Label, contentDescription = stringResource(R.string.cd_add_label)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    labels.forEach { l ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.add_label_named, l.name)) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(l.color))) },
                            onClick = { menu = false; onLabel(l.name) }
                        )
                    }
                }
            }
            IconButton(onClick = onArchive) { Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.cd_archive_selected)) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_selected)) }
        }
    )
}
