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
}
