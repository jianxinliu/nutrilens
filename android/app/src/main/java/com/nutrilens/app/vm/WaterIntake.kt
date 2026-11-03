package com.nutrilens.app.vm

/**
 * 判断识别出来的条目是不是「水」。
 * 只认明确的饮用水表述，避免把「水煮鱼」「水果」这类含「水」的菜当成水。
 */
internal object WaterIntake {

    private val WATER_WORDS = listOf(
        "矿泉水", "纯净水", "饮用水", "苏打水", "气泡水", "凉白开", "白开水", "蒸馏水", "饮用水"
    )

    fun isWaterName(name: String, stdName: String? = null): Boolean {
        val candidates = listOfNotNull(name, stdName).map { it.trim() }
        return candidates.any { c ->
            c == "水" || WATER_WORDS.any { w -> c.contains(w) }
        }
    }
}
