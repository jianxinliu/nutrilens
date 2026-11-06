package com.nutrilens.engine

/**
 * 营养数值文本归一化。
 *
 * 包装标签上的逗号有两种含义：千分位（钠 1,200mg）和小数逗号（脂肪 0,5g）。
 * AI 识别文本与 OCR 文本都会经过这里，统一判定口径，避免同一份标签被读出
 * 相差三个数量级的结果。
 */
internal object NumericText {

    /** 形如 1,200 / 12,345,678：逗号后恰好三位数字，按千分位处理。 */
    private val THOUSANDS = Regex("\\d{1,3}(,\\d{3})+")

    /** 形如 0,5 / 12,5：逗号后一到两位数字，按小数逗号处理。 */
    private val DECIMAL_COMMA = Regex("\\d+,\\d{1,2}")

    /** 形如 0,500：千分位不会以 0 开头，前导 0 的三位小数按小数读。 */
    private val LEADING_ZERO_DECIMAL = Regex("0,\\d{1,3}")

    /**
     * 返回可直接 `toDouble` 的写法；无法构成数字时返回 null。
     * 同时出现逗号和小数点时，逗号只能是千分位（「1,234.5」）。
     */
    fun normalize(raw: String): String? {
        val s = raw.trim().trimEnd('.', ',')
        if (s.isEmpty()) return null
        val normalized = when {
            s.contains(',') && s.contains('.') -> s.replace(",", "")
            LEADING_ZERO_DECIMAL.matches(s) -> s.replace(',', '.')
            THOUSANDS.matches(s) -> s.replace(",", "")
            DECIMAL_COMMA.matches(s) -> s.replace(',', '.')
            s.contains(',') -> s.replace(",", "")
            else -> s
        }
        return if (normalized.toDoubleOrNull() != null) normalized else null
    }
}
