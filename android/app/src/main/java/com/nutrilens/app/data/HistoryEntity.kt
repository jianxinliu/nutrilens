package com.nutrilens.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 一条历史扫描记录。rawText 保留原始 OCR 文本，打开详情时可重新解析得到完整分析。 */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val title: String,
    val rawText: String,
    val verdictLevel: String,
    val verdictTitle: String,
    val verdictSummary: String,
    val energyKJ: Int,
    val sodiumMg: Int,
    val sugarG: Double,
    /** 识别所用原图的本地路径；手动输入或旧版本记录为 null。 */
    val imagePath: String? = null
)
