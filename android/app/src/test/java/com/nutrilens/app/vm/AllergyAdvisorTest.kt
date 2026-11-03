package com.nutrilens.app.vm

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllergyAdvisorTest {

    @Test
    fun allergyMemoryFlagsMatchingFood() {
        val reason = AllergyAdvisor.hitReason("花生米", "坚果零食", listOf("对花生过敏"))
        assertNotNull(reason)
        assertTrue(reason!!.contains("花生"))
    }

    @Test
    fun unrelatedFoodIsNotFlagged() {
        assertNull(AllergyAdvisor.hitReason("米饭", "主食面点", listOf("对花生过敏")))
    }

    @Test
    fun multipleAvoidItemsSplitCorrectly() {
        assertNotNull(AllergyAdvisor.hitReason("鸡蛋", "肉蛋水产", listOf("避开：牛奶、鸡蛋")))
        assertNotNull(AllergyAdvisor.hitReason("牛奶", "豆制品乳品", listOf("避开：牛奶、鸡蛋")))
    }

    @Test
    fun vegetarianMemoryFlagsMeatCategoryOnly() {
        assertNotNull(AllergyAdvisor.hitReason("红烧肉", "肉蛋水产", listOf("素食")))
        assertNull(AllergyAdvisor.hitReason("青菜", "蔬菜", listOf("素食")))
    }

    @Test
    fun emptyMemoriesNeverFlag() {
        assertNull(AllergyAdvisor.hitReason("花生", "坚果零食", emptyList()))
    }

    @Test
    fun blankFoodNameIsIgnored() {
        assertNull(AllergyAdvisor.hitReason("  ", "蔬菜", listOf("对花生过敏")))
    }
}
