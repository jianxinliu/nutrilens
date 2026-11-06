package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolPolicyTest {

    @Test
    fun `rounds below limit are normal`() {
        assertEquals(ToolPolicy.Access.NORMAL, ToolPolicy.access(useTools = true, round = 0))
        assertEquals(ToolPolicy.Access.NORMAL, ToolPolicy.access(useTools = true, round = 3))
    }

    @Test
    fun `round at limit disables tool choice but still offers definitions`() {
        assertEquals(ToolPolicy.Access.DISABLED, ToolPolicy.access(useTools = true, round = 4))
    }

    @Test
    fun `rounds beyond limit are unavailable so loop must stop`() {
        assertEquals(ToolPolicy.Access.UNAVAILABLE, ToolPolicy.access(useTools = true, round = 5))
        assertEquals(ToolPolicy.Access.UNAVAILABLE, ToolPolicy.access(useTools = true, round = 99))
    }

    @Test
    fun `no tools at all is unavailable`() {
        assertEquals(ToolPolicy.Access.UNAVAILABLE, ToolPolicy.access(useTools = false, round = 0))
    }

    @Test
    fun `unavailable round never executes a tool`() {
        assertNull(
            ToolPolicy.decide(
                access = ToolPolicy.Access.UNAVAILABLE,
                name = "web_search",
                allowed = setOf("web_search"),
                localHandles = false
            )
        )
    }

    @Test
    fun `tool not offered in this request is refused`() {
        // 例如联网搜索开关关闭时模型仍请求 web_search
        assertEquals(
            ToolPolicy.Run.REFUSE,
            ToolPolicy.decide(
                access = ToolPolicy.Access.NORMAL,
                name = "web_search",
                allowed = setOf("list_scans"),
                localHandles = false
            )
        )
    }

    @Test
    fun `local tools run locally and remote tools run through the network`() {
        assertEquals(
            ToolPolicy.Run.LOCAL,
            ToolPolicy.decide(ToolPolicy.Access.NORMAL, "list_scans", setOf("list_scans"), localHandles = true)
        )
        assertEquals(
            ToolPolicy.Run.REMOTE,
            ToolPolicy.decide(ToolPolicy.Access.NORMAL, "fetch_url", setOf("fetch_url"), localHandles = false)
        )
    }

    @Test
    fun `refused tool has a readable message`() {
        val message = ToolPolicy.unavailableMessage("web_search")
        assertTrue(message.contains("web_search"))
        assertTrue(message.contains("不可用"))
    }
}
