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
    // 不饱和脂肪酸：不计入 NRV，单独展示
    "monoUnsatFat" to NutrientDef("monoUnsatFat", "单不饱和脂肪酸", "g", NutrientKind.MACRO,
        listOf("单不饱和脂肪酸", "单不饱和脂肪", "monounsaturated"), null, "g", null),
    "polyUnsatFat" to NutrientDef("polyUnsatFat", "多不饱和脂肪酸", "g", NutrientKind.MACRO,
        listOf("多不饱和脂肪酸", "多不饱和脂肪", "polyunsaturated"), null, "g", null),
    "cholesterol" to NutrientDef("cholesterol", "胆固醇", "mg", NutrientKind.OTHER,
        listOf("胆固醇", "cholesterol"), 300.0, "mg", null),

    // ---- 矿物质（NRV 取自 GB 28050-2011 附录 A 表 A.1）----
    "sodium" to NutrientDef("sodium", "钠", "mg", NutrientKind.MINERAL,
        listOf("钠", "sodium", "na"), 2000.0, "mg", null),
    "potassium" to NutrientDef("potassium", "钾", "mg", NutrientKind.MINERAL,
        listOf("钾", "potassium", "k"), 2000.0, "mg", null),
    "calcium" to NutrientDef("calcium", "钙", "mg", NutrientKind.MINERAL,
        listOf("钙", "calcium", "ca"), 800.0, "mg", null),
    "phosphorus" to NutrientDef("phosphorus", "磷", "mg", NutrientKind.MINERAL,
        listOf("磷", "phosphorus"), 700.0, "mg", null),
    "magnesium" to NutrientDef("magnesium", "镁", "mg", NutrientKind.MINERAL,
        listOf("镁", "magnesium"), 300.0, "mg", null),
    "iron" to NutrientDef("iron", "铁", "mg", NutrientKind.MINERAL,
        listOf("铁", "iron", "fe"), 15.0, "mg", null),
    "zinc" to NutrientDef("zinc", "锌", "mg", NutrientKind.MINERAL,
        listOf("锌", "zinc", "zn"), 15.0, "mg", null),
    "iodine" to NutrientDef("iodine", "碘", "μg", NutrientKind.MINERAL,
        listOf("碘", "iodine"), 150.0, "μg", null),
    "selenium" to NutrientDef("selenium", "硒", "μg", NutrientKind.MINERAL,
        listOf("硒", "selenium"), 50.0, "μg", null),
    "copper" to NutrientDef("copper", "铜", "mg", NutrientKind.MINERAL,
        listOf("铜", "copper"), 1.5, "mg", null),
    "manganese" to NutrientDef("manganese", "锰", "mg", NutrientKind.MINERAL,
        listOf("锰", "manganese"), 3.0, "mg", null),
    "chromium" to NutrientDef("chromium", "铬", "μg", NutrientKind.MINERAL,
        listOf("铬", "chromium"), 50.0, "μg", null),
    "molybdenum" to NutrientDef("molybdenum", "钼", "μg", NutrientKind.MINERAL,
        listOf("钼", "molybdenum"), 40.0, "μg", null),
    "fluoride" to NutrientDef("fluoride", "氟", "mg", NutrientKind.MINERAL,
        listOf("氟", "fluoride"), 1.0, "mg", null),

    // ---- 维生素（NRV 取自 GB 28050-2011 附录 A 表 A.1）----
    "vitaminA" to NutrientDef("vitaminA", "维生素A", "μgRE", NutrientKind.VITAMIN,
        listOf("维生素a", "vitamin a", "va"), 800.0, "μgRE", null),
    "vitaminD" to NutrientDef("vitaminD", "维生素D", "μg", NutrientKind.VITAMIN,
        listOf("维生素d", "vitamin d", "vd"), 5.0, "μg", null),
    "vitaminE" to NutrientDef("vitaminE", "维生素E", "mg", NutrientKind.VITAMIN,
        listOf("维生素e", "vitamin e", "生育酚当量"), 14.0, "mg", null),
    "vitaminK" to NutrientDef("vitaminK", "维生素K", "μg", NutrientKind.VITAMIN,
        listOf("维生素k", "vitamin k"), 80.0, "μg", null),
    "vitaminB1" to NutrientDef("vitaminB1", "维生素B1", "mg", NutrientKind.VITAMIN,
        listOf("维生素b1", "硫胺素", "vitamin b1", "thiamin"), 1.4, "mg", null),
    "vitaminB2" to NutrientDef("vitaminB2", "维生素B2", "mg", NutrientKind.VITAMIN,
        listOf("维生素b2", "核黄素", "vitamin b2", "riboflavin"), 1.4, "mg", null),
    "vitaminB6" to NutrientDef("vitaminB6", "维生素B6", "mg", NutrientKind.VITAMIN,
        listOf("维生素b6", "vitamin b6"), 1.4, "mg", null),
    "vitaminB12" to NutrientDef("vitaminB12", "维生素B12", "μg", NutrientKind.VITAMIN,
        listOf("维生素b12", "vitamin b12", "钴胺素"), 2.4, "μg", null),
    "vitaminC" to NutrientDef("vitaminC", "维生素C", "mg", NutrientKind.VITAMIN,
        listOf("维生素c", "vitamin c", "vc"), 100.0, "mg", null),
    "niacin" to NutrientDef("niacin", "烟酸", "mg", NutrientKind.VITAMIN,
        listOf("烟酸", "尼克酸", "niacin", "维生素b3"), 14.0, "mg", null),
    "folate" to NutrientDef("folate", "叶酸", "μg", NutrientKind.VITAMIN,
        listOf("叶酸", "folate", "folic acid", "维生素b9"), 400.0, "μg", null),
    "pantothenicAcid" to NutrientDef("pantothenicAcid", "泛酸", "mg", NutrientKind.VITAMIN,
        listOf("泛酸", "pantothenic", "维生素b5"), 5.0, "mg", null),
    "biotin" to NutrientDef("biotin", "生物素", "μg", NutrientKind.VITAMIN,
        listOf("生物素", "biotin", "维生素h", "维生素b7"), 30.0, "μg", null),
    "choline" to NutrientDef("choline", "胆碱", "mg", NutrientKind.VITAMIN,
        listOf("胆碱", "choline"), 450.0, "mg", null)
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
