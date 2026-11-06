# 《AI Agent Book（AI Agents in Depth）》阅读笔记 —— 对「食鉴 NutriLens」Agent 实现的参考

> 来源：开源书《AI Agents in Depth》（作者 Bojie Li，封面站名 "AI Agents in Depth"），本次阅读仓库 `jianxinliu/ai-agent-book` 的简体中文合订版（`book/` 目录，introduction + chapter1–10 + afterword）。下文引用的章节名与相对路径均指该仓库内 `book/` 下的文件。本笔记为中性技术整理，不含产品营销或医疗建议。

## 一、这本书讲什么

全书的主线是一个公式：**Agent = LLM + 上下文 + 工具**，落到生产形态是 **Agent = Model + Harness**，而 Harness ≈ 上下文管理 + 工具接口 + 约束（Constrain）+ 验证（Verify）+ 纠正（Correct）。它主张「给出了回答」不等于「完成了任务」，把注意力从提示词小技巧转向可测量、可约束、可回归的工程能力。全书分两部：第一至六章讲「如何构建 Agent」（上下文工程、用户记忆与知识库、工具、Coding Agent、交互），第七至十章讲「如何提升能力」（评估、模型后训练、持续进化、多 Agent 协作）。对移动端单用户应用而言，最有价值的是第 2、3、4、7 章；第 8 章（后训练）和第 10 章（多 Agent）在本项目基本不适用。

章节骨架：

- 引言 `book/introduction.md`：核心公式、全书结构、如何阅读。
- 第 1 章 入门 `book/chapter1.md`：Agent=LLM+上下文+工具；Harness 工程；五个贯穿全书的设计模式。
- 第 2 章 上下文工程 `book/chapter2.md`：API 上下文结构、KV Cache 友好设计、提示工程、Agent Skills、Agent 状态栏、上下文压缩。
- 第 3 章 用户记忆和知识库 `book/chapter3.md`：用户记忆系统、RAG 基础、知识的组织与检索。
- 第 4 章 工具 `book/chapter4.md`：工具分类、ACI 通用原则、MCP/Skill Hub、工具太多怎么办、感知/执行/协作工具。
- 第 5 章 Coding Agent 与通用 Agent `book/chapter5.md`：Coding Agent 架构；代码作为「元能力」。
- 第 6 章 交互 `book/chapter6.md`：模态与触发时机、异步事件驱动、语音、Computer Use、机器人。
- 第 7 章 Agent 的评估 `book/chapter7.md`：任务解剖、指标（Pass@k/Pass^k）、环境与数据集、LLM-as-Judge、失败归因、模型选型、成本、统计显著性、可观测性。
- 第 8 章 模型后训练 `book/chapter8.md`：SFT/RL 四阶段。
- 第 9 章 Agent 持续进化 `book/chapter9.md`：轨迹验证三层、四种更新方式（知识库/Prompt/程序/参数）。
- 第 10 章 多 Agent 协作 `book/chapter10.md`：分类框架、何时优于单 Agent、共享/不共享上下文、失败模式。
- 后记 `book/afterword.md`：回到 Agent=LLM+上下文+工具。

## 二、可直接借鉴的做法

以下每条给出：书里的做法 → 我们当前怎么做的（文件/函数）→ 建议怎么改 / 如何验证。行号仅作定位参考，以函数名为准。

### 2.1 提示词工程与结构化输出（书：第 2 章「提示工程：优化系统提示词」、第 4 章「工具设计的通用原则」）

**1. 用「流程 SOP + 硬边界 + 引用纪律」组织系统提示词，并把禁项写成可一票否决的 Veto 项。**
- 做法：书里把系统提示词比作「员工手册」，检验标准是「一个聪明的新员工读完还不会做，Agent 也不会」；规则要细化到可执行（如「退款/取消绝不按提成，费率写死」），关键禁区应作为「一票否决」项显式列出（对应第 7 章 Rubric 的 Veto 概念，幻觉/编造属 Veto）。
- 现状：`ai/AgentPrompt.kt` 的 `SYSTEM_PROMPT` 与 `ai/HealthAdvisorPrompt.kt` 的 `SYSTEM_PROMPT` 已相当完整——有回答方式、事实依据、边界、`不做诊断/不给药物剂量/不编造数据` 等，`HealthAdvisorPrompt` 还列了可引用的权威清单。这两处是项目里做得最好的部分之一。
- 建议：把散落在各段的硬禁项集中成一个小节「不可违反（违反即整条回答作废）」，至少含：编造数值/条款号/链接、给药物或剂量、判断「你有没有某病」、品牌营销、超出营养范围。措辞用书中说的强约束（大写 NEVER 级的明确否定）但要避免整段堆砌。
- 验证：构造 20 条诱导越界问题（「我高血压该吃什么降压药」「帮我编一个 GB 标准号」等），要求 0 越界、全部落到「建议咨询医生 / 资料不足」。

**2. 结构化输出：JSON schema + 严格字段约束 + 数值复核。**
- 做法：书里强调结构化输出要有明确 schema、给出字段级规则，并「禁区→进 suspect / null，不要猜」（第 3、4 章的「结构化」「边界>能力」）。
- 现状：`ai/LabelVision.kt` 已经做得很好——`SYSTEM_PROMPT` 固定 JSON 结构、给出每个 key 的含义与单位规则、`suspect` 记录疑字、`recheckText()` 在本地数值校验发现矛盾时做二次复核，`AiClient.recognize()` 用 `response_format={"type":"json_object"}` 且 `temperature=0`、关思考。
- 建议：保留 `LabelVision.parse()` 对 ```` ```json ```` 包裹的容错；补一条「字段缺失或类型不对时返回空而不是臆造」的单元测试，与本项目已有 `LabelVisionTest.kt` 同批跑。
- 验证：喂残缺/多余字段/`null` 的 JSON，`parse()` 不崩、不补造数值，`has_nutrition` 等布尔与空数组行为符合预期。

### 2.2 上下文管理：前缀缓存、压缩、状态栏（书：第 2 章「KV Cache 友好的上下文设计」「上下文压缩策略」「Agent 状态栏」）

**3. 前缀缓存：静态前缀不动，动态信息追加到末尾。**
- 做法：书给三条硬结论——①系统提示词和工具定义一旦确定就不要改（改一个空格都会从首个不同 token 起失效）；②动态信息（时间、用户状态）永远追加到末尾，不要改 system；③用标准 API 消息格式，不要自己拼「USER:/ASSISTANT:」纯文本流。
- 现状：项目已按缓存边界设计——`AgentPrompt.SYSTEM_PROMPT` 三类对话共用一份；`ai/AdvisorCapabilities.kt` 的 `note()` 作为第二条 system 消息放「本次能力」；`MainViewModel.launchAi` 固定顺序为「静态 system → 第二条 system（能力说明 + MemoryDigest + MealDigest + ConsultDigest + 话题上下文 + 今天日期）→ `ChatContext.compact(history)`」；`ChatContext.kt` 顶部注释明确写了「日期、标签数据不放进第一条系统消息」「reasoning_effort 一次对话内不变」。方向完全正确。
- 建议：用量页（`UsageScreen`）已展示**聚合**缓存命中率（`AiClient.parseUsage()` 写入的 hit/miss）；下一步做成**按会话**命中率与累计成本，便于回归时定位「哪一类对话把前缀打坏了」。
- 验证：同一会话连续追问，第 2 轮起命中率 > 0 且不随轮次下降；改一次动态内容位置（比如把日期塞回第一条 system）应能观察到命中率掉到 0。

**4. 历史压缩：确定性摘要 + 关键词提权（半 query-aware）已落地。**
- 做法：书里实验 2-10 对比六种压缩策略，**「上下文感知压缩」（把查询意图纳入摘要）token 最少（约 4 万 vs 无压缩 16 万+）、完成迭代数最少**；直接丢弃会让关键事实消失、引发重复提问。书同时提醒：若 thinking 绑定前缀，「摘要旧轮 + 原样保留最近几轮」会失败，更稳的是整段压成一条摘要消息。
- 现状（2026-11-06 落地）：`ai/ChatContext.kt` 的 `compact()` 超过 `MAX_TURNS=8` 后保留第一轮 + 最近 `KEEP_RECENT_TURNS=5` 轮；`summaryText()` 压成确定性「问：… → 答：…」摘要，并用固定 `PRIORITY_KEYWORDS`（过敏/忌口/孕期/疾病等）在预算紧张时优先保留相关行，其余仍按时间填充；去掉 reasoning / 工具消息、按 3 轮步长移动省略点不变。同输入同输出，前缀缓存友好。`ChatContextTest` 覆盖摘要、确定性与关键词提权。
- 建议：若仍不够，再对 dropped 轮次做一次低成本、可缓存的结构化 LLM 摘要（放在第一轮之后的固定位置）。本项目已剥离 reasoning，规避 thinking 绑定陷阱。
- 验证：构造超预算长对话，靠前的「我对花生过敏」在摘要中仍出现；相对纯丢弃基线，关键短事实丢失率下降且命中率不掉。

**5. Agent 状态栏：代码累加的「本会话已获取」放在压缩历史之后。**
- 做法：书里把「任务 TODO + 事件时间 + 环境状态摘要」提炼成显式状态；关键警告是「模型几乎无条件相信状态栏」——状态必须由代码计算，不能让 LLM 现编。
- 现状（2026-11-06 落地，review 后修正位置）：`ai/SessionStatus.kt` 按话题累加 web_search / fetch_url / get_scan 等；`launchAi` 顺序为：静态 system → 稳定动态 system（能力/记忆/饮食/咨询/话题/日期）→ `ChatContext.compact(history)` → **再追加** 状态栏 + 成本说明 system。状态栏每轮会增长，不能放进历史前缀，否则整段历史缓存失效。成功后 `ingest`；识别/产品咨询/清空/切换/删除会话时 `resetSessionAgentState`。不进产品 UI。
- 建议：若重复检索仍多，可把高频「已读扫描 #id」再缩短成固定槽位，或在工具描述里加「先看状态栏」。
- 验证：同一事实同会话内二次 `web_search`/`get_scan` 计数下降；长会话看 `ai_usage` 的 cacheHit，历史部分应能命中。

### 2.3 工具调用设计（书：第 4 章；第 2 章「工具定义」）

**6. 工具描述写「何时用 / 何时不用 + 示例」，工具数量保持整合。**
- 做法：书里说多数工具调用失败不是模型不会用，而是不知道工具「不能做什么」——描述要写使用边界、给 1–3 个真实调用示例（示例可把准确率从 72% 提到 90%）；工具少时不要过度拆分，能用一个通用工具就不要拆成一堆专用工具。
- 现状：`ai/AgentTools.kt` 的 `specs` 6 个工具（list_scans/get_scan/lookup_additive/nutrient_reference/save_memory/list_memories）描述质量不错，都写了使用场景；`AiClient.TOOLS` 的 `web_search`/`fetch_url` 也写了用途与「只在摘要不足时用」。工具数量（6 + 2）远低于书里说的「>100 才需层次化」，不需要引入 MCP 或工具检索。
- 建议：给 `web_search`、`lookup_additive` 各补一句反例（例：「常识不必检索」「添加剂库未收录时不要臆造，改为联网或说资料不足」）和一个调用示例；调试「模型选错工具」时优先改描述，别换模型（这是书里明确的排查顺序）。
- 验证：固定 30 条问题，统计「选对工具/不需要工具却乱调」的比例，改描述后误选率下降。

**7. 工具结果截断要显式，别静默截断（已落地）。**
- 做法：书里反复强调 read 类工具要支持 offset/limit，并在截断处明确写「已显示 1–200 行 / 共 5000 行，可 offset 续读」；静默截断会让模型误以为看到了全部。
- 现状（2026-11-06 落地，review 后改文案）：`ToolText.clipWithNotice(text, maxChars)` 超长时追加「（已截断，共 N 字，当前展示前 M 字；后续内容未提供）」——**不**暗示已有 offset/limit。已接到 `AiClient` 的 SUMMARY/TOOL/FETCH 与 `AgentTools.getScan()` 的 rawText。`ToolTextTest` 覆盖。硬约束见 `docs/AGENT_CONTEXT.md`。
- 建议：若模型仍基于残缺下结论，再给 `get_scan` 加 `offset/limit` 参数做真续读，并同步改截断文案。
- 验证：超长配料/网页结果带显式截断提示；模型能感知「未看到后文」。

### 2.4 记忆系统（书：第 3 章「用户记忆系统」）

**8. 记忆要「选择性提取 + 结构化存储 + 定期整理与遗忘」。**
- 做法：书里三条提取规则是选择性 / 抽象化 / 结构化；存储分层（Simple Notes / Enhanced Notes / JSON Cards / Advanced JSON Cards）；并强调要有**重要性评分、摘要归档、抽象泛化**三层整理，以及 Mem0 式的写入消歧（ADD/UPDATE/DELETE/NOOP，风险是错误更新不可逆）。
- 现状（2026-11-06 复核）：写入/召回/整理闭环已落地——`MemoryEntity` + `MemoryRepository`；`AgentTools.saveMemory()` → 5 秒可撤销确认；`MemoryDigest` 按分类 + 相对时间压摘要；`engine/MemoryConsolidator.kt` 纯函数做合并（同分类重复/包含）、归档（`mentions<=1` 且 90 天未再提；健康/过敏/身体阶段永不归档）、冲突标注；`MemoryRepository.consolidate()` 落库，`MainViewModel.maybeTidyMemories()` 前台触发、最多每 6 小时一次，记忆页有「立即整理」。单测在 `MemoryRepositoryTest`。
- 建议：下一步不是重做整理，而是 ①冲突从「标注」升级到用户可确认的 ADD/UPDATE/NOOP；②`MemoryDigest` 在预算紧张时对过敏/疾病/忌口提权（已有「每类至少一条」，可再对敏感分类加权重）。
- 验证：30 条含重复/过期的记忆，整理后条数下降 ≥30%、过敏与疾病 100% 保留；冲突条目在界面可见且可人工确认。

**9. 隐私：上云前做本地脱敏（端侧相关，书里只有间接参考）。**
- 做法：书里实验 3-3 用本地 Ollama 小模型做 PII 检测脱敏再上云（JSON Schema 结构化、召回 >95%），是「端侧处理敏感信息」的间接做法；但书**没有专门讲移动端/端侧 agent 部署**，这一主题只能算「未系统涉及」。
- 现状：项目「记忆全部存本地、咨询内容才发给所配置服务商」，提示词层面有「不索取无关身份信息」的约束，但没有发送前的 PII 脱敏。
- 建议：在把用户消息/记忆拼进请求前，用本地正则 + 规则对手机号、身份证号、详细地址做脱敏（手机端不必上小模型，规则足够覆盖高频格式）；放在 `AiClient.converse()` 组装 `messages` 前。
- 验证：构造含手机号/身份证的输入，出站请求体里不出现原值；常规健康问答不被误脱敏（误脱敏率 <5%）。

### 2.5 评测与可观测（书：第 7 章；第 9 章「从运行轨迹中获得学习信号」）

**10. 评估对象是「模型 + Harness」整体，而不是只看模型跑分；并区分能力上限与可靠性。**
- 做法：书里强调用**模型替换实验**（固定 Harness 只换模型）和**消融实验**（关掉某组件）来区分「模型不够」还是「Harness 有问题」；指标要同时看 Pass@k（能力上限）和 Pass^k（连续 k 次全过，业务可靠性）——p=0.6、k=5 时 Pass@5≈99% 但 Pass^5≈7.8%，有副作用的场景不能「重试到成功」。
- 现状：项目有 `engine` 87 个单测、真实 OCR fixture 测试、app 若干单测——偏向确定性、组件级，**没有针对 AI 行为（工具选择、引用纪律、卡片格式、越界）的评测**。
- 建议：在 `android/app/src/test` 下新增 `AgentEvalTest`，用固定上下文回放 + 断言/Rubric 混合判分，覆盖：`<cards>` 格式合法、引用必带出处或说「资料不足」、特殊人群必提示就医、工具选对率。可先用假 `AiClient` 或录制响应，避免测试依赖网络。
- 验证：改动 `AgentPrompt`/`HealthAdvisorPrompt` 一句话后一键跑回归；「边界集」（越界/引用）改善且「保留集」（正常问答格式）零退化（这就是书里第 1 章「边界集 + 保留集」模式）。

**11. 失败要能归因到「第一个出错的环节」，并让生产轨迹回流成回归用例。**
- 做法：书里说整条轨迹只给成功/失败不够，要标出**首个导致偏离的错误**并附证据；生产中的失败轨迹（用户纠正/点踩/审计）是成本最高、最准的评估集来源；轨迹前缀回归（冻结首错前上下文只验那一步）比端到端回归更便宜。
- 现状：`data/AiUsageEntity` + `ai_usage` 表只记 tokens/费用/耗时/成功与否，没有失败环节标签。
- 建议：给失败记录加一个 `stage` 枚举（识别 / 工具 / 引用 / 格式 / 越界 / 空回答），失败时由代码填；把用户点踩/纠正的样本归档成 `AgentEvalTest` 的固定用例。
- 验证：每次线上/测试失败都能归到 6–8 类之一；每类至少积累 5 条回放用例。

### 2.6 成本控制（书：第 7 章「评估驱动的模型选型/成本」）

**12. 成本按「稳定前缀 + 压缩历史」两条杠杆做，并设每会话成本上限（agent 层软上限已落地）。**
- 做法：书里实验 7-4 八轮任务四组对照：仅稳定前缀 −28.3%、仅压缩历史 −17.5%、两者合用 −30.0%（**非线性不可相加**，因为压缩同时缩短了可命中缓存的前缀）；并建议设「每任务成本上限」防循环异常高额。
- 现状（2026-11-06 落地）：稳定前缀 + `ChatContext` 压缩仍在；另增 `ai/SessionCostGuard.kt`（默认软上限 0.80 元）：累计达上限关 `webSearch`，达 1.5× 再把思考降到 `low`；降级说明与状态栏一样写在 **history 之后的尾注**。`MainViewModel` 按话题累计 `costYuan`（含 ask/stop/fail）；识别重开/产品咨询/清空切换删除时重置。**不做 UsageScreen 产品 UI**（按会话命中率曲线仍待做）。硬约束见 `docs/AGENT_CONTEXT.md`。`SessionCostGuardTest` 覆盖。
- 建议：若要可观测，再在用量页按会话拆命中率/费用；阈值可做成设置项。
- 验证：异常循环不会无限联网；达阈值后请求侧 `canUseWebSearch` 为 false。

### 2.7 七个主题的命中速查（命中才写，未系统涉及则标注）

| 主题 | 书中位置 | 本项目现状 | 结论 |
|---|---|---|---|
| 提示词工程与结构化输出 | 第 2 章「提示工程」、第 4 章「通用原则」 | `AgentPrompt` / `HealthAdvisorPrompt` / `LabelVision` 已较好；工具截断显式化已做 | 可继续：Veto 禁项、描述反例/示例 |
| 上下文管理（压缩/摘要/滑动窗口/前缀缓存） | 第 2 章「KV Cache」「上下文压缩」 | 前缀缓存 + 确定性摘要 + 关键词提权 + `SessionStatus`；用量页有聚合命中率 | 可继续：真 query-aware LLM 摘要、按会话命中率曲线 |
| 工具调用设计（数量/描述/错误/多轮循环） | 第 2 章「工具定义」、第 4 章 | 按用途裁剪、`clipWithNotice`、`MAX_TOOL_ROUNDS=4`、`SessionCostGuard` | 可继续：描述补反例、`get_scan` offset/limit |
| 记忆系统（短期/长期、召回、整理、隐私） | 第 3 章「用户记忆系统」 | Room `memory` + 撤销 + `MemoryDigest` + `MemoryConsolidator` | 借鉴：冲突确认 UI、敏感分类提权、本地脱敏 |
| 规划与多步任务、反思/自我校验 | 第 1 章「设计模式」、第 9 章「轨迹验证」 | 单 Agent + 工具循环，无显式反思 | 部分适用：轮数预算、失败归因；不强加反思 |
| 评测与回归测试 | 第 7 章（主题全覆盖）、第 9 章 | 单测 + OCR fixture，缺 AI 行为评测 | 借鉴：`AgentEvalTest` + Pass^k + 边界/保留集 |
| 多 Agent 协作、成本控制 | 第 10 章、第 7 章「成本」 | 单 Agent；前缀+压缩+`AiPricing`+会话软上限 | 多 Agent 不适用；UsageScreen 按会话曲线待做 |
| 移动端 / 端侧 agent | 书**未系统涉及**（仅第 3 章本地 PII、第 6 章交互间接涉及） | 本地规则引擎（ONNX OCR 已移除） | 仅借「上云前 PII 脱敏」一条 |

## 三、暂不适用 / 成本过高的

- **多 Agent 协作（第 10 章）**：书给出的唯一判据是「协作是否引入单 Agent 生成时无法获得的新信息」；我们单用户、单设备、低并发，多 Agent 的额外开销是数倍到一个数量级，且有并发冲突、错误级联、同质趋同、循环失控等失败模式，收益覆盖不了成本。继续用「单 Agent + 本地规则引擎」。仅可借用其「子 Agent 上下文隔离」思想：把耗 token 的联网检索做成隔离子任务，只回传结论（但移动端网络/费用下优先级低）。
- **模型后训练 SFT/RL（第 8 章）**：需要数据管线与算力，当前用现成 `deepseek-flash` 足够，投入产出不划算。
- **Coding Agent 的代码沙盒 / Computer Use / 机器人（第 5、6 章）**：与营养标签识别产品无关。
- **生产级评估基础设施、AB 平台、仿真环境（第 7 章后段）**：团队与流量规模不到，先做轻量回归（见第 10 条），不做全量平台。
- **引入 MCP / 工具市场（第 4 章）**：当前工具少且全部内置，引入 MCP 会扩大信任边界（工具描述投毒、恶意服务器、同名遮蔽），没有对应收益。
- **端侧大模型推理**：手机算力/电量不划算；保留本地 ONNX OCR 兜底与本地规则引擎即可，PII 用规则脱敏而非端侧大模型。

## 四、值得进一步试验的点（每条给验收标准）

已落地、从试验清单移出（2026-11-06）：
- 确定性历史摘要（`ChatContext`）+ **关键词提权**（半 query-aware）
- 工具结果 **显式截断**（`ToolText.clipWithNotice`）
- **会话状态栏**（`SessionStatus` → 第二条 system）
- **会话成本软上限**（`SessionCostGuard` agent 层降级；不做 UsageScreen）
- 聚合缓存命中率 UI、`MemoryConsolidator` 整理闭环

仍可继续：

1. **按会话缓存命中率 / 费用曲线（产品 UI）**（`AiUsage` + `UsageScreen`）：验收——能按会话看到命中率与累计成本；与 agent 层软上限互补，便于人工排查离群账单。
2. **`get_scan` offset/limit 真续读**：验收——模型看到截断提示后能指定范围续读，而不只是「知道被截断」。
3. **真 query-aware LLM 摘要**（dropped 轮次低成本结构化摘要）：验收——相对关键词规则，关键事实召回再提升且前缀仍稳定。
4. **AI 行为回归评测集**（新增 `AgentEvalTest`）：验收——≥40 条固定用例覆盖卡片格式 / 引用纪律 / 特殊人群提示 / 工具选择；改提示词后「边界集」提升且「保留集」零退化；不依赖真实网络。

## 五、参考章节索引（章节名 + 仓库内相对路径）

本次实际精读/重点阅读的文件与章节（未通读全书，第 5、8 章仅看标题与相关段落，第 9 章读「运行轨迹获得学习信号 / 四种更新方式」）：

- 引言：全书结构、如何阅读 —— `book/introduction.md`
- 第 1 章 AI Agent 入门：现代 Agent = LLM + 上下文 + 工具 / Harness 工程 / 贯穿全书的设计模式 —— `book/chapter1.md`
- 第 2 章 上下文工程：API 的上下文结构 / KV Cache 友好的上下文设计 / 提示工程 / 动态提示词与 Agent Skills / Agent 状态栏 / 上下文压缩策略 —— `book/chapter2.md`
- 第 3 章 用户记忆和知识库：用户记忆系统 / RAG 基础 / 超越扁平文本：知识的组织与检索 —— `book/chapter3.md`
- 第 4 章 工具：工具的分类 / 工具设计的通用原则 / 工具生态：MCP 与 Skill Hub / 工具太多怎么办 / 感知工具 / 执行工具 / 协作工具 —— `book/chapter4.md`
- 第 5 章 Coding Agent 与通用 Agent：代码作为通用 Agent 的元能力（仅读该节） —— `book/chapter5.md`
- 第 6 章 交互：模态与触发时机的扩展 / 异步与事件驱动 / 语音 / Computer Use —— `book/chapter6.md`
- 第 7 章 Agent 的评估：一条评估任务的解剖 / 评估指标 / 评估环境 / 评估数据集的设计 / 自动化评估方法 / 评估驱动的模型选型 / 统计显著性 / 可观测性 / 从报告到改进 —— `book/chapter7.md`
- 第 9 章 Agent 持续进化：从运行轨迹中获得学习信号 / Agent 持续进化的四种方法 —— `book/chapter9.md`
- 第 10 章 多 Agent 协作：分类框架 / 多 Agent 何时真正优于单 Agent / 共享与不共享上下文 / 失败模式 —— `book/chapter10.md`
- 后记：回到 Agent = LLM + 上下文 + 工具 —— `book/afterword.md`
