package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 一次 AI 操作的 token / 费用记录（识别、解读、追问、测试连接）。 */
@Entity(tableName = "ai_usage")
data class AiUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val purpose: String,
    val provider: String,
    val model: String,
    val requests: Int,
    val promptTokens: Long,
    val cacheHitTokens: Long,
    val cacheMissTokens: Long,
    val completionTokens: Long,
    val reasoningTokens: Long,
    val searchCalls: Int,
    val fetchCalls: Int,
    /** 估算费用（元）；没有内置价格的服务商为 null。 */
    val costYuan: Double?,
    val elapsedMs: Long,
    val ok: Boolean,
    val note: String
) {
    val totalTokens: Long get() = promptTokens + completionTokens
}

@Dao
interface AiUsageDao {
    @Query("SELECT * FROM ai_usage ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AiUsageEntity>>

    @Insert
    suspend fun insert(e: AiUsageEntity): Long

    @Query("DELETE FROM ai_usage")
    suspend fun clearAll()
}
