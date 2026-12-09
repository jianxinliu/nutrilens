package com.nutrilens.app

import android.app.Application
import com.nutrilens.app.ai.AiClient
import com.nutrilens.app.data.AiProviders
import com.nutrilens.app.data.AiUsageDao
import com.nutrilens.app.data.AiUsageEntity
import com.nutrilens.app.data.AppDatabase
import com.nutrilens.app.data.ConsultSessionDao
import com.nutrilens.app.data.HistoryDao
import com.nutrilens.app.data.MemoryDao
import com.nutrilens.app.data.MealDao
import com.nutrilens.app.data.MemoryRepository
import com.nutrilens.app.data.ScanImageStore
import com.nutrilens.app.data.SettingsRepository
import com.nutrilens.app.data.WaterDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 应用入口。集中持有数据库 / 设置仓库等单例，供 ViewModel 使用。
 */
class NutriLensApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val historyDao: HistoryDao by lazy { database.historyDao() }
    val aiUsageDao: AiUsageDao by lazy { database.aiUsageDao() }
    val memoryDao: MemoryDao by lazy { database.memoryDao() }
    val mealDao: MealDao by lazy { database.mealDao() }
    val consultDao: ConsultSessionDao by lazy { database.consultDao() }
    val waterDao: WaterDao by lazy { database.waterDao() }
    val customFoodDao: com.nutrilens.app.data.CustomFoodDao by lazy { database.customFoodDao() }
    val customStandardDao: com.nutrilens.app.data.CustomStandardDao by lazy { database.customStandardDao() }
    val customGlycemicDao: com.nutrilens.app.data.CustomGlycemicDao by lazy { database.customGlycemicDao() }
    val bodyMetricDao: com.nutrilens.app.data.BodyMetricDao by lazy { database.bodyMetricDao() }
    val memoryRepository: MemoryRepository by lazy { MemoryRepository(memoryDao) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val scanImages: ScanImageStore by lazy { ScanImageStore(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        seedBakedAiKey()
        syncLauncherIcon()
        // 每次 AI 调用结束都记一条 token / 费用
        AiClient.usageListener = { r ->
            appScope.launch {
                runCatching {
                    aiUsageDao.insert(
                        AiUsageEntity(
                            createdAt = r.createdAt, purpose = r.purpose, provider = r.provider, model = r.model,
                            requests = r.usage.requests, promptTokens = r.usage.promptTokens,
                            cacheHitTokens = r.usage.cacheHitTokens, cacheMissTokens = r.usage.cacheMissTokens,
                            completionTokens = r.usage.completionTokens, reasoningTokens = r.usage.reasoningTokens,
                            searchCalls = r.usage.searchCalls, fetchCalls = r.usage.fetchCalls,
                            costYuan = r.costYuan, elapsedMs = r.elapsedMs, ok = r.ok, note = r.note
                        )
                    )
                }
            }
        }
    }

    /**
     * 启动时核对桌面图标与视觉风格是否一致（已一致时不触发 PackageManager 写入）。
     */
    private fun syncLauncherIcon() {
        appScope.launch {
            runCatching {
                val style = com.nutrilens.app.ui.theme.VisualStyle.fromKey(settings.visualStyleFlow.first())
                val sync = settings.syncLauncherIconFlow.first()
                com.nutrilens.app.ui.theme.LauncherIconManager.apply(this@NutriLensApp, style, sync)
            }
        }
    }

    /**
     * 编译期内置 Key：仅在「未配置」或「Key 为空」时写入 DeepSeek 默认，
     * 已有有效配置绝不覆盖（避免冷启动把用户自配的服务商改回去）。
     */
    private fun seedBakedAiKey() {
        val key = BuildConfig.DEV_AI_KEY
        if (key.isBlank()) return
        appScope.launch {
            runCatching {
                val cur = settings.aiSettingsFlow.first()
                if (cur.isConfigured && cur.apiKey.isNotBlank()) return@runCatching
                settings.setAiSettings(
                    cur.copy(
                        provider = AiProviders.DEEPSEEK,
                        baseUrl = "https://api.deepseek.com/v1",
                        model = "deepseek-flash",
                        apiKey = key
                    )
                )
            }
        }
    }
}
