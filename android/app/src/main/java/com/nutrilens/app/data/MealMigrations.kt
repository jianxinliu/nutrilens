package com.nutrilens.app.data

/**
 * 餐食表的结构定义集中在这里，方便单元测试断言「迁移 SQL」与 [MealEntity] 的字段保持一致。
 * 改 Room 实体时务必同步修改这里的建表语句并补新的迁移。
 */
internal const val MEAL_TABLE = "meal"

internal const val MIGRATION_5_6_SQL: String =
    "CREATE TABLE IF NOT EXISTS `meal` (" +
        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `eatenAt` INTEGER NOT NULL, " +
        "`mealType` TEXT NOT NULL, `imagePath` TEXT, `itemsJson` TEXT NOT NULL, " +
        "`kcalMid` REAL, `proteinG` REAL, `fatG` REAL, `carbG` REAL, `fiberG` REAL, " +
        "`sodiumMg` REAL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
