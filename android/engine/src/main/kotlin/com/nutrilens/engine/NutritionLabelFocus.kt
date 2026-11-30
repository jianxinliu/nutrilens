package com.nutrilens.engine

/**
 * 单独看标签里的糖与饱和脂肪：这两项最容易被忽略，很多包装又还没标。
 *
 * 这里只做两件事：核对强制项是否齐全、把糖与饱和脂肪放到可比较的档位。
 * 不判断「合不合规」——标签是否合规由监管认定，本模块只提醒用户少了哪几行、数值大概什么水平。
 */
object NutritionLabelFocus {


    data class Item(val key: String, val name: String, val present: Boolean, val per100: Double?)

    data class Report(
        val items: List<Item>,
        /** 未标示的强制项名称，顺序同 [REQUIRED]。 */
        val missing: List<String>,
        val sugarPer100: Double?,
        val saturatedFatPer100: Double?,
        /** 糖的档位描述，未标示时为 null。 */
        val sugarLevel: String?,
        val saturatedFatLevel: String?,
        val note: String
    ) {
        val complete: Boolean get() = missing.isEmpty()
    }

    private val REQUIRED = listOf(
        "energy" to "能量",
        "protein" to "蛋白质",
        "fat" to "脂肪",
        "saturatedFat" to "饱和脂肪",
        "carb" to "碳水化合物",
        "sugar" to "糖",
        "sodium" to "钠"
    )

    fun assess(per100: Map<String, Double>): Report {
        val items = REQUIRED.map { (key, name) ->
            val v = per100[key]?.takeIf { it.isFinite() && it >= 0.0 }
            Item(key, name, v != null, v)
        }
        val missing = items.filterNot { it.present }.map { it.name }
        val sugar = items.first { it.key == "sugar" }.per100
        val sat = items.first { it.key == "saturatedFat" }.per100
        val note = when {
            missing.isEmpty() -> "糖与饱和脂肪都有标，按含量看分档即可。"
            else -> "缺 ${missing.joinToString("、")}。很多包装目前只标能量和四大项，看不到不代表不合格，只是这两项没法判断。"
        }
        return Report(
            items = items,
            missing = missing,
            sugarPer100 = sugar,
            saturatedFatPer100 = sat,
            sugarLevel = sugar?.let { sugarLevel(it) },
            saturatedFatLevel = sat?.let { saturatedFatLevel(it) },
            note = note
        )
    }

    /** 每 100 g 的粗档位，阈值取自常见「低糖/高糖」判定习惯，只用于比较，不是国标声称。 */
    private fun sugarLevel(v: Double): String = when {
        v <= 5.0 -> "低（≤5 g/100g）"
        v <= 22.5 -> "中（5–22.5 g/100g）"
        else -> "高（>22.5 g/100g）"
    }

    private fun saturatedFatLevel(v: Double): String = when {
        v <= 1.5 -> "低（≤1.5 g/100g）"
        v <= 5.0 -> "中（1.5–5 g/100g）"
        else -> "高（>5 g/100g）"
    }
}
