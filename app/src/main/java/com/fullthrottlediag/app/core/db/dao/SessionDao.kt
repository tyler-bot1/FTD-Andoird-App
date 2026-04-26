package com.fullthrottlediag.app.core.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fullthrottlediag.app.core.db.entity.SessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY createdAt DESC")
    suspend fun getAllNow(): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Int): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    fun getByIdSync(id: Int): SessionEntity?

    @Query("SELECT * FROM sessions WHERE vehicleVin = :vin AND status = 'complete' ORDER BY completedAt DESC")
    fun getByVinSync(vin: String): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<SessionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SessionEntity)

    @Query("UPDATE sessions SET leroyRunId = :leroyRunId WHERE id = :sessionId")
    suspend fun updateLeroyRunId(sessionId: Int, leroyRunId: String)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: Int)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()

    @Query("DELETE FROM sessions WHERE id NOT IN (:ids)")
    suspend fun deleteNotIn(ids: List<Int>)
}
