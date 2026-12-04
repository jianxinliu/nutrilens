package com.nutrilens.app.ui.screens

import com.nutrilens.engine.BodyMetricKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCopyTest {

    @Test
    fun `AI 不可用时的提示不含文件名和编译术语`() {
        val text = aiStatusText(configured = false)

        assertTrue(text.contains("联系帮你安装的人"))
        listOf("dev.properties", "Key", "编译", "release", "debug").forEach {
            assertFalse(it, text.contains(it, ignoreCase = true))
        }
    }

    @Test
    fun `页脚说明图片和咨询内容都会发出去`() {
        listOf("只留本机", "拍照识别的图片", "咨询的文字与图片", "AI 服务商").forEach {
            assertTrue(it, PRIVACY_FOOTNOTE.contains(it))
        }
    }

    @Test
    fun `身体指标输入框标签都带单位`() {
        BodyMetricKind.entries.forEach {
            assertTrue(it.key, valueFieldLabel(it).endsWith("（${it.unit}）"))
        }
        assertEquals("收缩压（mmHg）", valueFieldLabel(BodyMetricKind.BLOOD_PRESSURE))
        assertEquals("舒张压（mmHg）", secondFieldLabel(BodyMetricKind.BLOOD_PRESSURE))
    }
}
