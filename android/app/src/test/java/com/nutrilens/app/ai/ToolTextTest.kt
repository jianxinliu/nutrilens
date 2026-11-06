package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolTextTest {

    @Test
    fun cleanText_stripsHighlightTags() {
        assertEquals("粉皮的热量", ToolText.cleanText("<em>粉皮</em>的热量"))
    }

    @Test
    fun cleanText_decodesEntitiesAndCollapsesSpace() {
        assertEquals("A & B · 100g", ToolText.cleanText("A &amp; B&nbsp;·&#32;100g"))
        assertEquals("钙 < 钠 > 钾", ToolText.cleanText("钙 &lt; 钠 &gt; 钾"))
    }

    @Test
    fun cleanText_dropsScriptAndTableMarkup() {
        assertEquals("营养成分 能量", ToolText.cleanText("<script>x()</script>营养成分<table><tr><td>能量</td></tr></table>"))
    }

    @Test
    fun usableUrl_requiresAbsoluteHttpHost() {
        assertTrue(ToolText.isUsableUrl("https://www.msdmanuals.cn/home/xyz"))
        assertTrue(ToolText.isUsableUrl("http://who.int/news"))
        assertFalse(ToolText.isUsableUrl("/redirect?u=1"))
        assertFalse(ToolText.isUsableUrl("javascript:void(0)"))
        assertFalse(ToolText.isUsableUrl("https://localhost"))
    }

    @Test
    fun clipWithNotice_keepsShortText() {
        assertEquals("短文", ToolText.clipWithNotice("短文", 100))
    }

    @Test
    fun clipWithNotice_appendsExplicitNotice() {
        val raw = "配料".repeat(200)
        val out = ToolText.clipWithNotice(raw, 40)
        assertTrue(out.startsWith("配料".repeat(20).take(40).trimEnd()) || out.startsWith(raw.take(40).trimEnd()))
        assertTrue(out.contains("已截断"))
        assertTrue(out.contains("共 ${raw.length} 字"))
        assertTrue(out.contains("前 40 字"))
        assertTrue(out.contains("后续内容未提供"))
        assertFalse(out.contains("指定范围"))
    }
}

class ToolTextDisplayTitleTest {
    @Test
    fun dateOnlyTitle_fallsBackToSite() {
        assertEquals("European Food Safety Authority", ToolText.displayTitle("26 November 2026", "European Food Safety Authority"))
    }

    @Test
    fun latexFragmentIsStripped() {
        val t = ToolText.displayTitle("MINUTES OF THE \\(\\30^{\\text{th}}\\) PLENARY MEETING", "EFSA")
        assertFalse(t.contains("\\("))
        assertTrue(t.contains("MINUTES"))
    }

    @Test
    fun personListTitle_fallsBackToSite() {
        assertEquals("EFSA", ToolText.displayTitle("– Working Group Members: Gabriele Aquilina, Vasileios", "EFSA"))
    }

    @Test
    fun normalTitle_keepsAndTruncates() {
        assertEquals("BHT 的安全性评估", ToolText.displayTitle("BHT 的安全性评估", "EFSA"))
        assertTrue(ToolText.displayTitle("x".repeat(200), "EFSA").endsWith("…"))
    }
}
