package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TabEntity::class,
        ClosedTabEntity::class,
        SpeedDialEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        ExtensionEntity::class,
        FilterRuleEntity::class,
        SitePermissionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class BeeSurfDatabase : RoomDatabase() {
    abstract fun tabDao(): TabDao
    abstract fun speedDialDao(): SpeedDialDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun filterRuleDao(): FilterRuleDao
    abstract fun sitePermissionDao(): SitePermissionDao

    companion object {
        @Volatile
        private var INSTANCE: BeeSurfDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN pageUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): BeeSurfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BeeSurfDatabase::class.java,
                    "beesurf_local.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
