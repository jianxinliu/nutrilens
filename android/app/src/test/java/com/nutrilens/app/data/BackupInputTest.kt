package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupInputTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `readArchive reads json and extracts images to temp dir`() {
        val archive = zip(
            "backup.json" to """{"format":"nutrilens-backup","version":1}""".toByteArray(),
            "images/scan_1.jpg" to byteArrayOf(1, 2, 3)
        )
        val parsed = Backup.readArchive(ByteArrayInputStream(archive), tmp.newFolder("unzipped"))

        assertEquals("""{"format":"nutrilens-backup","version":1}""", parsed.rootJson)
        assertEquals(3, parsed.images.getValue("scan_1.jpg").readBytes().size)
    }

    @Test
    fun `readArchive rejects oversized entry`() {
        val archive = zip("backup.json" to ByteArray(20 * 1024 * 1024 + 1))
        assertThrows(IllegalArgumentException::class.java) {
            Backup.readArchive(ByteArrayInputStream(archive), tmp.newFolder())
        }
    }

    @Test
    fun `readArchive rejects archive without backup json`() {
        val archive = zip("images/a.jpg" to byteArrayOf(1))
        assertThrows(IllegalArgumentException::class.java) {
            Backup.readArchive(ByteArrayInputStream(archive), tmp.newFolder())
        }
    }

    /**
     * H4 回归：旧实现导出后调用 peekCounts，归档超过 50 MB 就被判成导出失败，
     * 数据多的用户永远导不出完整备份。导出与导入现在都不再按归档体积拒绝。
     */
    @Test
    fun `backup larger than old 50mb archive cap round trips`() {
        // 40 张 1.3 MB 的原图，合计约 52 MB：单条远低于图片上限，但整包超过旧的归档上限
        val images = (0 until 40).map { i ->
            val file = tmp.newFile("img$i.jpg")
            val bytes = ByteArray(1_300 * 1024)
            Random(i.toLong()).nextBytes(bytes)
            file.writeBytes(bytes)
            Backup.ExportImage("img$i.jpg", file)
        }
        val data = Backup.ExportData(
            rootJson = """{"format":"nutrilens-backup","version":1}""",
            images = images,
            counts = Backup.ExportCounts(history = images.size)
        )
        val zipFile = tmp.newFile("out.zip")
        zipFile.outputStream().use { Backup.writeZip(data, it) }
        assertTrue(
            "归档应超过旧的 50 MB 上限，实际 ${zipFile.length()} 字节",
            zipFile.length() > 50L * 1024 * 1024
        )

        val parsed = Backup.readArchive(zipFile.inputStream(), tmp.newFolder("restored"))
        assertEquals(images.size, parsed.images.size)
        assertEquals(1_300L * 1024, parsed.images.getValue("img0.jpg").length())
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray =
        ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                entries.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            output.toByteArray()
        }

    @Test
    fun mergeReviewsKeepsOnlyNewerAndValidEntries() {
        val existing = mapOf("20261101" to StoredReview("旧点评", "s", 500L))
        val imported = listOf(
            // 本地已有更新的同一天点评：跳过
            Backup.ImportedReview("20261101", "s", 400L, "更旧的点评"),
            // 本地没有的日期：写入
            Backup.ImportedReview("20261102", "s2", 600L, "第二天"),
            // 日期键非法（可能是路径拼接）：丢弃
            Backup.ImportedReview("../evil", "s3", 700L, "不该写"),
            // 空正文：丢弃
            Backup.ImportedReview("20261103", "s4", 800L, "  ")
        )
        val merged = Backup.mergeReviews(imported, existing)
        assertEquals(listOf("20261102"), merged.map { it.dateKey })
    }

    @Test
    fun mergeReviewsWritesWhenLocalIsMissing() {
        val merged = Backup.mergeReviews(
            listOf(Backup.ImportedReview("20261105", "s", 100L, "内容")),
            emptyMap()
        )
        assertEquals(1, merged.size)
        assertEquals("内容", merged.first().text)
    }

    @Test
    fun sampleFlagAcceptsBooleanAndLegacyNumbers() {
        assertTrue(isSampleFlag(true))
        assertTrue(isSampleFlag(1))
        assertFalse(isSampleFlag(false))
        assertFalse(isSampleFlag(0))
        assertFalse(isSampleFlag(null))
    }
}
