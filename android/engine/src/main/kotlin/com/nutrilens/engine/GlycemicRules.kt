package com.nutrilens.engine

/**
 * 「升糖倾向」维度的本地规则。
 *
 * 思路：先用 [GlycemicIndex] 把餐食里的食物对到具体的 GI 表项，再叠加 GI 表本身覆盖不到的两件事——
 * 含糖饮料的糖量与吸收速度、甜点的糖油组合。对不上表项的食物不猜数值，只由做法/标签参与油盐维度。
 *
 * 这不是血糖预测：份量、同餐搭配与个人代谢都会改变实际反应，所以结果只用于「同类替换」的比较。
 */
object GlycemicRules {

    const val ADVICE = "主食换一部分糙米、燕麦或杂豆，先吃菜和蛋白再吃主食；少油炸甜饮，粥别熬太烂。"

    /** 阈值：单份高 GI 主食只算留意，一天出现两次高 GI（或高 GI + 中 GI + 甜饮）才提示注意。 */
    private const val WARN_SCORE = 4

    data class Finding(val status: DietStatus, val detail: String, val advice: String)

    private data class Hit(
        val food: DietFood,
        val ref: GlycemicFood?,
        val tags: Set<FoodTag>
    ) {
        val grade: GlycemicGrade? get() = ref?.grade
        val isDrink: Boolean get() = FoodTag.SUGARY_DRINK in tags
        val isDessert: Boolean get() = FoodTag.DESSERT in tags
        /** 含糖饮料即使 GI 不高，糖多、吸收快，也单独计一分。 */
        val sugarLoad: Boolean get() = isDrink || (isDessert && grade != GlycemicGrade.HIGH)
    }

    fun assess(meals: List<DietMeal>): Finding {
        if (meals.isEmpty()) {
            return Finding(DietStatus.INFO, "今天还没有记录。", ADVICE)
        }
        val hits = meals.flatMap { m ->
            m.foods.map { f ->
                Hit(f, GlycemicIndex.find(f.name), FoodTagger.tags(f.name, f.category) + f.tagHints)
            }
        }
        val refs = hits.mapNotNull { h -> h.ref?.let { h to it } }
        val score = hits.sumOf { h ->
            val base = when (h.grade) {
                GlycemicGrade.HIGH -> 2
                GlycemicGrade.MEDIUM -> 1
                else -> 0
            }
            base + if (h.sugarLoad) 1 else 0
        }
        val status = when {
            score >= WARN_SCORE -> DietStatus.WARN
            score >= 1 -> DietStatus.INFO
            else -> DietStatus.GOOD
        }
        return Finding(status, detail(status, hits, refs, bufferedSameMeal(meals)), ADVICE)
    }

    /** 只认「同一餐」里的蛋白质/蔬菜，避免午餐的青菜给晚餐的米饭背书。 */
    private fun bufferedSameMeal(meals: List<DietMeal>): Boolean = meals.any { m ->
        val tags = m.foods.map { FoodTagger.tags(it.name, it.category) + it.tagHints }
        val hasCarb = m.foods.any {
            GlycemicIndex.find(it.name)?.let { r ->
                r.grade == GlycemicGrade.HIGH || r.grade == GlycemicGrade.MEDIUM
            } == true
        }
        val buffer = setOf(
            FoodTag.VEG, FoodTag.DARK_VEG, FoodTag.EGG, FoodTag.FISH,
            FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY, FoodTag.NUTS
        )
        hasCarb && tags.any { t -> t.any { it in buffer } }
    }

    private fun detail(
        status: DietStatus,
        hits: List<Hit>,
        refs: List<Pair<Hit, GlycemicFood>>,
        buffered: Boolean
    ): String {
        val high = refs.filter { it.second.grade == GlycemicGrade.HIGH }.distinctBy { it.second.id }
        val medium = refs.filter { it.second.grade == GlycemicGrade.MEDIUM }.distinctBy { it.second.id }
        val low = refs.filter { it.second.grade == GlycemicGrade.LOW }.distinctBy { it.second.id }
        val noted = (high + medium).distinctBy { it.second.id }

        if (noted.isEmpty()) {
            if (hits.any { it.sugarLoad }) {
                // 可乐、甜点这类 GI 不高但糖量/吸收速度不低的情况，单独说清楚，避免「低 GI 就能多喝」。
                return "含糖饮料或甜点 GI 未必高，但糖多、吸收快，仍算升糖负担。"
            }
            if (low.isEmpty()) return "今天没有记录到明显的主食、水果或含糖饮料。"
            return "记录到的主食或水果多为低 GI：${names(low)}。"
        }

        val head = when {
            status == DietStatus.WARN -> "今天高 GI 食物偏多：${names(noted)}，加起来负担不小。"
            else -> "偏高的有${names(noted)}。"
        }
        val tail = when {
            hasHeavyCooking(hits) -> "做法偏油炸/红烧，脂肪会拖慢消化，但热量更高。"
            buffered -> "同餐有蛋白质或蔬菜，通常比单吃主食稳一些。"
            else -> ""
        }
        return head + tail
    }

    private fun names(refs: List<Pair<Hit, GlycemicFood>>): String =
        refs.take(2).joinToString("、") { (hit, ref) ->
            val label = hit.food.name.trim().ifBlank { ref.name }
            "$label（GI ${GlycemicIndex.formatGi(ref.gi)}）"
        }

    private fun hasHeavyCooking(hits: List<Hit>): Boolean = hits.any {
        CookingMethod.fromKey(it.food.cooking) == CookingMethod.DEEP_FRIED ||
            CookingMethod.fromKey(it.food.cooking) == CookingMethod.BRAISED
    }

    // ---- 单餐升糖负担（定性血糖负荷） ----

    /**
     * 单餐负担：GI 说明「升多快」，这一餐吃进去的碳水说明「升多少」。
     * 用 GI × 可利用碳水 ÷ 100 得到血糖负荷的量级，只映射成低/中/高三档，不显示精确数字。
     * 碳水缺失或对不上 GI 表时返回 [GlycemicGrade] 为 null 的结果，不猜。
     */
    data class MealBurden(val grade: GlycemicGrade?, val detail: String)

    fun mealBurden(foods: List<DietFood>, carbsG: Double?): MealBurden {
        if (foods.isEmpty()) return MealBurden(null, "这一餐没有记录食物。")
        val carbs = carbsG?.takeIf { it.isFinite() && it > 0.0 }
            ?: return MealBurden(null, "这一餐的碳水还估不出来，暂时无法判断负担。")
        val refs = foods.mapNotNull { f ->
            GlycemicIndex.find(f.name)?.let { it to (FoodTagger.tags(f.name, f.category) + f.tagHints) }
        }.distinctBy { it.first.id }
        if (refs.isEmpty()) return MealBurden(null, "这一餐的食物不在 GI 参考表里，换一种说法或补查后再看。")

        val avgGi = refs.map { it.first.gi }.average()
        val load = avgGi * carbs / 100.0
        val grade = when {
            load <= 10.0 -> GlycemicGrade.LOW
            load <= 19.0 -> GlycemicGrade.MEDIUM
            else -> GlycemicGrade.HIGH
        }
        val band = when (grade) {
            GlycemicGrade.LOW -> "低"
            GlycemicGrade.MEDIUM -> "中"
            GlycemicGrade.HIGH -> "高"
        }
        val tail = if (grade == GlycemicGrade.HIGH) "；主食减半或换一部分粗粮会更稳" else ""
        return MealBurden(
            grade,
            "按碳水约 ${carbs.toInt()} g、参考 GI ${avgGi.toInt()} 估算，这一餐升糖负担$band$tail。"
        )
    }
}
