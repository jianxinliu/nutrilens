package com.nutrilens.app.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 回归 M3：被 max_tokens 截断或缺少结束标记时必须向上报告截断，不能当成完整回答。 */
class StreamTruncatedTest {

    @Test
    fun `finish reason length is truncated`() {
        assertTrue(StreamGuard.isTruncated("length", sawDone = true))
    }

    @Test
    fun `normal stop with done marker is complete`() {
        assertFalse(StreamGuard.isTruncated("stop", sawDone = true))
    }

    @Test
    fun `missing done marker is truncated`() {
        assertTrue(StreamGuard.isTruncated("stop", sawDone = false))
    }

    @Test
    fun `empty finish reason without done marker is truncated`() {
        assertTrue(StreamGuard.isTruncated("", sawDone = false))
    }
}
