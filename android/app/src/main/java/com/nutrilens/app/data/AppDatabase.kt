package com.nutrilens.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [HistoryEntity::class, AiUsageEntity::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao
    abstract fun aiUsageDao(): AiUsageDao

    companion object {
        /** v2：history 增加 imagePath（原图路径），保留已有记录。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history ADD COLUMN imagePath TEXT")
            }
        }

        /** v3：history 增加 kind / subtitle，用来保存配料表记录。 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history ADD COLUMN kind TEXT NOT NULL DEFAULT 'nutrition'")
                db.execSQL("ALTER TABLE history ADD COLUMN subtitle TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v4：新增 ai_usage（AI 调用的 token / 费用记录）。 */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ai_usage` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`purpose` TEXT NOT NULL, `provider` TEXT NOT NULL, `model` TEXT NOT NULL, " +
                        "`requests` INTEGER NOT NULL, `promptTokens` INTEGER NOT NULL, `cacheHitTokens` INTEGER NOT NULL, " +
                        "`cacheMissTokens` INTEGER NOT NULL, `completionTokens` INTEGER NOT NULL, `reasoningTokens` INTEGER NOT NULL, " +
                        "`searchCalls` INTEGER NOT NULL, `fetchCalls` INTEGER NOT NULL, `costYuan` REAL, " +
                        "`elapsedMs` INTEGER NOT NULL, `ok` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nutrilens.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
