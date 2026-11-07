package com.nutrilens.app.data

/**
 * 把多张本地图片路径塞进现有的单个 TEXT 字段（history/meal.imagePath），
 * 避免再做 Room 迁移。旧数据仍是单行绝对路径，也能读。
 */
object ImagePaths {
    private const val SEP = "\n"

    /** 拆成有序路径列表；空白、空行忽略。null/blank → 空列表。 */
    fun parse(stored: String?): List<String> =
        stored
            ?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()

    /** 多路径用换行拼接；空列表 → null（与旧「无图」语义一致）。 */
    fun join(paths: Collection<String>): String? {
        val cleaned = paths.map { it.trim() }.filter { it.isNotEmpty() }
        return cleaned.takeIf { it.isNotEmpty() }?.joinToString(SEP)
    }

    /** 列表第一张，兼容只认单图的调用方。 */
    fun primary(stored: String?): String? = parse(stored).firstOrNull()
}
