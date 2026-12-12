package com.example.focusflow.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LabelDao {
    @Query("SELECT * FROM labels WHERE deleted = 0 ORDER BY weight DESC, name ASC")
    fun observeAll(): Flow<List<TaskLabel>>

    // Used by cloud sync: includes deleted labels.
    @Query("SELECT * FROM labels")
    suspend fun getAllForSync(): List<TaskLabel>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(label: TaskLabel)

    @Query("UPDATE labels SET deleted = 1, updatedAt = :now WHERE name = :name")
    suspend fun softDelete(name: String, now: Long)
}
