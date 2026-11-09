# 代码审查：饮食模式偏好（2026-11-08）

- 基线：分支 `feat/diet-school-preference`（含未提交的工作区改动），对照 `main`。
- 范围：该分支 diff + 工作区改动；未改动代码只做抽查（异常吞掉、`GlobalScope`/`runBlocking`、TODO 残留、备份字段、默认值重复硬编码），未做全量通读。
- 方法：静态阅读，未运行构建与测试；下文均标注「已读代码确认」，涉及竞态/时序的标注「需复现」。
- 路径相对 `android/`：`app/` 指 `app/src/main/java/com/nutrilens/app/`，`engine/` 指 `engine/src/main/kotlin/com/nutrilens/engine/`。
- 状态：**R1–R8 已全部修复**（提交 `6b37926`，含咨询注入改用本轮餐食、可选模式白名单、中性兜底、点选即生效、取消断链、错误按流派过滤、区块只在有 WARN 时展开、抽出 `MealEntity.toDietMeal()`）。全仓复查见 [CODE_REVIEW_FULL_2026-11-08.md](CODE_REVIEW_FULL_2026-11-08.md)。

## 汇总

| 编号 | 位置 | 一句话 | 类型 |
|---|---|---|---|
| R1 | `app/vm/MainViewModel.kt:2319-2322` | 空餐食日把「没记录」写进 prompt 当成「没有缺口」 | 正确性 |
| R2 | `app/ui/screens/DietSchoolScreen.kt:73-76,135-146` | 点列表行即改偏好，确认按钮成死代码 | 正确性 / 交互 |
| R3 | `engine/DietSchoolFit.kt:82-96` | 未知流派 id 静默回落到地中海规则 | 正确性 |
| R4 | `engine/DietSchoolFit.kt:39-40` | 可选「模式」直接等于顾问知识库全量 | 设计层级 |
| R5 | `app/vm/MainViewModel.kt:562-578` | `MealEntity→DietMeal` 转换第三次重复实现 | 复用 |
| R6 | `app/vm/MainViewModel.kt:556-559` | 清除样例只取消协程，阻塞请求仍跑完并计费 | 性能 / 成本 |
| R7 | `app/ui/screens/DietSchoolScreen.kt:160-176` | 样例错误提示未按流派过滤，切流派后串台 | 正确性 |
| R8 | `app/ui/screens/MealDayScreen.kt:291-309` | 「相对流派」区块只有 INFO 时标题下没有内容 | 正确性 / UI |

---

## 一、需先修

### R1 空餐食日把「没记录」当成「没有缺口」（已读代码确认）

- 位置：`app/vm/MainViewModel.kt:2319-2322`（咨询上下文注入）；`engine/DietSchoolFit.kt:55-72`（空日分支）。
- 问题：当日没有餐食时，`analyzeDay` 只返回一条 `INFO`「先记一餐」；注入 prompt 时只筛 `WARN`，结果为空，`ifBlank` 于是写成「相对该模式今日提醒：暂无明显结构缺口」。同一条 system 消息里的【今日饮食】却说明今天没有记录，两段自相矛盾。
- 影响：用户早上还没记餐就咨询，模型可能回答「今天饮食与地中海模式大体贴合」，把「没记录」说成「没问题」。健康类场景属于信任问题。
- 相关：`dietSchoolFit` 是 `SharingStarted.WhileSubscribed(5_000)` 的 StateFlow（`MainViewModel.kt:562-583`），在 prompt 里读 `.value`，冷启动或界面未收集时读到的是初始占位报告（同样是空日）。
- 修法：
  1. 区分三种情况：无餐食 → 「今天还没有餐食记录，无法对照」；有 `WARN` → 取前 3 条；无 `WARN` 但有其它 `INFO` → 取前 1 条；两者都没有 → 「各维度与模式大体贴近」。
  2. 不在 prompt 里读 `dietSchoolFit.value`。`launchAi` 已经在同一段里从 DAO 取了 `todayMeals` / `todayWaterMl`（`MainViewModel.kt:2305-2312`），直接用它们调 `DietSchoolFit.analyzeDay(...)`，与【今日饮食】同源同刻。
- 测试：新增纯函数把「(餐食摘要, waterMl) → 缺口文案」抽出来，覆盖空餐食、只有 INFO、有 WARN 三种输入。

### R2 点列表行即改偏好，确认按钮成死代码（已读代码确认）

- 位置：`app/ui/screens/DietSchoolScreen.kt:73-76`（行点击）、`135-146`（确认分支）。
- 问题：行点击同时调 `onFocusSchool` 和 `onSelectSchool`，偏好立即写入 DataStore；`focus.id` 与 `selectedId` 总被同时改写，`isCurrent` 恒为真，`else` 分支里的「设为当前饮食模式」按钮永远不会渲染。
- 影响：用户只想看某个模式的说明，点一下就改了当前模式（并弹出「已切换为…」snackbar），饮食页对照提醒随之变化；浏览与确认两个意图被合并，误选后只能再点回原来那行。
- 修法（二选一，不要两套并存）：
  - **浏览后确认**：行点击只调 `onFocusSchool`；保留 `135-146` 的确认按钮作为唯一写入路径，选中态用 `RadioButton` 反映 `selectedId`。
  - **点选即生效**：删掉 `135-146` 的 `else` 分支与 `onSelectSchool` 的“确认”语义，行内文案明确「点选即生效」，并把 snackbar 改成更轻的提示。
- 测试：Compose 单测或真机验证「点未选中行 → 偏好未变」/「点未选中行 → 偏好立即变更」二选一的行为。

### R3 未知流派 id 静默回落到地中海规则（已读代码确认）

- 位置：`engine/DietSchoolFit.kt:82-96`（`when (school.id)` 的 `else -> mediterranean(facts)`）。
- 问题：新增一条 `DIET_SCHOOL` 知识库条目后，`schools()` 立即把它列进选择列表、`schoolOrDefault` 也能解析，但 `analyzeDay` 落到 `else` 分支。
- 影响：报告 `schoolTitle` 用新流派名、`gaps` 却是地中海规则。例：新增「低嘌呤 / 痛风饮食」，痛风用户会被建议「本周安排鱼虾」。目前只靠 `AGENTS.md` 的人工约定同步 `when` 分支。
- 修法：
  1. `else` 改为中性兜底 `generic(facts)`：只给「蔬菜 / 蛋白 / 加工食品」这类与流派无关的通用缺口，并在 `notes` 里写明「该模式暂无专属对照规则」。
  2. 加单测：遍历 `DietSchoolFit.schools()`，断言每个 id 产生的 gaps 至少有一条命中该流派的专属 `gap.id` 集合（用常量的 `Map<String, Set<String>>` 维护），漏写分支即失败。
- 测试：`DietSchoolFitTest` 新增「每个流派都有专属规则」的循环断言。

---

## 二、中风险

### R4 可选「模式」直接等于顾问知识库全量（已读代码确认）

- 位置：`engine/DietSchoolFit.kt:39-40`（`schools() = AdvisorKnowledgeLibrary.byKind(DIET_SCHOOL)`）。
- 问题：选择列表把顾问知识库里的说明型条目也当成与地中海并列的日常模式，当前包括「孕期膳食要点」「减重药/GLP-1 用药期间饮食注意」「弹性素食怎么吃够营养」（与「素食 / 弹性素」内容重叠）。
- 影响：任何用户都能把日常模式设成「孕期膳食要点」，此后饮食页与咨询上下文长期按孕期规则给提醒；确认只在 snackbar 里一闪而过，很难发现选错。
- 修法：在 `DietSchoolFit` 增加显式白名单，例如 `private val SELECTABLE_IDS = setOf("mediterranean", "dash", ...)`；`schools()` 只返回白名单内条目（供 UI 列表），`schoolOrDefault` 仍解析全部 14 条（供咨询 / 知识库检索），`resolveId` 对白名单外 id 归一为默认值。
- 测试：断言 `schools()` 不含 `pregnancy_diet`、`glp1_diet_notes`、`flexitarian_detail`，且 `resolveId("pregnancy_diet") == "mediterranean"`。

### R7 样例错误提示未按流派过滤（已读代码确认）

- 位置：`app/ui/screens/DietSchoolScreen.kt:160-176`。
- 问题：样例正文用 `sample.schoolId == focus.id` 过滤，错误分支只判 `sample.error != null`。
- 影响：为「生酮」生成失败后切到「DASH」，错误卡片仍显示在 DASH 页，看起来像当前流派生成失败，用户会反复重试。
- 修法：错误分支同样加 `sample.schoolId == focus.id`；或在 `focusDietSchool()` 里清掉当前 error（`_dietSchoolSample.update { it.copy(error = null) }`），二者取其一即可，建议前者（与正文判断保持一致）。

### R8 「相对流派」区块只有 INFO 时标题下没有内容（已读代码确认）

- 位置：`app/ui/screens/MealDayScreen.kt:291-309`。
- 问题：显示条件是 `fit.gaps` 非空（`analyzeDay` 已滤掉 `GOOD`），正文却只遍历 `WARN`。当天只记了不足 800ml 饮水、各维度都通过时，`gaps` 只剩 `INFO`「饮水」，于是渲染「相对『地中海』」+ summary + 「了解这个模式」按钮，中间一条都没有。
- 影响：看起来像内容没加载出来；另外 `292` 行的 `!= DietStatus.GOOD` 是冗余判断（上游已过滤）。
- 修法：显示条件改为「存在 `WARN` 项」才渲染完整区块；`INFO` 项要么一并渲染（最多 3 条，用 `onSurfaceVariant` 次级色），要么整块不显示。删掉冗余过滤。

---

## 三、复用与成本

### R5 `MealEntity→DietMeal` 转换第三次重复实现（已读代码确认）

- 位置：`app/vm/MainViewModel.kt:562-578`；对照 `app/vm/MealDayStats.kt:38-45`、`app/vm/MealWeekStats.kt:64-72`。
- 问题：同一段 `MealItemsCodec.decode(...).foods.filter { name 非空 }.map { DietFood(it.name, it.category, it.tags.mapNotNull(FoodTag::fromKey).toSet()) }` 出现三份。
- 影响：`itemsJson` 增字段或标签口径调整要改三处，漏一处就会出现「膳食结构卡」与「相对模式」对同一餐给出不同结论。
- 修法：抽 `internal fun MealEntity.toDietMeal(): DietMeal`（放 `app/vm/MealDayStats.kt` 或新文件 `MealDietConvert.kt`），三处改为调用；排序策略（`sortedBy { it.eatenAt }`）在调用点保留。
- 测试：现有 `MealDayStats` / `MealWeekStats` 单测应保持不变通过，可加一条「三处输入相同 → 输出 DietMeal 相同」的断言。

### R6 清除样例只取消协程，阻塞请求仍跑完并计费（已读代码确认）

- 位置：`app/vm/MainViewModel.kt:556-559`（`clearDietSchoolSample`）；`app/ai/AiClient.kt:381-409`（`completeText`）。
- 问题：`completeText` 用阻塞 `HttpURLConnection`（读超时 45s），没有 `streamChat` 里那套 `currentCoroutineContext()[Job]?.invokeOnCompletion { conn.disconnect() }`。`Job.cancel()` 只能让协程在返回后不再写 UI 状态，socket 仍继续读完。
- 影响：用户点「生成一日样例」后立刻清除或返回，token 照常计费，用量页多一条 `diet_school_sample` 记录，IO 线程在超时前一直被占；连续「生成 → 清除」会叠加计费。
- 修法：把 `open(...)` 提到 `runCatching` 外层，注册 `invokeOnCompletion { conn.disconnect() }`，`post` 改为接受已打开的连接（或加 `onCancel` 参数）；取消后 socket 立即断开，`report()` 仍按失败记录一次。
- 验证：真机点生成后立即清除，确认用量页只出现一条、日志里请求在取消时即结束。

---

## 修复顺序建议

1. **R1**（影响每一次未记餐时的咨询回答）→ **R2**（影响新页面每一次浏览）。
2. **R7 / R6**（改动小、收益直接：错误串台、重复计费）。
3. **R8 / R5**（UI 一致性、复用收敛，可与上面合并成一次提交）。
4. **R3 / R4**（涉及产品口径：哪些条目算「模式」、未知流派怎么兜底，需要先定结论再动手）。

## 验证

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
cd android
./gradlew :engine:test
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

另外需真机走查四个场景：未记餐时咨询的回答、选择页「只看不改」、生成失败后切换流派、只记饮水时的「相对流派」区块。

## 备注

工作区改动（饮食页顶部芯片改为底部一行入口、`DietSchoolScreen` 改列表单选）与分支已提交内容（`07f3a58`）并不完全一致；提交前把两部分一起纳入，避免 R2 的交互口径只改了一半。
