package com.nutrilens.app.data

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupInputTest {
    @Test
    fun readArchiveBytesReadsWithinLimit() {
        val expected = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(expected, Backup.readArchiveBytes(ByteArrayInputStream(expected), limit = 4))
    }

    @Test
    fun readArchiveBytesRejectsInputOverLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            Backup.readArchiveBytes(ByteArrayInputStream(byteArrayOf(1, 2, 3)), limit = 2)
        }
    }

    @Test
    fun peekCountsRejectsOversizedZipEntry() {
        val archive = ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write(ByteArray(20 * 1024 * 1024 + 1))
                zip.closeEntry()
            }
            output.toByteArray()
        }
        assertThrows(IllegalArgumentException::class.java) { Backup.peekCounts(archive) }
    }
}
