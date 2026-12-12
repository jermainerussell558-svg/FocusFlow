package com.example.focusflow.data

import androidx.room.Entity
import androidx.room.PrimaryKey

// One completed (or manually stopped) focus session. The statistics screen will read these.
@Entity(tableName = "focus_sessions")
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long?,            // null if no task was selected
    val startedAt: Long,          // epoch millis
    val durationSeconds: Int
)
