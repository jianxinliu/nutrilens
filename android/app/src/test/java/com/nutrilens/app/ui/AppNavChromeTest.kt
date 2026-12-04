package com.nutrilens.app.ui

import com.nutrilens.app.vm.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavChromeTest {

    private val tabs = listOf(Screen.HOME, Screen.HISTORY, Screen.MEAL, Screen.CONSULT, Screen.SETTINGS)

    @Test
    fun `五个底部标签页都显示底栏，包括咨询`() {
        tabs.forEach { assertTrue("$it 应显示底栏", AppNavChrome.showBottomBar(it, imeVisible = false)) }
    }

    @Test
    fun `键盘弹出时任何页面都收起底栏`() {
        Screen.entries.forEach { assertFalse("$it 键盘弹出时不应显示底栏", AppNavChrome.showBottomBar(it, imeVisible = true)) }
    }

    @Test
    fun `二级页和相机页不显示底栏`() {
        (Screen.entries - tabs.toSet()).forEach {
            assertFalse("$it 不应显示底栏", AppNavChrome.showBottomBar(it, imeVisible = false))
        }
    }

    @Test
    fun `咨询作为底部标签不显示返回箭头，咨询二级页仍显示`() {
        assertFalse(AppNavChrome.showBackArrow(Screen.CONSULT))
        assertTrue(AppNavChrome.showBackArrow(Screen.AI))
    }

    @Test
    fun `底栏显示与返回箭头互斥`() {
        Screen.entries.forEach {
            assertEquals("$it", AppNavChrome.showBottomBar(it, imeVisible = false), !AppNavChrome.showBackArrow(it))
        }
    }

    @Test
    fun `两个相机页都铺满整个窗口`() {
        assertTrue(AppNavChrome.isFullBleed(Screen.SCAN))
        assertTrue(AppNavChrome.isFullBleed(Screen.MEAL_SCAN))
        (Screen.entries - setOf(Screen.SCAN, Screen.MEAL_SCAN)).forEach {
            assertFalse("$it 不应铺满", AppNavChrome.isFullBleed(it))
        }
    }

    @Test
    fun `拍餐和餐食编辑归在饮食标签下`() {
        assertTrue(AppNavChrome.isTabSelected(Screen.MEAL, Screen.MEAL))
        assertTrue(AppNavChrome.isTabSelected(Screen.MEAL, Screen.MEAL_SCAN))
        assertTrue(AppNavChrome.isTabSelected(Screen.MEAL, Screen.MEAL_CONFIRM))
        assertFalse(AppNavChrome.isTabSelected(Screen.HOME, Screen.MEAL_SCAN))
        assertTrue(AppNavChrome.isTabSelected(Screen.CONSULT, Screen.CONSULT))
        assertFalse(AppNavChrome.isTabSelected(Screen.CONSULT, Screen.AI))
    }
}
