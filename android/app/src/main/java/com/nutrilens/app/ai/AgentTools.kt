package com.nutrilens.app.ai

import com.nutrilens.app.data.HistoryDao
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.engine.AdditiveLibrary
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
class AgentTools(private val historyDao: HistoryDao) {

    val specs: JSONArray = JSONArray()
        .put(fn("list_scans", "列出用户最近的食品扫描记录（营养成分表/配料表），含编号、日期、名称、本地评级和关键数值。用户问到自己吃过/扫过的东西、要比较几款食品、或想整体看饮食时使用。",
            JSONObject().put("limit", prop("integer", "返回条数，默认 10，最多 30"))
                .put("kind", prop("string", "nutrition | ingredients | all，默认 all"))))
        .put(fn("get_scan", "读取某条扫描记录的完整标签文字（营养成分或配料）。先用 list_scans 拿到编号。",
            JSONObject().put("id", prop("integer", "记录编号")), required = "id"))
        .put(fn("lookup_additive", "查本地食品添加剂库：类别、作用、ADI、使用说明、安全提示、敏感人群、依据。支持中文名、别名或 INS 编号。",
            JSONObject().put("name", prop("string", "添加剂名称或 INS 编号")), required = "name"))
        .put(fn("nutrient_reference", "查营养素参考值（GB 28050-2011 附录 A 的 NRV），用于换算 NRV% 或比较含量。",
            JSONObject().put("name", prop("string", "营养素名称，如 钠、膳食纤维、维生素C")), required = "name"))

    val names: Set<String> = setOf("list_scans", "get_scan", "lookup_additive", "nutrient_reference")

    suspend fun run(name: String, argsJson: String): String {
        val a = runCatching { JSONObject(argsJson) }.getOrElse { JSONObject() }
        return when (name) {
            "list_scans" -> listScans(a.optInt("limit", 10).coerceIn(1, 30), a.optString("kind", "all"))
            "get_scan" -> getScan(a.optLong("id", -1))
            "lookup_additive" -> lookupAdditive(a.optString("name"))
            "nutrient_reference" -> nutrientRef(a.optString("name"))
            else -> "未知工具：$name"
        }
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
            append(h.rawText.take(1500))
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

    private fun nutrientRef(q: String): String {
        val n = q.trim()
        val d = NUTRIENTS.values.firstOrNull { it.name == n || it.key.equals(n, true) }
            ?: NUTRIENTS.values.firstOrNull { it.name.contains(n) || n.contains(it.name) || it.aliases.any { a -> a.contains(n) || n.contains(a) } }
            ?: return "未收录「$q」的参考值。"
        val nrv = d.nrv?.let { "NRV ${it.toBigDecimal().stripTrailingZeros().toPlainString()}${d.nrvUnit}（GB 28050-2011 附录 A）" } ?: "GB 28050-2011 未设 NRV"
        return "${d.name}：$nrv"
    }

    private fun fn(name: String, desc: String, props: JSONObject, required: String? = null) =
        JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", name).put("description", desc)
            .put("parameters", JSONObject().put("type", "object").put("properties", props).apply {
                if (required != null) put("required", JSONArray().put(required))
            }))

    private fun prop(type: String, desc: String) = JSONObject().put("type", type).put("description", desc)
}
