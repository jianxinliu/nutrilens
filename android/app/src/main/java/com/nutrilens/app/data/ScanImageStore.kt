package com.nutrilens.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * 识别所用原图的本地存储。
 * - 营养成分表结果随历史记录永久保存在 filesDir/scans/，删除记录时一并删除；
 * - 配料表结果暂不进历史，只在 cacheDir 保留最近一张（文件名带时间戳）。
 * 保存的是送去识别的那张图（已按 EXIF 转正、长边不超过 2400px），JPEG 质量 92。
 */
class ScanImageStore(private val context: Context) {

    private val dir: File get() = File(context.filesDir, "scans").apply { mkdirs() }
    private val mealDir: File get() = File(context.filesDir, "meals").apply { mkdirs() }

    fun saveForHistory(bitmap: Bitmap): String? =
        write(bitmap, File(dir, "scan_${System.currentTimeMillis()}.jpg"))

    /** Keep meal photos separate from scan history until their meal records are deleted. */
    fun saveForMeal(bitmap: Bitmap): String? =
        write(bitmap, File(mealDir, "meal_${System.currentTimeMillis()}.jpg"))

    /** 每次用新文件名，避免界面仍按旧路径缓存图片；旧的一并清掉。 */
    fun saveLatestIngredient(bitmap: Bitmap): String? {
        context.cacheDir.listFiles { f -> f.name.startsWith("ingredient_") }?.forEach { it.delete() }
        return write(bitmap, File(context.cacheDir, "ingredient_${System.currentTimeMillis()}.jpg"))
    }

    fun delete(path: String?) {
        // imagePath 可能是换行拼接的多图；逐条删。
        ImagePaths.parse(path).forEach { p -> runCatching { File(p).delete() } }
    }

    /** 把一组位图依次落盘，返回成功写出的绝对路径（失败的跳过）。 */
    fun saveAllForHistory(bitmaps: List<Bitmap>): List<String> =
        bitmaps.mapNotNull { saveForHistory(it) }

    fun saveAllForMeal(bitmaps: List<Bitmap>): List<String> =
        bitmaps.mapNotNull { saveForMeal(it) }

    fun clearHistoryImages() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun write(bitmap: Bitmap, file: File): String? = runCatching {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        file.absolutePath
    }.getOrNull()

    companion object {
        /** 按目标长边解码（缩略图/全屏查看），避免一次性加载大图。 */
        fun decode(path: String, maxSide: Int): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
}
