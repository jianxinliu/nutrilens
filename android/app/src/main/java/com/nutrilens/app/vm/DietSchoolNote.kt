package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietSchoolDayReport
import com.nutrilens.engine.DietSchoolFit
import com.nutrilens.engine.DietStatus

/**
 * 把「当天餐食 + 所选模式」转成咨询里的一句话提醒。
 *
 * 抽成纯函数的原因：注入咨询系统消息时用的是本轮刚查出来的餐食，而不是 UI 层
 * `dietSchoolFit` 这个 StateFlow——它按 `WhileSubscribed` 冷启动，首次读到的可能是占位报告。
 */
internal object DietSchoolNote {

    /** 当天餐食 → 引擎输入（按用餐时间排序，口径与饮食页一致）。 */
    fun fit(schoolId: String, meals: List<MealEntity>, waterMl: Int): DietSchoolDayReport =
        DietSchoolFit.analyzeDay(schoolId, meals.sortedBy { it.eatenAt }.map { it.toDietMeal() }, waterMl)

    /**
     * 提醒正文，三种情况分开写，避免把「今天没记录」说成「没有缺口」：
     * 无记录 → 说明无法对照；有记录但无 WARN → 无缺口；有 WARN → 列最多 3 条。
     */
    fun gapLine(meals: List<MealEntity>, report: DietSchoolDayReport): String {
        if (meals.isEmpty()) return "今天还没有餐食记录，暂时无法对照"
        val warns = report.gaps.filter { it.status == DietStatus.WARN }.take(3)
        if (warns.isEmpty()) return "暂无明显结构缺口"
        return warns.joinToString("；") { "${it.title}：${it.detail}" }
    }
}
