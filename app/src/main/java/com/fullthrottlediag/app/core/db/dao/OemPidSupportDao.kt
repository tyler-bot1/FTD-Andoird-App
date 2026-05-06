package com.fullthrottlediag.app.core.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fullthrottlediag.app.core.db.entity.OemPidSupportEntity

@Dao
interface OemPidSupportDao {

    @Query("SELECT * FROM oem_pid_support WHERE vin = :vin")
    suspend fun getForVin(vin: String): List<OemPidSupportEntity>

    @Query("SELECT oemKey FROM oem_pid_support WHERE vin = :vin AND state = 'rejected'")
    suspend fun getRejectedKeys(vin: String): List<String>

    @Query("SELECT oemKey FROM oem_pid_support WHERE vin = :vin AND state = 'verified'")
    suspend fun getVerifiedKeys(vin: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entities: List<OemPidSupportEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OemPidSupportEntity)

    @Query("DELETE FROM oem_pid_support WHERE vin = :vin")
    suspend fun clearForVin(vin: String)
}
