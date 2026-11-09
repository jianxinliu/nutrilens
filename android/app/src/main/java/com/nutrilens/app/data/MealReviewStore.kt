package com.nutrilens.app.data

import android.content.Context
import java.io.File

/** 一条已生成的点评：文本、生成时的缓存键和生成时间。 */
data class StoredReview(val text: String, val signature: String, val createdAt: Long)

/**
 * 餐食点评的本地缓存。
 *
 * 点评是「可由记录重新生成」的派生数据，因此放在 filesDir 下的独立文本文件里，
 * 不新增 Room 表；缓存键不一致时视为过期，重新生成即可。
 * 生成一次要花 AI 调用费用，所以备份时会一并打包按天点评（见 [com.nutrilens.app.data.Backup]），
 * 恢复后仍是按缓存键判断是否可用。
 *
 * 用纯文本而不是 JSON：单测跑在 JVM 上，Android 自带的 org.json 是空实现，
 * 而点评内容本身也只是几行文字，没必要为它引入序列化依赖。
 * 格式为「签名\n生成时间\n正文」。
 */
class MealReviewStore(private val dir: File) {

    constructor(context: Context) : this(File(context.filesDir, "meal_reviews"))

    fun loadMeal(mealId: Long, signature: String? = null): StoredReview? =
        load(file("meal_$mealId.txt"), signature)

    fun saveMeal(mealId: Long, review: StoredReview) = write(file("meal_$mealId.txt"), review)

    fun deleteMeal(mealId: Long) {
        file("meal_$mealId.txt").delete()
    }

    fun loadDay(dateKey: String, signature: String? = null): StoredReview? =
        load(file("day_$dateKey.txt"), signature)

    fun saveDay(dateKey: String, review: StoredReview) = write(file("day_$dateKey.txt"), review)

    fun deleteDay(dateKey: String) {
        file("day_$dateKey.txt").delete()
    }

    /**
     * 全部按天点评（日期键 → 内容），供备份导出使用。
     * 点评本身是 AI 生成的内容、重新生成要花调用费用，换机时值得跟着记录一起带走。
     */
    fun allDays(): Map<String, StoredReview> {
        val files = dir.listFiles() ?: return emptyMap()
        return files.asSequence()
            .filter { it.isFile && it.name.startsWith(DAY_PREFIX) && it.name.endsWith(".txt") }
            .mapNotNull { f ->
                val key = f.name.removePrefix(DAY_PREFIX).removeSuffix(".txt")
                load(f, null)?.let { key to it }
            }
            .toMap()
    }

    private companion object {
        const val DAY_PREFIX = "day_"
    }

    private fun file(name: String): File = File(dir, name)

    private fun load(target: File, signature: String?): StoredReview? {
        if (!target.isFile) return null
        return runCatching {
            val raw = target.readText()
            val firstBreak = raw.indexOf('\n')
            val secondBreak = if (firstBreak < 0) -1 else raw.indexOf('\n', firstBreak + 1)
            if (secondBreak < 0) return@runCatching null
            val stored = StoredReview(
                text = raw.substring(secondBreak + 1).takeIf { it.isNotBlank() } ?: return@runCatching null,
                signature = raw.substring(0, firstBreak),
                createdAt = raw.substring(firstBreak + 1, secondBreak).toLongOrNull()
                    ?: return@runCatching null
            )
            if (signature != null && stored.signature != signature) null else stored
        }.getOrNull()
    }

    private fun write(target: File, review: StoredReview) {
        require(review.text.isNotBlank()) { "AI 点评内容不能为空" }
        check(dir.exists() || dir.mkdirs()) { "无法创建点评缓存目录：${dir.absolutePath}" }
        val body = buildString {
            append(review.signature).append('\n')
            append(review.createdAt).append('\n')
            append(review.text)
        }
        // 先写临时文件再改名，避免生成过程中退出留下半截内容。
        val tmp = File(dir, target.name + ".tmp")
        tmp.writeText(body)
        if (!tmp.renameTo(target)) {
            target.writeText(body)
            check(tmp.delete() || !tmp.exists()) { "无法清理点评缓存临时文件：${tmp.name}" }
        }
    }
}
