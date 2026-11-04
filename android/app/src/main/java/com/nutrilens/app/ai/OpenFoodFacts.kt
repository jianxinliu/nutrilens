package com.nutrilens.app.ai

import com.nutrilens.engine.AiLabelText
import com.nutrilens.engine.NUTRIENTS
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Open Food Facts 条码查询：把公开商品库的字段转成与拍照识别相同的 [ProductRecord]，
 * 再走本地 LabelParser / IngredientParser / 结果页。
 *
 * 营养数字一律按每 100g（或每 100mL）输出；钠在 OFF 里是克，这里换成毫克。
 */
object OpenFoodFacts {

    data class LookupResult(
        val record: ProductRecord,
        val barcode: String,
        val sourceLabel: String = "条码 · Open Food Facts"
    )

    sealed class Outcome {
        data class Found(val result: LookupResult) : Outcome()
        data class NotFound(val barcode: String) : Outcome()
        data class Failed(val barcode: String, val message: String) : Outcome()
    }

    /** 仅解析 JSON 正文，便于单测；不发网络请求。 */
    fun parseResponse(json: String, barcode: String = ""): Outcome {
        val root = runCatching { MiniJson.parse(json) as? Map<*, *> }.getOrNull()
            ?: return Outcome.Failed(barcode, "商品数据无法解析")
        val code = (root["code"] as? String)?.takeIf { it.isNotBlank() } ?: barcode
        val status = when (val s = root["status"]) {
            is Number -> s.toInt()
            is String -> s.toIntOrNull() ?: 0
            else -> 0
        }
        if (status != 1) return Outcome.NotFound(code)
        val product = root["product"] as? Map<*, *>
            ?: return Outcome.NotFound(code)
        val name = firstNonBlank(
            product["product_name_zh"],
            product["product_name_cn"],
            product["product_name"],
            product["product_name_en"],
            product["generic_name_zh"],
            product["generic_name"]
        )
        val brands = str(product["brands"])
        val quantity = str(product["quantity"])
        val storage = firstNonBlank(
            product["conservation_conditions_zh"],
            product["conservation_conditions"],
            product["conservation_conditions_en"]
        )
        val ingredients = firstNonBlank(
            product["ingredients_text_zh"],
            product["ingredients_text_cn"],
            product["ingredients_text_en"],
            product["ingredients_text"]
        )
        val nutriments = product["nutriments"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        val per = str(product["nutrition_data_per"]).ifBlank { "100g" }
        val basis = when {
            per.contains("serving", ignoreCase = true) -> "每100g" // 优先用 *_100g 字段
            Regex("100\\s*ml", RegexOption.IGNORE_CASE).containsMatchIn(per) -> "每100mL"
            else -> "每100g"
        }
        val rows = buildNutritionRows(nutriments)
        if (name.isBlank() && rows.isEmpty() && ingredients.isBlank()) {
            return Outcome.NotFound(code)
        }
        val nutritionText = if (rows.isEmpty()) "" else AiLabelText.nutritionText(basis, rows)
        val ingredientsRaw = if (ingredients.isBlank()) "" else AiLabelText.ingredientText(ingredients)
        val info = ProductInfo(
            name = name.ifBlank { brands }.ifBlank { "条码 $code" },
            manufacturer = brands,
            standardCode = "",
            netContent = quantity,
            shelfLife = "",
            storage = storage
        )
        return Outcome.Found(
            LookupResult(
                record = ProductRecord(info, nutritionText, ingredientsRaw),
                barcode = code
            )
        )
    }

    /** 同步查询；调用方放 IO 线程。 */
    fun lookup(barcode: String, timeoutMs: Int = 12_000): Outcome {
        val code = barcode.filter { it.isDigit() }
        if (code.length !in 8..14) return Outcome.Failed(barcode, "条码格式不正确")
        val fields = listOf(
            "product_name", "product_name_en", "product_name_zh", "product_name_cn",
            "generic_name", "generic_name_zh", "brands", "quantity",
            "ingredients_text", "ingredients_text_en", "ingredients_text_zh", "ingredients_text_cn",
            "nutriments", "nutrition_data_per",
            "conservation_conditions", "conservation_conditions_en", "conservation_conditions_zh",
            "code", "status"
        ).joinToString(",")
        val url = "https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$fields"
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                // OFF 要求带联系方式的 User-Agent，避免被限流
                setRequestProperty("User-Agent", "NutriLens/1.3 (Android; barcode lookup; local-only)")
            }
            try {
                val http = conn.responseCode
                val stream = if (http in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                when {
                    http == 404 -> Outcome.NotFound(code)
                    http !in 200..299 -> Outcome.Failed(code, "查询失败（HTTP $http）")
                    body.isBlank() -> Outcome.Failed(code, "商品库返回为空")
                    else -> parseResponse(body, code)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { Outcome.Failed(code, it.message ?: "网络异常") }
    }

    private fun buildNutritionRows(n: Map<*, *>): List<AiLabelText.Row> {
        val out = ArrayList<AiLabelText.Row>()
        fun add(key: String, vararg offKeys: String, scale: Double = 1.0, unitOverride: String? = null) {
            val def = NUTRIENTS[key] ?: return
            val raw = offKeys.firstNotNullOfOrNull { k -> num(n[k]) } ?: return
            val value = raw * scale
            if (value.isNaN() || value.isInfinite()) return
            val unit = unitOverride ?: def.unit
            out += AiLabelText.Row(
                key = key,
                name = def.name,
                value = formatNumber(value),
                unit = unit,
                nrv = ""
            )
        }
        // 能量优先千焦；没有再退到千卡×4.184
        val kj = num(n["energy-kj_100g"]) ?: num(n["energy-kj"])
        val kcal = num(n["energy-kcal_100g"]) ?: num(n["energy-kcal"])
        when {
            kj != null -> out += AiLabelText.Row("energy", "能量", formatNumber(kj), "kJ", "")
            kcal != null -> out += AiLabelText.Row("energy", "能量", formatNumber(kcal * 4.184), "kJ", "")
        }
        add("protein", "proteins_100g", "proteins")
        add("fat", "fat_100g", "fat")
        add("saturatedFat", "saturated-fat_100g", "saturated-fat")
        add("transFat", "trans-fat_100g", "trans-fat")
        add("carb", "carbohydrates_100g", "carbohydrates")
        add("sugar", "sugars_100g", "sugars")
        add("fiber", "fiber_100g", "fiber")
        // OFF 钠单位是 g/100g，标签常用 mg
        add("sodium", "sodium_100g", "sodium", scale = 1000.0, unitOverride = "mg")
        if (out.none { it.key == "sodium" }) {
            // 只有盐时按盐×400 估钠（g→mg）
            num(n["salt_100g"])?.let { salt ->
                out += AiLabelText.Row("sodium", "钠", formatNumber(salt * 400.0), "mg", "")
            }
        }
        add("cholesterol", "cholesterol_100g", "cholesterol")
        add("calcium", "calcium_100g", "calcium", scale = 1000.0, unitOverride = "mg")
        add("iron", "iron_100g", "iron", scale = 1000.0, unitOverride = "mg")
        add("potassium", "potassium_100g", "potassium", scale = 1000.0, unitOverride = "mg")
        add("vitaminA", "vitamin-a_100g", "vitamin-a", scale = 1000_000.0, unitOverride = "μgRE")
        add("vitaminC", "vitamin-c_100g", "vitamin-c", scale = 1000.0, unitOverride = "mg")
        add("vitaminD", "vitamin-d_100g", "vitamin-d", scale = 1000_000.0, unitOverride = "μg")
        return out
    }

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().replace(',', '.').toDoubleOrNull()
        else -> null
    }

    private fun str(v: Any?): String = (v as? String)?.trim().orEmpty()

    private fun firstNonBlank(vararg values: Any?): String {
        for (v in values) {
            val s = str(v)
            if (s.isNotBlank()) return s
        }
        return ""
    }

    private fun formatNumber(v: Double): String {
        if (v >= 100 || v == v.toLong().toDouble()) return String.format(Locale.US, "%.0f", v)
        if (v >= 10) return String.format(Locale.US, "%.1f", v).trimEnd('0').trimEnd('.')
        return String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
    }
}
