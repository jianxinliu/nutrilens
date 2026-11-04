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
    val memoryRepository: MemoryRepository by lazy { MemoryRepository(memoryDao) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val scanImages: ScanImageStore by lazy { ScanImageStore(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        seedDebugDevKey()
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

    /** Debug 包内置开发用 Key：未配置时自动填好 DeepSeek，省去手动输入。 */
    private fun seedDebugDevKey() {
        if (!BuildConfig.DEBUG) return
        val key = BuildConfig.DEV_AI_KEY
        if (key.isBlank()) return
        appScope.launch {
            runCatching {
                val cur = settings.aiSettingsFlow.first()
                if (cur.provider != AiProviders.DEEPSEEK || cur.apiKey.isBlank()) {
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
}
