package com.fullthrottlediag.app.core.db.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Persists per-VIN OEM PID support state across sessions.
 *
 * After a capability probe (or accumulated NODATA / NRC evidence), each
 * DID is classified as `verified` or `rejected` for a given VIN. On the
 * next session with the same VIN, rejected DIDs are skipped immediately
 * and verified DIDs are polled from sweep 1 (no warmup penalty).
 */
@Entity(
    tableName = "oem_pid_support",
    primaryKeys = ["vin", "oemKey"],
    indices = [Index("vin")],
)
data class OemPidSupportEntity(
    val vin: String,
    val oemKey: String,
    /** "verified" or "rejected". */
    val state: String,
    /** NRC code if rejected via UDS negative response, null otherwise. */
    val nrc: Int? = null,
    /** Epoch millis of last update. */
    val updatedAt: Long = System.currentTimeMillis(),
)
