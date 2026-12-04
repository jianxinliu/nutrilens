package com.nutrilens.app.vm

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteGuardTest {

    @Test
    fun `写入成功时保持安静`() = runBlocking {
        val failures = mutableListOf<Throwable>()
        var written = false

        val ok = guardedWrite(onFailure = { failures += it }) { written = true }

        assertTrue(ok)
        assertTrue(written)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun `写入失败时回调一次并带上原因`() = runBlocking {
        val failures = mutableListOf<Throwable>()
        val cause = IllegalStateException("disk full")

        val ok = guardedWrite(onFailure = { failures += it }) { throw cause }

        assertFalse(ok)
        assertEquals(1, failures.size)
        assertSame(cause, failures.single())
    }

    @Test
    fun `协程取消不当作写入失败`() {
        val failures = mutableListOf<Throwable>()

        assertThrows(CancellationException::class.java) {
            runBlocking { guardedWrite(onFailure = { failures += it }) { throw CancellationException("cancel") } }
        }
        assertTrue(failures.isEmpty())
    }
}
