package com.nutrilens.app

import android.app.Application
import com.nutrilens.app.data.AppDatabase
import com.nutrilens.app.data.HistoryDao
import com.nutrilens.app.data.ScanImageStore
import com.nutrilens.app.data.SettingsRepository

/**
 * 应用入口。集中持有数据库 / 设置仓库等单例，供 ViewModel 使用。
 */
class NutriLensApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val historyDao: HistoryDao by lazy { database.historyDao() }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val scanImages: ScanImageStore by lazy { ScanImageStore(this) }
}
