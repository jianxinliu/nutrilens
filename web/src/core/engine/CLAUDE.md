module: src/core/engine/
level: L2
parent: ../../../CLAUDE.md
members:
  NumericText.ts: 标签数值归一化（千分位与小数逗号判定），对应 Kotlin NumericText.kt
  MealClock.ts: 7 时段判定与已过正餐，对应 Kotlin MealClock.kt
  NutritionData.ts: 39 项营养素定义、声称阈值、每日建议与能量比区间
  Models.ts: 标签解析与分析结果的类型集合与 hasSevereIssue
  LabelCheck.ts: 标签内部一致性校验（能量比、子项、宏量、钠、NRV）
  Memory.ts: 记忆分类、营养/配料警示规则与摘要（对应 Memory.kt）
  MemoryConsolidator.ts: 记忆去重合并、版本冲突与过期归档（对应 MemoryConsolidator.kt）
  MealLog.ts: 餐食记录模型、日历日切分与记录条目（对应 MealLog.kt）
  MealFoodsData.ts: 本地常见食物营养数据表 332 条（对应 MealFoodsData.kt）
  MealNutritionEstimator.ts: 餐食热量与宏量四层估算、CookingMethod（对应 MealNutritionEstimator.kt）
  GlycemicIndex.ts: GI/GL 食物库与血糖指数分级、计算 76 条（对应 GlycemicIndex.kt）
  GlycemicRules.ts: 血糖负荷告警与单餐糖负荷提示（对应 GlycemicRules.kt）
  DietQuality.ts: 单日与单餐膳食结构评估、FoodTag/FoodTagger/DietGroupRules（对应 DietQuality.kt）
  DietWeek.ts: 近 7 天膳食结构汇总与每日趋势（对应 DietWeek.kt）
  DietSchoolFit.ts: 饮食流派适配度排序与说明（对应 DietSchoolFit.kt）
  MealCompanion.ts: 下一餐建议、个人规律洞察与陪伴摘要（对应 MealCompanion.kt）
  AdvisorKnowledge.ts: 饮食流派/生活方式/指南/FAQ 知识模型与检索（对应 AdvisorKnowledge.kt）
  AdvisorKnowledgeData.ts: 38 条顾问知识数据（对应 AdvisorKnowledgeData.kt）
  AiPricing.ts: 模型定价表、DeepSeek 峰谷计价与 AiUsage 累计（对应 AiPricing.kt）
  BodyMetrics.ts: BMI、基础代谢、每日能量与宏量目标推算（对应 BodyMetrics.kt）
  DrugFoodRules.ts: 10 条药物-食物相互作用提示规则（对应 DrugFoodRules.kt）
  NutritionLabelFocus.ts: 营养素关注权重与标签阅读重点（对应 NutritionLabelFocus.kt）
  FoodStandards.ts: 食品标准模型、标准号匹配与分类检索（对应 FoodStandards.kt）
  FoodStandardsData.ts: 按规范化标准号去重的标准库入口 52 条（对应 FoodStandardsData.kt）
  FoodStandardsGeneral.ts: 18 条通用与标签类食品标准
  FoodStandardsCondiment.ts: 16 条调味品类食品标准
  FoodStandardsStaple.ts: 16 条主食与谷薯类食品标准
  FoodStandardsDrink.ts: 14 条饮料与乳品等食品标准
  BuyGuide.ts: 36 个品类的选购指南与检索（对应 BuyGuide.kt）
  LabelParser.ts: OCR 文本解析营养标签、单位换算与可信度评分（对应 LabelParser.kt）
  Analyzer.ts: 每 100g 归一化、供能比、声称、警示、每日上限与综合判定（对应 Analyzer.kt）
  NumericText.test.ts: 数值归一化 5 个用例
  MealClock.test.ts: 时段语义 5 个用例
  LabelParserAliasTest.test.ts: 短拉丁别名边界 3 个用例
  EngineTest.test.ts: 解析与判定 23 个用例
  LabelCheckTest.test.ts: 标签一致性 5 个用例
  CoreCoverageTest.test.ts: 完整标签/噪声/换算/声称/钠警示/配料表 6 个用例
  Memory.test.ts: 记忆规则与警示 28 个用例
  MemoryConsolidator.test.ts: 记忆合并与归档 29 个用例
  MealLog.test.ts: 餐食记录与日历日 11 个用例
  MealFoodsData.test.ts: 本地食物数据表 7 个用例
  MealNutritionEstimator.test.ts: 餐食营养估算 8 个用例
  AdvisorKnowledge.test.ts: 顾问知识检索 5 个用例
  AiPricing.test.ts: 价格与用量 4 个用例
  BodyMetrics.test.ts: 身体指标 6 个用例
  FoodStandards.test.ts: 食品标准库 6 个用例
  FoodStandardExtras.test.ts: 标准补充与去重 3 个用例
  BuyGuide.test.ts: 选购指南 5 个用例
  GlycemicIndexTest.test.ts: GI 查找与分级 12 个用例
  DietQuality.test.ts: 膳食结构评估 39 个用例
  DietWeek.test.ts: 七日膳食汇总 8 个用例
  DietSchoolFit.test.ts: 流派适配 10 个用例
  MealCompanion.test.ts: 下一餐建议与陪伴 6 个用例
  HealthRules.test.ts: 单餐糖负荷（MealBurdenTest）4 个用例
protocol: 变更时更新此头部，然后检查 web/CLAUDE.md
