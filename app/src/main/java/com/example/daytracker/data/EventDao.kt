// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE deleted = 0")
    fun observeAll(): Flow<List<Event>>

    @Query("SELECT * FROM events WHERE deleted = 0")
    suspend fun getAll(): List<Event>

    /** Includes hidden "deleted" rows. Used by cloud sync only. */
    @Query("SELECT * FROM events")
    suspend fun getAllIncludingDeleted(): List<Event>

    @Query("SELECT * FROM events WHERE syncId = :syncId LIMIT 1")
    suspend fun getBySyncId(syncId: String): Event?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: Event)

    @Update
    suspend fun update(event: Event)

    @Delete
    suspend fun delete(event: Event)

    @Query("DELETE FROM events")
    suspend fun deleteAll()
}
