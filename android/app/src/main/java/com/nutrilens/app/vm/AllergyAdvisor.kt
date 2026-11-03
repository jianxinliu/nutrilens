package com.nutrilens.app.vm

/**
 * 根据用户记忆里的「过敏 / 忌口」内容，判断某个食物是否需要提醒。
 *
 * 纯本地规则、不调用模型。记忆文本是自然语言（如「对花生过敏」「避开：牛奶、鸡蛋」
 * 「不吃肉」），这里做轻量关键词抽取后与食物名做包含匹配。宁可少报，避免误报：
 * 关键词长度 < 2 或与食物名互相包含但不构成子串关系时不提示。
 */
internal object AllergyAdvisor {

    /** 语气/介词等噪声词，抽关键词前先剔除。 */
    private val NOISE = listOf(
        "对", "过敏", "不耐受", "不能吃", "不可以吃", "不吃", "忌口", "忌", "少吃", "避免",
        "讨厌", "不喜欢", "饮食：", "饮食:", "避开：", "避开:", "乳糖"
    )

    private val VEGETARIAN_HINTS = listOf("素食", "吃素", "不吃肉", "避免肉", "不吃荤", "全素")
    private val MEAT_CATEGORY = "肉蛋水产"

    /** 返回命中原因，未命中返回 null。 */
    fun hitReason(foodName: String, category: String, memos: List<String>): String? {
        val name = foodName.trim()
        if (name.isEmpty()) return null
        if (memos.isEmpty()) return null

        if (category == MEAT_CATEGORY && memos.any { memo -> VEGETARIAN_HINTS.any { memo.contains(it) } }) {
            return "你记录过素食/不吃肉"
        }

        for (memo in memos) {
            for (keyword in keywordsOf(memo)) {
                if (keyword.length >= 2 && (name.contains(keyword) || keyword.contains(name))) {
                    return "忌口/过敏：$keyword"
                }
            }
        }
        return null
    }

    private fun keywordsOf(memo: String): List<String> {
        var text = memo
        for (word in NOISE) text = text.replace(word, "")
        return text.split(',', '，', '、', '/', ';', '；', '和', '及', ' ', '\n')
            .map { it.trim() }
            .filter { it.length >= 2 }
    }
}
