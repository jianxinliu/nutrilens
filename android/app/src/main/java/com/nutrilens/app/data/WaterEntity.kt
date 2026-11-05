package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 一次饮水记录。水没有热量与营养素，所以单独存一张轻量表，按天累计即可，
 * 不做编辑，只支持撤销最近一杯。
 */
@Entity(tableName = "water_log")
data class WaterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val ml: Int
)

@Dao
interface WaterDao {
    @Query("SELECT * FROM water_log ORDER BY at DESC, id DESC")
    fun observeAll(): Flow<List<WaterEntity>>

    @Query("SELECT * FROM water_log")
    suspend fun all(): List<WaterEntity>

    @Query("SELECT * FROM water_log WHERE at >= :startInclusive AND at < :endExclusive ORDER BY at DESC, id DESC")
    fun observeBetween(startInclusive: Long, endExclusive: Long): Flow<List<WaterEntity>>

    @Query("SELECT * FROM water_log ORDER BY at DESC, id DESC LIMIT 1")
    suspend fun latest(): WaterEntity?

    @Insert
    suspend fun insert(entity: WaterEntity): Long

    @Query("DELETE FROM water_log WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM water_log")
    suspend fun clearAll()
}
