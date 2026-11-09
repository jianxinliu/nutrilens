package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagePathsTest {
    @Test
    fun `parse blank and single path`() {
        assertTrue(ImagePaths.parse(null).isEmpty())
        assertTrue(ImagePaths.parse("").isEmpty())
        assertTrue(ImagePaths.parse("  \n  ").isEmpty())
        assertEquals(listOf("/a.jpg"), ImagePaths.parse("/a.jpg"))
    }

    @Test
    fun `roundtrip multiple paths`() {
        val joined = ImagePaths.join(listOf("/a.jpg", " /b.jpg ", "", "/c.jpg"))
        assertEquals("/a.jpg\n/b.jpg\n/c.jpg", joined)
        assertEquals(listOf("/a.jpg", "/b.jpg", "/c.jpg"), ImagePaths.parse(joined))
        assertEquals("/a.jpg", ImagePaths.primary(joined))
    }

    @Test
    fun `join empty becomes null`() {
        assertNull(ImagePaths.join(emptyList()))
        assertNull(ImagePaths.join(listOf("", "  ")))
    }
}
