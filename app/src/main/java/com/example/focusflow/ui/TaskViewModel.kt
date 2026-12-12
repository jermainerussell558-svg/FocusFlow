package com.example.focusflow.ui

import android.app.Application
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

enum class TaskFilter(val label: String) { ALL("All"), ACTIVE("Active"), DONE("Done") }

class TaskViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val db = AppDatabase.get(app)
    private val dao = db.taskDao()
    private val labelDao = db.labelDao()

    init {
        // Tasks left in the Recycle bin for more than 30 days are removed for good.
        viewModelScope.launch {
            dao.purgeDeletedBefore(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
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
    val tasks: StateFlow<List<Task>> = combine(
        dao.observeAll(), labelDao.observeAll(), _filter, _labelFilter, _query
    ) { list, allLabels, status, labelName, q ->
        val weightOf = allLabels.associate { it.name to it.weight }
        list
            .filter { !it.archived }
            .filter {
                when (status) {
                    TaskFilter.ALL -> true
                    TaskFilter.ACTIVE -> !it.isDone
                    TaskFilter.DONE -> it.isDone
                }
            }
            .filter { labelName == null || labelName in it.labelList() }
            .filter { q.isBlank() || it.title.contains(q, ignoreCase = true) }
            .sortedWith(
                compareBy<Task> { it.isDone }
                    .thenByDescending { t -> t.labelList().maxOfOrNull { weightOf[it] ?: 1 } ?: 1 }
                    .thenByDescending { it.createdAt }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
