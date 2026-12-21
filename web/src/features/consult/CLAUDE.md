module: src/features/consult/
level: L2
parent: ../CLAUDE.md
members:
  AiAdvisorScreenView.tsx: 咨询（tab 根）与 AI 解读（二级）共用容器，零参数导出 AiAdvisorScreenView
  ConsultComposer.tsx: 输入栏（多行自适应、发送/停止、图片附件选择+预览+清除、桌面 Enter 策略）
  ConsultMessageViews.tsx: 用户气泡、助手答案卡（思考/工具步骤/正文/来源）、记忆候选卡、追问卡片
  ConsultRichText.tsx: 轻量 Markdown 与 RichAnswer（复用共享 ChartBlock/TableBlock/SourcesBlock/InlineBadge）
  ConsultSessionsSheet.tsx: 历史会话抽屉（按日期分组、置顶、重命名、删除、新建）与确认对话框
  ConsultApp.ts: 局部 AppModel 契约 ConsultApp / MaybePromise
  consultLogic.ts: 纯逻辑（聊天条目合并、追问卡片、流式阶段文案、滚动跟随判定、金额/token 格式、会话分组）
  consultLogic.test.ts: consultLogic 单测（23 例，node 环境）
  richText.ts: 文本清洗与富块分词纯函数（decodeEntities/stripHtml/plainSourceText/truncateUnclosedRich/tokenizeRich）
  richText.test.ts: richText 单测（24 例，node 环境）
  consult.css: 咨询页移动优先样式（390–430px，令牌来自 theme.css，暗色随变量切换）
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
---

# 咨询与 AI 解读

Android `AiAdvisorScreen.kt`（1620 行，最大单页）的 React 移植。同一组件服务两个 Screen：

- `Screen.CONSULT`（tab 根页）：标题「健康咨询」，杂志页眉 + 新会话 + 历史按钮，无返回；根元素带 `consult-screen--tab`，底部给 tab 栏留白。
- `Screen.AI`（二级页）：按 `app.aiTopic` 显示「AI 营养解读」/「AI 配料表解读」；`AppTopBar` 带返回 `app.back()`，不显示新会话/历史（与 Android 仅 CONSULT 传 `showHistory = true` 一致）。

## 数据与动作

只通过 `useApp<ConsultApp>()` + `useAppState(app)` 读写；不导入 AppModel 实现，不直接访问 DB / AiClient。`ConsultApp`（`ConsultApp.ts`）声明：

- 状态：`ui.screen`、`ai`（`messages`、`streaming`、`loading`、`error`、`pendingAsk`、`importantSkipped`）、`aiTopic`、`aiSettings`（`isConfigured`、`showThinking`）、`currentConsultId`、`consultSessions`、`consultStarters`、`consultImage`、`pendingMemories`、`showProfileIntro`。
- 动作：`navigate`、`back`、`askAi`、`stopAi`、`retryAi`、`askMany`、`submitAskAnswers`、`skipAsk`、`confirmPendingMemory`、`undoPendingMemory`、`saveProfileIntro`、`dismissProfileIntro`、`attachConsultImage`、`clearConsultImage`、`newConsult`、`openConsultSession`、`deleteConsultSession`、`renameConsultSession`、`togglePinConsultSession`、`refreshConsultStarters`。
- `imageUrl(path): Promise<string | null>`：把消息里的本地图片路径换成可显示地址；AppModel 契约尚未定稿，该成员按 home 模块既有用法补在局部接口里。
- 动作返回 `MaybePromise<T> = T | Promise<T>`（AppModel 未定稿时同步/Promise 都能编译）；页面统一 `void app.xxx()` 调用，不持有过期闭包。
- 空白与空值以 AppModel 为准：`isEmpty = visibleMessageCount(messages) === 0 && !loading && error == null`；不自己维护消息副本。

## 页面结构

- 未配置 AI：不显示输入栏；展示「开始营养咨询 / 配置你选择的 AI 服务后，即可讨论营养、食品与日常饮食。/ 连接 AI 服务卡（去配置 AI → `navigate(Screen.AI_SETTINGS)`）/ 信任说明」，文案对齐 Android。
- 空态（CONSULT 且已配置）：`BrandLeafLensIcon` 极光占位 → 「随时聊聊怎么吃」→ 副文案 → `ProfileIntroCard`（`showProfileIntro` 时）→ 三条 `consultStarters`（点击 `askAi(q)`）。进入空态/切换会话时调用 `refreshConsultStarters()`（不传 force；去重由 AppModel 负责）。
- 消息区：`buildChatItems([...messages, ...streaming], loading, streaming.length > 0)` 合成条目 → 用户气泡（图片走 `app.imageUrl`）/ 助手答案卡。其下依次为错误卡（重试 `retryAi()`）、`pendingMemories` 候选卡（记住 / 不要）、`importantSkipped` 提示、`AskQuestionCard`、多选 `FollowUpCards`。
- 答案卡：头部「顾问」+ 流式阶段文案（由 `liveStatusText` 给出）；已完成显示「用时 X 秒 · N tokens · ≈¥x」；思考块（`showThinking` 且 `reasoning` 非空，默认折叠，流式且还没有正文时展开显示最后 600 字）；工具步骤折叠（`stepsSummary` + `stepLabel`）；正文 `RichAnswer`；来源 `ConsultSourcesList`（完成后才显示，按 `authority` 降序）。
- 输入栏：`ConsultComposer`；本地草稿只存在页面 `draft`，发送时 `trim()` 非空且非 loading 才清空并调用 `askAi(q)`。`ConsultComposer` 用隐藏的 `<input type="file" accept="image/*">` 读 dataURL，经 `AiImagePayload.encodeDataUrlForAi` 缩到长边 1600 的 JPEG（失败退回原图）后 → `app.attachConsultImage(dataUrl)`，预览 + 清除（`clearConsultImage`）。桌面（`pointer: fine`）Enter 发送、Shift+Enter 换行，输入法组字（`isComposing`/`keyCode 229`）不发送；移动端只走发送按钮。输入栏在 `pendingAsk` 时占位文案变为「也可以直接打字回答…」。
- 跟随滚动：`followingRef` 初始 true；用户滚动时用 `isNearBottom(overflow, 72px)` 决定是否跟随（上滚后不再拉回）。新用户轮次/切换会话 → 强制 `following = true` 并滚到底；流式按 `streamChars / 80` 分桶节流触发布局后的 `scrollTop = scrollHeight`。
- 会话抽屉：`ConsultSessionsSheet`；仅 CONSULT 渲染；按 Today/Yesterday/近7天/更早 分组（本地零点起算，含今天共 7 天）。支持新建、切换（`openConsultSession`）、置顶、重命名、删除（二次确认），并处理 Esc / 遮罩关闭、打开时锁 body 滚动。置顶/重命名/删除后抽屉保持打开，切换/新建后关闭。
- 自适应/可达性：390–430px 单列无横向溢出；按钮与链接由 CSS 保证命中区 ≥44px（小圆角图标按钮 44px）；`aria-label`、`aria-expanded`、`role="dialog"` 齐备。

## 富文本

- `richText.ts`（纯函数）：`truncateUnclosedRich` 丢弃尾部未闭合的自定义富块（流式稳定）；`tokenizeRich` 按 `<chart>` / `<table>` / `<sources>` / `<badge tone="...">` 切块，坏 JSON 不抛出；`stripHtml` / `decodeEntities` / `plainSourceText` 清掉模型夹带的 HTML 与实体。
- `ConsultRichText.tsx`：文本段走轻量 Markdown（标题、`【小标题】`、列表、引用、粗体、链接、行内代码；`MarkdownText` 内先 `stripHtml`，对齐 Android）；富块复用共享 `ChartBlock` / `TableBlock` / `SourcesBlock` / `InlineBadge`（解析器 `TableSpecParser` / `SourcesParser` / `ChartSpecParser` 均来自 `ui/components`）。解析失败的富块直接丢弃。
- 共享组件（`ui/components/index.ts`）：`AppCard`、`AppTopBar`、`PrimaryButton`、`StatusBadge`、`AskQuestionCard`、`ProfileIntroCard`、`ChartBlock`、`TableBlock`、`SourcesBlock`、`InlineBadge`。共享 `AskQuestionCard`/`ProfileIntroCard` 的回调是 `Map<string,string>`，页面转成契约要求的 `Record<string,string>`（`Object.fromEntries`）后调 `submitAskAnswers` / `saveProfileIntro`。
- 图标：`AppIcon`（plus / history / close / image / chevron-right / leaf / search / book）与 `BrandLeafLensIcon`；发送/停止用组件内联 SVG（共享图标集没有）。

## 测试

`pnpm typecheck && pnpm test`（全量 95 个测试文件、880 例；其中本模块 `consultLogic.test.ts` 23 例、`richText.test.ts` 24 例，node 环境、无 jsdom）。覆盖：聊天条目合并（思考/步骤/来源/流式 live/隐藏消息/工具后无收尾）、追问卡片、流式阶段文案、工具汇总与标签、滚动跟随判定、金额/token/耗时格式、会话分组与排序边界、实体/标签清洗、空白富块截断、富块分词与流式半截标签。

## 与 Android 的已知差异

- 仅 CONSULT 显示新会话/历史；AI 解读页按 Android `showHistory = false` 只保留返回。
- Android 极光思考球（`AuroraThinkingOrb`）在 Web 用 `BrandLeafLensIcon` 圆形容器占位；不实现 Neo/Aurora 多视觉风格变体，统一使用 `theme.css` 令牌（暗色自动适配）。
- 不支持从剪贴板粘贴图片（Android 输入框有剪贴板图片钩子）；Web 用 `<input type="file">` 选图。
- 共享 `ProfileIntroCard` 默认展开，Android 的卡片默认收起；未覆盖共享组件行为。
- 流式滚动用 `scrollTop = scrollHeight` 立即跟随（Android 为 `animateScrollBy/ToItem`）；判定逻辑同源。
- `askAi` 的图片消费、`refreshConsultStarters` 的 400ms 防抖/指纹去重、标题生成、`pendingMemories` 倒计时都依赖 AppModel；页面只调用契约动作，不在页面内重复实现。

## 维护

- 修改 `consultLogic.ts` / `richText.ts` 先改/补对应 `*.test.ts`。
- AppModel 落地后：去掉 `ConsultApp.ts` 的重复声明（或让其 `extends AppModel`），核对 `imageUrl`、`submitAskAnswers`/`saveProfileIntro` 的参数形状（`Record<string,string>`）与 `ai` 的 `streaming` 字段。
- 主题令牌改动只改 `consult.css`，不要写死颜色。
