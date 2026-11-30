package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 体重/腰围/血压/血糖/尿酸的本地记录。
 * kind 用 [com.nutrilens.engine.BodyMetricKind.key]，血压把舒张压放在 [second]，其余类型 second 为空。
 */
@Entity(tableName = "body_metric", indices = [Index("at"), Index("kind")])
data class BodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val value: Double,
    val second: Double? = null,
    val at: Long,
    val note: String = ""
)

@Dao
interface BodyMetricDao {
    @Query("SELECT * FROM body_metric ORDER BY at DESC, id DESC")
    fun observeAll(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metric ORDER BY at DESC, id DESC")
    suspend fun all(): List<BodyMetricEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BodyMetricEntity): Long

    @Query("DELETE FROM body_metric WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM body_metric")
    suspend fun clearAll()
}
