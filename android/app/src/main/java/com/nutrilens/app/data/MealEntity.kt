package com.nutrilens.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A locally stored meal log entry and its user-confirmed nutrition summary. */
@Entity(tableName = "meal")
data class MealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eatenAt: Long,
    /** Meal occasion, such as breakfast, lunch, dinner, or snack. */
    val mealType: String,
    val imagePath: String? = null,
    /** Serialized meal items, including the recognized and user-confirmed item values. */
    val itemsJson: String,
    val kcalMid: Double? = null,
    val proteinG: Double? = null,
    val fatG: Double? = null,
    val carbG: Double? = null,
    val fiberG: Double? = null,
    val sodiumMg: Double? = null,
    /** Origin marker, for example AI-assisted or manually entered. */
    val source: String,
    val createdAt: Long,
    /** 最后更新时间（编辑或补记餐后体感时更新；旧记录与 createdAt 对齐）。 */
    val updatedAt: Long = createdAt
)
