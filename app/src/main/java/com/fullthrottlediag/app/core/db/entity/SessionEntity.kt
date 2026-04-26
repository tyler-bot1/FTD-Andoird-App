package com.fullthrottlediag.app.core.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sessions",
    indices = [
        Index(value = ["vehicleVin"]),
        Index(value = ["status"]),
        Index(value = ["createdAt"]),
    ]
)
data class SessionEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val vehicleMake: String,
    val vehicleModel: String,
    val vehicleYear: Int,
    val vehicleVin: String?,
    val customerConcern: String?,
    val status: String,
    val aiSummary: String?,
    val repairActionsJson: String? = null,
    val repairResolved: Boolean? = null,
    val repairNotes: String? = null,
    val createdAt: String?,
    val completedAt: String?,
    val autoClosedAt: Long? = null,
    val leroyRunId: String? = null,
    val syncedAt: Long = System.currentTimeMillis(),
)
