package com.fullthrottlediag.app.core.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local crash queue. The crash handler in [com.fullthrottlediag.app.core.telemetry.FtdTelemetry]
 * persists one row here synchronously before chaining to the system handler so
 * the report survives process death even when the network is unavailable.
 *
 * On next app launch (and after every successful login) [com.fullthrottlediag.app.core.telemetry.CrashReporter]
 * drains this table, POSTs each row to the backend at `/api/telemetry/crash`,
 * and deletes the row on success. Rows that fail to send remain queued for the
 * next attempt.
 *
 * We intentionally store fields as a flat record rather than a single JSON
 * blob so future schema additions (new device columns, etc.) can be added
 * without rewriting parsers — and so that the in-memory cost of an unsent
 * queue is bounded.
 */
@Entity(
    tableName = "crash_reports",
    indices = [
        Index(value = ["sentAt"]),
        Index(value = ["crashedAt"]),
    ],
)
data class CrashReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,

    val crashedAt: Long,
    val threadName: String?,
    val exceptionClass: String?,
    val exceptionMessage: String?,
    val stackTrace: String,
    val breadcrumbsJson: String,

    val appVersion: String?,
    val buildNumber: String?,
    val applicationId: String?,
    val deviceLabel: String?,
    val deviceManufacturer: String?,
    val deviceModel: String?,
    val deviceId: String?,
    val osVersion: String?,

    val userId: Int?,
    val shopId: Int?,
    val username: String?,
    val currentScreen: String?,
    val sessionId: Int?,

    val attemptCount: Int = 0,
    val lastAttemptAt: Long? = null,
    /** Set when the row has been successfully POSTed to the backend (we then delete it). */
    val sentAt: Long? = null,
)
