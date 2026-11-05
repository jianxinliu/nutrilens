package com.nutrilens.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MealDao {

    @Query("SELECT * FROM meal ORDER BY eatenAt DESC, id DESC")
    fun observeAll(): Flow<List<MealEntity>>

    @Query("SELECT * FROM meal")
    suspend fun all(): List<MealEntity>

    @Query("SELECT * FROM meal WHERE eatenAt >= :startInclusive AND eatenAt < :endExclusive ORDER BY eatenAt DESC, id DESC")
    fun observeBetween(startInclusive: Long, endExclusive: Long): Flow<List<MealEntity>>

    @Query("SELECT * FROM meal WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): MealEntity?

    @Insert
    suspend fun insert(entity: MealEntity): Long

    @Update
    suspend fun update(entity: MealEntity)

    @Query("DELETE FROM meal WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM meal")
    suspend fun clearAll()
}
