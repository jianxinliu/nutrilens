package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings

/**
 * 单次咨询会话的成本软上限（只影响 agent 能力，不进产品 UI）。
 * 超过阈值后：优先关联网；仍超则把思考降到 low。
 */
class SessionCostGuard(
    /** 累计估算费用（元）软上限。 */
    val softCapYuan: Double = DEFAULT_SOFT_CAP_YUAN
) {
    @Volatile private var spentYuan: Double = 0.0
    @Volatile private var degradedWeb: Boolean = false
    @Volatile private var degradedThinking: Boolean = false

    @Synchronized
    fun addCost(yuan: Double?) {
        if (yuan == null || yuan <= 0.0) return
        spentYuan += yuan
    }

    @Synchronized
    fun clear() {
        spentYuan = 0.0
        degradedWeb = false
        degradedThinking = false
    }

    fun spent(): Double = spentYuan

    /**
     * 按累计成本改写本轮请求设置：
     * - ≥ softCap：关闭 webSearch
     * - ≥ softCap * 1.5 且仍在思考：thinking → low
     */
    fun guard(settings: AiSettings): Pair<AiSettings, String?> {
        var cfg = settings
        val notes = mutableListOf<String>()
        if (spentYuan >= softCapYuan && cfg.webSearch) {
            cfg = cfg.copy(webSearch = false)
            degradedWeb = true
            notes += "本会话费用已近上限（约 ${"%.2f".format(spentYuan)} 元），已暂时关闭联网检索"
        }
        if (spentYuan >= softCapYuan * 1.5 &&
            cfg.thinking != AiSettings.THINKING_OFF &&
            cfg.thinking != AiSettings.THINKING_LOW
        ) {
            cfg = cfg.copy(thinking = AiSettings.THINKING_LOW)
            degradedThinking = true
            notes += "思考强度已降为 low 以控制成本"
        }
        val note = notes.takeIf { it.isNotEmpty() }?.joinToString("；")?.let {
            "【本会话成本控制】$it。若仍需联网或深度思考，请新开咨询会话。"
        }
        return cfg to note
    }

    fun didDegradeWeb(): Boolean = degradedWeb
    fun didDegradeThinking(): Boolean = degradedThinking

    companion object {
        const val DEFAULT_SOFT_CAP_YUAN = 0.80
    }
}
