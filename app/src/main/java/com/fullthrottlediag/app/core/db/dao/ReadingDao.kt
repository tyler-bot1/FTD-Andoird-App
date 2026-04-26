package com.fullthrottlediag.app.core.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingDao {
    @Query("SELECT * FROM readings WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun observeForSession(sessionId: Int): Flow<List<ReadingEntity>>

    @Query("SELECT * FROM readings WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    suspend fun getForSession(sessionId: Int): List<ReadingEntity>

    /** Same ordering as [getForSession]; for sync callers (e.g. cached session merge). */
    @Query("SELECT * FROM readings WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun getForSessionSync(sessionId: Int): List<ReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(readings: List<ReadingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reading: ReadingEntity)

    @Query("DELETE FROM readings WHERE sessionId = :sessionId")
    suspend fun deleteForSession(sessionId: Int)

    @Query("DELETE FROM readings")
    suspend fun deleteAll()

    @Query("DELETE FROM readings WHERE sessionId NOT IN (:sessionIds)")
    suspend fun deleteNotInSessions(sessionIds: List<Int>)
}
