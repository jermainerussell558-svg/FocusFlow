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

    // The Recycle bin: tasks that were deleted but can still be restored.
    @Query("SELECT * FROM tasks WHERE deleted = 1 ORDER BY updatedAt DESC")
    fun observeDeleted(): Flow<List<Task>>

    // Tasks the AI daily planner may use.
    @Query("SELECT * FROM tasks WHERE deleted = 0 AND archived = 0 AND isDone = 0")
    suspend fun getOpenTasks(): List<Task>

    // Items left in the Recycle bin for 30 days are removed for good.
    @Query("DELETE FROM tasks WHERE deleted = 1 AND updatedAt < :cutoff")
    suspend fun purgeDeletedBefore(cutoff: Long)

    @Insert suspend fun insert(task: Task): Long
    @Update suspend fun update(task: Task)
    @Delete suspend fun delete(task: Task)
}
