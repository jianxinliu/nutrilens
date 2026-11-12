package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealFoodTags
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterIntakeTest {

    @Test
    fun recognizesBottledWaterNames() {
        assertTrue(WaterIntake.isWaterName("矿泉水"))
        assertTrue(WaterIntake.isWaterName("农夫山泉饮用水", null))
        assertTrue(WaterIntake.isWaterName("苏打水"))
        assertTrue(WaterIntake.isWaterName("水"))
        assertTrue(WaterIntake.isWaterName("某品牌", "纯净水"))
        assertTrue(WaterIntake.isWaterName("农夫山泉饮用天然水"))
        assertTrue(WaterIntake.isWaterName("一杯水"))
    }

    @Test
    fun doesNotTreatWaterCookedDishesOrFruitAsWater() {
        assertFalse(WaterIntake.isWaterName("水煮鱼"))
        assertFalse(WaterIntake.isWaterName("水果沙拉"))
        assertFalse(WaterIntake.isWaterName("水煮牛肉"))
        assertFalse(WaterIntake.isWaterName("西瓜"))
    }

    @Test
    fun honeyWaterAndLightTeaCountAsHydrationButAreNotPureWater() {
        assertFalse(WaterIntake.isWaterName("蜂蜜水"))
        assertFalse(WaterIntake.isWaterName("柠檬水"))
        assertFalse(WaterIntake.isWaterName("淡茶"))
        assertTrue(WaterIntake.countsAsHydration("蜂蜜水"))
        assertTrue(WaterIntake.countsAsHydration("一杯柠檬水"))
        assertTrue(WaterIntake.countsAsHydration("淡茶"))
        assertTrue(WaterIntake.countsAsHydration("无糖绿茶"))
    }

    @Test
    fun hydratingTagFromAiCountsEvenWithoutLocalNameMatch() {
        assertTrue(
            WaterIntake.countsAsHydration(
                "温杯草本冲剂",
                tags = listOf(MealFoodTags.HYDRATING)
            )
        )
    }

    @Test
    fun milkyCoffeeJuiceSoupDoNotCountAsHydration() {
        assertFalse(WaterIntake.countsAsHydration("珍珠奶茶"))
        assertFalse(WaterIntake.countsAsHydration("果茶"))
        assertFalse(WaterIntake.countsAsHydration("拿铁咖啡"))
        assertFalse(WaterIntake.countsAsHydration("橙汁"))
        assertFalse(WaterIntake.countsAsHydration("番茄汤"))
        assertFalse(WaterIntake.countsAsHydration("小米粥"))
        assertFalse(WaterIntake.countsAsHydration("豆浆"))
        // 奶茶等硬排除优先于 AI 误标
        assertFalse(
            WaterIntake.countsAsHydration(
                "珍珠奶茶",
                tags = listOf(MealFoodTags.HYDRATING)
            )
        )
    }

    @Test
    fun teaNamedSolidsAreNotHydrationByLocalFallback() {
        assertFalse(WaterIntake.countsAsHydration("绿茶饼干"))
        assertFalse(WaterIntake.countsAsHydration("红茶蛋糕"))
        // AI 明确标了 hydrating 时仍可信（罕见固态误标由提示词约束）
        assertTrue(
            WaterIntake.countsAsHydration(
                "温杯草本",
                tags = listOf(MealFoodTags.HYDRATING)
            )
        )
    }

    @Test
    fun soupWordDoesNotBlockExplicitHydratingTag() {
        assertTrue(
            WaterIntake.countsAsHydration(
                "柠檬水汤",
                tags = listOf(MealFoodTags.HYDRATING)
            )
        )
    }
}
