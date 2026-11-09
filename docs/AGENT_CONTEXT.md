# Agent 上下文管理硬约束

给后续改 `launchAi` / `ChatContext` / 工具结果 / 会话状态的人看。
对照书笔记见 `docs/agent-book-notes.md` §2.2；实现入口在 `MainViewModel.launchAi`。

违反下面任一条，通常会表现为：缓存命中率骤降、重复检索、关键忌口丢失、费用失控。
改动前先读本节；改动后跑 `:app:testDebugUnitTest --tests 'com.nutrilens.app.ai.*'`。

## 1. 请求消息顺序（不可乱）

`launchAi` 组装 `payload` 的顺序必须是：

1. **静态 system**：`AgentPrompt.effective(...)`（三类话题共用，保证最长公共前缀）。
2. **稳定动态 system**：能力说明 + MemoryDigest + MealDigest + ConsultDigest + 话题上下文 + 今天日期 + 跳过提醒。
   - 这里只放「本会话内相对稳定」的内容；日期可以在这里，因为每天变一次、可接受。
3. **压缩历史**：`ChatContext.compact(history)`。
4. **每轮易变尾注（单独一条 system，必须在 history 之后）**：当前时刻说明（`MainViewModel.nowNote()`，分钟级）+ `SessionStatus.note()` + `SessionCostGuard` 降级说明。

**禁止：**

- 把 `SessionStatus` / 成本说明 / 精确时刻塞回第 2 条 system，或插到 `compact(history)` 之前——状态栏每轮增长、时刻每分钟变化，会让整段历史前缀失效。`MealDigest` 进入稳定前缀时只写时段（`engine/MealClock` 的 label），不写 HH:mm。
- 在第 1 条静态 system 里写日期、用户记忆、标签原文、会话状态。
- 同一会话中途改 `reasoning_effort` / 工具定义顺序（会打坏已命中的前缀）。
- 后续轮次重复上传首轮图片。

## 2. 历史压缩

- `ChatContext`：`MAX_TURNS=8`，`KEEP_RECENT_TURNS=5`；省略步长 3 轮。
- 被省略轮次压成确定性「问→答」摘要，**不要**静默丢弃。
- `PRIORITY_KEYWORDS` 只放强事实词（过敏/忌口/疾病/孕期等）；不要加「减脂/儿童/大豆/不吃」这类易泛滥词。
- 预算紧张时：**优先保留命中关键词的行，且从新到旧填充**，再按时间补齐。
- 压缩前剥离 reasoning / tool 消息；摘要必须确定性（同输入同输出），便于缓存与单测。

## 3. 工具结果预算

- 超长结果一律走 `ToolText.clipWithNotice`，禁止 `.take(N)` 静默截断。
- 截断文案写「后续内容未提供」；**不要**写「可指定范围 / offset / limit」，除非真的实现了续读参数。
- 当前接入点：`AiClient` 的 SUMMARY / TOOL / FETCH，以及 `AgentTools.getScan` 的 `rawText`。
- 新增工具若返回长文本，必须走同一 helper。

## 4. 会话状态栏与成本软上限

- `SessionStatus`：按话题用代码累加已检索/已读扫描等；**禁止**让模型自己总结「我已经查过什么」。
- 成功路径 `ingest(out.messages)`；编解码会丢掉 tool 消息的入口（如打开历史咨询）**不要**空 `ingest`。
- `SessionCostGuard`：默认软上限 0.80 元 → 关联网；1.5× → 思考降为 `low`。用 `guard()`，不要叫 `apply()`（与 Kotlin 作用域函数冲突）。
- 费用计入：成功与 ask 暂停用 `ConverseResult.costYuan`；失败/停止用 `AiClient.failedConverseSpendListener`。不要只在 happy path 加成本。

## 5. 何时必须 `resetSessionAgentState`

下列入口都要同时清掉该话题的 `SessionStatus` 与 `SessionCostGuard`：

- 清空当前对话
- 新建 / 切换 / 删除咨询会话
- 识别重开（同一话题新一轮产品上下文）
- 从结果页进入产品咨询（新话题上下文）

漏重置的典型症状：状态栏还挂着上一次扫描的「已读 #id」，或成本软上限带着上一段对话的累计值。

## 6. 回归检查清单（改上下文相关代码后）

- [ ] `payload` 顺序仍是：静态 → 稳定动态 → compact(history) → 尾注
- [ ] 状态栏/成本说明不在 history 之前
- [ ] 新开对话路径都调用了 `resetSessionAgentState`
- [ ] 长工具结果带显式截断说明，且文案未暗示未实现的续读 API
- [ ] `PRIORITY_KEYWORDS` 无易泛滥词；摘要测例仍绿
- [ ] ask / stop / fail 费用仍计入会话软上限
- [ ] `:engine:test` 与 `:app:testDebugUnitTest` 通过

## 7. 相关文件

| 职责 | 路径 |
|---|---|
| 组装顺序 | `android/app/.../vm/MainViewModel.kt` → `launchAi` |
| 历史压缩 | `android/app/.../ai/ChatContext.kt` |
| 显式截断 | `android/app/.../ai/ToolText.kt` |
| 状态栏 | `android/app/.../ai/SessionStatus.kt` |
| 成本软上限 | `android/app/.../ai/SessionCostGuard.kt` |
| 费用回传 | `AiClient.kt` / `AiModels.kt`（`ConverseResult.costYuan`、`failedConverseSpendListener`） |
| 单测 | `android/app/src/test/.../ai/*` |
