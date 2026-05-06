package com.fullthrottlediag.app.di

import android.content.Context
import androidx.room.Room
import com.fullthrottlediag.app.core.db.FtdDatabase
import com.fullthrottlediag.app.core.db.dao.CrashReportDao
import com.fullthrottlediag.app.core.db.dao.OemPidSupportDao
import com.fullthrottlediag.app.core.db.dao.ReadingDao
import com.fullthrottlediag.app.core.db.dao.SessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FtdDatabase =
        Room.databaseBuilder(context, FtdDatabase::class.java, "ftd_database")
            .addMigrations(*FtdDatabase.ALL_MIGRATIONS)
            .build()

    @Provides fun provideSessionDao(db: FtdDatabase): SessionDao   = db.sessionDao()
    @Provides fun provideReadingDao(db: FtdDatabase): ReadingDao   = db.readingDao()
    @Provides fun provideCrashReportDao(db: FtdDatabase): CrashReportDao = db.crashReportDao()
    @Provides fun provideOemPidSupportDao(db: FtdDatabase): OemPidSupportDao = db.oemPidSupportDao()
}
