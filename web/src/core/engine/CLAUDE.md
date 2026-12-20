module: src/core/engine/
level: L2
parent: ../../../CLAUDE.md
members:
  NumericText.ts: 标签数值归一化（千分位与小数逗号判定），对应 Kotlin NumericText.kt
  MealClock.ts: 7 时段判定与已过正餐，对应 Kotlin MealClock.kt
  NutritionData.ts: 39 项营养素定义、声称阈值、每日建议与能量比区间
  Models.ts: 标签解析与分析结果的类型集合与 hasSevereIssue
  LabelCheck.ts: 标签内部一致性校验（能量比、子项、宏量、钠、NRV）
  LabelParser.ts: OCR 文本解析营养标签、单位换算与可信度评分（对应 LabelParser.kt）
  Analyzer.ts: 每 100g 归一化、供能比、声称、警示、每日上限与综合判定（对应 Analyzer.kt）
  NumericText.test.ts: 数值归一化 5 个用例
  MealClock.test.ts: 时段语义 5 个用例
  LabelParserAliasTest.test.ts: 短拉丁别名边界 3 个用例
  EngineTest.test.ts: 解析与判定 23 个用例
  LabelCheckTest.test.ts: 标签一致性 5 个用例
  CoreCoverageTest.test.ts: 完整标签/噪声/换算/声称/钠警示/配料表 6 个用例
protocol: 变更时更新此头部，然后检查 web/CLAUDE.md
