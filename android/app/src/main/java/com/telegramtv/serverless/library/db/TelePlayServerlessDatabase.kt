package com.telegramtv.serverless.library.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Room database for the serverless library.
 *
 * Version 1 is the initial schema (files, folders, progress, sync state).
 * Later versions must add a [Migration] instead of falling back to destructive
 * migration so installed libraries survive app updates.
 */
@Database(
    entities = [
        ServerlessFileEntity::class,
        ServerlessFolderEntity::class,
        WatchProgressEntity::class,
        SyncStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TelePlayServerlessDatabase : RoomDatabase() {

    abstract fun serverlessFileDao(): ServerlessFileDao

    abstract fun serverlessFolderDao(): ServerlessFolderDao

    abstract fun watchProgressDao(): WatchProgressDao

    abstract fun syncStateDao(): SyncStateDao

    companion object {
        const val DATABASE_NAME = "teleplay_serverless.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for the next schema change. No-op keeps the template valid.
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideServerlessDatabase(
        @ApplicationContext context: Context
    ): TelePlayServerlessDatabase {
        return Room.databaseBuilder(
            context,
            TelePlayServerlessDatabase::class.java,
            TelePlayServerlessDatabase.DATABASE_NAME
        ).build()
    }
}
