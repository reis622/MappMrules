package com.notifyguard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppRuleEntity::class, ChannelBackupEntity::class, MutedNotificationEntity::class, ProfileEntity::class,
        AppGroupEntity::class, AppGroupMemberEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rules(): RuleDao
    abstract fun backups(): ChannelBackupDao
    abstract fun history(): HistoryDao
    abstract fun profiles(): ProfileDao
    abstract fun groups(): GroupDao

    companion object {
        const val VERSION = 2
        const val NAME = "notify_guard.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                DbMigrations.SQL_1_2.forEach(db::execSQL)
            }
        }

        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
