package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenBackStackTest {

    @Test
    fun `逐级返回按进入顺序回退`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.RESULT)

        assertEquals(Screen.SCAN, stack.pop())
        assertEquals(Screen.HOME, stack.pop())
        assertNull(stack.pop())
    }

    @Test
    fun `结果页进 AI 设置后返回到结果页`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.RESULT)
        stack.record(Screen.RESULT, Screen.AI_SETTINGS)

        assertEquals(Screen.RESULT, stack.pop())
    }

    @Test
    fun `记录页打开历史结果后返回到记录页`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HISTORY, Screen.PRODUCT_RESULT)

        assertEquals(Screen.HISTORY, stack.pop())
    }

    @Test
    fun `结果页打开添加剂百科后返回到结果页`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.INGREDIENT_RESULT)
        stack.record(Screen.INGREDIENT_RESULT, Screen.ADDITIVES)

        assertEquals(Screen.INGREDIENT_RESULT, stack.pop())
    }

    @Test
    fun `切到底部 tab 根页面时清空返回栈`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.RESULT)
        stack.record(Screen.RESULT, Screen.MEAL)

        assertNull(stack.pop())
    }

    @Test
    fun `回到栈顶页时弹栈而不是压入重复项`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.RESULT)
        // 结果页「重新拍照」：目标页正是栈顶的扫描页
        stack.record(Screen.RESULT, Screen.SCAN)

        assertEquals(Screen.HOME, stack.pop())
        assertNull(stack.pop())
    }

    @Test
    fun `替换当前页不留返回记录`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.SCAN)
        stack.record(Screen.SCAN, Screen.RESULT, replace = true)

        assertNull(stack.pop())
    }

    @Test
    fun `同一页面之间不记录`() {
        val stack = ScreenBackStack()
        stack.record(Screen.HOME, Screen.HOME)

        assertNull(stack.pop())
    }
}
