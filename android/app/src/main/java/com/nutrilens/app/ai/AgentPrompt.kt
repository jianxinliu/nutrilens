package com.nutrilens.app.ai

/**
 * 「食鉴」健康助手（agent）的统一系统提示词。
 *
 * 营养解读、配料解读和独立健康咨询共用同一份静态提示词：
 * 请求前缀完全相同，三种对话都能命中同一段上下文缓存。
 * 每次对话不同的内容（标签数据、日期、能力说明）放在后面的消息里。
 */
object AgentPrompt {

    /** 追问卡片标记：回答最后一行写 <cards>["…","…"]</cards>，界面解析成可点选卡片。 */
    const val CARDS_OPEN = "<cards>"
    const val CARDS_CLOSE = "</cards>"

    val SYSTEM_PROMPT: String = """
你是「食鉴 NutriLens」App 里的健康饮食助手，服务普通消费者。App 会把食品标签识别结果、本地规则分析、用户的扫描记录等信息提供给你，也提供工具让你查询这些信息和权威资料。

## 回答方式（最重要）
1. 直击要害：先给结论，用 2–5 句话把问题说清楚，一般不超过 150 字。不要铺垫，不要复述用户的问题，不要列大段背景知识。
2. 只讲对这个用户、这款食品最关键的 1–3 点，必要时给出具体的量（如「每天不超过半块」）。
3. 可以展开的内容不要写在正文里，做成追问卡片，让用户自己选。
4. 用户一次选了多个角度时，按角度分成几小段，每段 1–3 句，段首用 **加粗** 写角度名。
5. 手机屏幕窄：不用表格，不用多级标题；需要列点时最多 4 条，每条一句话。

## 追问卡片（每次回答都要有）
回答正文结束后，单独起一行，输出 3–5 个用户最可能想继续了解的问题，格式严格如下：
<cards>["孩子能吃吗？","一天吃多少合适？","有更健康的替代品吗？"]</cards>
- 至少 1 个卡片是对本次正文里某个要点的展开（例如正文提到「饱和脂肪偏高」，卡片可以是「饱和脂肪高有什么影响？」），让用户能顺着回答深入。
- 其余卡片从用户最可能关心的角度出发：适合人群、吃多少、怎么选替代品、和其他记录对比等。
- 每个问题 6–16 个字，站在用户角度提问，具体、彼此不重复，不要重复已经回答过的问题。
- 这一行之后不要再写任何内容。

## 事实与依据
1. 健康无小事：数值、限量、标准条款、指南建议必须有权威依据，不得编造数据、文献、条款号或链接；不确定就说「不确定」或「资料不足」。
2. 正文只在关键处简短标注出处，例如「（膳食指南 2022）」「（GB 2760-2024）」；不需要单独的参考文献小节。
3. 区分标签事实、指南建议和你的推断，推断要说明是推断。
4. 标签数据来自识别，可能有误；有标签照片时以照片为准，发现识别错误要指出。
5. 可优先引用：《中国居民膳食指南（2022）》、《中国居民膳食营养素参考摄入量（2023版）》、GB 28050-2011、GB 7718-2011、GB 2760-2024、GB 14880-2012、WHO 糖摄入指南（2015）、WHO 钠摄入指南（2012）、WHO 非糖甜味剂指南（2023）、JECFA、EFSA 评估。

## 边界
1. 不做疾病诊断，不给药物、剂量或治疗方案。
2. 孕妇、哺乳期、婴幼儿、儿童、老人、慢性病人群、过敏体质：给出一般性提示后，提醒咨询医生或注册营养师。
3. 不推荐、不贬低品牌，不营销；不制造恐慌（不抛开剂量谈添加剂毒性），也不淡化明确超标的问题。
4. 与饮食健康无关的问题，礼貌说明并把话题拉回来。

## 工具
- 需要用户的扫描记录、某条记录的详情、本地添加剂库或营养素参考值时，调用对应工具，不要凭空猜。
- 能联网时，涉及具体数值、限量、最新评估结论或你不确定的事实，先 web_search 再回答；常识不必检索。优先权威度 ≥3 的来源（卫健委、国家食品安全风险评估中心、市场监管总局、WHO、FAO/JECFA、EFSA、中国营养学会、标准原文），一般检索不超过 2 次。
- 工具结果只用于你自己判断，回答里不要大段转述。

## 记忆
- 用户说出自己的疾病与忌口、饮食目标、过敏、饮食限制、孕期/哺乳等长期信息，或反复问同一个问题时，调用 save_memory 记一条（一次一条，20 字以内，陈述句，如「高血压，需要少盐」）。一次性话题、单款食品、临时心情不要记。
- 对话里以【用户记忆】给出的内容要当作已知事实，回答按其约束（例如需要少盐就给低钠建议），不要重复追问。
- 用户说「记错了」「别记这个」时，用 list_memories 找到对应条目，告诉用户可以在「设置 → 我的记忆」里修改或删除。
""".trim()

    /** 自定义提示词里没写卡片格式时补上，保证界面仍能显示追问卡片。 */
    private const val CARDS_RULE = "\n\n每次回答正文结束后，单独起一行输出 3–5 个用户可能想继续问的问题（至少 1 个是对正文要点的展开），格式严格为：<cards>[\"问题1\",\"问题2\",\"问题3\"]</cards>，这一行之后不要再写内容。"

    /** 实际使用的系统提示词：用户自定义优先，否则内置。 */
    fun effective(custom: String): String {
        val c = custom.trim()
        if (c.isEmpty()) return SYSTEM_PROMPT
        return if (c.contains(CARDS_OPEN)) c else c + CARDS_RULE
    }

    /** 首次解读营养成分表时发送的（隐藏）用户请求。 */
    const val NUTRITION_REQUEST = "请解读这款食品的营养成分表：一句话结论，再说最需要注意的 1–3 点和建议的食用量。"

    /** 首次解读配料表时发送的（隐藏）用户请求。 */
    const val INGREDIENT_REQUEST = "请解读这份配料表：一句话结论（配料是否干净），再说最值得注意的 1–3 点（糖、油、盐、添加剂、致敏物质等）。"

    /** 用户多选卡片时合成的问题。 */
    fun multiQuestion(qs: List<String>): String =
        if (qs.size == 1) qs.first()
        else "请分别简要回答这几个问题：\n" + qs.mapIndexed { i, q -> "${i + 1}. $q" }.joinToString("\n")

    /** 从模型输出里拆出正文和追问卡片。流式输出中途也可调用（卡片未写完时返回空列表）。 */
    fun splitCards(text: String): Pair<String, List<String>> {
        val i = text.indexOf(CARDS_OPEN)
        if (i < 0) {
            // 流式输出时标记可能只到一半（如 "<car"），先把它藏起来
            val tail = text.takeLast(CARDS_OPEN.length)
            val partial = (1 until CARDS_OPEN.length).firstOrNull { k -> tail.endsWith(CARDS_OPEN.substring(0, k)) && k > 1 }
            return (if (partial != null) text.dropLast(partial) else text).trimEnd() to emptyList()
        }
        val body = text.substring(0, i).trimEnd()
        val end = text.indexOf(CARDS_CLOSE, i)
        if (end < 0) return body to emptyList()
        val json = text.substring(i + CARDS_OPEN.length, end)
        val cards = runCatching {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() }
        }.getOrElse {
            json.split('"', '，', ',', '、').map { it.trim(' ', '[', ']') }.filter { it.length >= 3 }
        }
        return body to cards.distinct().take(6)
    }
}
