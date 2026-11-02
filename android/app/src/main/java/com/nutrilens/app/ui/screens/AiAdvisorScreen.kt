package com.nutrilens.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ai.AiSource
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.ProfileIntroCard
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700

/** 界面上的一次回答：思考 + 检索步骤 + 最终回答，由若干条 assistant/tool 消息合成。 */
private sealed interface ChatItem {
    data class User(val text: String) : ChatItem
    data class Answer(
        val reasoning: String,
        val steps: List<AiMessage>,
        val content: String,
        val sources: List<AiSource>,
        val elapsedMs: Long,
        val live: Boolean,
        val usage: com.nutrilens.engine.AiUsage? = null,
        val costYuan: Double? = null
    ) : ChatItem
}

private fun buildItems(messages: List<AiMessage>, live: Boolean, hasStream: Boolean): List<ChatItem> {
    val out = mutableListOf<ChatItem>()
    var reasoning = StringBuilder()
    var steps = mutableListOf<AiMessage>()
    var sources = mutableListOf<AiSource>()
    var pending = false
    fun flush(content: String, elapsed: Long, isLive: Boolean, final: AiMessage? = null) {
        out += ChatItem.Answer(reasoning.toString().trim(), steps.toList(), content, sources.distinctBy { it.url }, elapsed, isLive, final?.usage, final?.costYuan)
        reasoning = StringBuilder(); steps = mutableListOf(); sources = mutableListOf(); pending = false
    }
    for (m in messages) {
        when (m.role) {
            "user" -> {
                if (pending) flush("", 0, false)
                if (!m.hidden) out += ChatItem.User(m.content)
            }
            "assistant" -> {
                if (m.reasoning.isNotBlank()) { if (reasoning.isNotEmpty()) reasoning.append("\n\n"); reasoning.append(m.reasoning.trim()) }
                pending = true
                if (m.toolCalls.isEmpty()) flush(m.content, m.elapsedMs, false, m)
            }
            "tool" -> { steps += m; sources += m.sources; pending = true }
        }
    }
    if (pending) flush("", 0, false)
    if (live) {
        // 正在生成：最后一条回答标为进行中；还没收到任何输出时补一个占位
        val last = out.lastOrNull()
        if (hasStream && last is ChatItem.Answer) out[out.lastIndex] = last.copy(live = true, elapsedMs = 0)
        else out += ChatItem.Answer("", emptyList(), "", emptyList(), 0, true)
    }
    return out
}

@Composable
fun AiAdvisorScreen(
    ai: AiChatState,
    configured: Boolean,
    providerLabel: String,
    title: String = "AI 健康顾问",
    capabilities: String = "",
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onClear: () -> Unit,
    onSendMany: (List<String>) -> Unit = { qs -> qs.forEach(onSend) },
    showBack: Boolean = true,
    starters: List<String> = emptyList(),
    placeholder: String = "继续追问…",
    pendingMemories: List<com.nutrilens.app.vm.PendingMemory> = emptyList(),
    onConfirmMemory: (String) -> Unit = {},
    onUndoMemory: (String) -> Unit = {},
    onSubmitAsk: (Map<String, String>) -> Unit = {},
    onSkipAsk: () -> Unit = {},
    showProfileIntro: Boolean = false,
    onSaveProfileIntro: (Map<String, String>) -> Unit = {},
    onDismissProfileIntro: () -> Unit = {}
) {
    var input by remember { mutableStateOf("") }
    // 最新一次回答的追问卡片；没有对话时用开场卡片
    val lastCards = ai.messages.lastOrNull { it.role == "assistant" && it.toolCalls.isEmpty() }?.cards.orEmpty()
    val cards = if (ai.messages.none { !it.hidden }) starters else lastCards
    val listState = rememberLazyListState()
    val items = remember(ai.messages, ai.streaming, ai.loading) { buildItems(ai.messages + ai.streaming, ai.loading, ai.streaming.isNotEmpty()) }
    val streamLen = ai.streaming.sumOf { it.content.length + it.reasoning.length }

    LaunchedEffect(items.size, ai.loading, streamLen / 200) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
            else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (configured) {
                    Text(
                        if (capabilities.isBlank()) providerLabel else "$providerLabel · $capabilities",
                        fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (ai.messages.isNotEmpty()) TextButton(onClick = onClear) { Text("清空", fontSize = 12.sp) }
        }

        if (!configured) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("尚未配置 AI Provider", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "去「设置」选择 DeepSeek / OpenAI / 通义千问 / Kimi 或自定义 OpenAI 兼容服务，填写 API Key 与模型后即可使用。推荐 DeepSeek（deepseek-flash）：支持看图、深度思考和联网检索。",
                    fontSize = 13.sp, color = Muted
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onOpenSettings) { Text("去设置") }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "AI 生成内容仅供参考，不能替代医生或注册营养师。请核对「参考来源」。",
                    fontSize = 11.sp, color = Color(0xFF92400E)
                )
            }
            if (showProfileIntro && ai.messages.none { !it.hidden } && !ai.loading) {
                item(key = "profile-intro") {
                    ProfileIntroCard(onSave = onSaveProfileIntro, onDismiss = onDismissProfileIntro)
                }
            }
            if (ai.messages.none { !it.hidden } && !ai.loading && starters.isNotEmpty()) {
                item {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        Text("想问点什么？", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "饮食、营养、食品添加剂都可以问。我能查看你的扫描记录，也会在需要时联网核对权威资料。",
                            fontSize = 13.sp, color = Muted, lineHeight = 19.sp
                        )
                    }
                }
            }
            items(items) { item ->
                when (item) {
                    is ChatItem.User -> UserBubble(item.text)
                    is ChatItem.Answer -> AnswerCard(item)
                }
            }
            ai.error?.let { err ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(err, fontSize = 13.sp, color = Bad)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = onRetry, enabled = !ai.loading) { Text("重试") }
                        }
                    }
                }
            }
            items(pendingMemories, key = { it.id }) { p ->
                MemoryCandidateCard(p, onConfirm = { onConfirmMemory(p.id) }, onUndo = { onUndoMemory(p.id) })
            }
            if (ai.importantSkipped.isNotEmpty()) {
                item(key = "important-" + ai.importantSkipped.joinToString("|")) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        border = BorderStroke(1.dp, Color(0xFFFCD34D))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                "还有关键信息没填：" + ai.importantSkipped.joinToString("、"),
                                fontSize = 12.sp, color = Color(0xFF92400E), lineHeight = 17.sp
                            )
                            Text(
                                "方便时告诉我，给的建议会更贴合你。也可以在「设置 → 我的记忆」里补充。",
                                fontSize = 11.sp, color = Muted, lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
            ai.pendingAsk?.let { ask ->
                item(key = "ask-${ask.toolCallId}") {
                    com.nutrilens.app.ui.AskQuestionCard(ask, onSubmit = onSubmitAsk, onSkip = onSkipAsk)
                }
            }
            if (!ai.loading && ai.error == null && ai.pendingAsk == null && cards.isNotEmpty()) {
                item(key = cards.joinToString("|")) { FollowUpCards(cards, onSendMany) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(if (ai.pendingAsk != null) "也可以直接打字回答…" else placeholder) },
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            if (ai.loading) {
                IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, contentDescription = "停止", tint = Bad) }
            } else {
                IconButton(
                    onClick = {
                        val q = input.trim()
                        if (q.isNotEmpty()) { input = ""; onSend(q) }
                    },
                    enabled = input.isNotBlank()
                ) { Icon(Icons.Filled.Send, contentDescription = "发送", tint = Teal700) }
            }
        }
    }
}

/**
 * 追问卡片（模型顺带生成）：点一下选中/取消，可多选；选一张直接问，选多张一起问。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FollowUpCards(cards: List<String>, onSendMany: (List<String>) -> Unit) {
    var selected by remember(cards) { mutableStateOf(listOf<String>()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (selected.isEmpty()) "想了解更多？可多选" else "已选 ${selected.size} 个角度",
            fontSize = 12.sp, color = Muted
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cards.forEach { q ->
                val on = q in selected
                androidx.compose.material3.FilterChip(
                    selected = on,
                    onClick = { selected = if (on) selected - q else selected + q },
                    label = { Text(q, fontSize = 13.sp) },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Teal700.copy(alpha = 0.16f),
                        selectedLabelColor = Teal700
                    )
                )
            }
        }
        if (selected.isNotEmpty()) {
            Button(onClick = { val qs = selected; selected = emptyList(); onSendMany(qs) }) {
                Text(if (selected.size == 1) "问这个" else "一起问（${selected.size}）")
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Card(
            modifier = Modifier.fillMaxWidth(0.86f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Teal700.copy(alpha = 0.10f))
        ) { Text(text, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(12.dp)) }
    }
}

@Composable
private fun AnswerCard(a: ChatItem.Answer) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("健康顾问", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal700)
                Spacer(Modifier.weight(1f))
                if (a.live) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(liveStatus(a), fontSize = 11.sp, color = Muted)
                } else if (a.elapsedMs > 0) {
                    Text(
                        buildString {
                            append("用时 ${"%.1f".format(a.elapsedMs / 1000.0)} 秒")
                            a.usage?.takeIf { it.totalTokens > 0 }?.let { append(" · ${formatTokens(it.totalTokens)} tokens") }
                            a.costYuan?.let { append(" · ≈${formatYuan(it)}") }
                        },
                        fontSize = 11.sp, color = Muted
                    )
                }
            }
            if (a.reasoning.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                ThinkingBlock(a.reasoning, expandedWhileLive = a.live && a.content.isBlank())
            }
            a.steps.forEach { step ->
                Spacer(Modifier.height(4.dp))
                SearchStep(step)
            }
            if (a.content.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                SelectionContainer { MarkdownText(a.content) }
            }
            if (a.sources.isNotEmpty() && !a.live) {
                Spacer(Modifier.height(8.dp))
                SourceList(a.sources)
            }
        }
    }
}

private fun liveStatus(a: ChatItem.Answer): String = when {
    a.content.isNotBlank() -> "正在回答…"
    a.steps.lastOrNull()?.content?.isEmpty() == true -> "正在检索…"
    a.reasoning.isNotBlank() -> "正在思考…"
    else -> "正在连接…"
}

@Composable
private fun ThinkingBlock(text: String, expandedWhileLive: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    val show = open || expandedWhileLive
    Column(
        Modifier.fillMaxWidth()
            .clickable { open = !open }
            .padding(vertical = 2.dp)
    ) {
        Text(
            (if (show) "▾ " else "▸ ") + "思考过程（${text.length} 字）",
            fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Medium
        )
        if (show) {
            Text(
                if (expandedWhileLive) text.takeLast(600) else text,
                fontSize = 12.sp, lineHeight = 18.sp, color = Muted,
                modifier = Modifier.padding(start = 10.dp, top = 4.dp)
            )
        }
    }
}

@Composable
private fun SearchStep(step: AiMessage) {
    val done = step.content.isNotEmpty()
    val label = when (step.toolName) {
        "fetch_url" -> "读取网页：${step.toolQuery.orEmpty()}"
        "web_search" -> "联网检索：${step.toolQuery.orEmpty()}"
        else -> step.toolQuery.orEmpty() // 本地工具：描述已包含动词（查看扫描记录 / 查添加剂库…）
    }
    val local = step.toolName != "fetch_url" && step.toolName != "web_search"
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            if (local) Icons.Filled.List else Icons.Filled.Search,
            contentDescription = null, tint = Muted,
            modifier = Modifier.padding(top = 1.dp).size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        val lines = label.split("\n")
        if (lines.size > 1) {
            // 多个问答一行一条，字号比正文小一档
            Column {
                lines.forEachIndexed { i, line ->
                    Text(
                        line,
                        fontSize = if (i == 0) 12.sp else 11.sp,
                        lineHeight = 15.sp,
                        color = if (i == 0) Muted else Muted.copy(alpha = 0.9f)
                    )
                }
            }
        } else {
            Text(
                label + if (done) (if (step.sources.isNotEmpty()) " · ${step.sources.size} 条结果" else "") else " …",
                fontSize = 12.sp, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SourceList(sources: List<AiSource>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val sorted = sources.sortedByDescending { it.authority }
    Column {
        Text(
            (if (open) "▾ " else "▸ ") + "检索到的资料（${sources.size}）",
            fontSize = 12.sp, color = Teal700, fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable { open = !open }.padding(vertical = 2.dp)
        )
        if (open) {
            sorted.forEach { s ->
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { runCatching { uri.openUri(s.url) } }
                        .padding(start = 10.dp, top = 4.dp, bottom = 2.dp)
                ) {
                    Text(s.title.ifBlank { s.url }, fontSize = 12.sp, color = Teal700, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        s.site.takeIf { it.isNotBlank() },
                        s.date.takeIf { it.isNotBlank() },
                        if (s.authority >= 3) "权威来源" else null
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, fontSize = 10.sp, color = Muted)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 简易 Markdown

@Composable
private fun MarkdownText(md: String) {
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        md.replace("\r", "").split('\n').forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("#") -> {
                    val t = line.trimStart('#').trim()
                    Spacer(Modifier.height(4.dp))
                    Text(inline(t), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Teal700)
                }
                line.trimStart().startsWith("【") && line.trimStart().indexOf('】') in 1..14 -> {
                    val t = line.trimStart()
                    val end = t.indexOf('】')
                    Spacer(Modifier.height(4.dp))
                    Text(t.substring(0, end + 1), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Teal700)
                    val rest = t.substring(end + 1).trim()
                    if (rest.isNotEmpty()) LinkText(inline(rest), uri)
                }
                Regex("^\\s*([-*•])\\s+").containsMatchIn(line) -> {
                    val indent = line.takeWhile { it == ' ' }.length
                    val t = line.trimStart().drop(1).trim()
                    Row(Modifier.padding(start = (4 + indent * 4).dp)) {
                        Text("• ", fontSize = 14.sp, lineHeight = 21.sp)
                        LinkText(inline(t), uri)
                    }
                }
                Regex("^\\s*\\d+[.、)]\\s*").containsMatchIn(line) -> {
                    val m = Regex("^\\s*(\\d+)[.、)]\\s*").find(line)!!
                    Row(Modifier.padding(start = 4.dp)) {
                        Text("${m.groupValues[1]}. ", fontSize = 14.sp, lineHeight = 21.sp)
                        LinkText(inline(line.substring(m.range.last + 1)), uri)
                    }
                }
                line.startsWith(">") -> Text(inline(line.trimStart('>').trim()), fontSize = 13.sp, color = Muted, lineHeight = 20.sp)
                line.trim().matches(Regex("[-*_]{3,}")) -> Spacer(Modifier.height(4.dp))
                else -> LinkText(inline(line), uri)
            }
        }
    }
}

@Composable
@Suppress("DEPRECATION")
private fun LinkText(text: AnnotatedString, uri: androidx.compose.ui.platform.UriHandler) {
    androidx.compose.foundation.text.ClickableText(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
        onClick = { off ->
            text.getStringAnnotations("url", off, off).firstOrNull()?.let { runCatching { uri.openUri(it.item) } }
        }
    )
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|(https?://[\\w\\-./?=&%#:~+@!,;]+[\\w/=#])|`([^`]+)`")

/** 行内：**粗体**、[文字](链接)、裸链接、`代码`。 */
private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in INLINE.findAll(s)) {
        append(s.substring(i, m.range.first))
        when {
            m.groupValues[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groupValues[2].isNotEmpty() -> {
                pushStringAnnotation("url", m.groupValues[3])
                withStyle(SpanStyle(color = Teal700, textDecoration = TextDecoration.Underline)) { append(m.groupValues[2]) }
                pop()
            }
            m.groupValues[4].isNotEmpty() -> {
                pushStringAnnotation("url", m.groupValues[4])
                withStyle(SpanStyle(color = Teal700, textDecoration = TextDecoration.Underline)) { append(m.groupValues[4]) }
                pop()
            }
            else -> withStyle(SpanStyle(background = Color(0xFFF1F5F9))) { append(m.groupValues[5]) }
        }
        i = m.range.last + 1
    }
    append(s.substring(i))
}

/**
 * 模型想记住的一条信息：先给用户看，5 秒没有操作就自动记住，也可以立即确认或撤销。
 */
@Composable
private fun MemoryCandidateCard(
    p: com.nutrilens.app.vm.PendingMemory,
    onConfirm: () -> Unit,
    onUndo: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDFA)),
        border = BorderStroke(1.dp, Color(0xFF99F6E4))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("记住这件事？", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "「${p.content}」（${com.nutrilens.engine.MemoryCategory.label(p.category)}）",
                fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (p.remainingSec > 0) "${p.remainingSec} 秒后自动记住，只保存在本机" else "正在保存…",
                fontSize = 11.sp, color = Muted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onConfirm) { Text("记住", fontSize = 12.sp) }
                TextButton(onClick = onUndo) { Text("不要", fontSize = 12.sp, color = Muted) }
            }
        }
    }
}
