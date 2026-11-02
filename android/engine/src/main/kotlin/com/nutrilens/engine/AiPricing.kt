package com.nutrilens.engine

import java.util.Calendar
import java.util.TimeZone

/**
 * 一次 AI 操作的用量（可能包含多次 HTTP 请求）。
 * 字段对应 OpenAI / DeepSeek 返回的 usage：
 * prompt_tokens、prompt_cache_hit_tokens、prompt_cache_miss_tokens、completion_tokens、
 * completion_tokens_details.reasoning_tokens。
 */
data class AiUsage(
    val requests: Int = 0,
    val promptTokens: Long = 0,
    val cacheHitTokens: Long = 0,
    val cacheMissTokens: Long = 0,
    val completionTokens: Long = 0,
    val reasoningTokens: Long = 0,
    val searchCalls: Int = 0,
    val fetchCalls: Int = 0
) {
    val totalTokens: Long get() = promptTokens + completionTokens

    operator fun plus(o: AiUsage) = AiUsage(
        requests + o.requests,
        promptTokens + o.promptTokens,
        cacheHitTokens + o.cacheHitTokens,
        cacheMissTokens + o.cacheMissTokens,
        completionTokens + o.completionTokens,
        reasoningTokens + o.reasoningTokens,
        searchCalls + o.searchCalls,
        fetchCalls + o.fetchCalls
    )

    companion object {
        val EMPTY = AiUsage()
    }
}

/**
 * 按 DeepSeek 官方价格估算费用（元）。
 * 来源：https://api-docs.deepseek.com/zh-cn/quick_start/pricing （2026-11 查阅）。
 * - 价格单位：元 / 百万 tokens；空闲时段为高峰时段的一半。
 * - 高峰：北京时间周一至周五 9:00–12:00、14:00–18:00（法定节假日无法判断，按工作日处理）。
 * - Search / Fetch：各 5 元 / 1000 次成功请求。
 * 其他服务商没有内置价格，返回 null（界面只显示 token）。
 */
object AiPricing {

    const val PRICE_SOURCE = "DeepSeek 官方价格（api-docs.deepseek.com，2026-11）"

    /** 高峰时段价格：缓存命中输入、缓存未命中输入、输出（元 / 百万 tokens）。 */
    data class Rate(val cacheHit: Double, val cacheMiss: Double, val output: Double)

    private val FLASH = Rate(0.04, 2.0, 8.0)
    private val PRO = Rate(0.30, 9.0, 27.0)
    const val TOOL_CALL_YUAN = 0.005

    private val BEIJING: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun rateFor(model: String, isDeepSeek: Boolean): Rate? {
        if (!isDeepSeek) return null
        val m = model.lowercase().trim()
        return when {
            m.contains("pro") -> PRO
            m.contains("flash") || m == "deepseek-chat" || m == "deepseek-reasoner" -> FLASH
            else -> null
        }
    }

    fun isPeak(atMillis: Long): Boolean {
        // 用 Calendar 而不是 java.time：minSdk 24 未开启 desugaring
        val c = Calendar.getInstance(BEIJING).apply { timeInMillis = atMillis }
        val dow = c.get(Calendar.DAY_OF_WEEK)
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return false
        val minutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return minutes in 9 * 60 until 12 * 60 || minutes in 14 * 60 until 18 * 60
    }

    /** 估算费用（元）；未知价格返回 null。 */
    fun costYuan(model: String, isDeepSeek: Boolean, usage: AiUsage, atMillis: Long): Double? {
        val rate = rateFor(model, isDeepSeek) ?: return null
        val factor = if (isPeak(atMillis)) 1.0 else 0.5
        // 服务未返回命中/未命中拆分时，全部按未命中计
        val hit = usage.cacheHitTokens
        val miss = if (usage.cacheHitTokens + usage.cacheMissTokens == 0L) usage.promptTokens else usage.cacheMissTokens
        val tokens = (hit * rate.cacheHit + miss * rate.cacheMiss + usage.completionTokens * rate.output) / 1_000_000.0 * factor
        val tools = (usage.searchCalls + usage.fetchCalls) * TOOL_CALL_YUAN
        return tokens + tools
    }
}
