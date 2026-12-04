package com.nutrilens.app.ui.screens

import android.net.Uri

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ai.AiSource
import com.nutrilens.app.data.ConsultSessionEntity
import kotlinx.coroutines.launch
import com.nutrilens.app.ui.ProfileIntroCard
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.ChartBlock
import com.nutrilens.app.ui.components.InlineBadge
import com.nutrilens.app.ui.components.SourcesBlock
import com.nutrilens.app.ui.components.SourcesParser
import com.nutrilens.app.ui.components.TableBlock
import com.nutrilens.app.ui.components.TableSpecParser
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Sizes
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAdvisorScreen(
    ai: AiChatState,
    configured: Boolean,
    title: String = "AI 健康顾问",
    capabilities: String = "",
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    consultImage: String? = null,
    onAttachImage: (android.net.Uri) -> Unit = {},
    onClearImage: () -> Unit = {},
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
    showThinking: Boolean = false,
    showProfileIntro: Boolean = false,
    onSaveProfileIntro: (Map<String, String>) -> Unit = {},
    onDismissProfileIntro: () -> Unit = {},
    consultSessions: List<ConsultSessionEntity> = emptyList(),
    currentConsultId: Long? = null,
    onNewConsult: () -> Unit = {},
    onOpenConsult: (Long) -> Unit = {},
    onDeleteConsult: (Long) -> Unit = {},
    onRenameConsult: (Long, String) -> Unit = { _, _ -> },
    onTogglePinConsult: (Long) -> Unit = {},
    showConsultHistory: Boolean = false
) {
    if (!showConsultHistory) {
        AiAdvisorContent(
            ai, configured, title, capabilities, onBack, onSend, consultImage,
            onAttachImage, onClearImage, onRetry, onStop, onOpenSettings, onClear, onSendMany,
            showBack, starters, placeholder, pendingMemories, onConfirmMemory, onUndoMemory,
            onSubmitAsk, onSkipAsk, showThinking, showProfileIntro, onSaveProfileIntro, onDismissProfileIntro
        )
        return
    }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                ConsultHistorySheet(
                    sessions = consultSessions,
                    currentId = currentConsultId,
                    onNew = { onNewConsult(); scope.launch { drawerState.close() } },
                    onOpen = { id -> onOpenConsult(id); scope.launch { drawerState.close() } },
                    onDelete = onDeleteConsult,
                    onRename = onRenameConsult,
                    onTogglePin = onTogglePinConsult
                )
            }
        }
    ) {
        AiAdvisorContent(
            ai, configured, title, capabilities, onBack, onSend, consultImage,
            onAttachImage, onClearImage, onRetry, onStop, onOpenSettings, onClear, onSendMany,
            showBack, starters, placeholder, pendingMemories, onConfirmMemory, onUndoMemory,
            onSubmitAsk, onSkipAsk, showThinking, showProfileIntro, onSaveProfileIntro, onDismissProfileIntro,
            conversationId = currentConsultId,
            showHistory = true,
            onOpenHistory = { scope.launch { drawerState.open() } },
            onNewConsult = onNewConsult
        )
    }
}

@Composable
private fun AiAdvisorContent(
    ai: AiChatState,
    configured: Boolean,
    title: String = "AI 健康顾问",
    capabilities: String = "",
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    consultImage: String? = null,
    onAttachImage: (android.net.Uri) -> Unit = {},
    onClearImage: () -> Unit = {},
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
    showThinking: Boolean = false,
    showProfileIntro: Boolean = false,
    onSaveProfileIntro: (Map<String, String>) -> Unit = {},
    onDismissProfileIntro: () -> Unit = {},
    conversationId: Long? = null,
    showHistory: Boolean = false,
    onOpenHistory: () -> Unit = {},
    onNewConsult: () -> Unit = {}
) {
    var input by remember { mutableStateOf("") }
    // 最新一次回答的追问卡片；没有对话时用开场卡片
    val lastCards = ai.messages.lastOrNull { it.role == "assistant" && it.toolCalls.isEmpty() }?.cards.orEmpty()
    val cards = if (ai.messages.none { !it.hidden }) starters else lastCards
    val listState = rememberLazyListState()
    val items = remember(ai.messages, ai.streaming, ai.loading) { buildItems(ai.messages + ai.streaming, ai.loading, ai.streaming.isNotEmpty()) }
    val streamLen = ai.streaming.sumOf { it.content.length + it.reasoning.length }

    val nearBottomPx = with(LocalDensity.current) { ConsultAutoScroll.NEAR_BOTTOM_DP.dp.roundToPx() }
    var following by remember { mutableStateOf(true) }
    var userScrolling by remember { mutableStateOf(false) }
    val userTurns = remember(items) { items.count { it is ChatItem.User } }
    var lastUserTurns by remember { mutableIntStateOf(-1) }
    var lastConversationId by remember { mutableStateOf<Long?>(null) }

    fun bottomOverflow(): Int? {
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        return ConsultAutoScroll.overflowBelowViewport(
            totalItems = info.totalItemsCount,
            lastVisibleIndex = last?.index,
            lastVisibleBottomPx = last?.let { it.offset + it.size } ?: 0,
            viewportBottomPx = info.viewportEndOffset - info.afterContentPadding
        )
    }

    // 滚到最后一项的底边，而不是它的顶边：长回答还在生成时，要看到的是最新写出的那几行。
    suspend fun scrollToBottom() {
        val count = listState.layoutInfo.totalItemsCount
        if (count == 0) return
        if (bottomOverflow() == null) listState.animateScrollToItem(count - 1)
        val overflow = bottomOverflow() ?: return
        if (overflow > 0) listState.animateScrollBy(overflow.toFloat())
    }

    // 只有用户亲手滑动才会改变「是否跟随」：停在底部附近就继续跟，上滑回看就不再拉回。
    LaunchedEffect(listState) {
        launch {
            listState.interactionSource.interactions.collect {
                if (it is DragInteraction.Start) userScrolling = true
            }
        }
        snapshotFlow { listState.isScrollInProgress }.collect { inProgress ->
            if (!inProgress) {
                following = ConsultAutoScroll.followingAfterScroll(
                    wasUserScroll = userScrolling,
                    previous = following,
                    nearBottom = ConsultAutoScroll.isNearBottom(bottomOverflow(), nearBottomPx)
                )
                userScrolling = false
            }
        }
    }

    LaunchedEffect(items.size, ai.loading, streamLen / 80, userTurns, conversationId) {
        // 发出新消息或换了一段对话：回到底部并恢复跟随
        val jumpToBottom = ConsultAutoScroll.isNewTurnOrConversation(
            userTurns, lastUserTurns, conversationId, lastConversationId
        )
        lastUserTurns = userTurns
        lastConversationId = conversationId
        if (jumpToBottom) following = true
        else if (userScrolling) return@LaunchedEffect
        if (ConsultAutoScroll.shouldScroll(jumpToBottom, following)) scrollToBottom()
    }

    // enableEdgeToEdge 下窗口不会因键盘改变大小，必须自己按 IME 高度留白，否则输入框会被键盘挡住
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = title,
            // 服务商名对用户没有信息量；这一行固定在顶栏，兼作回答的参考性说明
            subtitle = if (configured) "AI 生成，仅供参考" else null,
            onBack = if (showBack) onBack else null,
            actions = {
                if (showHistory) {
                    IconButton(onClick = onNewConsult) {
                        Icon(Icons.Filled.Add, contentDescription = "新会话")
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Filled.Menu, contentDescription = "咨询记录")
                    }
                }
            }
        )

        if (!configured) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenH, vertical = Spacing.xl)
            ) {
                Text(
                    "开始营养咨询",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "配置你选择的 AI 服务后，即可讨论营养、食品与日常饮食。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.lg))
                AppCard(containerColor = MaterialTheme.colorScheme.surface) {
                    Text(
                        "连接 AI 服务",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "在设置中选择服务商并完成模型配置，即可开始对话。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.md))
                    PrimaryButton(text = "去配置 AI", onClick = onOpenSettings)
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "对话内容由你选择的 AI 服务商处理；建议仅供参考，不替代专业诊疗。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        if (ai.messages.none { !it.hidden } && !ai.loading && ai.error == null) {
            // 可滚动：小屏或大字号下，开场问题与「认识你」卡片够得到底部
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.screenH, vertical = Spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "需要我帮你做些什么？",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "食品、营养、饮食习惯都可以问",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (showProfileIntro) {
                    Spacer(Modifier.height(Spacing.xl))
                    ProfileIntroCard(onSave = onSaveProfileIntro, onDismiss = onDismissProfileIntro)
                }
                if (starters.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.xl))
                    StarterPrompts(starters, onSend)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap)
            ) {
            items(items) { item ->
                when (item) {
                    is ChatItem.User -> UserBubble(item.text)
                    is ChatItem.Answer -> AnswerCard(item, showThinking)
                }
            }
            ai.error?.let { err ->
                item {
                    AppCard(containerColor = MaterialTheme.extraColors.dangerContainer, border = false) {
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extraColors.danger)
                        Spacer(Modifier.height(Spacing.xs))
                        TextButton(onClick = onRetry, enabled = !ai.loading) {
                            Text("重试", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extraColors.danger)
                        }
                    }
                }
            }
            items(pendingMemories, key = { it.id }) { p ->
                MemoryCandidateCard(p, onConfirm = { onConfirmMemory(p.id) }, onUndo = { onUndoMemory(p.id) })
            }
            if (ai.importantSkipped.isNotEmpty()) {
                item(key = "important-" + ai.importantSkipped.joinToString("|")) {
                    AppCard(containerColor = MaterialTheme.extraColors.warningContainer, border = false) {
                        Text(
                            "还有关键信息没填：" + ai.importantSkipped.joinToString("、"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            "方便时告诉我，给的建议会更贴合你；也可以在「我的 → 我的记忆」里补充。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
        }

        if (consultImage != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenH, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.nutrilens.app.ui.ScanThumbnail(consultImage, 44.dp)
                Spacer(Modifier.width(Spacing.sm))
                Text("已添加图片，会一起发给模型", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                IconButton(onClick = onClearImage, modifier = Modifier.size(Sizes.touch)) {
                    Icon(Icons.Filled.Close, contentDescription = "移除图片",
                        modifier = Modifier.size(18.dp))
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm, vertical = Spacing.sm)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
            verticalAlignment = Alignment.Bottom
        ) {
            val imageLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.GetContent()
            ) { uri -> uri?.let(onAttachImage) }
            // 相册选图
            IconButton(onClick = { imageLauncher.launch("image/*") }, modifier = Modifier.size(Sizes.touch)) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "添加图片",
                    tint = MaterialTheme.colorScheme.primary)
            }
            // 长按输入框出现系统「粘贴」时，先把剪贴板里的图片接住；没有图片才走默认的文本粘贴
            CompositionLocalProvider(LocalTextToolbar provides rememberClipboardImageToolbar(onAttachImage)) {
                androidx.compose.material3.TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(if (ai.pendingAsk != null) "也可以直接打字回答…" else placeholder) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                    )
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            if (ai.loading) {
                IconButton(onClick = onStop, modifier = Modifier.size(Sizes.touch)) {
                    Icon(Icons.Filled.Stop, contentDescription = "停止", tint = MaterialTheme.extraColors.danger)
                }
            } else {
                val enabled = input.isNotBlank()
                val bg = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                val fg = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                Box(
                    Modifier
                        .size(Sizes.touch)
                        .clip(CircleShape)
                        .background(bg)
                        .clickable(enabled = enabled) {
                            val q = input.trim()
                            if (q.isNotEmpty()) { input = ""; onSend(q) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", tint = fg, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** 空态推荐问题：点一下直接发送，居中排布。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StarterPrompts(starters: List<String>, onSend: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        starters.forEach { q ->
            FilterChip(
                selected = false,
                onClick = { onSend(q) },
                label = { Text(q, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}

/**
 * 追问卡片（模型顺带生成）：点一下选中/取消，可多选；选一张直接问，选多张一起问。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun FollowUpCards(cards: List<String>, onSendMany: (List<String>) -> Unit) {
    var selected by remember(cards) { mutableStateOf(listOf<String>()) }
    // 发送按钮选中第一项后才出现，位置在列表最底下，会被输入框挡住一半；等它排好版后滚进可见区。
    val sendButton = remember { BringIntoViewRequester() }
    LaunchedEffect(selected.isNotEmpty()) {
        if (selected.isNotEmpty()) {
            withFrameNanos { }
            sendButton.bringIntoView()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            if (selected.isEmpty()) "可多选" else "已选 ${selected.size} 个",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            cards.forEach { q ->
                val on = q in selected
                FilterChip(
                    selected = on,
                    onClick = { selected = if (on) selected - q else selected + q },
                    label = { Text(q, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }
        if (selected.isNotEmpty()) {
            Box(Modifier.bringIntoViewRequester(sendButton)) {
                PrimaryButton(
                    text = if (selected.size == 1) "问这个" else "一起问（${selected.size}）",
                    onClick = { val qs = selected; selected = emptyList(); onSendMany(qs) }
                )
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Box(
            Modifier
                .fillMaxWidth(0.82f)
                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun AnswerCard(a: ChatItem.Answer, showThinking: Boolean = false) {
    Column(
        Modifier
            .fillMaxWidth(0.92f)
            .animateContentSize()
            .clip(RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "顾问",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.weight(1f))
            if (a.live) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                Spacer(Modifier.width(Spacing.xs))
                Text(liveStatus(a), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (a.elapsedMs > 0) {
                Text(
                    buildString {
                        append("用时 ${"%.1f".format(a.elapsedMs / 1000.0)} 秒")
                        a.usage?.takeIf { it.totalTokens > 0 }?.let { append(" · ${formatTokens(it.totalTokens)} tokens") }
                        a.costYuan?.let { append(" · ≈${formatYuan(it)}") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (showThinking && a.reasoning.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            ThinkingBlock(a.reasoning, expandedWhileLive = a.live && a.content.isBlank())
        }
        if (a.steps.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            StepsSummary(a.steps, live = a.live)
        }
        if (a.content.isNotBlank()) {
            Spacer(Modifier.height(Spacing.sm))
            RichAnswer(a.content)
        }
        if (a.sources.isNotEmpty() && !a.live) {
            Spacer(Modifier.height(Spacing.sm))
            SourceList(a.sources)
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
            .padding(vertical = Spacing.xxs)
    ) {
        Text(
            (if (show) "▾ " else "▸ ") + "思考过程（${text.length} 字）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        if (show) {
            Text(
                if (expandedWhileLive) text.takeLast(600) else text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.md, top = Spacing.xs)
            )
        }
    }
}

@Composable
private fun StepsSummary(steps: List<AiMessage>, live: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    val searches = steps.count { it.toolName == "web_search" || it.toolName == "fetch_url" }
    val others = steps.size - searches
    val summary = buildString {
        if (others > 0) append("查记录等 $others 项")
        if (searches > 0) {
            if (isNotEmpty()) append(" · ")
            append("联网检索 $searches 次")
        }
        if (isEmpty()) append("工具 ${steps.size} 次")
    }
    Column(
        Modifier.fillMaxWidth()
            .clickable { open = !open }
            .padding(vertical = Spacing.xxs)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                if (live) "正在查阅资料…" else summary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(Spacing.xxs))
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }
        if (open) {
            steps.forEach { step ->
                Spacer(Modifier.height(Spacing.xxs))
                SearchStep(step)
            }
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
            if (local) Icons.AutoMirrored.Filled.List else Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 1.dp).size(14.dp)
        )
        Spacer(Modifier.width(Spacing.xs))
        val lines = label.split("\n")
        if (lines.size > 1) {
            // 多个问答一行一条，字号比正文小一档
            Column {
                lines.forEach { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Text(
                label + if (done) (if (step.sources.isNotEmpty()) " · ${step.sources.size} 条结果" else "") else " …",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 搜索结果偶尔带 HTML 标签/实体（如 <em> 高亮），展示前再兜一层，避免界面上出现标记。 */
private fun plainSourceText(raw: String): String {
    if (raw.isBlank()) return ""
    var t = raw.replace(Regex("(?s)<[^>]+>"), "")
    val named = mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&nbsp;" to " ")
    for ((k, v) in named) t = t.replace(k, v, ignoreCase = true)
    return t.replace(Regex("\\s+"), " ").trim()
}

@Composable
private fun SourceList(sources: List<AiSource>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val sorted = sources.sortedByDescending { it.authority }
    Column {
        Text(
            (if (open) "▾ " else "▸ ") + "检索到的资料（${sources.size}）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable { open = !open }.padding(vertical = Spacing.xxs)
        )
        if (open) {
            sorted.forEach { s ->
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { runCatching { uri.openUri(s.url) } }
                        .padding(start = Spacing.md, top = Spacing.xs, bottom = Spacing.xxs)
                ) {
                    // 站点名优先展示（搜索结果的标题常常只是段落片段），标题作为第二行补充
                    val siteText = plainSourceText(s.site).ifBlank {
                        s.url.substringAfter("//").substringBefore('/')
                    }
                    val titleText = plainSourceText(s.title)
                    Text(
                        siteText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (titleText.isNotBlank() && !titleText.equals(siteText, ignoreCase = true)) {
                        Text(
                            titleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val meta = listOfNotNull(
                        s.date.takeIf { it.isNotBlank() },
                        if (s.authority >= 3) "权威来源" else null
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 简易 Markdown

private val RICH_TAG = Regex(
    "<chart>\\s*([\\s\\S]*?)</chart>" +
        "|<table>\\s*([\\s\\S]*?)</table>" +
        "|<sources>\\s*([\\s\\S]*?)</sources>" +
        "|<badge(?:\\s+tone=\"(\\w+)\"\\s*)?>([\\s\\S]*?)</badge>"
)

private val RICH_OPENERS = listOf(
    "<chart" to "</chart>",
    "<table" to "</table>",
    "<sources" to "</sources>",
    "<badge" to "</badge>"
)

/** 流式输出时某类标签可能还没闭合，截掉尾部半截，避免闪出原始标签。 */
private fun truncateUnclosedRich(s: String): String {
    var cut = s.length
    for ((openTag, closeTag) in RICH_OPENERS) {
        val start = s.indexOf(openTag)
        if (start >= 0 && s.indexOf(closeTag, start) < 0) cut = minOf(cut, start)
    }
    return s.substring(0, cut)
}

/** 正文：把 <chart>/<table>/<sources>/<badge> 渲染成对应组件，其余按 Markdown 文本渲染。 */
@Composable
private fun RichAnswer(text: String) {
    // 不能先 stripHtml，否则自定义标签会被当成 HTML 去掉；文本段交给 MarkdownText 各自清理
    val visible = remember(text) { truncateUnclosedRich(text) }
    val tokens = remember(visible) {
        val out = mutableListOf<RichToken>()
        var last = 0
        for (m in RICH_TAG.findAll(visible)) {
            if (m.range.first > last) out += RichToken.Text(visible.substring(last, m.range.first))
            val g = m.groupValues
            when {
                g[1].isNotBlank() || m.value.startsWith("<chart") -> out += RichToken.Chart(g[1])
                m.value.startsWith("<table") -> out += RichToken.Table(g[2])
                m.value.startsWith("<sources") -> out += RichToken.Sources(g[3])
                else -> out += RichToken.Badge(g[5], g[4])
            }
            last = m.range.last + 1
        }
        if (last < visible.length) out += RichToken.Text(visible.substring(last))
        out
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        tokens.forEach { token ->
            when (token) {
                is RichToken.Text -> if (token.body.isNotBlank()) {
                    SelectionContainer { MarkdownText(token.body) }
                }
                is RichToken.Chart -> ChartBlock(token.json.trim())
                is RichToken.Table -> TableSpecParser.parse(token.json)?.let { TableBlock(it) }
                is RichToken.Sources -> SourcesBlock(SourcesParser.parse(token.json))
                is RichToken.Badge -> InlineBadge(token.text.trim(), token.tone)
            }
        }
    }
}

private sealed interface RichToken {
    data class Text(val body: String) : RichToken
    data class Chart(val json: String) : RichToken
    data class Table(val json: String) : RichToken
    data class Sources(val json: String) : RichToken
    data class Badge(val text: String, val tone: String) : RichToken
}

@Composable
private fun MarkdownText(md: String) {
    val uri = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val clean = remember(md) { stripHtml(md) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        clean.split('\n').forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(Spacing.xxs))
                line.startsWith("#") -> {
                    val t = line.trimStart('#').trim()
                    Spacer(Modifier.height(Spacing.xs))
                    Text(inline(t, linkColor, codeBg), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                line.trimStart().startsWith("【") && line.trimStart().indexOf('】') in 1..14 -> {
                    val t = line.trimStart()
                    val end = t.indexOf('】')
                    Spacer(Modifier.height(Spacing.xs))
                    Text(t.substring(0, end + 1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    val rest = t.substring(end + 1).trim()
                    if (rest.isNotEmpty()) LinkText(inline(rest, linkColor, codeBg), uri)
                }
                Regex("^\\s*([-*•])\\s+").containsMatchIn(line) -> {
                    val indent = line.takeWhile { it == ' ' }.length
                    val t = line.trimStart().drop(1).trim()
                    Row(Modifier.padding(start = (4 + indent * 4).dp)) {
                        Text("• ", style = MaterialTheme.typography.bodyMedium)
                        LinkText(inline(t, linkColor, codeBg), uri)
                    }
                }
                Regex("^\\s*\\d+[.、)]\\s*").containsMatchIn(line) -> {
                    val m = Regex("^\\s*(\\d+)[.、)]\\s*").find(line)!!
                    Row(Modifier.padding(start = Spacing.xs)) {
                        Text("${m.groupValues[1]}. ", style = MaterialTheme.typography.bodyMedium)
                        LinkText(inline(line.substring(m.range.last + 1), linkColor, codeBg), uri)
                    }
                }
                line.startsWith(">") -> Text(
                    inline(line.trimStart('>').trim(), linkColor, codeBg),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                line.trim().matches(Regex("[-*_]{3,}")) -> Spacer(Modifier.height(Spacing.xs))
                else -> LinkText(inline(line, linkColor, codeBg), uri)
            }
        }
    }
}

@Composable
@Suppress("DEPRECATION")
private fun LinkText(text: AnnotatedString, uri: UriHandler) {
    androidx.compose.foundation.text.ClickableText(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        onClick = { off ->
            text.getStringAnnotations("url", off, off).firstOrNull()?.let { runCatching { uri.openUri(it.item) } }
        }
    )
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|(https?://[\\w\\-./?=&%#:~+@!,;]+[\\w/=#])|`([^`]+)`")

/** 行内：**粗体**、[文字](链接)、裸链接、`代码`。 */
private fun inline(s: String, linkColor: androidx.compose.ui.graphics.Color, codeBg: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in INLINE.findAll(s)) {
        append(s.substring(i, m.range.first))
        when {
            m.groupValues[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groupValues[2].isNotEmpty() -> {
                pushStringAnnotation("url", m.groupValues[3])
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) { append(m.groupValues[2]) }
                pop()
            }
            m.groupValues[4].isNotEmpty() -> {
                pushStringAnnotation("url", m.groupValues[4])
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) { append(m.groupValues[4]) }
                pop()
            }
            else -> withStyle(SpanStyle(background = codeBg)) { append(m.groupValues[5]) }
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
    AppCard(contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.extraColors.success))
            Spacer(Modifier.width(Spacing.xs))
            Text("记住这件事？", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Text("仅本机", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "「${p.content}」（${com.nutrilens.engine.MemoryCategory.label(p.category)}）",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            if (p.remainingSec > 0) "${p.remainingSec} 秒后自动记住，只保存在本机" else "正在保存…",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextButton(onClick = onConfirm) { Text("记住", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            TextButton(onClick = onUndo) { Text("不要", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** 去掉模型偶尔夹带的 HTML（<table>/<div>/<br> 等），并把表格行折成文本，避免界面上出现代码。 */
private fun stripHtml(src: String): String {
    var t = src
    // 表格：单元格之间用「 · 」，行尾换行
    t = t.replace(Regex("(?is)<\\s*/\\s*(td|th)\\s*>"), " · ")
    t = t.replace(Regex("(?is)<\\s*(br|/tr|/p|/div|/li)\\s*/?>"), "\n")
    // 其余标签直接删掉
    t = t.replace(Regex("(?is)<[^>]{1,200}>"), "")
    // 常见实体
    t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
    t = t.replace(Regex("\n{3,}"), "\n\n")
    return t.trim()
}


/** 剪贴板里的图片 URI；没有图片返回 null。 */
private fun clipboardImage(context: android.content.Context): Uri? {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as? android.content.ClipboardManager ?: return null
    val item = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
    val uri = item.uri ?: return null
    return uri.takeIf { context.contentResolver.getType(it)?.startsWith("image/") == true }
}

/**
 * 复用系统自带的文本选择菜单，只在「粘贴」被点击时插一手中转：
 * 剪贴板里是图片就作为附图，是文字则交回系统默认粘贴。
 */
@Composable
private fun rememberClipboardImageToolbar(onImagePasted: (Uri) -> Unit): androidx.compose.ui.platform.TextToolbar {
    val base = LocalTextToolbar.current
    val context = LocalContext.current
    return remember(base, context, onImagePasted) {
        object : androidx.compose.ui.platform.TextToolbar {
            override val status: androidx.compose.ui.platform.TextToolbarStatus
                get() = base.status

            override fun hide() = base.hide()

            override fun showMenu(
                rect: androidx.compose.ui.geometry.Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                base.showMenu(
                    rect,
                    onCopyRequested,
                    {
                        val image = clipboardImage(context)
                        if (image != null) onImagePasted(image) else onPasteRequested?.invoke()
                    },
                    onCutRequested,
                    onSelectAllRequested
                )
            }
        }
    }
}

/** 侧边栏：历史咨询会话，按「今天/昨天/近 7 天/更早」分组。 */
@Composable
private fun ConsultHistorySheet(
    sessions: List<ConsultSessionEntity>,
    currentId: Long?,
    onNew: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    onTogglePin: (Long) -> Unit
) {
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var renameTarget by remember { mutableStateOf<ConsultSessionEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ConsultSessionEntity?>(null) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("咨询记录", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onNew) {
                Icon(Icons.Filled.Add, contentDescription = "新对话")
            }
        }
        if (sessions.isEmpty()) {
            Text(
                "还没有历史对话",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
            )
            return@Column
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            for ((label, list) in groupConsultSessions(sessions)) {
                item(key = "hdr-$label") {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                    )
                }
                items(list, key = { it.id }) { s ->
                    val selected = s.id == currentId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { onOpen(s.id) }
                            .padding(start = 16.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (s.pinned) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = "已置顶",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            s.title.ifBlank { "新对话" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            IconButton(
                                onClick = { menuFor = s.id },
                                modifier = Modifier.size(Sizes.touch)
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "更多操作",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(expanded = menuFor == s.id, onDismissRequest = { menuFor = null }) {
                                DropdownMenuItem(
                                    text = { Text(if (s.pinned) "取消置顶" else "置顶") },
                                    onClick = { menuFor = null; onTogglePin(s.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text("重命名") },
                                    onClick = { menuFor = null; renameTarget = s }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuFor = null; deleteTarget = s }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    deleteTarget?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除这段对话？") },
            text = { Text("「${target.title.ifBlank { "新对话" }}」的全部消息会被删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(target.id)
                    deleteTarget = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } }
        )
    }
    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(30) },
                    singleLine = true,
                    label = { Text("标题") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.id, text)
                    renameTarget = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } }
        )
    }
}

private fun groupConsultSessions(
    sessions: List<ConsultSessionEntity>
): List<Pair<String, List<ConsultSessionEntity>>> {
    val todayStart = consultDayStart(0)
    val yesterdayStart = consultDayStart(-1)
    val weekStart = consultDayStart(-6)
    val today = mutableListOf<ConsultSessionEntity>()
    val yesterday = mutableListOf<ConsultSessionEntity>()
    val week = mutableListOf<ConsultSessionEntity>()
    val older = mutableListOf<ConsultSessionEntity>()
    for (s in sessions) {
        when {
            s.updatedAt >= todayStart -> today += s
            s.updatedAt >= yesterdayStart -> yesterday += s
            s.updatedAt >= weekStart -> week += s
            else -> older += s
        }
    }
    return listOf(
        "今天" to today, "昨天" to yesterday, "近 7 天" to week, "更早" to older
    ).filter { it.second.isNotEmpty() }
}

private fun consultDayStart(offsetDays: Int): Long {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.DAY_OF_MONTH, offsetDays)
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis
}
