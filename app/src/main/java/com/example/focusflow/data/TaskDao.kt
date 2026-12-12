package com.example.focusflow.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    // Deleted tasks stay in the table (for syncing) but are never shown.
    @Query("SELECT * FROM tasks WHERE deleted = 0")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id AND deleted = 0")
    suspend fun getById(id: Long): Task?

    // Used by cloud sync: includes deleted tasks.
    @Query("SELECT * FROM tasks")
    suspend fun getAllForSync(): List<Task>

    // Used when a different Google account signs in on this phone.
    @Query("DELETE FROM tasks")
    suspend fun clearAll()

    @Insert suspend fun insert(task: Task): Long
    @Update suspend fun update(task: Task)
    @Delete suspend fun delete(task: Task)
}
