package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 提醒：WaterEntity 的列集合若变化，必须同步补 Room 迁移（当前 v7→v8 建 water_log）。 */
class WaterMigrationTest {

    private val expected = setOf("id", "at", "ml")

    private fun columnsOf(cls: Class<*>): Set<String> =
        cls.declaredFields
            .filterNot { it.isSynthetic || it.name.startsWith("$") }
            .map { it.name }
            .toSet()

    @Test
    fun entityColumnsMatchWaterTable() {
        assertEquals(expected, columnsOf(WaterEntity::class.java))
    }
}
