package com.nutrilens.app.vm

import com.nutrilens.app.data.WaterEntity

/** 饮水的本地汇总：只按天累加毫升数，不涉及热量。 */
internal object WaterStats {
    const val DEFAULT_CUP_ML = 250
    /** 成年人每天建议饮水量的通用参考值（毫升）。 */
    const val DEFAULT_GOAL_ML = 2000

    fun totalMl(entries: List<WaterEntity>): Int = entries.sumOf { it.ml }
}
