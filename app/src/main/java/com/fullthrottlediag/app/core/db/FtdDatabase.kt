package com.fullthrottlediag.app.core.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fullthrottlediag.app.core.db.dao.CrashReportDao
import com.fullthrottlediag.app.core.db.dao.OemPidSupportDao
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import com.fullthrottlediag.app.core.db.entity.CrashReportEntity
import com.fullthrottlediag.app.core.db.entity.OemPidSupportEntity
import com.fullthrottlediag.app.core.db.entity.ReadingEntity
import com.fullthrottlediag.app.core.db.entity.SessionEntity

@Database(
    entities  = [SessionEntity::class, ReadingEntity::class, CrashReportEntity::class, OemPidSupportEntity::class],
    version   = 7,
    exportSchema = true,
)
abstract class FtdDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun readingDao(): ReadingDao
    abstract fun crashReportDao(): CrashReportDao
    abstract fun oemPidSupportDao(): OemPidSupportDao

    companion object {
        /**
         * Prior releases used fallbackToDestructiveMigration which silently
         * wiped the local DB on every version bump. These explicit migrations
         * preserve cached sessions and unsent crash reports.
         *
         * History (versions 1-5 all used destructive fallback, so any device
         * still on those versions has already been wiped at least once):
         *   1 → sessions + readings only
         *   2 → added crash_reports
         *   3 → added repairActionsJson / repairResolved / repairNotes to sessions
         *   4 → added autoClosedAt to sessions
         *   5 → added leroyRunId / syncedAt to sessions
         *   6 → current (no schema change from 5 — version bump was for data migration)
         *
         * We provide the full chain so that any installed version can upgrade
         * without data loss. Each step is a CREATE-IF-NOT-EXISTS / ALTER that
         * is safe to replay.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS crash_reports (
                        id                  INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        crashedAt           INTEGER NOT NULL,
                        threadName          TEXT,
                        exceptionClass      TEXT,
                        exceptionMessage    TEXT,
                        stackTrace          TEXT NOT NULL,
                        breadcrumbsJson     TEXT NOT NULL,
                        appVersion          TEXT,
                        buildNumber         TEXT,
                        applicationId       TEXT,
                        deviceLabel         TEXT,
                        deviceManufacturer  TEXT,
                        deviceModel         TEXT,
                        deviceId            TEXT,
                        osVersion           TEXT,
                        userId              INTEGER,
                        shopId              INTEGER,
                        username            TEXT,
                        currentScreen       TEXT,
                        sessionId           INTEGER,
                        attemptCount        INTEGER NOT NULL DEFAULT 0,
                        lastAttemptAt       INTEGER,
                        sentAt              INTEGER
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_crash_reports_sentAt ON crash_reports(sentAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_crash_reports_crashedAt ON crash_reports(crashedAt)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN repairActionsJson TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE sessions ADD COLUMN repairResolved INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE sessions ADD COLUMN repairNotes TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN autoClosedAt INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN leroyRunId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE sessions ADD COLUMN syncedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No-op: version bump without schema change.
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS oem_pid_support (
                        vin       TEXT NOT NULL,
                        oemKey    TEXT NOT NULL,
                        state     TEXT NOT NULL,
                        nrc       INTEGER,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY (vin, oemKey)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_oem_pid_support_vin ON oem_pid_support(vin)")
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
        )
    }
}
