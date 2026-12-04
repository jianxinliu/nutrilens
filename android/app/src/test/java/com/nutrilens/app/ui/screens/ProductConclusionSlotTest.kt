package com.nutrilens.app.ui.screens

import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.engine.NovaGroup
import com.nutrilens.engine.ProcessingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductConclusionSlotTest {

    private val nutrition = VerdictChip("比较均衡 ✅", "good")
    private val ingredients = VerdictChip("识别到常见食品添加剂", "low")

    @Test
    fun aiReviewLeadsAndLocalLabelsNameTheirScope() {
        val slot = conclusionSlot("结论：一般，可按需购买", false, nutrition, ingredients)
        assertTrue(slot.aiLeads)
        assertEquals(listOf("营养表：比较均衡", "配料：识别到常见食品添加剂"), slot.chips.map { it.text })
    }

    @Test
    fun withoutReviewLocalLabelsAreTheConclusion() {
        for (review in listOf(null, "", "  ")) {
            val slot = conclusionSlot(review, false, nutrition, null)
            assertFalse(slot.aiLeads)
            assertEquals(listOf(VerdictChip("比较均衡", "good")), slot.chips)
        }
    }

    @Test
    fun whileLoadingLocalLabelsStayAsConclusion() {
        assertFalse(conclusionSlot("旧解读", true, nutrition, null).aiLeads)
    }

    @Test
    fun processingBadgeSaysCannotJudgeWhenEvidenceIsInsufficient() {
        // 依据不足时分组是占位的第 3 组，徽标不能显示成「加工食品」
        val finding = ProcessingLevel.assess("")
        assertTrue(finding.insufficient)
        assertEquals("无法判断" to StatusTone.NEUTRAL, processingBadge(finding))
    }

    @Test
    fun processingBadgeFollowsGroupWhenJudged() {
        val single = ProcessingLevel.assess("生牛乳")
        assertFalse(single.insufficient)
        assertEquals(NovaGroup.ONE.label to StatusTone.SUCCESS, processingBadge(single))

        val several = ProcessingLevel.assess("小麦粉、饮用水、食用盐")
        assertEquals(NovaGroup.THREE.label to StatusTone.NEUTRAL, processingBadge(several))

        val ultra = ProcessingLevel.Finding(NovaGroup.FOUR, listOf("香精", "色素", "乳化剂"), "")
        assertEquals(NovaGroup.FOUR.label to StatusTone.WARNING, processingBadge(ultra))
    }
}
