package com.nutrilens.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [HistoryEntity::class, AiUsageEntity::class, MemoryEntity::class, MealEntity::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao
    abstract fun aiUsageDao(): AiUsageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun mealDao(): MealDao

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

        /** v5：新增 memory（用户记忆，只存本机）。列定义必须与 MemoryEntity 一致。 */
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memory` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, `source` TEXT NOT NULL, `firstSeenAt` INTEGER NOT NULL, " +
                        "`lastSeenAt` INTEGER NOT NULL, `mentions` INTEGER NOT NULL, `status` TEXT NOT NULL)"
                )
            }
        }

        /** v6：新增 meal（餐食记录）。列定义必须与 MealEntity 一致。 */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meal` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `eatenAt` INTEGER NOT NULL, " +
                        "`mealType` TEXT NOT NULL, `imagePath` TEXT, `itemsJson` TEXT NOT NULL, " +
                        "`kcalMid` REAL, `proteinG` REAL, `fatG` REAL, `carbG` REAL, `fiberG` REAL, " +
                        "`sodiumMg` REAL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { INSTANCE = it }
            }
    }
}
