package com.example.focusflow.ui
import com.example.focusflow.Prefs
import androidx.annotation.StringRes
import com.example.focusflow.R

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.focusflow.data.AppDatabase
import com.example.focusflow.data.Task
import com.example.focusflow.data.TaskLabel
import com.example.focusflow.data.labelList
import com.example.focusflow.data.subtaskList
import com.example.focusflow.data.toJsonString
import com.example.focusflow.reminders.ReminderScheduler
import com.example.focusflow.sync.SyncManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// How long a task stays in the Recycle bin before it is removed for good.
private const val BIN_DAYS = 30L

enum class TaskFilter(@StringRes val labelRes: Int) { ALL(R.string.filter_all), ACTIVE(R.string.filter_active), DONE(R.string.done) }

enum class SortMode(@StringRes val labelRes: Int) {
    SMART(R.string.sort_smart),
    NAME_ASC(R.string.sort_name_asc), NAME_DESC(R.string.sort_name_desc),
    MODIFIED_NEW(R.string.sort_mod_new), MODIFIED_OLD(R.string.sort_mod_old),
    CREATED_NEW(R.string.sort_cre_new), CREATED_OLD(R.string.sort_cre_old)
}

enum class ViewMode { LIST, GRID, DETAIL }

private data class ListOptions(val status: TaskFilter, val label: String?, val query: String, val sort: SortMode)

class TaskViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val db = AppDatabase.get(app)
    private val dao = db.taskDao()
    private val labelDao = db.labelDao()

    init {
        // Tasks left in the Recycle bin for more than 30 days are removed for good.
        viewModelScope.launch {
            dao.purgeDeletedBefore(System.currentTimeMillis() - BIN_DAYS * 24 * 60 * 60 * 1000)
        }
    }

    private val _filter = MutableStateFlow(TaskFilter.ALL)
    val filter: StateFlow<TaskFilter> = _filter

    private val _labelFilter = MutableStateFlow<String?>(null)   // null = every label
    val labelFilter: StateFlow<String?> = _labelFilter

    private val _query = MutableStateFlow("")                  // search box text
    val query: StateFlow<String> = _query

    val labels: StateFlow<List<TaskLabel>> = labelDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Re-runs whenever tasks, labels or either filter change.
    // Order: unfinished first, then by the heaviest label's importance, then newest.
    private val prefs = appContext.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    // How the list is sorted and shown. Both choices are remembered.
    private val _sort = MutableStateFlow(
        runCatching { SortMode.valueOf(prefs.getString("sort_mode", null) ?: "SMART") }.getOrDefault(SortMode.SMART)
    )
    val sort: StateFlow<SortMode> = _sort

    private val _view = MutableStateFlow(
        runCatching { ViewMode.valueOf(prefs.getString("view_mode", null) ?: "DETAIL") }.getOrDefault(ViewMode.DETAIL)
    )
    val view: StateFlow<ViewMode> = _view

    private val options = combine(_filter, _labelFilter, _query, _sort) { status, label, query, sort ->
        ListOptions(status, label, query, sort)
    }

    val tasks: StateFlow<List<Task>> = combine(
        dao.observeAll(), labelDao.observeAll(), options
    ) { list, allLabels, o ->
        val weightOf = allLabels.associate { it.name to it.weight }
        val shown = list
            .filter { !it.archived }
            .filter {
                when (o.status) {
                    TaskFilter.ALL -> true
                    TaskFilter.ACTIVE -> !it.isDone
                    TaskFilter.DONE -> it.isDone
                }
            }
            .filter { o.label == null || o.label in it.labelList() }
            .filter { o.query.isBlank() || it.title.contains(o.query, ignoreCase = true) }
        when (o.sort) {
            SortMode.SMART -> shown.sortedWith(
                compareBy<Task> { it.isDone }
                    .thenByDescending { t -> t.labelList().maxOfOrNull { weightOf[it] ?: 1 } ?: 1 }
                    .thenByDescending { it.createdAt }
            )
            SortMode.NAME_ASC -> shown.sortedBy { it.title.lowercase() }
            SortMode.NAME_DESC -> shown.sortedByDescending { it.title.lowercase() }
            SortMode.MODIFIED_NEW -> shown.sortedByDescending { it.updatedAt }
            SortMode.MODIFIED_OLD -> shown.sortedBy { it.updatedAt }
            SortMode.CREATED_NEW -> shown.sortedByDescending { it.createdAt }
            SortMode.CREATED_OLD -> shown.sortedBy { it.createdAt }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSort(mode: SortMode) {
        _sort.value = mode
        prefs.edit().putString("sort_mode", mode.name).apply()
    }

    fun setView(mode: ViewMode) {
        _view.value = mode
        prefs.edit().putString("view_mode", mode.name).apply()
    }

    // Selecting several tasks at once (press and hold a task to start).
    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected

    fun toggleSelect(id: Long) {
        _selected.value = if (id in _selected.value) _selected.value - id else _selected.value + id
    }
    fun clearSelection() { _selected.value = emptySet() }
    fun selectAll() { _selected.value = tasks.value.map { it.id }.toSet() }

    private fun selectedTasks(): List<Task> = tasks.value.filter { it.id in _selected.value }

    fun completeSelected() = viewModelScope.launch {
        val now = System.currentTimeMillis()
        selectedTasks().filter { !it.isDone }.forEach {
            val done = it.copy(isDone = true, completedAt = now, updatedAt = now)
            dao.update(done)
            ReminderScheduler.schedule(appContext, done)
        }
        clearSelection()
        SyncManager.requestSync(appContext)
    }

    fun archiveSelected() = viewModelScope.launch {
        val now = System.currentTimeMillis()
        selectedTasks().forEach {
            dao.update(it.copy(archived = true, updatedAt = now))
            ReminderScheduler.cancel(appContext, it.id)
        }
        clearSelection()
        SyncManager.requestSync(appContext)
    }

    fun deleteSelected() = viewModelScope.launch {
        val now = System.currentTimeMillis()
        selectedTasks().forEach {
            dao.update(it.copy(deleted = true, updatedAt = now))
            ReminderScheduler.cancel(appContext, it.id)
        }
        clearSelection()
        SyncManager.requestSync(appContext)
    }

    fun labelSelected(name: String) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        selectedTasks().forEach {
            val current = it.labelList()
            if (name !in current) dao.update(it.copy(labels = (current + name).joinToString("|"), updatedAt = now))
        }
        clearSelection()
        SyncManager.requestSync(appContext)
    }

    // Archive: tasks you want out of the way but not deleted.
    val archived: StateFlow<List<Task>> = dao.observeAll()
        .map { list -> list.filter { it.archived }.sortedByDescending { it.updatedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Recycle bin: deleted tasks that can still be restored.
    val bin: StateFlow<List<Task>> = dao.observeDeleted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun archive(task: Task) = viewModelScope.launch {
        dao.update(task.copy(archived = true, updatedAt = System.currentTimeMillis()))
        ReminderScheduler.cancel(appContext, task.id)
        SyncManager.requestSync(appContext)
    }

    fun unarchive(task: Task) = viewModelScope.launch {
        val back = task.copy(archived = false, updatedAt = System.currentTimeMillis())
        dao.update(back)
        ReminderScheduler.schedule(appContext, back)
        SyncManager.requestSync(appContext)
    }

    // "Delete forever": the task is removed from this phone and from the cloud.
    fun deleteForever(task: Task) = viewModelScope.launch {
        dao.delete(task)
        ReminderScheduler.cancel(appContext, task.id)
        SyncManager.purge(appContext, task.cloudId)
    }

    fun emptyBin() = viewModelScope.launch {
        bin.value.forEach {
            dao.delete(it)
            ReminderScheduler.cancel(appContext, it.id)
            SyncManager.purge(appContext, it.cloudId)
        }
    }

    fun setFilter(f: TaskFilter) { _filter.value = f }
    fun setLabelFilter(name: String?) { _labelFilter.value = name }
    fun setQuery(text: String) { _query.value = text }

    fun save(task: Task) = viewModelScope.launch {
        val stamped = task.copy(updatedAt = System.currentTimeMillis())
        val id = if (stamped.id == 0L) {
            dao.insert(stamped)
        } else {
            dao.update(stamped)
            stamped.id
        }
        ReminderScheduler.schedule(appContext, stamped.copy(id = id))
        SyncManager.requestSync(appContext)
    }

    fun toggleDone(task: Task) = viewModelScope.launch {
        val nowDone = !task.isDone
        val updated = task.copy(
            isDone = nowDone,
            completedAt = if (nowDone) System.currentTimeMillis() else null,
            updatedAt = System.currentTimeMillis()
        )
        dao.update(updated)
        ReminderScheduler.schedule(appContext, updated)
        SyncManager.requestSync(appContext)
    }

    // "Soft delete": the task is hidden but kept, so the deletion can sync to the cloud.
    // Tick or untick one step of a task.
    fun toggleSubtask(task: Task, index: Int) = viewModelScope.launch {
        val steps = task.subtaskList().toMutableList()
        if (index !in steps.indices) return@launch
        steps[index] = steps[index].copy(done = !steps[index].done)
        dao.update(task.copy(subtasks = steps.toJsonString(), updatedAt = System.currentTimeMillis()))
        SyncManager.requestSync(appContext)
    }

    fun delete(task: Task) = viewModelScope.launch {
        dao.update(task.copy(deleted = true, updatedAt = System.currentTimeMillis()))
        ReminderScheduler.cancel(appContext, task.id)
        SyncManager.requestSync(appContext)
    }

    // Undo a delete: the task was only hidden, so bring it back.
    fun restore(task: Task) = viewModelScope.launch {
        val back = task.copy(deleted = false, updatedAt = System.currentTimeMillis())
        dao.update(back)
        ReminderScheduler.schedule(appContext, back)
        SyncManager.requestSync(appContext)
    }

    fun addLabel(name: String, color: Long, weight: Int) = viewModelScope.launch {
        labelDao.upsert(TaskLabel(name = name.trim(), color = color, weight = weight))
        SyncManager.requestSync(appContext)
    }

    fun deleteLabel(name: String) = viewModelScope.launch {
        labelDao.softDelete(name, System.currentTimeMillis())
        if (_labelFilter.value == name) _labelFilter.value = null
        SyncManager.requestSync(appContext)
    }
}
