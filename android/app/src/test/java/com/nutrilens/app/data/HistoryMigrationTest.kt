package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * 提醒：HistoryEntity 的列集合若变化，必须同步补 Room 迁移（当前 v12→v13 加 `source`）。
 * 这里做定义层面的守卫：改实体却忘了写迁移，或迁移版本号对不上时会在这些用例里失败。
 */
class HistoryMigrationTest {

    private val expected = setOf(
        "id", "createdAt", "title", "rawText", "verdictLevel", "verdictTitle", "verdictSummary",
        "energyKJ", "sodiumMg", "sugarG", "imagePath", "kind", "subtitle", "isSample", "source"
    )

    private fun columnsOf(cls: Class<*>): Set<String> =
        cls.declaredFields
            .filterNot { it.isSynthetic || it.name.startsWith("$") }
            .filterNot { Modifier.isStatic(it.modifiers) } // 排除 Companion 与 const 常量
            .map { it.name }
            .toSet()

    @Test
    fun entityColumnsMatchHistoryTable() {
        assertEquals(expected, columnsOf(HistoryEntity::class.java))
    }

    @Test
    fun sourceColumnMigrationIsFromTwelveToThirteen() {
        assertEquals(12, AppDatabase.MIGRATION_12_13.startVersion)
        assertEquals(13, AppDatabase.MIGRATION_12_13.endVersion)
    }
}
