package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * 咨询会话（一条 = 一段连续对话）。
 *
 * 消息本身（[com.nutrilens.app.ai.AiMessage]）字段较多且以展示为主，这里整体存成 JSON，
 * 避免为每个可选字段单开一列；侧边栏只需要 id/标题/更新时间，所以单表足够。
 */
@Entity(tableName = "consult_session")
data class ConsultSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 由首条用户提问生成的标题。 */
    val title: String,
    /** 会话消息的 JSON（见 com.nutrilens.app.ai.ConsultChatCodec）。 */
    val messagesJson: String,
    val createdAt: Long,
    /** 最后一次有新消息的时间，侧边栏按它倒序并按日期分组。 */
    val updatedAt: Long,
    /** 置顶的会话排在列表最前。 */
    val pinned: Boolean = false
)

@Dao
interface ConsultSessionDao {
    @Query("SELECT * FROM consult_session ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ConsultSessionEntity>>

    @Query("SELECT * FROM consult_session")
    suspend fun all(): List<ConsultSessionEntity>

    @Query("SELECT * FROM consult_session WHERE id = :id")
    suspend fun findById(id: Long): ConsultSessionEntity?

    @Insert
    suspend fun insert(entity: ConsultSessionEntity): Long

    @Update
    suspend fun update(entity: ConsultSessionEntity)

    @Query("DELETE FROM consult_session WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE consult_session SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE consult_session SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM consult_session")
    suspend fun clearAll()
}
