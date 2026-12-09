package com.nutrilens.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nutrilens_settings")

/**
 * 设置仓库：保存 AI 配置、记忆开关等本地偏好。
 */
class SettingsRepository(private val context: Context) {

    /** AI 解读 Provider 配置。默认关闭，用户需在设置页自行填写。 */
    val aiSettingsFlow: Flow<AiSettings> =
        context.dataStore.data.map { p ->
            AiSettings(
                provider = p[KEY_AI_PROVIDER] ?: AiProviders.OFF,
                baseUrl = p[KEY_AI_BASE_URL] ?: "",
                apiKey = p[KEY_AI_API_KEY] ?: "",
                model = p[KEY_AI_MODEL] ?: "",
                temperature = p[KEY_AI_TEMPERATURE] ?: 0.2,
                maxTokens = p[KEY_AI_MAX_TOKENS] ?: 8000,
                thinking = p[KEY_AI_THINKING] ?: AiSettings.THINKING_LOW,
                showThinking = p[KEY_AI_SHOW_THINKING] ?: false,
                answerStyle = p[KEY_AI_STYLE] ?: AiSettings.STYLE_BALANCED,
                webSearch = p[KEY_AI_WEB_SEARCH] ?: true,
                aiRecognition = p[KEY_AI_RECOGNITION] ?: true,
                customPrompt = p[KEY_AI_PROMPT] ?: "",
                language = p[KEY_AI_LANGUAGE] ?: AiSettings.LANG_AUTO
            )
        }

    suspend fun setAiSettings(settings: AiSettings) {
        context.dataStore.edit { p ->
            p[KEY_AI_PROVIDER] = settings.provider
            p[KEY_AI_BASE_URL] = settings.baseUrl
            p[KEY_AI_API_KEY] = settings.apiKey
            p[KEY_AI_MODEL] = settings.model
            p[KEY_AI_TEMPERATURE] = settings.temperature
            p[KEY_AI_MAX_TOKENS] = settings.maxTokens
            p[KEY_AI_THINKING] = settings.thinking
            p[KEY_AI_SHOW_THINKING] = settings.showThinking
            p[KEY_AI_STYLE] = settings.answerStyle
            p[KEY_AI_WEB_SEARCH] = settings.webSearch
            p[KEY_AI_RECOGNITION] = settings.aiRecognition
            p[KEY_AI_LANGUAGE] = settings.language
            // 自定义提示词允许为空（表示用内置提示词），空值时移除键而不是写空串
            if (settings.customPrompt.isBlank()) p.remove(KEY_AI_PROMPT) else p[KEY_AI_PROMPT] = settings.customPrompt
        }
    }

    /** 单独保存自定义提示词（空字符串 = 恢复默认），不影响其他未保存的设置项。 */
    suspend fun setCustomPrompt(text: String) {
        context.dataStore.edit { p -> if (text.isBlank()) p.remove(KEY_AI_PROMPT) else p[KEY_AI_PROMPT] = text }
    }

    /** 记忆功能开关，默认关闭；首次开启前需展示说明。 */
    val memoryEnabledFlow: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_MEMORY_ENABLED] ?: false }

    suspend fun setMemoryEnabled(v: Boolean) {
        context.dataStore.edit { it[KEY_MEMORY_ENABLED] = v }
    }

    val memoryConsentAskedFlow: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_MEMORY_CONSENT_ASKED] ?: false }

    suspend fun setMemoryConsentAsked(v: Boolean) {
        context.dataStore.edit { it[KEY_MEMORY_CONSENT_ASKED] = v }
    }

    /** 「认识你」卡片是否已处理过（填写或选择以后再说）。 */
    val profileIntroDoneFlow: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_PROFILE_INTRO_DONE] ?: false }

    suspend fun setProfileIntroDone(done: Boolean = true) {
        context.dataStore.edit { it[KEY_PROFILE_INTRO_DONE] = done }
    }

    /** 上次整理记忆的时间与结果摘要，用于节流与界面展示。 */
    val memoryTidySummaryFlow: Flow<String> =
        context.dataStore.data.map { it[KEY_MEMORY_TIDY_SUMMARY] ?: "" }

    suspend fun memoryLastTidyAt(): Long =
        context.dataStore.data.map { it[KEY_MEMORY_LAST_TIDY] ?: 0L }.first()

    suspend fun setMemoryTidy(at: Long, summary: String) {
        context.dataStore.edit {
            it[KEY_MEMORY_LAST_TIDY] = at
            it[KEY_MEMORY_TIDY_SUMMARY] = summary
        }
    }

    /** 外观：主题模式（system/light/dark）。 */
    val themeModeFlow: Flow<String> =
        context.dataStore.data.map { it[KEY_THEME_MODE] ?: "system" }

    suspend fun setThemeMode(v: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = v }
    }

    /** 外观：字体大小档位（small/default/large/xlarge）。 */
    val fontSizeFlow: Flow<String> =
        context.dataStore.data.map { it[KEY_FONT_SIZE] ?: "default" }

    suspend fun setFontSize(v: String) {
        context.dataStore.edit { it[KEY_FONT_SIZE] = v }
    }

    /** 外观：界面视觉风格（bento/aurora/neo）。 */
    val visualStyleFlow: Flow<String> =
        context.dataStore.data.map { it[KEY_VISUAL_STYLE] ?: "bento" }

    suspend fun setVisualStyle(v: String) {
        context.dataStore.edit { it[KEY_VISUAL_STYLE] = v }
    }

    /** 外观：切换视觉风格时同步更换桌面图标（默认开启）。 */
    val syncLauncherIconFlow: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_SYNC_LAUNCHER_ICON] ?: true }

    suspend fun setSyncLauncherIcon(v: Boolean) {
        context.dataStore.edit { it[KEY_SYNC_LAUNCHER_ICON] = v }
    }

    /** 饮水：用户常用杯子容量（毫升），记住后不再反复询问。 */
    val waterCupMlFlow: Flow<Int> = context.dataStore.data.map { it[KEY_WATER_CUP_ML] ?: 250 }

    suspend fun setWaterCupMl(v: Int) {
        context.dataStore.edit { it[KEY_WATER_CUP_ML] = v }
    }

    /**
     * 用户当前倾向遵守的饮食流派 id（顾问知识库 DIET_SCHOOL）。
     * 缺省 / 非法值由 [com.nutrilens.engine.DietSchoolFit] 归一为地中海。
     */
    val dietSchoolIdFlow: Flow<String> =
        context.dataStore.data.map { it[KEY_DIET_SCHOOL_ID] ?: DEFAULT_DIET_SCHOOL_ID }

    suspend fun setDietSchoolId(id: String) {
        val v = id.trim().ifBlank { DEFAULT_DIET_SCHOOL_ID }
        context.dataStore.edit { it[KEY_DIET_SCHOOL_ID] = v }
    }

    /** 上次成功备份的时间（0 = 从未备份）。 */
    val lastBackupAtFlow: Flow<Long> = context.dataStore.data.map { it[KEY_LAST_BACKUP] ?: 0L }

    suspend fun setLastBackupAt(v: Long) {
        context.dataStore.edit { it[KEY_LAST_BACKUP] = v }
    }

    /** 上次提醒用户备份的时间，用来做到「每周最多提醒一次」。 */
    suspend fun backupPromptedAt(): Long =
        context.dataStore.data.map { it[KEY_BACKUP_PROMPTED_AT] ?: 0L }.first()

    suspend fun setBackupPromptedAt(v: Long) {
        context.dataStore.edit { it[KEY_BACKUP_PROMPTED_AT] = v }
    }

    /** 上次在饮食页展示过周报的时间；满 7 天会再次静默标为「新周报」。 */
    suspend fun lastWeekReportShownAt(): Long =
        context.dataStore.data.map { it[KEY_WEEK_REPORT_SHOWN_AT] ?: 0L }.first()

    suspend fun setLastWeekReportShownAt(v: Long) {
        context.dataStore.edit { it[KEY_WEEK_REPORT_SHOWN_AT] = v }
    }

    /**
     * 备份内容去重清理的版本号。
     * 0=未做过；1=仅识别/餐食；2=含记忆/咨询/饮水；3=示例记录按内容去重。
     * 低于 [CURRENT_BACKUP_DEDUPE_VERSION] 时再跑一轮。
     */
    suspend fun backupDedupeVersion(): Int =
        context.dataStore.data.map { prefs ->
            prefs[KEY_BACKUP_DEDUPE_VERSION]
                ?: if (prefs[KEY_BACKUP_DEDUPE_DONE] == true) 1 else 0
        }.first()

    suspend fun setBackupDedupeVersion(v: Int) {
        context.dataStore.edit {
            it[KEY_BACKUP_DEDUPE_VERSION] = v
            it[KEY_BACKUP_DEDUPE_DONE] = v > 0
        }
    }

    companion object {
        const val CURRENT_BACKUP_DEDUPE_VERSION = 3
        const val DEFAULT_DIET_SCHOOL_ID = "mediterranean"

        private val KEY_DIET_SCHOOL_ID = stringPreferencesKey("diet_school_id")
        private val KEY_WATER_CUP_ML = intPreferencesKey("water_cup_ml")
        private val KEY_LAST_BACKUP = longPreferencesKey("last_backup_at")
        private val KEY_BACKUP_PROMPTED_AT = longPreferencesKey("backup_prompted_at")
        private val KEY_WEEK_REPORT_SHOWN_AT = longPreferencesKey("week_report_shown_at")
        private val KEY_BACKUP_DEDUPE_DONE = booleanPreferencesKey("backup_dedupe_done")
        private val KEY_BACKUP_DEDUPE_VERSION = intPreferencesKey("backup_dedupe_version")
        private val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        private val KEY_AI_BASE_URL = stringPreferencesKey("ai_base_url")
        private val KEY_AI_API_KEY = stringPreferencesKey("ai_api_key")
        private val KEY_AI_MODEL = stringPreferencesKey("ai_model")
        private val KEY_AI_TEMPERATURE = doublePreferencesKey("ai_temperature")
        private val KEY_AI_MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        private val KEY_AI_THINKING = stringPreferencesKey("ai_thinking")
        private val KEY_AI_SHOW_THINKING = booleanPreferencesKey("ai_show_thinking")
        private val KEY_AI_STYLE = stringPreferencesKey("ai_answer_style")
        private val KEY_AI_WEB_SEARCH = booleanPreferencesKey("ai_web_search")
        private val KEY_AI_RECOGNITION = booleanPreferencesKey("ai_recognition")
        private val KEY_AI_PROMPT = stringPreferencesKey("ai_custom_prompt")
        private val KEY_AI_LANGUAGE = stringPreferencesKey("ai_language")

        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        private val KEY_PROFILE_INTRO_DONE = booleanPreferencesKey("profile_intro_done")
        private val KEY_MEMORY_CONSENT_ASKED = booleanPreferencesKey("memory_consent_asked")
        private val KEY_MEMORY_LAST_TIDY = longPreferencesKey("memory_last_tidy")
        private val KEY_MEMORY_TIDY_SUMMARY = stringPreferencesKey("memory_tidy_summary")

        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_FONT_SIZE = stringPreferencesKey("font_size")
        private val KEY_VISUAL_STYLE = stringPreferencesKey("visual_style")
        private val KEY_SYNC_LAUNCHER_ICON = booleanPreferencesKey("sync_launcher_icon")
    }
}
