package com.nutrilens.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextRecordDialogTest {

    private val typed = TextRecordDialog(open = true, text = "喝了一杯水")

    @Test
    fun `自己提交的识别成功后关掉并清空，同一段话不会被再提交一次`() {
        val waiting = typed.submitted().afterRecognition(recognizing = true, error = null)
        assertEquals(typed.submitted(), waiting)
        assertEquals(TextRecordDialog(), waiting.afterRecognition(recognizing = false, error = null))
    }

    @Test
    fun `自己提交的识别失败后留着文字并显示原因`() {
        val failed = typed.submitted().afterRecognition(recognizing = false, error = "餐食识别失败：超时")
        assertEquals(typed.copy(submittedHere = true), failed)
        assertEquals("餐食识别失败：超时", failed.errorToShow("餐食识别失败：超时"))
    }

    @Test
    fun `别处发起的识别不打开也不改动这个弹窗`() {
        // 拍照识别进行中回到这一页
        val closed = TextRecordDialog()
        assertEquals(closed, closed.afterRecognition(recognizing = true, error = null))
        assertEquals(closed, closed.afterRecognition(recognizing = false, error = null))
        // 写了一半还没提交
        assertEquals(typed, typed.afterRecognition(recognizing = false, error = null))
    }

    @Test
    fun `另一个入口留下的报错不显示在这里`() {
        assertNull(typed.errorToShow("餐食识别失败：超时"))
        assertNull(typed.submitted().errorToShow(null))
        assertNull(typed.submitted().errorToShow(" "))
    }

    @Test
    fun `界面重建后状态原样恢复`() {
        val state = typed.submitted()
        val saved = listOf(state.open, state.text, state.awaiting, state.submittedHere)
        assertEquals(state, TextRecordDialog.Saver.restore(saved))
    }
}
