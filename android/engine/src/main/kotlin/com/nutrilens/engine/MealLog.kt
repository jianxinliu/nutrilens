package com.nutrilens.engine

import java.util.Locale

/** Approximate nutrition per 100 g of edible portion. Values are estimates, not clinical or authoritative measurements. */
data class FoodNutrition(
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carbs: Double,
    val fiber: Double,
    val sodium: Double
) {
    init {
        require(listOf(kcal, protein, fat, carbs, fiber, sodium).all { it.isFinite() && it >= 0.0 }) {
            "Nutrition values must be finite and non-negative"
        }
    }

    operator fun plus(other: FoodNutrition) = FoodNutrition(
        kcal + other.kcal, protein + other.protein, fat + other.fat,
        carbs + other.carbs, fiber + other.fiber, sodium + other.sodium
    )

    operator fun times(factor: Double): FoodNutrition {
        require(factor.isFinite() && factor >= 0.0) { "Nutrition scale must be finite and non-negative" }
        return FoodNutrition(kcal * factor, protein * factor, fat * factor, carbs * factor, fiber * factor, sodium * factor)
    }

    companion object { val ZERO = FoodNutrition(0.0, 0.0, 0.0, 0.0, 0.0, 0.0) }
}

enum class PortionTier(val factor: Double) { SMALL(0.6), MEDIUM(1.0), LARGE(1.5) }

data class MealFood(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val category: String,
    /** Reference serving size used as the medium portion, in grams. */
    val baseGrams: Double,
    val per100g: FoodNutrition
) {
    init {
        require(id.isNotBlank() && name.isNotBlank()) { "Food id and name must not be blank" }
        require(baseGrams.isFinite() && baseGrams > 0.0) { "Base portion must be finite and positive" }
    }
}

data class MealFoodMatch(val food: MealFood, val matchedText: String, val score: Int)
data class MealItem(
    val foodId: String,
    val portion: PortionTier = PortionTier.MEDIUM,
    /** 明确的克数（用户给了重量或能按碗量估算时），优先于档位。 */
    val grams: Double? = null
)
data class MealNutritionTotal(val nutrition: FoodNutrition, val itemCount: Int, val unknownFoodIds: List<String>)

/** Pure matching, portion scaling and meal aggregation helpers. */
object MealLog {
    val foods: List<MealFood> get() = MealFoodsData.foods
    private val byId: Map<String, MealFood> by lazy(LazyThreadSafetyMode.PUBLICATION) { foods.associateBy { it.id } }

    fun resolveFood(id: String): MealFood? = byId[id]

    /** Resolve against a merged catalog (built-in + user/AI added foods). */
    fun resolveFood(id: String, foods: List<MealFood>): MealFood? = foods.firstOrNull { it.id == id }

    /** Exact name/alias matches rank first, followed by prefix and contained-name matches. */
    fun matchFoods(query: String, limit: Int = 10): List<MealFoodMatch> =
        matchFoods(query, limit, foods)

    /** Match against a merged catalog (built-in + user/AI added foods). */
    fun matchFoods(query: String, limit: Int = 10, foods: List<MealFood>): List<MealFoodMatch> {
        if (query.isBlank() || limit <= 0) return emptyList()
        val q = normalize(query)
        return foods.mapNotNull { food ->
            val candidates = (listOf(food.name) + food.aliases).map { normalize(it) }.filter { it.isNotEmpty() }
            val best = candidates.mapNotNull { candidate ->
                when {
                    candidate == q -> 100
                    candidate.startsWith(q) || q.startsWith(candidate) -> 70
                    candidate.contains(q) || q.contains(candidate) -> 40
                    else -> null
                }?.let { score -> score to candidate }
            }.maxByOrNull { it.first }
            best?.let { MealFoodMatch(food, it.second, it.first) }
        }.sortedWith(compareByDescending<MealFoodMatch> { it.score }.thenBy { it.food.name }).take(limit)
    }

    fun nutritionFor(food: MealFood, portion: PortionTier, grams: Double? = null): FoodNutrition {
        val actual = grams?.takeIf { it > 0.0 } ?: (food.baseGrams * portion.factor)
        return food.per100g * (actual / 100.0)
    }

    /** Unknown ids are reported and excluded from totals; callers can present them for correction. */
    fun total(items: List<MealItem>): MealNutritionTotal = total(items, foods)

    /** 目录可传入（内置 + 运行期补充库的并集），未知 id 报告并跳过。 */
    fun total(items: List<MealItem>, catalog: List<MealFood>): MealNutritionTotal {
        val byId = catalog.associateBy { it.id }
        var nutrition = FoodNutrition.ZERO
        val unknown = ArrayList<String>()
        var counted = 0
        for (item in items) {
            val food = byId[item.foodId]
            if (food == null) unknown += item.foodId
            else {
                nutrition += nutritionFor(food, item.portion, item.grams)
                counted++
            }
        }
        return MealNutritionTotal(nutrition, counted, unknown)
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT)
        .filterNot { it.isWhitespace() || it in "，。；：、,.!?！？()（）[]【】-_/·" }
}

enum class ProfileSex { MALE, FEMALE }
enum class ActivityLevel(val multiplier: Double) {
    SEDENTARY(1.2), LIGHT(1.375), MODERATE(1.55), HIGH(1.725), VERY_HIGH(1.9)
}
enum class NutritionGoal { MAINTAIN, LOSE_WEIGHT, GAIN_WEIGHT }

data class MealProfile(
    val ageYears: Int? = null,
    val sex: ProfileSex? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val activityLevel: ActivityLevel? = null,
    val goal: NutritionGoal? = null
)

data class DailyNutritionTarget(
    val kcal: Double,
    val proteinGrams: Double,
    val fatGrams: Double,
    val carbsGrams: Double,
    val fiberGrams: Double = 25.0,
    val sodiumMg: Double = 2000.0
)

object MealProfileExtractor {
    /** Parses explicit profile facts in Chinese or simple English; absent or implausible facts remain null. */
    fun extract(text: String): MealProfile {
        val age = Regex("(?:年龄\\s*[:：]?\\s*|\\b)(\\d{1,3})\\s*(?:岁|years?\\s*old)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..120 }
        val height = Regex("(?:身高\\s*[:：]?\\s*)(\\d{2,3}(?:\\.\\d+)?)\\s*(?:cm|厘米)?", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 100.0..250.0 }
        val weight = Regex("(?:体重\\s*[:：]?\\s*)(\\d{2,3}(?:\\.\\d+)?)\\s*(?:kg|公斤|千克)?", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 25.0..350.0 }
        val sex = when {
            listOf("女性", "女", "female", "woman").any { text.contains(it, true) } -> ProfileSex.FEMALE
            listOf("男性", "男", "male", "man").any { text.contains(it, true) } -> ProfileSex.MALE
            else -> null
        }
        val activity = when {
            listOf("高强度", "体力劳动", "每天剧烈运动", "very active").any { text.contains(it, true) } -> ActivityLevel.VERY_HIGH
            listOf("高活动", "高活动量", "剧烈运动", "high activity").any { text.contains(it, true) } -> ActivityLevel.HIGH
            listOf("中等活动", "适度运动", "每周运动", "moderately active").any { text.contains(it, true) } -> ActivityLevel.MODERATE
            listOf("轻度活动", "轻度运动", "偶尔运动", "lightly active").any { text.contains(it, true) } -> ActivityLevel.LIGHT
            listOf("久坐", "少运动", "不运动", "sedentary").any { text.contains(it, true) } -> ActivityLevel.SEDENTARY
            else -> null
        }
        val goal = when {
            listOf("减脂", "减重", "减肥", "lose weight", "weight loss").any { text.contains(it, true) } -> NutritionGoal.LOSE_WEIGHT
            listOf("增肌", "增重", "gain weight", "muscle gain").any { text.contains(it, true) } -> NutritionGoal.GAIN_WEIGHT
            listOf("维持体重", "保持体重", "维持", "maintain weight").any { text.contains(it, true) } -> NutritionGoal.MAINTAIN
            else -> null
        }
        return MealProfile(age, sex, height, weight, activity, goal)
    }
}

object DailyNutritionTargets {
    /** Mifflin–St Jeor estimate; no target is returned for incomplete profiles or people under 18. */
    fun calculate(profile: MealProfile): DailyNutritionTarget? {
        val age = profile.ageYears?.takeIf { it in 18..120 } ?: return null
        val sex = profile.sex ?: return null
        val height = profile.heightCm?.takeIf { it in 100.0..250.0 && it.isFinite() } ?: return null
        val weight = profile.weightKg?.takeIf { it in 25.0..350.0 && it.isFinite() } ?: return null
        val bmr = 10.0 * weight + 6.25 * height - 5.0 * age + if (sex == ProfileSex.MALE) 5.0 else -161.0
        val maintenance = bmr * (profile.activityLevel ?: ActivityLevel.SEDENTARY).multiplier
        val kcal = when (profile.goal) {
            NutritionGoal.LOSE_WEIGHT -> maintenance * 0.85
            NutritionGoal.GAIN_WEIGHT -> maintenance * 1.10
            else -> maintenance
        }.coerceAtLeast(1200.0)
        return DailyNutritionTarget(
            kcal = kcal,
            proteinGrams = kcal * 0.20 / 4.0,
            fatGrams = kcal * 0.30 / 9.0,
            carbsGrams = kcal * 0.50 / 4.0
        )
    }

    fun fromText(profileText: String): DailyNutritionTarget? = calculate(MealProfileExtractor.extract(profileText))
}
