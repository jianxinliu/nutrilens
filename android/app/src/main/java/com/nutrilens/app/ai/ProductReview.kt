package com.nutrilens.app.ai

import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.IngredientAnalysis

/**
 * 「这款值不值得买」的综合解读：把营养、配料、标准号与厂家信息交给模型，
 * 只做信息归纳与提示，不做疾病诊断、不给药物或剂量。
 */
object ProductReview {

    const val TIMEOUT_MS = 30_000
    const val MAX_TOKENS = 700

    val SYSTEM_PROMPT = """
你是食品信息助手，根据给出的营养、配料、产品标准与厂家信息，帮用户判断这款食品值不值得买。

## 要求
- 先给结论：值得买 / 一般 / 建议少买，再给 2–4 句理由，总长不超过 150 字。
- 必须综合营养、配料、添加剂、执行标准与厂家信息；某项缺失就跳过，不要编造。
- 指出最值得注意的 1–2 点（如钠/糖/饱和脂肪偏高、添加剂较多、含致敏物、标准号无法确认等）。
- 保持中立克制：不说「有毒/致癌/不能吃」，不下疾病诊断，不给药物或剂量。
- 有【标准要点】时，用一句话说明这类产品执行该标准意味着什么、同类怎么挑；不评价品牌，不给标准打分。
- 包装标明执行标准时顺带核对：先用【标准要点】看它属于哪类产品，再对照营养与配料；若指标或配料与所标标准明显不符（如标「纯牛奶/灭菌乳」却蛋白质很低、标婴幼儿食品却高糖高盐），用一句话提示「与所标标准可能不符，建议以包装原文为准核实」，不要说成违法或造假，也不要替监管部门下结论。
- 标准号在本地库没有、又无法核实时，直说「这个标准号我没有可靠信息」，不要猜测它的要求。
- 不用 Markdown 表格；数字用日常说法解释即可。
""".trim()

    fun userText(
        product: ProductInfo,
        nutrition: AnalysisResult?,
        ingredients: IngredientAnalysis?,
        nutritionText: String,
        ingredientsRaw: String
    ): String = buildString {
        appendLine("【产品信息】")
        appendLine("名称：" + product.name.ifBlank { "未识别" })
        if (product.manufacturer.isNotBlank()) appendLine("生产厂家：" + product.manufacturer)
        if (product.standardCode.isNotBlank()) appendLine("执行标准：" + product.standardCode)
        if (product.standardCode.isNotBlank()) {
            com.nutrilens.engine.FoodStandardLibrary.matchLabel(product.standardCode).take(2).forEach { d ->
                appendLine("【标准要点】${d.fullCode} ${d.title}（${d.kind}）：" + d.keyPoints.take(3).joinToString("；"))
                if (d.howToPick.isNotBlank()) appendLine("同类怎么挑：" + d.howToPick)
            }
            com.nutrilens.engine.FoodStandardLibrary.enterpriseNote(product.standardCode)?.let { appendLine("【标准说明】$it") }
        }
        if (product.netContent.isNotBlank()) appendLine("净含量：" + product.netContent)
        if (product.shelfLife.isNotBlank()) appendLine("保质期：" + product.shelfLife)
        if (product.storage.isNotBlank()) appendLine("贮存条件：" + product.storage)
        if (nutrition != null) {
            appendLine("【营养分析】" + nutrition.verdict.title + "：" + nutrition.verdict.summary)
            val top = nutrition.warnings.take(4).joinToString("；") { it.name + "-" + it.msg }
            if (top.isNotBlank()) appendLine("营养提示：" + top)
        } else if (nutritionText.isNotBlank()) {
            appendLine("【营养成分原文】" + nutritionText.take(400))
        }
        if (ingredients != null) {
            appendLine("【配料分析】" + ingredients.verdictTitle + "：" + ingredients.verdictSummary)
            if (ingredients.additives.isNotEmpty()) appendLine("识别到添加剂：" + ingredients.additives.joinToString("、") { it.name })
            if (ingredients.insights.allergens.isNotEmpty()) appendLine("致敏提示：" + ingredients.insights.allergens.keys.joinToString("、"))
            val flags = ingredients.insights.flags.take(3).joinToString("；") { it.title + "-" + it.detail }
            if (flags.isNotBlank()) appendLine("配料提示：" + flags)
        } else if (ingredientsRaw.isNotBlank()) {
            appendLine("【配料原文】" + ingredientsRaw.take(400))
        }
        append("请据此给出是否值得购买的简短判断。")
    }
}
