package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {

    @Query("SELECT * FROM memory WHERE status = 'active' ORDER BY lastSeenAt DESC")
    fun observeActive(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memory WHERE status = 'active' ORDER BY lastSeenAt DESC")
    suspend fun allActive(): List<MemoryEntity>

    @Query("SELECT * FROM memory")
    suspend fun all(): List<MemoryEntity>

    @Query("SELECT * FROM memory WHERE category = :category AND content = :content LIMIT 1")
    suspend fun findSimilar(category: String, content: String): MemoryEntity?

    @Query("SELECT * FROM memory WHERE id = :id")
    suspend fun findById(id: Long): MemoryEntity?

    @Insert
    suspend fun insert(entity: MemoryEntity): Long

    @Update
    suspend fun update(entity: MemoryEntity)

    @Query("DELETE FROM memory WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory")
    suspend fun clearAll()
}
