package com.nutrilens.app.ai

import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.DietSchoolFit

/**
 * 按用户常吃食物生成「一日食谱样例」的提示词。
 * 目标：少改动即可贴近所选流派；本土化替换（如橄榄油→菜籽油/茶油）。
 */
object DietSchoolSample {

    const val TIMEOUT_MS = 45_000
    const val MAX_TOKENS = 700

    private val SYSTEM_PROMPT = """
        你是「食鉴 NutriLens」里的饮食顾问，为用户生成一天（早午晚+可选加餐）的食谱样例。
        目的是让用户用自己常吃的东西、少改动地贴近所选饮食流派，而不是炫技或开小灶。

        硬性要求：
        1. 优先使用「用户常吃食物」列表里的名称做替换与组合；列表没有的，只用中国超市/菜市场常见食材。
        2. 本土化：地中海的橄榄油可用菜籽油、茶油等常见植物油；鱼类用鲈鱼带鱼虾等常见品种即可，不硬推进口三文鱼/奇亚籽等小众货。
        3. 输出结构固定为中文，短句：先 1 句总说明（为何这样配、改动点），再按 早餐/午餐/晚餐/加餐（可省略）列出菜名；每餐 2–4 个食物名即可。
        4. 不要写克数、热量、营养素数值；不做疾病诊断；不推销补剂或药物。
        5. 若流派是低 FODMAP / 孕期 / GLP-1 等特殊场景：只给温和框架，并写明需遵医嘱/营养师，不装作处方。
        6. 不用 Markdown 表格；可用简单换行与「·」列表。总长控制在约 350 字以内。
    """.trimIndent()

    fun systemPrompt(): String = SYSTEM_PROMPT

    fun userText(
        school: AdvisorKnowledgeEntry,
        frequentFoods: List<Pair<String, String>>,
        recentFoods: List<String> = emptyList()
    ): String = buildString {
        appendLine("请为用户生成贴近「${school.title}」的一日食谱样例。")
        appendLine("流派结论：${school.summary}")
        if (school.principles.isNotEmpty()) {
            appendLine("要点：${school.principles.joinToString("；")}")
        }
        if (school.howToPractice.isNotEmpty()) {
            appendLine("落地建议：${school.howToPractice.joinToString("；")}")
        }
        appendLine("本土化说明：${DietSchoolFit.localizationNote(school.id)}")
        if (frequentFoods.isNotEmpty()) {
            appendLine("用户常吃（优先使用）：")
            frequentFoods.take(16).forEach { (name, cat) ->
                appendLine("- $name（$cat）")
            }
        } else {
            appendLine("用户暂无足够常吃记录：请用中国家庭常见食材，并说明这是通用样例。")
        }
        if (recentFoods.isNotEmpty()) {
            appendLine("近几天还出现过：${recentFoods.take(12).joinToString("、")}")
        }
        append("请按系统要求输出一日样例。")
    }
}
