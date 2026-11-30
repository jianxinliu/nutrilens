package com.nutrilens.engine

/**
 * 体重/腰围/血压/血糖/尿酸的本地记录与解释。
 *
 * 只做「这次读数落在常用参考范围的哪一段」和「比上次变化多少」，不做诊断、不给用药建议。
 * 参考范围取常见成人标准：腰围男 <90 cm、女 <85 cm（这里按更严格的 85 做提示），
 * 血压 <130/85 mmHg 为常用家庭自测参考，空腹血糖 3.9–6.1 mmol/L，尿酸 <420 μmol/L。
 */
enum class BodyMetricKind(val key: String, val label: String, val unit: String, val hint: String) {
    WEIGHT("weight", "体重", "kg", "晨起空腹、同一台秤更可比"),
    WAIST("waist", "腰围", "cm", "肚脐水平一圈，别收腹"),
    BLOOD_PRESSURE("bp", "血压", "mmHg", "静坐 5 分钟后测，填收缩压/舒张压"),
    GLUCOSE("glucose", "空腹血糖", "mmol/L", "空腹 8 小时以上"),
    URIC("uric", "尿酸", "μmol/L", "以化验单为准");

    companion object {
        fun fromKey(key: String): BodyMetricKind? = entries.firstOrNull { it.key == key }
    }
}

data class BodyMetricReading(
    val id: Long,
    val kind: BodyMetricKind,
    val value: Double,
    val second: Double?,
    val at: Long,
    val note: String = ""
)

object BodyMetrics {

    /** 读数解释：只说落在哪一段与要不要复测，不替代检查。 */
    fun interpret(kind: BodyMetricKind, value: Double, second: Double? = null): String = when (kind) {
        BodyMetricKind.WEIGHT -> "单次体重受水分和进食影响，看一周趋势比看一天更准。"
        BodyMetricKind.WAIST -> when {
            value < 85.0 -> "在常用参考范围内（男 <90、女 <85 cm）。"
            value < 90.0 -> "接近常用上限，继续留意腰围变化。"
            else -> "高于常用参考（男 <90、女 <85 cm），建议结合体重与运动一起看。"
        }
        BodyMetricKind.BLOOD_PRESSURE -> {
            val dia = second ?: Double.NaN
            when {
                !dia.isFinite() -> "请同时记录舒张压，单看收缩压意义有限。"
                value >= 140.0 || dia >= 90.0 -> "偏高。建议安静休息后复测，并带着记录咨询医生。"
                value >= 130.0 || dia >= 85.0 -> "略高于常用家庭参考（<130/85），可连续几天同一时间再测。"
                value < 90.0 || dia < 60.0 -> "偏低。若有头晕乏力，建议咨询医生。"
                else -> "在常用家庭参考范围内。"
            }
        }
        BodyMetricKind.GLUCOSE -> when {
            value < 3.9 -> "偏低。若伴随心慌出汗，及时补充碳水并咨询医生。"
            value <= 6.1 -> "在常用空腹参考范围内（3.9–6.1 mmol/L）。"
            value <= 7.0 -> "略高于常用空腹参考，建议复查空腹血糖。"
            else -> "明显高于常用空腹参考，建议尽快就医确认。"
        }
        BodyMetricKind.URIC -> if (value <= 420.0) "在常用参考范围内（<420 μmol/L）。"
        else "高于常用参考（<420 μmol/L），建议结合饮食与医生意见看。"
    }

    /** 与上一条同类记录比较；没有上一条或类型不同就返回 null。 */
    fun change(kind: BodyMetricKind, latest: BodyMetricReading, previous: BodyMetricReading?): String? {
        if (previous == null || previous.kind != kind) return null
        if (kind == BodyMetricKind.BLOOD_PRESSURE) {
            val d1 = latest.value - previous.value
            val d2 = (latest.second ?: 0.0) - (previous.second ?: 0.0)
            if (d1 == 0.0 && d2 == 0.0) return "与上次持平"
            return "较上次 ${signed(d1)}/${signed(d2)} mmHg"
        }
        val diff = latest.value - previous.value
        if (diff == 0.0) return "与上次持平"
        val unit = if (kind.unit.isEmpty()) "" else " ${kind.unit}"
        return "较上次 ${signed(diff)}$unit"
    }

    private fun signed(v: Double): String {
        val text = if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(java.util.Locale.ROOT, "%.1f", v)
        return if (v > 0) "+$text" else text
    }
}
