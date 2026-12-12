package com.example.focusflow.data

import androidx.room.Entity
import androidx.room.PrimaryKey

// A label like an email label: a name, a colour, and an importance used for sorting.
@Entity(tableName = "labels")
data class TaskLabel(
    @PrimaryKey val name: String,
    val color: Long,                 // ARGB, e.g. 0xFFD93025
    val weight: Int = 1,             // importance: 0 low, 1 normal, 2 high, 3 urgent
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false
)
