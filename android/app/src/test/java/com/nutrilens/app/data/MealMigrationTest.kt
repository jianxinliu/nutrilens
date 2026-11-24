package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验 5→6 迁移的建表语句与 [MealEntity] 的字段完全对齐。
 * 这是定义层面的守卫：改实体却忘了改迁移（或反之）时会在这里失败。
 */
class MealMigrationTest {

    private val entityFields: Set<String> =
        MealEntity::class.java.declaredFields
            .filterNot { it.isSynthetic || it.name.startsWith("$") } // 排除编译器生成的 $stable 等
            .map { it.name }
            .toSet()

    private val columns: List<String> =
        Regex("`([A-Za-z][A-Za-z0-9]*)`").findAll(MIGRATION_5_6_SQL)
            .map { it.groupValues[1] }
            .toList()

    @Test
    fun tableNameIsMeal() {
        assertEquals(MEAL_TABLE, columns.first())
    }

    @Test
    fun migrationColumnsMatchEntityFields() {
        // updatedAt 由 13→14 追加，不在最初建表语句里。
        assertEquals(entityFields - "updatedAt", columns.drop(1).toSet())
    }

    @Test
    fun laterMigrationAddsUpdatedAt() {
        assertTrue(MIGRATION_13_14_SQL.contains("ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0"))
        assertTrue(MIGRATION_13_14_SQL.contains("UPDATE meal SET updatedAt = createdAt WHERE updatedAt = 0"))
    }

    @Test
    fun nonNullableColumnsAreNotNull() {
        listOf("id", "eatenAt", "mealType", "itemsJson", "source", "createdAt").forEach { c ->
            assertTrue("列 $c 应为 NOT NULL", Regex("`$c`[^,)]*NOT NULL").containsMatchIn(MIGRATION_5_6_SQL))
        }
        listOf("imagePath", "kcalMid", "proteinG", "fatG", "carbG", "fiberG", "sodiumMg").forEach { c ->
            assertFalse("列 $c 不应为 NOT NULL", Regex("`$c`[^,)]*NOT NULL").containsMatchIn(MIGRATION_5_6_SQL))
        }
    }

    @Test
    fun idIsPrimaryKeyAutoincrement() {
        assertTrue(Regex("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL").containsMatchIn(MIGRATION_5_6_SQL))
    }
}
