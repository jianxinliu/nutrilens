package com.nutrilens.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 一条历史扫描记录。rawText 保留原始识别文本，打开详情时可重新解析得到完整分析。 */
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
    val imagePath: String? = null,
    /** 记录类型：nutrition（营养成分表）或 ingredients（配料表）。 */
    @ColumnInfo(defaultValue = KIND_NUTRITION) val kind: String = KIND_NUTRITION,
    /** 列表里的摘要行（配料表记录用，如「配料 6 项 · 添加剂 0 种」）。 */
    @ColumnInfo(defaultValue = "") val subtitle: String = "",
    /** 是否为新用户预置的示例记录（有真实记录后列表不再展示）。 */
    @ColumnInfo(defaultValue = "0") val isSample: Boolean = false,
    /** 这份结果是怎么来的：photo 看图 / text 文字 / manual 手填 / barcode 商品库；旧记录为空。 */
    @ColumnInfo(defaultValue = "") val source: String = ""
) {
    val isIngredients: Boolean get() = kind == KIND_INGREDIENTS

    companion object {
        const val KIND_NUTRITION = "nutrition"
        const val KIND_INGREDIENTS = "ingredients"
        const val KIND_PRODUCT = "product"
    }
}
