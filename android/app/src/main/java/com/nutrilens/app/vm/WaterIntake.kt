package com.nutrilens.app.vm

/**
 * 判断识别出来的条目是不是「水」。
 * 只认明确的饮用水表述，避免把「水煮鱼」「水果」这类含「水」的菜当成水。
 */
internal object WaterIntake {

    private val WATER_WORDS = listOf(
        "矿泉水", "纯净水", "饮用水", "天然水", "山泉水", "山泉", "弱碱水", "冰川水",
        "苏打水", "气泡水", "凉白开", "白开水", "蒸馏水",
        "白水", "开水", "温水", "热水", "冰水", "水杯", "玻璃杯水"
    )

    private val WATER_EXACT = setOf("水", "一杯水", "一杯白水", "杯子里的水", "杯装水")

    fun isWaterName(name: String, stdName: String? = null): Boolean {
        val candidates = listOfNotNull(name, stdName).map { it.trim() }
        return candidates.any { c ->
            c in WATER_EXACT || WATER_WORDS.any { w -> c.contains(w) }
        }
    }
}
