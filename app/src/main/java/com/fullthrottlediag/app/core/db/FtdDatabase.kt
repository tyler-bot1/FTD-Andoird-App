package com.fullthrottlediag.app.core.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.fullthrottlediag.app.core.db.dao.CrashReportDao
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import com.fullthrottlediag.app.core.db.entity.CrashReportEntity
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import com.fullthrottlediag.app.core.db.entity.SessionEntity

@Database(
    entities  = [SessionEntity::class, ReadingEntity::class, CrashReportEntity::class],
    version   = 6,
    exportSchema = false,
)
abstract class FtdDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun readingDao(): ReadingDao
    abstract fun crashReportDao(): CrashReportDao
}
