package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Entity
import kotlinx.coroutines.flow.Flow

/**
 * 本地库里没有、由 AI 查证补充的食物。与内置 [com.nutrilens.engine.MealFoodsData] 合并后参与匹配与营养计算。
 * 单独建表，避免污染内置目录，用户可随时删除。
 */
@Entity(tableName = "custom_food", indices = [androidx.room.Index(value = ["normalizedName"], unique = true)])
data class CustomFoodEntity(
    @PrimaryKey val id: String,
    val normalizedName: String,
    val name: String,
    val aliasesJson: String,
    val category: String,
    val baseGrams: Double,
    val kcal: Double,
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double,
    val sodiumMg: Double,
    val source: String = "ai",
    val confidence: Double = 0.0,
    val createdAt: Long
)

@Dao
interface CustomFoodDao {
    @Query("SELECT * FROM custom_food ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomFoodEntity>>

    @Query("SELECT * FROM custom_food ORDER BY createdAt DESC")
    suspend fun all(): List<CustomFoodEntity>

    @Query("SELECT * FROM custom_food WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): CustomFoodEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomFoodEntity)

    @Query("DELETE FROM custom_food WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_food")
    suspend fun clearAll()
}
