package com.nutrilens.app.vm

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
}
