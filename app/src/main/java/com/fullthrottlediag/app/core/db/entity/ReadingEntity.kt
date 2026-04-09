package com.fullthrottlediag.app.core.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "readings",
    foreignKeys = [
        ForeignKey(
            entity        = SessionEntity::class,
            parentColumns = ["id"],
            childColumns  = ["sessionId"],
            onDelete      = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sessionId")],
)
data class ReadingEntity(
    @PrimaryKey val id: Int,
    val sessionId: Int,
    val rpm: Double?,
    val speed: Double?,
    val coolantTemp: Double?,
    val intakeTemp: Double?,
    val throttlePos: Double?,
    val mafRate: Double?,
    val o2Voltage: Double?,
    val fuelTrim: Double?,
    val engineLoad: Double?,
    val fuelPressure: Double?,
    val voltage: Double?,
    val dtcCodesJson: String,   // JSON array stored as string
    val timestamp: String?,
)
