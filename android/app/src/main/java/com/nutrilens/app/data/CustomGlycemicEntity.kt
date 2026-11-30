package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.nutrilens.engine.GlycemicFood
import kotlinx.coroutines.flow.Flow

/**
 * AI 联网核对后补充进本地 GI 表的食物（内置 76 条覆盖不到的常见菜/主食）。
 *
 * 单独建表，不污染引擎里的内置数据；行内展示时标「AI 补充」，用户可删除。
 * 数值必须带来源，查不到就不写，避免把模型猜测当成 GI 数据。
 */
@Entity(tableName = "custom_gi")
data class CustomGlycemicEntity(
    /** 归一化名称作为主键（小写去空格），同一食物只保留一条。 */
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val gi: Double,
    val note: String = "",
    /** 权威来源说明，如「中国食物成分表 GI 附表」。 */
    val source: String = "",
    val createdAt: Long
) {
    fun toFood(): GlycemicFood = GlycemicFood(
        id = "ai_$id",
        name = name,
        category = category,
        gi = gi,
        note = note,
        source = source.ifBlank { AI_SOURCE },
        aliases = listOf(name)
    )

    companion object {
        const val AI_SOURCE = "AI 联网补充"

        fun normalizeName(name: String): String =
            name.trim().lowercase().replace(" ", "").replace("　", "")
    }
}

@Dao
interface CustomGlycemicDao {
    @Query("SELECT * FROM custom_gi ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomGlycemicEntity>>

    @Query("SELECT * FROM custom_gi ORDER BY createdAt DESC")
    suspend fun all(): List<CustomGlycemicEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomGlycemicEntity)

    @Query("DELETE FROM custom_gi WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_gi")
    suspend fun clearAll()
}
