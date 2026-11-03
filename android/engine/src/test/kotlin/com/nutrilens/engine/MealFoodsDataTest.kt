package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * Invariants for the hand-curated meal-food catalog.
 *
 * These deliberately avoid pinning an exact entry count or exact id list so the catalog can
 * keep growing; every assertion is a lower/upper bound rather than an equality on the dataset.
 */
class MealFoodsDataTest {

    private val foods = MealFoodsData.foods

    @Test
    fun catalogHasAtLeast150EntriesWithUniqueIds() {
        assertTrue(foods.size >= 150, "expected at least 150 foods but found ${foods.size}")
        val ids = foods.map { it.id }
        val duplicates = ids.groupingBy { it }.eachCount().filterValues { it > 1 }
        assertEquals(ids.size, ids.distinct().size, "duplicate food ids: $duplicates")
    }

    @Test
    fun idsAreNonEmptyLowercaseSlugs() {
        val slug = Regex("^[a-z0-9_]+$")
        foods.forEach { food ->
            assertTrue(food.id.isNotEmpty(), "empty id for food '${food.name}'")
            assertTrue(slug.matches(food.id), "id '${food.id}' does not match ^[a-z0-9_]+$")
        }
    }

    @Test
    fun namesAreNonBlankAndAliasesAreNonEmpty() {
        foods.forEach { food ->
            assertTrue(food.name.isNotEmpty(), "blank name for id=${food.id}")
            assertEquals(food.name.trim(), food.name, "name has leading/trailing whitespace: '${food.name}'")
            food.aliases.forEach { alias ->
                assertTrue(alias.isNotEmpty(), "blank alias for id=${food.id}")
            }
        }
    }

    @Test
    fun categoriesAreNonEmptyAndCoverAtLeastTen() {
        foods.forEach { assertTrue(it.category.isNotEmpty(), "blank category for id=${it.id}") }
        val categories = foods.map { it.category }.distinct()
        assertTrue(
            categories.size >= MIN_DISTINCT_CATEGORIES,
            "expected at least $MIN_DISTINCT_CATEGORIES distinct categories but found ${categories.size}: $categories"
        )
    }

    @Test
    fun baseGramsAndPer100gValuesStayWithinPlausibleRanges() {
        foods.forEach { food ->
            assertTrue(
                food.baseGrams in 5.0..600.0,
                "baseGrams out of range for id=${food.id}: ${food.baseGrams}"
            )
            with(food.per100g) {
                assertTrue(kcal in 0.0..950.0, "kcal out of range for id=${food.id}: $kcal")
                assertTrue(protein in 0.0..100.0, "protein out of range for id=${food.id}: $protein")
                assertTrue(fat in 0.0..100.0, "fat out of range for id=${food.id}: $fat")
                assertTrue(carbs in 0.0..100.0, "carbs out of range for id=${food.id}: $carbs")
                assertTrue(fiber in 0.0..100.0, "fiber out of range for id=${food.id}: $fiber")
                // Every food must stay within 5000 mg sodium per 100 g, except the one documented
                // dried-seafood outlier: 虾皮/dried_shrimp legitimately sits at ~5058 mg.
                val sodiumCeiling = if (food.id == "dried_shrimp") 6000.0 else 5000.0
                assertTrue(
                    sodium in 0.0..sodiumCeiling,
                    "sodium out of range for id=${food.id}: $sodium (ceiling=$sodiumCeiling)"
                )
            }
        }
    }

    @Test
    fun statedEnergyIsWithinFortyPercentOfMacronutrientEstimate() {
        // kcal should roughly agree with 4*protein + 4*carbs + 9*fat. The 40% band leaves room for
        // fibre-heavy vegetables and rounding. Alcoholic drinks are excluded: ethanol contributes
        // ~7 kcal/g which the 4/4/9 macro estimate does not model, so their stated energy is legitimately higher.
        foods.filterNot(::isAlcoholicDrink).forEach { food ->
            val n = food.per100g
            val fromMacros = 4.0 * n.protein + 4.0 * n.carbs + 9.0 * n.fat
            val larger = maxOf(n.kcal, fromMacros)
            if (larger > 0.0) {
                val deviation = abs(n.kcal - fromMacros) / larger
                assertTrue(
                    deviation <= 0.40,
                    "energy mismatch for id=${food.id}: kcal=${n.kcal}, macros=${fromMacros}, deviation=${"%.1f".format(deviation * 100)}%"
                )
            }
        }
    }

    @Test
    fun resolveFoodReturnsSameEntryForSampledIds() {
        foods.take(20).forEach { food ->
            val resolved = MealLog.resolveFood(food.id)
            assertNotNull(resolved, "resolveFood returned null for id=${food.id}")
            assertEquals(food, resolved)
        }
    }

    private fun isAlcoholicDrink(food: MealFood): Boolean {
        if (food.category != "饮品") return false
        val id = food.id.lowercase()
        val name = food.name.lowercase()
        return ALCOHOL_MARKERS.any { it in name || it in id }
    }

    private companion object {
        const val MIN_DISTINCT_CATEGORIES = 10
        val ALCOHOL_MARKERS = listOf(
            "啤酒", "红酒", "白酒", "黄酒", "米酒", "清酒", "鸡尾酒", "酒",
            "wine", "beer", "liquor", "whisky", "whiskey", "vodka", "cocktail", "sake"
        )
    }
}
