package com.nutrilens.app.vm

import com.nutrilens.engine.MealFood
import com.nutrilens.engine.MealLog

/**
 * 运行期的食物总目录 = 内置目录 + AI 查证补充（custom_food 表）。
 * 用内存缓存，让纯函数式的 [MealItemsCodec]、统计类也能解析到补充食物，而不必层层传参。
 */
internal object MealCatalog {
    @Volatile private var extras: List<MealFood> = emptyList()

    fun setExtras(list: List<MealFood>) { extras = list }

    fun foods(): List<MealFood> = if (extras.isEmpty()) MealLog.foods else MealLog.foods + extras

    fun resolve(id: String): MealFood? = MealLog.resolveFood(id, foods())
}
