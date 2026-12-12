package com.example.focusflow.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {
    @Insert suspend fun insert(session: FocusSession)

    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<FocusSession>>

    // Used by cloud sync.
    @Query("SELECT * FROM focus_sessions")
    suspend fun getAllForSync(): List<FocusSession>

    // Used when a different Google account signs in on this phone.
    @Query("DELETE FROM focus_sessions")
    suspend fun clearAll()
}
