package com.nutrilens.app.ai

/**
 * 一次「食品标签」识别记录在 history.rawText 里的序列化格式。
 * 同时保存营养表原文与配料原文，打开历史时无需再调用模型即可重建分析。
 * [review] 为「值不值得买」解读，可选；旧记录无此字段时视为尚未生成。
 */
data class ProductRecord(
    val product: ProductInfo,
    val nutritionText: String,
    val ingredientsRaw: String,
    val review: String? = null
) {
    fun encode(): String {
        val q = AskQuestions::quoteJsonString
        return buildString {
            append("{\"product\":{")
            append("\"name\":").append(q(product.name)).append(',')
            append("\"manufacturer\":").append(q(product.manufacturer)).append(',')
            append("\"standardCode\":").append(q(product.standardCode)).append(',')
            append("\"netContent\":").append(q(product.netContent)).append(',')
            append("\"shelfLife\":").append(q(product.shelfLife)).append(',')
            append("\"storage\":").append(q(product.storage))
            append("},\"nutritionText\":").append(q(nutritionText))
            append(",\"ingredientsRaw\":").append(q(ingredientsRaw))
            val r = review?.trim().orEmpty()
            if (r.isNotEmpty()) {
                append(",\"review\":").append(q(r))
            }
            append('}')
        }
    }

    companion object {
        fun decode(json: String): ProductRecord? {
            val root = runCatching { MiniJson.parse(json) as? Map<*, *> }.getOrNull() ?: return null
            val p = root["product"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
            fun str(k: String, m: Map<*, *> = p): String = (m[k] as? String).orEmpty()
            val review = (root["review"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            return ProductRecord(
                product = ProductInfo(
                    name = str("name"),
                    manufacturer = str("manufacturer"),
                    standardCode = str("standardCode"),
                    netContent = str("netContent"),
                    shelfLife = str("shelfLife"),
                    storage = str("storage")
                ),
                nutritionText = (root["nutritionText"] as? String).orEmpty(),
                ingredientsRaw = (root["ingredientsRaw"] as? String).orEmpty(),
                review = review
            )
        }
    }
}
