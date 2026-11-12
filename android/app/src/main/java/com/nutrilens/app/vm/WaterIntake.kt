package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealFoodTags

/**
 * 饮水判定：
 * - [isWaterName]：明确的「纯水」，记入 water_log 后从餐食项剔除，不进确认页。
 * - [countsAsHydration]：清水类饮品（纯水 + 蜂蜜水/淡茶等），只负责写入 water_log；
 *   非纯水项仍保留在餐食里（双记），便于含糖等结构评估继续生效。
 */
internal object WaterIntake {

    private val WATER_WORDS = listOf(
        "矿泉水", "纯净水", "饮用水", "天然水", "山泉水", "山泉", "弱碱水", "冰川水",
        "苏打水", "气泡水", "凉白开", "白开水", "蒸馏水",
        "白水", "开水", "温水", "热水", "冰水", "水杯", "玻璃杯水"
    )

    private val WATER_EXACT = setOf("水", "一杯水", "一杯白水", "杯子里的水", "杯装水")

    /** 清水基质饮品常见名；不含奶咖、含糖汽水、汤粥。 */
    private val HYDRATING_DRINK_WORDS = listOf(
        "蜂蜜水", "柠檬水", "柠檬片水", "泡柠檬",
        "淡茶", "清茶", "绿茶", "红茶", "乌龙茶", "普洱茶", "花茶", "菊花茶",
        "无糖茶", "茶水", "热茶", "温茶"
    )

    private val HYDRATING_DRINK_EXACT = setOf("茶", "一杯茶", "一壶茶")

    /** 名称虽含茶/水，但不是清水类补水。 */
    private val HYDRATING_EXCLUDE_WORDS = listOf(
        "奶茶", "果茶", "酥油茶", "珍珠", "茶蛋", "茶树菇", "茶点", "茶油",
        "汽水", "可乐", "雪碧", "果汁", "咖啡", "拿铁", "卡布", "豆浆",
        "汤", "粥", "羹", "水煮"
    )

    fun isWaterName(name: String, stdName: String? = null): Boolean {
        val candidates = listOfNotNull(name, stdName).map { it.trim() }
        return candidates.any { c ->
            c in WATER_EXACT || WATER_WORDS.any { w -> c.contains(w) }
        }
    }

    /**
     * 是否应计入当天水分摄入。
     * 已知非清水类名优先排除；再认 AI 的 [MealFoodTags.HYDRATING]；最后用本地常见名与纯水名兜底。
     */
    fun countsAsHydration(
        name: String,
        tags: Collection<String> = emptyList(),
        stdName: String? = null
    ): Boolean {
        val candidates = listOfNotNull(name, stdName).map { it.trim() }.filter { it.isNotEmpty() }
        if (candidates.any { c -> HYDRATING_EXCLUDE_WORDS.any { ex -> c.contains(ex) } }) return false
        if (MealFoodTags.HYDRATING in tags) return true
        if (isWaterName(name, stdName)) return true
        return candidates.any { c ->
            c in HYDRATING_DRINK_EXACT || HYDRATING_DRINK_WORDS.any { w -> c.contains(w) }
        }
    }
}
