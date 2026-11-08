package com.nutrilens.app.ai

import com.nutrilens.app.data.HistoryDao
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.MealDao
import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.app.data.WaterDao
import com.nutrilens.app.vm.MealDietQuery
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.DietGroupRules
import com.nutrilens.engine.MemoryEntry
import com.nutrilens.engine.NUTRIENTS
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App 提供给模型的本地工具：模型需要用户数据或本地知识库时自己去取，
 * 不必把所有记录一次性塞进上下文（省 token）。结果都是精简文本。
 */
class AgentTools(
    private val historyDao: HistoryDao,
    private val memoryRepo: com.nutrilens.app.data.MemoryRepository? = null,
    /** 模型想记住一条用户信息时回调给界面，由界面请用户确认（5 秒内可撤销）。 */
    private val onMemoryCandidate: ((category: String, content: String) -> Unit)? = null,
    /** 咨询历史（只读，用于 list_consults / get_consult）。 */
    private val consultDao: com.nutrilens.app.data.ConsultSessionDao? = null,
    /** AI 补充的食品标准（写入本地库）。 */
    private val customStandardDao: com.nutrilens.app.data.CustomStandardDao? = null,
    /** 餐食记录（只读，用于 list_meals / get_day_diet）。 */
    private val mealDao: MealDao? = null,
    /** 饮水记录（只读，与餐食一起按日汇总）。 */
    private val waterDao: WaterDao? = null,
    /**
     * 写操作（删除/改写记忆、写入标准）执行前请用户确认；返回 false 表示拒绝。
     * 未提供该回调时一律按拒绝处理——工具结果里可能混入网页正文，不能让它直接改本地数据。
     */
    private val onConfirmWrite: (suspend (title: String, detail: String) -> Boolean)? = null
) {

    private val allSpecs: JSONArray = JSONArray()
        .put(fn("list_scans", "列出用户最近的食品扫描记录（营养成分表/配料表），含编号、日期、名称、本地评级和关键数值。用户问到自己吃过/扫过的东西、要比较几款食品、或想整体看饮食时使用。",
            JSONObject().put("limit", prop("integer", "返回条数，默认 10，最多 30"))
                .put("kind", prop("string", "nutrition | ingredients | all，默认 all"))))
        .put(fn("get_scan", "读取某条扫描记录的完整标签文字（营养成分或配料）。先用 list_scans 拿到编号。",
            JSONObject().put("id", prop("integer", "记录编号")), required = listOf("id")))
        .put(fn("lookup_additive", "查本地食品添加剂库：类别、作用、ADI、使用说明、安全提示、敏感人群、依据。支持中文名、别名或 INS 编号。",
            JSONObject().put("name", prop("string", "添加剂名称或 INS 编号")), required = listOf("name")))
        .put(fn("lookup_standard", "查本地食品标准库：标准号、名称、性质（强制/推荐/企业）、适用范围、关键要求、等级、选购建议与依据。支持标准号（如 GB 25190、GB/T 1354）、名称或品类（如 纯牛奶、酱油）。",
            JSONObject().put("query", prop("string", "标准号、标准名称或产品品类")), required = listOf("query")))
        .put(fn("save_standard", "把已联网核对过的食品标准写入本地标准库（内置目录覆盖不到的细分品类、地方标准或更新版本）。只在用户想了解某个标准、且你确认了标准号与关键要求时调用；具体限值不确定就写进 key_points 的说明里，不要编造。",
            JSONObject()
                .put("code", prop("string", "标准号，如 GB 25190、GB/T 1354、DBS52/056"))
                .put("title", prop("string", "标准名称"))
                .put("category", prop("string", "品类，如 乳制品/主食与烘焙/调味品/饮料与饮用水"))
                .put("scope", prop("string", "适用范围，一句话"))
                .put("key_points", prop("string", "关键要求，用；分隔，2–5 条，尽量写具体限值或条件"))
                .put("grades", prop("string", "等级或分类说明，可为空"))
                .put("how_to_pick", prop("string", "选购建议，讲区别、不打分"))
                .put("year", prop("string", "版本年份，可为空"))
                .put("related", prop("string", "相关标准号，用；分隔，可为空"))
                .put("sources", prop("string", "依据来源，用；分隔，可为空")),
            required = listOf("code", "title", "category", "scope", "key_points")))
        .put(fn("nutrient_reference", "查营养素参考值（GB 28050-2011 附录 A 的 NRV），用于换算 NRV% 或比较含量。",
            JSONObject().put("name", prop("string", "营养素名称，如 钠、膳食纤维、维生素C")), required = listOf("name")))
        .put(fn("lookup_advisor_knowledge", "查本地营养顾问知识库：饮食流派（地中海/DASH/MIND/北欧/控碳/生酮/轻断食/素食/高蛋白/抗炎/低FODMAP/孕期等）、生活方式（睡眠/运动/久坐/屏幕睡眠/应酬/出差/压力/饮水/节律/习惯）、常见问答（早餐/夜宵/代餐/外卖/奶茶/蛋白粉/少油/血压与盐）、以及《中国居民膳食指南》要点。返回原理、适合谁、风险、怎么做与出处。谈这些话题必须先查再答；本地没有或要最新数值再联网。",
            JSONObject().put("query", prop("string", "流派名、生活方式主题、指南关键词，如 生酮、地中海、轻断食、睡眠、控盐、膳食指南")), required = listOf("query")))
        .put(fn("save_memory", "把用户长期有效的信息记下来，以后回答和扫描提醒都会用到。只在用户明确说出自己的基本信息、疾病/忌口、饮食目标、过敏、饮食限制、家人情况，或反复关心同一个问题时调用；一次只记一条，内容用一句简短的中文陈述，不要把临时话题或一次性的食物记下来。",
            JSONObject()
                .put("category", prop("string", "profile（年龄/性别/身高体重/职业/地区/家庭构成）、health（疾病/忌口）、goal（饮食目标）、knowledge（反复问的知识）、allergy（过敏与不耐受）、stage（孕期/哺乳/年龄阶段）、diet（素食/清真/口味）、family（家人）"))
                .put("content", prop("string", "一句话，例如「高血压，需要少盐」")), required = listOf("category", "content")))
        .put(fn("update_memory", "修改一条已有记忆的内容（先用 list_memories 拿到编号）。只在用户指出记错、要改说法时使用；改完保持一条一句的中性陈述。",
            JSONObject()
                .put("id", prop("integer", "记忆条目编号，来自 list_memories 的 #编号"))
                .put("content", prop("string", "改后的内容")), required = listOf("id", "content")))
        .put(fn("delete_memory", "删除一条记忆条目。只在用户明确说「别记这个」「删掉」时使用；不确定时先问用户。",
            JSONObject().put("id", prop("integer", "记忆条目编号，来自 list_memories 的 #编号")), required = listOf("id")))
        .put(fn("list_memories", "列出用户当前所有有效的记忆条目。需要确认自己知道什么、或要更新旧记忆前先查。",
            JSONObject()))
        .put(fn("list_consults", "列出用户最近的健康咨询对话历史（编号、时间、标题、首句提问）。用户提到以前问过/聊过什么时使用；要具体内容再用 get_consult。",
            JSONObject().put("limit", prop("integer", "返回条数，默认 8，最多 20"))))
        .put(fn("get_consult", "读取某次咨询对话的详情摘要（问答要点）。先用 list_consults 拿到编号。",
            JSONObject().put("id", prop("integer", "对话编号")), required = listOf("id")))
        .put(fn("list_meals", "列出用户本地餐食记录（餐次、食物名与分类、饮水），按日分组。系统消息里的【今日饮食】只覆盖今天；问昨天、某天或近几天时必须调用本工具。参数优先级：from+to > date > days > 今天。查近一周用 days=7 一次取齐，不要按天连调。不含热量。",
            mealRangeProps()))
        .put(fn("get_day_diet", "读取某日或一段日期的膳食结构摘要（多样性、需注意维度、特定人群关注；多日时含亮点/需注意/建议与分日一行）。问「今天吃得怎么样」「上周结构」时用。参数与 list_meals 相同：from+to > date > days > 今天。不含热量。",
            mealRangeProps()))

    /** 全量工具名（兼容旧调用方）。 */
    val names: Set<String> = setOf("list_scans", "get_scan", "lookup_additive", "lookup_standard", "lookup_advisor_knowledge", "nutrient_reference", "save_memory", "list_memories", "update_memory", "delete_memory", "list_consults", "get_consult", "save_standard", "list_meals", "get_day_diet")

    /**
     * 不同用途只暴露真正可能用到的工具，减少工具定义占用的输入 token。
     * 未列出的用途回退为全量，保证行为不退化。
     */
    fun namesFor(purpose: String): Set<String> = when (purpose) {
        AiPurpose.CONSULT_NUTRITION -> setOf(
            "nutrient_reference", "lookup_advisor_knowledge", "list_scans", "get_scan", "list_meals", "get_day_diet",
            "save_memory", "list_memories", "update_memory", "delete_memory"
        )
        AiPurpose.CONSULT_INGREDIENTS -> setOf("lookup_additive", "lookup_standard", "save_standard", "get_scan", "save_memory", "list_memories")
        AiPurpose.CONSULT_GENERAL -> setOf(
            "list_consults", "get_consult", "list_scans", "get_scan", "list_meals", "get_day_diet",
            "lookup_additive", "lookup_standard", "save_standard", "lookup_advisor_knowledge",
            "nutrient_reference", "save_memory", "list_memories"
        )
        else -> names
    }

    fun specsFor(purpose: String): JSONArray {
        val allow = namesFor(purpose)
        return JSONArray().apply {
            for (i in 0 until allSpecs.length()) {
                val spec = allSpecs.getJSONObject(i)
                if (spec.getJSONObject("function").getString("name") in allow) put(spec)
            }
        }
    }

    fun handles(purpose: String, name: String): Boolean = name in namesFor(purpose)

    suspend fun run(name: String, argsJson: String): String {
        val a = runCatching { JSONObject(argsJson) }.getOrElse { JSONObject() }
        return when (name) {
            "list_scans" -> listScans(a.optInt("limit", 10).coerceIn(1, 30), a.optString("kind", "all"))
            "get_scan" -> getScan(a.optLong("id", -1))
            "lookup_additive" -> lookupAdditive(a.optString("name"))
            "lookup_standard" -> lookupStandard(a.optString("query"))
            "lookup_advisor_knowledge" -> lookupAdvisorKnowledge(a.optString("query"))
            "nutrient_reference" -> nutrientRef(a.optString("name"))
            "save_memory" -> saveMemory(a.optString("category"), a.optString("content"))
            "list_memories" -> listMemories()
            "update_memory" -> updateMemory(a.optLong("id", -1), a.optString("content"))
            "delete_memory" -> deleteMemory(a.optLong("id", -1))
            "list_consults" -> listConsults(a.optInt("limit", 8).coerceIn(1, 20))
            "get_consult" -> getConsult(a.optLong("id", -1))
            "save_standard" -> saveStandard(a)
            "list_meals" -> listMeals(a)
            "get_day_diet" -> getDayDiet(a)
            else -> "未知工具：$name"
        }
    }

    private fun mealRangeProps(): JSONObject = JSONObject()
        .put("date", prop("string", "单日，yyyy-MM-dd；与 from/to、days 三选一，缺省为今天"))
        .put("from", prop("string", "区间起点，yyyy-MM-dd；须与 to 成对，最多 31 天"))
        .put("to", prop("string", "区间终点，yyyy-MM-dd；须与 from 成对"))
        .put("days", prop("integer", "含今天在内的最近 N 天，1–31；查近一周用 7"))

    private suspend fun listMeals(a: JSONObject): String {
        val dao = mealDao ?: return "当前没有可用的餐食记录。"
        val resolved = resolveMealWindow(a)
        val window = when (resolved) {
            is MealDietQuery.ResolveResult.Ok -> resolved.window
            is MealDietQuery.ResolveResult.Err -> return resolved.message
        }
        val meals = dao.observeBetween(window.startInclusive, window.endExclusive).first()
        val water = waterDao?.observeBetween(window.startInclusive, window.endExclusive)?.first().orEmpty()
        return MealDietQuery.formatList(window, meals, MealDietQuery.waterMlByDay(water))
    }

    private suspend fun getDayDiet(a: JSONObject): String {
        val dao = mealDao ?: return "当前没有可用的餐食记录。"
        val resolved = resolveMealWindow(a)
        val window = when (resolved) {
            is MealDietQuery.ResolveResult.Ok -> resolved.window
            is MealDietQuery.ResolveResult.Err -> return resolved.message
        }
        val meals = dao.observeBetween(window.startInclusive, window.endExclusive).first()
        val water = waterDao?.observeBetween(window.startInclusive, window.endExclusive)?.first().orEmpty()
        val groups = dietGroupsFromMemory()
        return MealDietQuery.formatDiet(window, meals, MealDietQuery.waterMlByDay(water), groups)
    }

    private fun resolveMealWindow(a: JSONObject): MealDietQuery.ResolveResult {
        val date = a.optString("date").trim().ifEmpty { null }
        val from = a.optString("from").trim().ifEmpty { null }
        val to = a.optString("to").trim().ifEmpty { null }
        val days = if (a.has("days")) a.optInt("days") else null
        return MealDietQuery.resolve(date = date, from = from, to = to, days = days)
    }

    private suspend fun dietGroupsFromMemory(): Set<com.nutrilens.engine.SpecialGroup> {
        val repo = memoryRepo ?: return emptySet()
        val active = repo.allActive().filter { it.status == MemoryEntity.STATUS_ACTIVE }
        return DietGroupRules.detect(
            active.map {
                MemoryEntry(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions)
            }
        )
    }

    private fun saveMemory(category: String, content: String): String {
        val cat = category.trim()
        val text = content.trim()
        if (!com.nutrilens.engine.MemoryCategory.isValid(cat)) {
            return "分类无效，请使用 profile / health / goal / knowledge / allergy / stage / diet / family 之一。"
        }
        if (text.isBlank()) return "内容为空，未保存。"
        val hook = onMemoryCandidate ?: return "当前没有可用的记忆存储。"
        hook(cat, text.take(80))
        return "已提请用户确认（5 秒内可撤销），确认后这条记忆才会生效。"
    }

    private suspend fun listConsults(limit: Int): String {
        val dao = consultDao ?: return "当前没有可用的咨询记录。"
        val all = dao.observeAll().first()
        if (all.isEmpty()) return "用户还没有历史咨询对话。"
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        return buildString {
            appendLine("共 ${all.size} 个咨询对话，最近 ${minOf(limit, all.size)} 个（详情用 get_consult）：")
            all.take(limit).forEach { s ->
                val msgs = com.nutrilens.app.ai.ConsultChatCodec.decode(s.messagesJson)
                appendLine("#${s.id} ${fmt.format(Date(s.updatedAt))} ${s.title}｜首问：${com.nutrilens.app.ai.ConsultDigest.firstQuestion(msgs)}")
            }
        }.trim()
    }

    private suspend fun getConsult(id: Long): String {
        val dao = consultDao ?: return "当前没有可用的咨询记录。"
        val s = dao.observeAll().first().firstOrNull { it.id == id } ?: return "找不到编号为 $id 的咨询对话。"
        val msgs = com.nutrilens.app.ai.ConsultChatCodec.decode(s.messagesJson)
        val detail = com.nutrilens.app.ai.ConsultDigest.detail(msgs)
        return "【咨询 #${s.id}｜${s.title}】\n" + detail.ifBlank { "（没有可读内容）" }
    }

    private suspend fun listMemories(): String {
        val repo = memoryRepo ?: return "当前没有可用的记忆存储。"
        val all = repo.allActive()
        if (all.isEmpty()) return "用户还没有任何记忆。"
        return all.joinToString("\n") { "#${it.id} [${com.nutrilens.engine.MemoryCategory.label(it.category)}] ${it.content}（共 ${it.mentions} 次）" }
    }

    /** 写操作统一在这里过确认；未配置回调按拒绝处理。 */
    private suspend fun confirmWrite(title: String, detail: String): Boolean =
        onConfirmWrite?.invoke(title, detail) ?: false

    private suspend fun updateMemory(id: Long, content: String): String {
        val repo = memoryRepo ?: return "当前没有可用的记忆存储。"
        val text = content.trim()
        if (text.isBlank()) return "内容为空，未修改。"
        val old = repo.allActive().firstOrNull { it.id == id }
            ?: return "没有找到 #$id，先用 list_memories 查一下编号。"
        if (!confirmWrite("修改记忆 #$id", "原：「${old.content.take(60)}」\n新：「${text.take(60)}」")) {
            return "用户没有确认修改，#$id 保持原样。"
        }
        repo.updateContent(id, text.take(120))
        return "已更新 #$id。"
    }

    private suspend fun deleteMemory(id: Long): String {
        val repo = memoryRepo ?: return "当前没有可用的记忆存储。"
        val entry = repo.allActive().firstOrNull { it.id == id }
            ?: return "没有找到 #$id，先用 list_memories 查一下编号。"
        if (!confirmWrite("删除记忆 #$id", "「${entry.content.take(80)}」\n删除后无法恢复。")) {
            return "用户没有确认删除，#$id 仍在。"
        }
        repo.delete(id)
        return "已删除 #$id。"
    }

    private suspend fun listScans(limit: Int, kind: String): String {
        val all = historyDao.observeAll().first()
        val rows = all.filter {
            when (kind) {
                "nutrition" -> !it.isIngredients
                "ingredients" -> it.isIngredients
                else -> true
            }
        }.take(limit)
        if (rows.isEmpty()) return "没有扫描记录。"
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        // 按购物批次（时间簇）分组列出，方便模型理解「那次逛超市买的」
        val sessions = com.nutrilens.app.data.ScanSessions.group(rows)
        return buildString {
            appendLine("共 ${all.size} 条记录，最近 ${rows.size} 条，按扫描批次分组：")
            sessions.forEach { s ->
                appendLine("【${com.nutrilens.app.data.ScanSessions.title(s)}，${s.items.size} 件】")
                s.items.forEach { h -> appendLine(line(h, fmt)) }
            }
        }.trim()
    }

    private fun line(h: HistoryEntity, fmt: SimpleDateFormat): String {
        val date = fmt.format(Date(h.createdAt))
        return if (h.isIngredients) {
            "#${h.id} $date 配料表｜${h.title}｜${h.verdictTitle}｜${h.subtitle}"
        } else {
            "#${h.id} $date 营养表｜${h.title}｜${h.verdictTitle}｜每100g 能量${h.energyKJ}kJ 钠${h.sodiumMg}mg 糖${"%.1f".format(h.sugarG)}g"
        }
    }

    private suspend fun getScan(id: Long): String {
        val h = historyDao.observeAll().first().firstOrNull { it.id == id } ?: return "找不到编号为 $id 的记录。"
        return buildString {
            appendLine(line(h, SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)))
            appendLine("本地判断：${h.verdictTitle} —— ${h.verdictSummary}")
            appendLine("标签文字：")
            append(ToolText.clipWithNotice(h.rawText, 1500))
        }
    }

    private fun lookupAdditive(q: String): String {
        if (q.isBlank()) return "请提供添加剂名称。"
        val hits = AdditiveLibrary.search(q).take(2)
        if (hits.isEmpty()) return "本地添加剂库未收录「$q」。需要时可联网检索。"
        return hits.joinToString("\n\n") { d ->
            buildString {
                append("${d.name}")
                if (d.ins.isNotBlank()) append("（INS ${d.ins}）")
                appendLine("：${d.category}；${d.function}")
                appendLine("ADI：${d.adi}")
                if (d.useNote.isNotBlank()) appendLine("使用：${d.useNote}")
                if (d.safetyNote.isNotBlank()) appendLine("安全：${d.safetyNote}")
                if (d.sensitiveGroups.isNotEmpty()) appendLine("敏感人群：${d.sensitiveGroups.joinToString("、")}")
                append("依据：${d.sources.joinToString("；")}")
            }
        }
    }

    private suspend fun saveStandard(a: JSONObject): String {
        val dao = customStandardDao ?: return "当前没有可用的标准库。"
        val raw = a.optString("code").trim()
        if (raw.isBlank()) return "请提供标准号。"
        if (!com.nutrilens.engine.FoodStandardLibrary.isValidCode(raw)) {
            return "「$raw」不像有效的标准号（应形如 GB 25190、GB/T 1354、DBS52/056、Q/XXX）。"
        }
        val code = com.nutrilens.engine.FoodStandardLibrary.normalize(raw)
        val title = a.optString("title").trim()
        val scope = a.optString("scope").trim()
        val category = a.optString("category").trim()
        if (title.isBlank() || scope.isBlank() || category.isBlank()) {
            return "标题、品类、适用范围都需要填写。"
        }
        if (!confirmWrite("写入本地标准库", "$code $title\n写入后会像内置条目一样在「食品标准百科」里展示。")) {
            return "用户没有确认写入，标准库未改动。"
        }
        fun list(key: String) = a.optString(key).split("；", ";", "\n")
            .map { it.trim() }.filter { it.isNotEmpty() }
        dao.insert(
            com.nutrilens.app.data.CustomStandardEntity(
                code = code,
                year = a.optString("year").trim(),
                title = title,
                category = category,
                kind = a.optString("kind").trim().ifBlank { "国家标准" },
                scope = scope,
                keyPointsJson = com.nutrilens.app.data.CustomStandards.encodeList(list("key_points")),
                grades = a.optString("grades").trim(),
                howToPick = a.optString("how_to_pick").trim(),
                relatedJson = com.nutrilens.app.data.CustomStandards.encodeList(list("related")),
                sourcesJson = com.nutrilens.app.data.CustomStandards.encodeList(list("sources")),
                createdAt = System.currentTimeMillis()
            )
        )
        return "已写入本地标准库：$code $title。之后用户可以直接在「食品标准百科」里查到。"
    }

    private fun lookupStandard(q: String): String {
        if (q.isBlank()) return "请提供标准号、名称或品类。"
        val enterprise = com.nutrilens.engine.FoodStandardLibrary.enterpriseNote(q)
        val hits = com.nutrilens.engine.FoodStandardLibrary.search(q, limit = 3)
        if (hits.isEmpty()) {
            return enterprise ?: "本地食品标准库未收录「$q」。可以说明这是标准号还是品类；如果用户想了解，可联网核对官方来源后调用 save_standard 写入本地库。"
        }
        return buildString {
            if (enterprise != null) appendLine(enterprise)
            append(hits.joinToString("\n\n") { d ->
                buildString {
                    appendLine("${d.fullCode} ${d.title}（${d.kind}，${d.category}）")
                    appendLine("范围：${d.scope}")
                    if (d.keyPoints.isNotEmpty()) appendLine("关键要求：${d.keyPoints.joinToString("；")}")
                    if (d.grades.isNotBlank()) appendLine("等级/分类：${d.grades}")
                    if (d.howToPick.isNotBlank()) appendLine("怎么挑：${d.howToPick}")
                    if (d.related.isNotEmpty()) appendLine("相关：${d.related.joinToString("、")}")
                    if (d.pending.isNotBlank()) appendLine("待核对：${d.pending}")
                    append("依据：${d.sources.joinToString("；")}")
                }
            })
        }
    }

    private fun lookupAdvisorKnowledge(q: String): String {
        if (q.isBlank()) return "请提供流派名、生活方式主题或指南关键词，例如：生酮、地中海、轻断食、睡眠、控盐、膳食指南。"
        val hits = com.nutrilens.engine.AdvisorKnowledgeLibrary.search(q, limit = 3)
        if (hits.isEmpty()) {
            return "本地顾问知识库未收录「$q」。可换关键词再查；若涉及最新限量或本库没有的专题，再用 web_search 限定权威站点核对。"
        }
        return com.nutrilens.engine.AdvisorKnowledgeLibrary.formatHits(hits)
    }

    private fun nutrientRef(q: String): String {
        val n = q.trim()
        val d = NUTRIENTS.values.firstOrNull { it.name == n || it.key.equals(n, true) }
            ?: NUTRIENTS.values.firstOrNull { it.name.contains(n) || n.contains(it.name) || it.aliases.any { a -> a.contains(n) || n.contains(a) } }
            ?: return "未收录「$q」的参考值。"
        val nrv = d.nrv?.let { "NRV ${it.toBigDecimal().stripTrailingZeros().toPlainString()}${d.nrvUnit}（GB 28050-2011 附录 A）" } ?: "GB 28050-2011 未设 NRV"
        return "${d.name}：$nrv"
    }

    private fun fn(name: String, desc: String, props: JSONObject, required: List<String> = emptyList()) =
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", name).put("description", desc)
            .put("parameters", JSONObject().put("type", "object").put("properties", props).apply {
                if (required.isNotEmpty()) put("required", JSONArray().apply { required.forEach { put(it) } })
            }))

    private fun prop(type: String, desc: String) = JSONObject().put("type", type).put("description", desc)
}
