package com.example.focusflow.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val priority: Int = 1,           // old system, no longer used by the screens (kept so no data is lost)
    val isDone: Boolean = false,
    val dueDate: Long? = null,       // exact moment (date + time), epoch millis
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    // ---- new: labels and cloud-sync fields ----
    val labels: String = "",         // label names joined with "|", e.g. "Urgent|Study"
    val cloudId: String = UUID.randomUUID().toString(),   // the same task has the same id on every device
    val updatedAt: Long = System.currentTimeMillis(),     // last-edit-wins when syncing
    val deleted: Boolean = false,    // "soft delete": hidden, but still known so deletions can sync
    val subtasks: String = "",       // the steps of this task, stored as JSON text
    val archived: Boolean = false    // hidden from the main list but kept in the Archive
)

// One step of a task.
data class Subtask(val title: String, val done: Boolean = false)

// Reads the steps back out of the JSON text. Blank or damaged text simply gives no steps.
fun Task.subtaskList(): List<Subtask> = runCatching {
    val array = JSONArray(subtasks)
    (0 until array.length()).map {
        val o = array.getJSONObject(it)
        Subtask(o.getString("t"), o.optBoolean("d", false))
    }
}.getOrDefault(emptyList())

// Writes a list of steps as JSON text, ready to store in the task.
fun List<Subtask>.toJsonString(): String {
    val array = JSONArray()
    forEach { array.put(JSONObject().put("t", it.title).put("d", it.done)) }
    return array.toString()
}

// The label names of a task as a list.
fun Task.labelList(): List<String> = if (labels.isBlank()) emptyList() else labels.split("|")
