package com.nutrilens.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [HistoryEntity::class, AiUsageEntity::class, MemoryEntity::class, MealEntity::class, ConsultSessionEntity::class, WaterEntity::class, CustomFoodEntity::class, CustomStandardEntity::class, CustomGlycemicEntity::class, BodyMetricEntity::class], version = 16, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao
    abstract fun aiUsageDao(): AiUsageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun mealDao(): MealDao
    abstract fun consultDao(): ConsultSessionDao
    abstract fun waterDao(): WaterDao
    abstract fun customFoodDao(): CustomFoodDao
    abstract fun customStandardDao(): CustomStandardDao
    abstract fun customGlycemicDao(): CustomGlycemicDao
    abstract fun bodyMetricDao(): BodyMetricDao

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

        /** v9：history 增加 isSample，用于把新用户预置示例与真实记录区分。 */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history ADD COLUMN isSample INTEGER NOT NULL DEFAULT 0")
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
                db.execSQL(MIGRATION_5_6_SQL)
            }
        }

        /** v7：新增 consult_session（咨询聊天记录，只存本机）。列定义必须与 ConsultSessionEntity 一致。 */
        /** v8：新增 water_log（饮水记录，按天累计的轻量数据）。 */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `water_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`at` INTEGER NOT NULL, `ml` INTEGER NOT NULL)"
                )
            }
        }

        /** v10：新增 custom_food（AI 查证补充的食物，单独存放，不污染内置目录）。 */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE consult_session ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_standard` (" +
                        "`code` TEXT NOT NULL, `year` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `scope` TEXT NOT NULL, `keyPointsJson` TEXT NOT NULL, `grades` TEXT NOT NULL, " +
                        "`howToPick` TEXT NOT NULL, `relatedJson` TEXT NOT NULL, `sourcesJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`code`))"
                )
            }
        }

        /** v13：history 增加 source（这次结果是看图/文字/手填/条码库来的），旧记录留空表示未知。 */
        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history ADD COLUMN source TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v14：meal 增加 updatedAt，供事后补记体感与编辑进入增量备份，并支持导入时按新版本更新同餐。 */
        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_13_14_SQL.split(";").filter { it.isNotBlank() }.forEach { db.execSQL(it) }
            }
        }

        /** v15：新增 custom_gi，保存 AI 联网补查的升糖指数条目。 */
        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_gi` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `gi` REAL NOT NULL, " +
                        "`note` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        /** v16：新增 body_metric，保存体重/腰围/血压/血糖/尿酸的自行记录。 */
        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `body_metric` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`value` REAL NOT NULL, `second` REAL, `at` INTEGER NOT NULL, `note` TEXT NOT NULL DEFAULT '')"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_at` ON `body_metric` (`at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_kind` ON `body_metric` (`kind`)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_food` (" +
                        "`id` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `name` TEXT NOT NULL, `aliasesJson` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, `baseGrams` REAL NOT NULL, `kcal` REAL NOT NULL, `proteinG` REAL NOT NULL, " +
                        "`fatG` REAL NOT NULL, `carbsG` REAL NOT NULL, `fiberG` REAL NOT NULL, `sodiumMg` REAL NOT NULL, " +
                        "`source` TEXT NOT NULL, `confidence` REAL NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_food_normalizedName` ON `custom_food` (`normalizedName`)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `consult_session` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                        "`messagesJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16).build().also { INSTANCE = it }
            }
    }
}
