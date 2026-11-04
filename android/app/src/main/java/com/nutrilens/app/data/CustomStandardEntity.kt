package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.nutrilens.engine.FoodStandard
import kotlinx.coroutines.flow.Flow

/**
 * AI 联网核对后补充进本地库的食品标准（内置目录覆盖不到的细分品类/地方标准/更新版本）。
 * 单独建表，避免污染内置数据；用户可以删掉，删掉后仍可从内置目录查询。
 */
@Entity(tableName = "custom_standard")
data class CustomStandardEntity(
    /** 归一化后的标准号，如 "GB 25190"，作为主键便于覆盖旧版本。 */
    @PrimaryKey val code: String,
    val year: String = "",
    val title: String,
    val category: String,
    val kind: String = "国家标准",
    val scope: String,
    val keyPointsJson: String,
    val grades: String = "",
    val howToPick: String = "",
    val relatedJson: String = "",
    val sourcesJson: String = "",
    val createdAt: Long
) {
    fun toStandard(): FoodStandard = FoodStandard(
        code = code,
        year = year,
        title = title,
        category = category,
        kind = kind,
        scope = scope,
        keyPoints = CustomStandards.decodeList(keyPointsJson),
        grades = grades,
        howToPick = howToPick,
        related = CustomStandards.decodeList(relatedJson),
        sources = CustomStandards.decodeList(sourcesJson),
        pending = "由 AI 联网补充，未逐条对照标准原文核对"
    )
}

/** 列表字段用最朴素的换行分隔存，避免再依赖 JSON 解析。 */
internal object CustomStandards {
    fun encodeList(items: List<String>): String = items.map { it.replace("\n", " ") }.joinToString("\n")
    fun decodeList(raw: String): List<String> = raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
}

@Dao
interface CustomStandardDao {
    @Query("SELECT * FROM custom_standard ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomStandardEntity>>

    @Query("SELECT * FROM custom_standard ORDER BY createdAt DESC")
    suspend fun all(): List<CustomStandardEntity>

    @Query("SELECT * FROM custom_standard WHERE code = :code LIMIT 1")
    suspend fun findByCode(code: String): CustomStandardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomStandardEntity)

    @Query("DELETE FROM custom_standard WHERE code = :code")
    suspend fun deleteByCode(code: String)

    @Query("DELETE FROM custom_standard")
    suspend fun clearAll()
}
