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
    fun `隐私说明写明照片、提问、饮食记录和记忆摘要都会发出去`() {
        listOf("保存在本机", "拍的照片", "你的提问", "饮食记录", "记忆摘要", "AI 服务商").forEach {
            assertTrue(it, PRIVACY_FOOTNOTE.contains(it))
        }
    }

    @Test
    fun `记忆入口有待确认的版本时优先提示`() {
        assertEquals("记住你的健康状况、饮食目标与忌口", memoryEntrySubtitle(0, 0))
        assertEquals("已记住 6 条 · 点此查看修改", memoryEntrySubtitle(6, 0))
        assertEquals("已记住 6 条 · 2 处说法不一样，等你确认", memoryEntrySubtitle(6, 2))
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
