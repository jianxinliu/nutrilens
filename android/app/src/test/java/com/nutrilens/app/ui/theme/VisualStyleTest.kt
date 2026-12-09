package com.nutrilens.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class VisualStyleTest {

    @Test
    fun `fromKey 正常解析三套风格并对非法值回落到温润便当`() {
        assertEquals(VisualStyle.BENTO, VisualStyle.fromKey("bento"))
        assertEquals(VisualStyle.AURORA, VisualStyle.fromKey("aurora"))
        assertEquals(VisualStyle.NEO, VisualStyle.fromKey("neo"))
        assertEquals(VisualStyle.BENTO, VisualStyle.fromKey(null))
        assertEquals(VisualStyle.BENTO, VisualStyle.fromKey(""))
        assertEquals(VisualStyle.BENTO, VisualStyle.fromKey("unknown"))
    }

    @Test
    fun `LauncherIconManager 在跟随开启时映射三套风格关闭时固定默认图标`() {
        assertEquals(LauncherIconManager.ALIAS_BENTO, LauncherIconManager.aliasNameFor(VisualStyle.BENTO, true))
        assertEquals(LauncherIconManager.ALIAS_AURORA, LauncherIconManager.aliasNameFor(VisualStyle.AURORA, true))
        assertEquals(LauncherIconManager.ALIAS_NEO, LauncherIconManager.aliasNameFor(VisualStyle.NEO, true))
        assertEquals(LauncherIconManager.ALIAS_BENTO, LauncherIconManager.aliasNameFor(VisualStyle.AURORA, false))
        assertEquals(LauncherIconManager.ALIAS_BENTO, LauncherIconManager.aliasNameFor(VisualStyle.NEO, false))
    }
}
