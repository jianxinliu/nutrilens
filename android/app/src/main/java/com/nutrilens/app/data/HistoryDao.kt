package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {

    @Query("SELECT * FROM history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history")
    suspend fun all(): List<HistoryEntity>

    @Insert
    suspend fun insert(entity: HistoryEntity): Long

    /** 回写产品记录 rawText（例如补上「值不值得买」解读）。 */
    @Query("UPDATE history SET rawText = :rawText WHERE id = :id")
    suspend fun updateRawText(id: Long, rawText: String)

    @Query("SELECT imagePath FROM history WHERE imagePath IS NOT NULL")
    suspend fun allImagePaths(): List<String>

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()

    /** 把历史遗留的示例记录补打标记（仅匹配标题与原文完全一致的旧数据）。 */
    @Query("UPDATE history SET isSample = 1 WHERE isSample = 0 AND title = :title AND rawText = :rawText")
    suspend fun markSample(title: String, rawText: String)
}
