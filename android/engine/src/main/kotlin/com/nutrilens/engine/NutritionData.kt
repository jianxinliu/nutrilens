package com.nutrilens.engine

/**
 * 营养素知识库（中国 NRV / GB 28050 / 中国居民膳食指南 2022 / WHO）。
 * 纯数据 + 纯函数，无任何 Android 依赖，可单独编译与单测。
 */

object EnergyFactors {
    const val PROTEIN = 17.0
    const val FAT = 37.0
    const val CARB = 17.0
    const val FIBER = 8.0
    const val ALCOHOL = 29.0
}

enum class NutrientKind { MACRO, MINERAL, VITAMIN, OTHER }

data class NutrientDef(
    val key: String,
    val name: String,
    val unit: String,
    val kind: NutrientKind,
    val aliases: List<String>,
    val nrv: Double?,
    val nrvUnit: String,
    val factor: Double?
)

/** 顺序即展示顺序（LinkedHashMap 保序）。 */
val NUTRIENTS: Map<String, NutrientDef> = linkedMapOf(
    "energy" to NutrientDef("energy", "能量", "kJ", NutrientKind.OTHER,
        listOf("能量", "热量", "energy", "energi", "kcal", "千焦", "千卡", "大卡"), 8400.0, "kJ", null),
    "protein" to NutrientDef("protein", "蛋白质", "g", NutrientKind.MACRO,
        listOf("蛋白质", "蛋白", "protein", "proteina"), 60.0, "g", EnergyFactors.PROTEIN),
    "fat" to NutrientDef("fat", "脂肪", "g", NutrientKind.MACRO,
        listOf("脂肪", "fat", "总脂肪", "total fat"), 60.0, "g", EnergyFactors.FAT),
    "saturatedFat" to NutrientDef("saturatedFat", "饱和脂肪", "g", NutrientKind.MACRO,
        listOf("饱和脂肪", "饱和脂肪酸", "saturated fat", "saturates"), 20.0, "g", EnergyFactors.FAT),
    "transFat" to NutrientDef("transFat", "反式脂肪", "g", NutrientKind.MACRO,
        listOf("反式脂肪", "反式脂肪酸", "trans fat", "trans fatty acid"), null, "g", EnergyFactors.FAT),
    "carb" to NutrientDef("carb", "碳水化合物", "g", NutrientKind.MACRO,
        listOf("碳水化合物", "碳水", "carbohydrate", "carbs", "总碳水"), 300.0, "g", EnergyFactors.CARB),
    "sugar" to NutrientDef("sugar", "糖", "g", NutrientKind.MACRO,
        listOf("糖", "添加糖", "糖分", "sugar", "sugars", "of which sugars"), 50.0, "g", EnergyFactors.CARB),
    "fiber" to NutrientDef("fiber", "膳食纤维", "g", NutrientKind.MACRO,
        listOf("膳食纤维", "纤维", "dietary fiber", "dietary fibre", "fiber", "fibre"), 25.0, "g", EnergyFactors.FIBER),
    "sodium" to NutrientDef("sodium", "钠", "mg", NutrientKind.MINERAL,
        listOf("钠", "sodium", "na"), 2000.0, "mg", null),
    "potassium" to NutrientDef("potassium", "钾", "mg", NutrientKind.MINERAL,
        listOf("钾", "potassium", "k"), 2000.0, "mg", null),
    "calcium" to NutrientDef("calcium", "钙", "mg", NutrientKind.MINERAL,
        listOf("钙", "calcium", "ca"), 800.0, "mg", null),
    "iron" to NutrientDef("iron", "铁", "mg", NutrientKind.MINERAL,
        listOf("铁", "iron", "fe"), 15.0, "mg", null),
    "zinc" to NutrientDef("zinc", "锌", "mg", NutrientKind.MINERAL,
        listOf("锌", "zinc", "zn"), 15.0, "mg", null),
    "cholesterol" to NutrientDef("cholesterol", "胆固醇", "mg", NutrientKind.OTHER,
        listOf("胆固醇", "cholesterol"), 300.0, "mg", null),
    "vitaminA" to NutrientDef("vitaminA", "维生素A", "μgRE", NutrientKind.VITAMIN,
        listOf("维生素a", "vitamin a", "va"), 800.0, "μgRE", null),
    "vitaminC" to NutrientDef("vitaminC", "维生素C", "mg", NutrientKind.VITAMIN,
        listOf("维生素c", "vitamin c", "vc"), 100.0, "mg", null),
    "vitaminD" to NutrientDef("vitaminD", "维生素D", "μg", NutrientKind.VITAMIN,
        listOf("维生素d", "vitamin d", "vd"), 10.0, "μg", null)
)

val NUTRIENT_KEYS: List<String> = NUTRIENTS.keys.toList()

data class ClaimThreshold(val low: Double?, val none: Double?, val high: Double?)

val CLAIM_THRESHOLDS: Map<String, ClaimThreshold> = mapOf(
    "fat" to ClaimThreshold(3.0, 0.5, null),
    "sugar" to ClaimThreshold(5.0, 0.5, null),
    "sodium" to ClaimThreshold(120.0, 5.0, 600.0),
    "fiber" to ClaimThreshold(null, null, 6.0),
    "protein" to ClaimThreshold(null, null, 12.0),
    "saturatedFat" to ClaimThreshold(1.5, 0.1, 5.0)
)

data class DailyAdvice(val limit: Double, val ideal: Double?, val unit: String, val text: String)

val DAILY_ADVICE: Map<String, DailyAdvice> = mapOf(
    "sugar" to DailyAdvice(50.0, 25.0, "g", "添加糖每日不超过 50g，最好控制在 25g 以内"),
    "sodium" to DailyAdvice(2000.0, 1500.0, "mg", "钠（食盐）每日不超过 2000mg（约 5g 盐）"),
    "fat" to DailyAdvice(60.0, null, "g", "脂肪每日建议不超过 60g"),
    "satFat" to DailyAdvice(20.0, null, "g", "饱和脂肪每日建议不超过 20g"),
    "transFat" to DailyAdvice(2.0, null, "g", "反式脂肪每日建议不超过 2g（越少越好）"),
    "energy" to DailyAdvice(8400.0, null, "kJ", "能量每日参考值 8400kJ（约 2000kcal）")
)

data class RatioRange(val min: Double, val max: Double, val label: String)

val ENERGY_RATIO_RANGE: Map<String, RatioRange> = mapOf(
    "protein" to RatioRange(10.0, 20.0, "蛋白质供能比"),
    "fat" to RatioRange(20.0, 30.0, "脂肪供能比"),
    "carb" to RatioRange(50.0, 65.0, "碳水化合物供能比"),
    "sugar" to RatioRange(0.0, 10.0, "糖供能比")
)

object Severity {
    const val GOOD = "good"
    const val WARN = "warn"
    const val BAD = "bad"
    const val INFO = "info"
}
