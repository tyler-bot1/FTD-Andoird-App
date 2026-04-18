package com.fullthrottlediag.app.core.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.fullthrottlediag.app.core.db.entity.CrashReportEntity

@Dao
interface CrashReportDao {

    @Insert
    suspend fun insert(crash: CrashReportEntity): Long

    /**
     * Synchronous insert used inside the uncaught-exception handler. The handler
     * runs on the failing thread immediately before the process is torn down,
     * so we cannot rely on a coroutine scope being able to finish.
     */
    @Insert
    fun insertBlocking(crash: CrashReportEntity): Long

    @Query("SELECT * FROM crash_reports WHERE sentAt IS NULL ORDER BY crashedAt ASC")
    suspend fun pending(): List<CrashReportEntity>

    @Query("SELECT COUNT(*) FROM crash_reports WHERE sentAt IS NULL")
    suspend fun pendingCount(): Int

    @Query("UPDATE crash_reports SET attemptCount = attemptCount + 1, lastAttemptAt = :now WHERE id = :id")
    suspend fun markAttempt(id: Long, now: Long)

    @Query("DELETE FROM crash_reports WHERE id = :id")
    suspend fun delete(id: Long)

    /** Best-effort cleanup of any rows older than [olderThan] ms that have already been sent. */
    @Query("DELETE FROM crash_reports WHERE sentAt IS NOT NULL AND sentAt < :olderThan")
    suspend fun pruneSent(olderThan: Long)
}
