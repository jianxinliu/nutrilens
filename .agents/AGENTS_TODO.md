# Agent 待办（会话跟踪）

按用户消息追加；做完勾掉。避免漏需求。

## 已完成（2026-11-30，六项健康能力）

用户原话：「之前写的，建议的优先级那 6 个都做」。

- [x] 结果页「糖与饱和脂肪」分档与缺项说明（不提标准号与实施日期）
- [x] 结果页「加工程度」（NOVA 1–4，标志物与免责口径）
- [x] 药物—食物提醒（读记忆药名，仅结果页提示问医生/药师）
- [x] 饮食页每餐「升糖低/中/高」+ 今日看板纤维进度
- [x] 「我的 → 身体指标」（体重/腰围/血压/血糖/尿酸，Room v16 + 备份覆盖）
- [x] 引擎与 app 单测全绿；CHANGELOG / AGENTS §16 / CLAUDE 同步

## 已完成（2026-11-30，升糖指数）

用户原话：
1. 「还要关注升糖指数。食物的做法和升糖、糖油盐摄入都有关系」→ 饮食页加「升糖倾向」维度，做法同时参与油盐判断。
2. 「首页加一个常见食物的升糖指数，需要参考权威信息来源」→ 首页加 GI 查询页，数据与中国营养学会分级。

- [x] 对齐方案：本地规则维度 + 本地静态 GI 表，不做 AI 实时生成
- [x] 抓取权威来源（《中国食物成分表》GI 附表 259 条、T/CNSS 018—2023 分级）
- [x] 引擎 `GlycemicIndex`（76 条）/ `GlycemicRules` + `DietQuality` 第 10 维 + `DietFood.cooking`
- [x] app 三处传入做法；`DietViews` / `DietWeek` 补短标签与周报建议
- [x] 首页「食物升糖指数」入口 + `GlycemicIndexScreen` + `Screen.GLYCEMIC` 路由
- [x] 单测（engine/app）通过，同步 CHANGELOG / AGENTS / CLAUDE / PROMPTS

## 已完成（2026-11-24，温暖杂志风改版 + A+B+C 立体饮食陪伴）

用户原话：
1. 界面有点朴素，不够吸引人，有点死板的感觉，调研市面饮食辅助 App 重新设计 → 确认采用「温暖杂志风」。
2. 目前饮食记录功能鸡肋、单薄（只会记住吃过的种类）→ 确认采用「A（尽量准确的四层营养估算）+ B（照片时间轴+场景/餐后体感手账）+ C（动态目标/下一餐建议/个人规律周报/包装扫描一键入餐）」。

- [x] 阶段 1：温暖杂志风视觉基座（暖纸色板/衬线标题层次/无硬边框微阴影卡片/底部导航/首页露图/结果页视觉升级）
- [x] 阶段 2：A 四层精准营养估算引擎（容器视觉参照 + 烹调油盐档位 + 本地库交叉校验 + 包装扫描精确直通）与确认页零负担微调
- [x] 阶段 3：B+C 照片时间轴手账（餐间隔/露图/餐后体感轻记）+ 动态目标预算 + 下一餐行动建议 + 个人规律洞察周报
- [x] 全量单测（`:engine:test` + `:app:testDebugUnitTest`）全部通过，同步 `CHANGELOG.md` / `AGENTS.md` / `CLAUDE.md` / `docs/PROMPTS.md`
- [x] 真机反馈修复（2026-11-24）：① 全站二级页（我的/设置、添加剂百科、食品标准百科、我的记忆、AI 用量、关于、咨询历史选中态）同步温暖杂志风（统一衬线顶栏、暖色搜索框、EditorialNoteCard、风险筛选芯片）；② 移除首页顶部日期，修复午间因误写 `"midday"` 键落入「晚安」问候的 bug 并补齐 7 时段单测 `HomeGreetingTest`
- [x] 代码审查修复（2026-11-24，用户确认全部修、备份走更新时间）：Room 13→14 给 `meal` 加 `updatedAt`，增量备份能带上改过的餐，同一餐导入时更新而不是再插一条，也不再误删复用照片。扫描记一餐改为复制照片、只在可换算时用每 100 克精确值、能量缺失时用千焦换算。改名/改分类/改克数会重算营养；餐后体感点选即写入；文字识别失败会关掉输入框。深色咨询正文补上表面色，状态标签改用深色字，编辑/删除按钮放到 48dp。

## 已完成（2026-11-08，饮食流派偏好）

用户原话：饮食页可选流派（如地中海）；记饮食时按所选流派给提醒；介绍页用知识库；按常吃食物生成一日样例；本土化（橄榄油→菜籽油/茶油等）。

- [x] 对齐入口/范围/提醒/介绍页/样例/本土化
- [x] 引擎 `DietSchoolFit` + 单测
- [x] DataStore 偏好 + ViewModel + 饮食页选择器 + 介绍页 + 样例 AI + 咨询注入
- [x] 全量单测 / AGENTS / PROMPTS / CHANGELOG 收尾；准备提交 feat/diet-school-preference

## 已完成（2026-11-08，咨询 AI 身份与提示词）

用户原话：咨询功能里 AI 应是全能营养健康顾问，熟悉饮食流派与健康生活方式；先调研怎么做才能发挥最大效用；觉得现有 AI 有点蠢，怀疑提示词限制过多，希望优化、少限制。后续指出：不能只靠提示词自称，要有实际依据与资料。

- [x] 对齐「蠢」的具体表现与优化目标（先问清再改）→ 主因：太短/太浅；深度：自适应
- [x] 调研营养顾问型 AI 产品最佳做法（近半年）→ `docs/CONSULT_ADVISOR_RESEARCH.md`
- [x] 优化 AgentPrompt 身份与约束分层；同步 docs/PROMPTS.md / CHANGELOG / 知识文档
- [x] 跑 `AgentEvalTest`；不擅自打包
- [x] 本地顾问知识库 MVP（8 流派 + 6 生活方式 + 指南要点）+ `lookup_advisor_knowledge` + 咨询注入 + 单测
- [x] 知识库扩展推荐包（+6 流派 +4 生活方式 +8 FAQ → 约 35 条）+ 单测；向量嵌入原理/数据来源/暂缓理由写入 `docs/CONSULT_ADVISOR_RESEARCH.md` §6

## 进行中（2026-11-04 晚）

- [x] 藏掉扫描页「扫条码」入口（国内 OFF 覆盖不足）；底层代码保留
- [x] 结果页「继续问 AI」没带识别结果 → `PRODUCT_RESULT` 误绑 `openAiAdvisor`，已改 `openProductConsult`
- [x] 结果页执行标准：无库条目时 AI 自动补充；标准入口与按钮同行压紧
- [x] 百科页搜不到（如「五常大米」）时显示「用 AI 联网补充」并写入本地库
- [x] 咨询页三个开场按钮改为 **AI 总结生成**（失败回落本地时段模板）
- [x] 装 Debug 验证上述项；更新 CHANGELOG / AGENTS；提交

## 已完成（2026-11-05）

- [x] 百科：补库/搜索过程中不列无关条目；查询有明确 Loading；顶部靛蓝色说明精简（1.3.28）

## 已完成（2026-11-05）

- [x] 饮食记录重构：一次识别直接给「食物名+粗分类+整餐定性评价」；确认页自由增删任意食物（含库外）、改名改分类；去掉热量/营养素/份量/「少中多」档位
- [x] 饮食页 / 首页今日饮食卡 / 近 7 天周视图改为定性（餐数+食物名+分类+结构提示）
- [x] 移除 FoodLookup / MealCatalog / CustomFoods 与单餐点评调用；itemsJson 改存 name+category+review；咨询开场问题改按餐数
- [x] 重写相关单测并跑通 `:engine:test :app:testDebugUnitTest` 与 `:app:assembleDebug`；更新 AGENTS.md / docs/PROMPTS.md / CHANGELOG.md

## 用户原话摘要（饮食记录，2026-11-05）
1. 库里没有的食物无法添加 → 去掉本地库依赖，任何食物都能自由加
2. 要模型直接给识别结果和评价，不要先识别再评价（识别不准用户改起来累）
3. 不需要识别分类和营养素含量，不切实际；只要食物种类+大致分类；不要「少/中/多」粗略等级
4. 重新设计，要准确、用起来舒畅且有用

## 用户原话摘要

1. 扫码公开库缺国内商品 → 先藏入口等国内源
2. 百科搜「五常大米」没有 → 空搜自动补
3. 「营养成分表适合经常吃吗」不合逻辑 → 开场改 AI 生成
4. 结果页点标准没有应 AI 补；标准组件间隔太大
5. 结果页按 AI 按钮显示没有识别结果（上次提过未修好）

## 追加（2026-11-05，v3 膳食结构体检）

- [x] 用户反馈「v2 太简单、没技术含量」后改为框架化：新增 `engine/DietQuality` 9 维膳食结构评估（多样性/蔬果/奶豆坚果/全谷薯/蛋白/油盐/添加糖/规律进餐/饮水），每维带依据+指南建议
- [x] 特定人群：`DietGroupRules` 依记忆识别孕期/哺乳/老年/儿童/青少年/素食，追加关注点
- [x] 接引擎：MealDayStats/MealWeekStats/MealDigest/MealReview(structureSummary)/MainViewModel(dietGroups)
- [x] 界面：饮食页膳食结构卡（维度灯+展开建议）、首页多样性+缺口、周视图按天维度圆点/建议；新增 `ui/components/DietViews.kt`
- [x] 单测（引擎 DietQualityTest + app 结构断言）与 `:engine:test :app:testDebugUnitTest :app:assembleDebug` 全绿；文档 AGENTS/CHANGELOG/PROMPTS/CLAUDE 同步
- [ ] 真机视觉复验（设备锁屏需手动解锁后截图）

## 饮食记录重构（2026-11-05，worktree feat-meal-redesign，未提交）

- [x] 修「库里没有的食物无法添加」→ 确认页自由文本加任意食物，去掉本地库依赖
- [x] 识别一次同时给「食物名+粗分类+整餐评价」，不再先识别再评价
- [x] 去掉营养/热量/份量统计，不用「少/中/多」
- [x] v2 定性版被否决 → v3 膳食结构体检（DietQuality 引擎 9 维 + 特定人群）
- [x] 特定人群指导（孕/哺乳/老年/儿童/青少年/素食，由记忆本地识别）
- [x] 膳食餐盘环形图（DietPlateChart）替换原文字卡
- [x] 识别加「做法/加工标签」+ 复合菜拆主要食材，喂引擎
- [x] engine/app 单测 + assembleDebug 全绿；真机验证 UI
- [x] Stage 2 个性化解读（「今天可以这样补」+ 点评注入人群/目标记忆）
- [x] Stage 3 对话（AI 点评下「怎么补/配一餐/看趋势」一键带入咨询）
- [ ] 提交（等用户同意）

- [x] 近 7 天膳食结构静默周报（App 内展示，无系统通知）

## 追加（2026-11-05，备份导入去重）

- [x] 导入时识别/餐食按内容键跳过已存在
- [x] 升级后一次性清理库内重复（保留 id 更小）
- [x] BackupDedupe 单测；升 1.3.30
- [x] 补记忆/咨询/饮水内容键去重；升级版本门槛到 2，再清一轮；升 1.3.31

## 追加（2026-11-05，饮食 UI + 咨询历史间距）

- [x] 膳食餐盘环改平头扇区+加大间隙，避免收尾叠段
- [x] 维度区改色点短标签；图下文只写缺项；拉开图/维度/缺项间距
- [x] 咨询历史行距收紧（padding 2dp、删除按钮 32dp）
- [x] 真机验收通过；文档同步；准备提交开 PR

## 追加（2026-11-06，Android 代码审查）

- [x] 跑单测 + lint，按模块审查 Android 项目
- [x] 问题与修复方法写成文档 docs/CODE_REVIEW_2026-11-06.md
- [x] 由修复会话按文档修复（第一批：H1/H2/H3/H9/H4/H5/M1/M2，PR #7）
- [x] 修复完成后 lead 复核 diff、跑测试与 lint（意见已发 PR #7 评论）
- [ ] 修复会话补 H5 设备直传缺口等意见后，lead 再复核

## 追加（2026-11-06，品类选购要点 + 结果页简化 + 添加剂深链）

用户原话收窄（m00072）：只做「品类购买标准 / 添加剂跳百科 / 结果页层次」；温度与餐食时间项取消。
效果维口径（m00112）：核对产品是否兑现自身宣传（含量/配料能否撑住宣称）。

- [x] 引擎 `BuyGuide` + `BuyGuideLibrary.match`（日常包装食品约 30 类 × 四维）与 `BuyGuideTest`
- [x] `ProductResultScreen` 结论→关键点→选购要点→AI→折叠详情
- [x] 添加剂 chips / 条目可点；`openAdditiveLibrary(name)` 深链 + `AdditiveLibraryScreen(initialQuery)`；`back()` 返回来源页
- [x] `IngredientResultScreen` 同步可点进百科（同问题一并改）
- [x] `:engine:test` + `:app:testDebugUnitTest` 通过；CHANGELOG / AGENTS 同步
- [x] PR #10 已 squash merge；真机验收层次与添加剂深链通过
- [x] 联网对照后补齐品类（PR #11 待合）

## 追加（2026-11-06，产品解读持久化）

用户（m00590）：从记录再进结果页会重新跑「值不值得买」AI。

- [x] `ProductRecord.review` 写入 `history.rawText`；`HistoryDao.updateRawText`
- [x] 识别后先落库拿 id，解读成功再回写；`openHistory` 有解读则直接显示
- [x] 取消/换产品时不让旧任务改 loading；`ProductRecordTest` + app 单测通过
- [x] PR #12 已合；release 1.3.33 已发

## 追加（2026-11-06，餐食查询工具）

用户：模型只能看当天饮食；指定日期/近一周查不了。

- [x] `MealDietQuery` 日期范围（date / from+to / days）+ 列表/结构格式化
- [x] `AgentTools.list_meals` / `get_day_diet`；通用+营养咨询暴露；注入 mealDao/waterDao
- [x] SessionStatus / AiClient.describeCall / GENERAL 话题提示同步
- [x] `MealDietQueryTest` + SessionStatusTest；文档 CHANGELOG/AGENTS
- [x] PR #13 已 squash merge（`ef56e80`）；worktree/分支已清理
- [x] 真机验收（M2102K1C debug 1.3.33）：咨询问「past 7 days meals」正确读出 11/4–11/5 餐食与 11/3 饮水，走工具非今日注入
- [x] 发版 1.3.34（versionCode 40）：debug 证书重签、已装到 M2102K1C，数据保留

## 追加（2026-11-06，ai-agent-book 第 2 章上下文管理增量复核）

- [x] 对照当前代码复核 `docs/agent-book-notes.md` §2.2 / §2.4 / 试验清单
- [x] 修正过时论断：丢弃式窗口、无命中率 UI、无 MemoryConsolidator
- [x] 修正第二条 system「今日饮食」仍写「热量估算」的文案
- [x] P0–P3 agent 层落地（worktree `agent-context-ch2`）：显式截断 / 摘要关键词提权 / SessionStatus / SessionCostGuard；单测 `ai.*` 通过；文档与 CHANGELOG 已更新
- [x] 开 PR #8；按 review 修：恢复 CHANGELOG PR#7 节、状态栏移到 history 后、reset 缺口、关键词收紧、成本少算、截断文案、删无效 ingest
- [x] 新增 docs/AGENT_CONTEXT.md 硬约束（顺序/截断/reset/成本）
- [x] squash merge #8（`156c7ca`）+ 清理 `agent-context-ch2` / `review-pr8` worktree

## 追加（2026-11-07，饮食 UX 四项）

用户（m01593）：时间线不要强制早午晚分组；油盐常偏高；「奶饮」含义不清；多图只存一张。

- [x] 时间线按 `eatenAt`/`at` 排序，卡片自带餐次标签；规律进餐仍看 mealType
- [x] 油盐：关键词去掉单独「煎」「咸」；炸/腌各计 1，单次 INFO、≥2 WARN
- [x] 「奶饮」→「奶类」；含糖饮料归「零食甜点」；旧数据兼容
- [x] `imagePath` 换行多图 + `ImagePaths`；结果/确认/详情可横滑；备份导出 `images` 数组
- [x] `:engine:test` + `:app:testDebugUnitTest` 全绿；CHANGELOG / AGENTS / PROMPTS 同步
- [x] 并入 `feat/diet-school-preference`（2026-11-08，cherry-pick 解冲突）
- [ ] 真机验收（待用户）

## 追加（2026-11-08，饮食模式静态审查 R1–R8）

- [x] R1 咨询注入改 `DietSchoolNote.fit`（三态文案），不再读 UI StateFlow 占位报告
- [x] R2 列表页点选即生效，删掉恒为真的「设为当前饮食模式」按钮
- [x] R3 无专属规则的流派走中性 `generic()` 兜底并注明
- [x] R4 `SELECTABLE_IDS` 白名单 11 个，说明类条目不再进列表；`resolveId` 归一
- [x] R5 抽 `MealEntity.toDietMeal()`，去掉三处重复转换
- [x] R6 `completeText` 连接登记到协程 Job，取消即断开；写回前 `ensureActive()`
- [x] R7 样例错误按 `sample.schoolId == focus.id` 过滤
- [x] R8 「相对流派」只在有 WARN 时展开行
- [x] 验证 `:engine:test` `:app:testDebugUnitTest` `:app:assembleDebug`；提交 `6b37926`
- [ ] 真机验收新版列表页（设备不可用，待插 USB）
- [ ] PR #15 squash merge
- [ ] `docs/CODE_REVIEW_2026-11-08.md` 处置（保留归档 / 删除）待用户定

## 追加（2026-11-08，历史记录保留结果来源）

- [x] `history` 加 `source`（photo/text/manual/barcode），持久化时按识别路径写入，含备份导出与导入
- [x] 打开历史详情按记录来源还原标注；旧记录为空时显示中性标题，不回退成看图识别
- [x] Room v12→v13 迁移 + `HistoryMigrationTest`；真机确认迁移后旧数据完整（9 条记录，版本 13）
- [ ] 新记录写入 source 的真机端到端未验（需相机或相册扫描，当前环境没跑通相册选取）

## 追加（2026-11-09，产品/UI 审查 P1 + P2）

设备：`192.168.88.31:37313` 无线真机（v1.3.35-debug）。

- [x] P1-1 咨询上下文注入当日饮食与流派缺口（前一轮已完成）
- [x] P1-2 备份包含设置（记忆开关/杯量/饮食模式）与自定义标准
- [x] P1-3 手动输入标签文字的入口：扫描页、结果页失败态、配料表页失败态
- [x] P1-4 近 7 天页点开某餐进详情（与饮食页共用 `MealDetailDialog`）
- [x] P2 识别遮罩拦触摸；相机页真正全屏（`PaddingValues(0.dp)`）
- [x] P2 手动输入页补键盘避让（AI 设置/餐食确认/添加剂/标准页此前已加）
- [x] P2 饮食页一键饮水 + 杯量选择（空态也可记录）
- [x] P2 确认页可改日期（今天/昨天/前天）+ 保存按钮固定在底部
- [x] P2 结果页营养数据默认折叠
- [x] P2 咨询每条回答带「AI 生成 · 仅供参考」；空态可滚动
- [x] P2 AI 设置页未保存改动返回提示；成功提示改用成功样式消息
- [x] P2 标准页联网补库改手动触发并提示费用
- [x] P2 深色模式状态栏图标跟随主题；`ProfileIntroCard`、`AppMessageHost` 改用主题色
- [x] P2 折线图/费用柱图补文字替代；`Sizes.touch` 44→48dp；记录页与周视图折叠状态 `rememberSaveable`
- [x] 全量 `:engine:test :app:testDebugUnitTest`（504 项）与 `:app:assembleDebug` 通过
- [x] 真机验证：一键饮水、杯量切换、日期切换、固定保存、结果页折叠、设置页未保存提示、深色状态栏
- [ ] 未做（需产品或更大改动）：系统提醒（要有 POST_NOTIFICATIONS 与 WorkManager）、首页/饮食页信息密度重排、记忆「5 秒自动写入」策略、结构化目标与跨周对比、记录页搜索筛选、可读导出
