# 提示词总览

本文件索引 App 里所有发给模型的提示词：谁负责、在哪、输出什么结构、谁解析。
新增或修改提示词时先看这里的「修改约定」，避免只改一半。

提示词**故意分散**在各自的功能文件里，而不是集中到一个 `Prompts.kt`：

- 每个提示词和它的 JSON schema、解析函数、单测放在同一文件，改字段时不会漏改另一半
  （历史上 `volume_ml`、`grams` 都是靠同文件对照才没漏）。
- 对话类提示词有「静态前缀 / 动态上下文」的分层要求，混在一起容易被误改而破坏前缀缓存。

## 1. 对话与解读（走 `AiClient.converse`，SSE 流式）

| 提示词 | 文件 | 入口 | 用途 |
| --- | --- | --- | --- |
| 通用咨询系统提示 | `android/app/src/main/java/com/nutrilens/app/ai/AgentPrompt.kt` | `AgentPrompt.effective(custom, language, systemLang, answerStyle)` | 所有咨询对话的静态系统提示：全能营养健康顾问身份、自适应回答深度、追问卡片 `<cards>`、权威来源、表达方式、图表/徽章/表格/来源标签规则；再拼用户自定义提示、语言规则、风格规则 |
| 营养解读上下文 | `android/app/src/main/java/com/nutrilens/app/ai/HealthAdvisorPrompt.kt` | `contextMessage(result, rawText)` + `interpretationRequest()` + `followUpRequest(q)` | 标签扫描后的「AI 解读」：把标签原文、解析值、本地判定、供能比作为上下文；首次解读用固定请求模板，追问只发问题 |
| 配料解读上下文 | `android/app/src/main/java/com/nutrilens/app/ai/IngredientAdvisorPrompt.kt` | `contextMessage(a, rawText)` + `interpretationRequest()` | 配料表解读：配料顺序、添加剂匹配结果作为上下文，要求不抛开剂量谈毒性、可指出本地误判 |

要点：

- `AgentPrompt.SYSTEM_PROMPT` 是**静态段**，不放日期、用户信息、本次扫描结果等每次都变的内容；
  这些放在第二条 system 消息（能力说明 + 话题上下文 + 记忆摘要 + 今日饮食 + 咨询摘要）。
- `effective()` 顺序固定：静态提示 → 语言规则 → 风格规则。顺序变了会导致 DeepSeek 前缀缓存失效。
- 用户自定义提示词存在 DataStore（`ai_custom_prompt`），若其中已含 `<cards>` 则不再追加卡片规则。

## 2. 识别与生成（非流式，`AiClient.recognize` / `AiClient.completeText`）

| 提示词 | 文件 | 入口 | 用途 / 输出 |
| --- | --- | --- | --- |
| 标签转录 | `ai/LabelVision.kt` | `LabelVision.SYSTEM_PROMPT` + `USER_TEXT`，`parse(text)` | 一次识别整张包装：`product_name/manufacturer/standard_code/net_content/shelf_life/storage/has_nutrition/basis/nutrition[]/has_ingredients/ingredients_raw/ingredients[]/suspect[]/notes`。只转录不解读；支持多张照片合并成一份 |
| 标签复核 | `ai/LabelVision.kt` | `LabelVision.recheckText(issues)`（`RECHECK_TIMEOUT_MS = 25s`） | 本地 `LabelCheck` 发现严重矛盾时，用低思考强度让模型复核一次 |
| 餐食识别与评价（照片） | `ai/MealVision.kt` | `MealVision.SYSTEM_PROMPT` + `USER_TEXT`，`parse(text)` | 一次返回 `items[{name,category,confidence,evidence,volume_ml,tags,grams,cooking,kcal,protein_g,fat_g,carb_g,fiber_g,sodium_mg}]` + `review` + `notes`（`tags` 为做法/加工属性白名单，含 `hydrating` 表示清水类可计水分；`cooking` 为 `steamed/stir_fry/braised/fried`）；按餐具/掌心等视觉参照估算克数并遵守 4/9/4 宏量自洽，后续再由本地 `MealNutritionEstimator` 交叉校验；`category` 仅七类；`review` 为 1–2 句整餐评价 |
| 餐食识别与评价（纯文字） | `ai/MealVision.kt` | `MealVision.TEXT_SYSTEM_PROMPT` | 同上结构，输入是用户文字描述，按常见单人份或用户给出的份量给出克数与营养估算 |
| 当天总结 | `ai/MealReview.kt` | `MealReview.systemPrompt()` + `dayUserText(input)` + `daySignature()`（`TIMEOUT_MS = 30s`，`maxTokens = 400`） | 汇总当天各餐（食物名+分类+可选体感/场景+估算热量/宏量）、饮水与 `structureSummary`（本地 `engine/DietQuality` 的 10 维膳食结构评估结果），2–4 句温和务实小结；结果按 `daySignature()` 缓存在 `filesDir/meal_reviews/`。`DayReviewInput.nowMillis` 非空时写明当前时刻与未到时间餐次；缓存签名含 `engine/MealClock` 时段键、营养估算与体感摘要 |
| 值不值得买 | `ai/ProductReview.kt` | `ProductReview.SYSTEM_PROMPT` + `userText(...)`（`TIMEOUT_MS = 30s`，`maxTokens = 700`） | 综合营养/配料/添加剂/执行标准/厂家，先给「值得买 / 一般 / 建议少买」+ 2–4 句理由，≤150 字 |

### 用途枚举（`ai/AiModels.kt` 的 `AiPurpose`）

| 用途 | 值 | 谁在用 |
| --- | --- | --- |
| `RECOGNIZE_NUTRITION` | `recognize_nutrition` | 旧的「只识别营养成分表」入口（`MainViewModel.processBitmap`），界面已统一走 `RECOGNIZE_PRODUCT`，代码保留 |
| `RECOGNIZE_INGREDIENTS` | `recognize_ingredients` | 旧的「只识别配料表」入口（`processIngredientBitmap`），界面不再调用 |
| `RECOGNIZE_PRODUCT` | `recognize_product` | 统一标签识别 |
| `RECOGNIZE_MEAL` | `recognize_meal` | 餐食照片/文字识别 |
| `REVIEW_DAY` | `review_day` | 当天饮食总结（`REVIEW_MEAL` 常量保留用于历史用量记录，餐食流程已不再调用） |
| `DIET_SCHOOL_SAMPLE` | `diet_school_sample` | 介绍页「按我常吃的生成一日样例」（`DietSchoolSample`；优先常吃食物 + 本土化替换） |
| `REVIEW_PRODUCT` | `review_product` | 值不值得买 |
| `CONSULT_*` / `TEST` | — | 咨询对话与设置页连通性测试 |

用途同时决定「挂哪些工具」：`AgentTools.namesFor(purpose)` 只把需要的工具定义放进请求，`AiClient.converse` 用 `specsFor(purpose)` 取；`ask_user_question` 仅咨询类用途附加。

## 3. 解析与容错约定

- 所有结构化输出都要求「只输出一个 JSON 对象，不要 Markdown、不要外层包装」，但解析端仍做容错：
  - `LabelVision.parse` 兼容 ```` ```json ```` 包裹与 `{"type":"json_object","content":{…}}` 外层。
  - `MealVision.parse` 用 `MiniJson`（`ai/AskQuestion.kt` 内的极简解析器，单测不依赖 `org.json`），
    严格校验根键（`items`/`review`/`notes`）与每项键；未知键（如模型偷加 kcal/grams）会使该项被丢弃，`category` 归一为七类之一。
  - `ProductRecord` / `MealItemsCodec` / `ConsultChatCodec` 同样用 `MiniJson` + `AskQuestions.quoteJsonString`。
- 超时与 token：识别类 12–45s（见各 `TIMEOUT_MS`），点评类 30s/700 tokens，查证 45s/1200 tokens。

## 4. 修改约定（改之前先读）

1. **改 schema 必须同时改**：提示词里的 JSON 示例 → `parse` 里的键校验 → 对应单测
   （`LabelVisionTest`、`MealVisionTest`、`MealReviewTest`、`ProductRecordTest` 等）。
2. **静态段不要放动态内容**（日期、用户名、本次记录），否则每条消息都会 miss 缓存。
3. **餐食估算校验规则**：`MealVision` 仅输出白名单字段（`grams`/`cooking`/`kcal`/`protein_g`/`fat_g`/`carb_g`/`fiber_g`/`sodium_mg`），实际展示与落库前必须经过 `engine/MealNutritionEstimator` 做四层校准与区间计算，不可直接把模型单点数值当精确测量值展示。
4. **回答长度**：咨询用自适应深度——简单题 2–4 句，结合个人情况 4–8 句，流派/原理/生活方式约 300–450 字；细枝末节进追问卡片。点评仍 2–4 句 / ≤120 字；产品「值不值得买」≤150 字。改长要同时改界面预期与 `AgentEvalTest`。
5. **安全边界**：不诊断疾病、不给药物或剂量；涉及疾病建议咨询医生或注册营养师。所有健康结论附「仅供参考」。
6. **权威来源**：只认梅奥诊所、默沙东、WHO、中国营养学会/膳食指南、国家卫健委、NHS、CDC、FDA、EFSA、JECFA，以及《柳叶刀》（thelancet.com）可核验的综述或指南性文章；
   检索用 `site:` 限定，查不到就说「资料不足」，不编造链接。
7. 改完跑 `:engine:test` 与 `:app:testDebugUnitTest`；提示词模板的单测都在 `android/app/src/test/java/com/nutrilens/app/`。

## 5. 一致性检查（2026-11-04）

逐条对照当前实现，修掉的不一致：

| 位置 | 原内容 | 问题 | 处理 |
| --- | --- | --- | --- |
| `AgentPrompt` 表达方式 | 「不要输出 HTML、`<table>`、`<div>` 这类代码」 | 与同文件的 `<table>` 嵌入规则自相矛盾 | 改为禁止原始 HTML/`<div>`，对比数据改用 `<table>` |
| `AgentPrompt` 回答方式 | 「不用表格」 | 同上，且与 `RichAnswer` 支持表格冲突 | 改为「不用 Markdown 表格，需要对比用 `<table>`」 |
| `AgentPrompt` 事实与依据 | 「不需要单独的参考文献小节」 | 与 `<sources>` 链接嵌入冲突 | 改为「正文不贴长网址，需要列链接用 `<sources>`」 |
| `AgentPrompt` 记忆 | 「设置 → 我的记忆」 | 入口已迁到「我的 → 我的记忆」 | 改正路径 |
| `AgentPrompt` 工具 | 「能联网时…web_search」 | 工具按用途裁剪，不保证都有 | 补「工具按用途提供，没有的不要假装调用」 |
| `HealthAdvisorPrompt` | 要求按【结论】【关键依据】【食用建议】【需要特别注意的人】【参考来源】五节长回答 | 与全局「2–5 句、≤150 字、不分节」冲突 | 改为 2–3 句结论 + 1–3 个关键点 + 一条建议，可用 `<table>`/`<sources>` |
| `IngredientAdvisorPrompt` | 要求按七节长回答 | 同上 | 改为 2–3 句结论 + 1–3 个注意点 |
| `MealVision.TEXT_SYSTEM_PROMPT` | 「可能一次收到多张照片」 | 纯文字入口只会收到一段文字 | 删除该条（2026-11-05 随定性重构再次确认无此条） |
| `AgentTools.save_memory` | category 说明缺 `profile`；`required` 只有 category | 与「个人信息」记忆类别、以及 `content` 必填不符 | 补 `profile` 说明；`required` 改为 `category` + `content` |
| `MealReview` | 未提饮水 | 当天总结已带饮水数据 | 允许顺带一句补水情况 |

未改动的：`LabelVision`（字段与解析一致）、`ProductReview`、`AskQuestion.SPEC`、`AiClient.test` 的连通性测试文本。

## 6. 变更记录

- 2026-11-04：新增本索引；同步当前 8 个提示词文件与用途枚举、工具裁剪、`grams`/`volume_ml` 字段。
- 2026-11-04：做了一次全量一致性检查，修掉 11 处与实现不符的表述（见上一节）。
- 2026-11-05：餐食识别与评价重构——`MealVision` 一次输出食物名+粗分类+整餐定性评价，删除 `FoodLookup`/`MealCatalog` 与餐食单餐点评；本表与用途枚举同步更新。
- 2026-11-05：新增本地膳食结构引擎 `engine/DietQuality`（9 维度 + 特定人群），`DayReviewInput.structureSummary` 把规则结果注入当天总结、`profile` 注入人群/饮食目标/忌口记忆让点评个性化（要求「对你意味着什么」+ 具体补法）；该引擎无提示词、纯本地计算。
- 2026-11-05：`MealVision` 增加 `tags`（做法/加工属性白名单，映射 engine `FoodTag`），与名称关键词推断的标签合并后进入结构引擎，复合菜拆主要食材；饮食页主图改为膳食餐盘环形图。
- 2026-11-04：新增 `lookup_standard` 工具；AgentPrompt 与 ProductReview 加入食品标准使用规则（讲区别与怎么挑，不评价品牌、不打分）。
- 2026-11-08：咨询系统提示改为「全能营养健康顾问」身份；去掉「≤150 字」硬限，改为按问题复杂度自适应深度（简单短答 / 中等 4–8 句 / 流派与生活方式约 300–450 字）；明确饮食流派与健康生活方式能力，安全边界与追问卡片保留。
- 2026-11-08：落地本地顾问知识库 `AdvisorKnowledgeLibrary`（后扩至约 35 条：14 流派 + 10 生活方式 + 3 指南 + 8 FAQ）与工具 `lookup_advisor_knowledge`；咨询动态 system 注入目录摘要；提示词要求谈流派/生活方式/指南/常见问答时先查库，不够再 `web_search`。
- 2026-11-09：时间感知。新增 `engine/MealClock`（时段、已过用餐时间的正餐、未到时间的正餐）；`MealReview` 注入当前时刻与「未到时间不算漏餐」，并在缓存签名加入时段键；`MealDigest` 在稳定前缀里只写时段（避免分钟级变化破坏前缀缓存），精确时刻放在 `compact(history)` 之后的 `nowNote()`；`AgentPrompt` 增加「结合当前时间 / 定时服药只在对应时段提」的通用规则。
