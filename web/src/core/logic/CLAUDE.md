module: src/core/logic/
level: L2
parent: ../../CLAUDE.md
members:
  AppMessage.ts: 全局轻提示模型、严重程度与默认值工厂（对应 Android vm/AppMessage.kt）
  TrustOrigin.ts: 结论来源常量、标注文案与存储码往返（对应 Android vm/TrustOrigin.kt）
  AllergyAdvisor.ts: 过敏/忌口与素食提醒关键词匹配（对应 Android vm/AllergyAdvisor.kt）
  ConsultStarters.ts: 咨询空态三条开场问题生成（对应 Android vm/ConsultStarters.kt）
  LabelSamples.ts: 三个标签扫描预置示例与固化结论（对应 Android vm/LabelSamples.kt）
  WriteGuard.ts: 本地写入失败回调与取消透传守卫（对应 Android vm/WriteGuard.kt）
  FineRecognition.ts: 精细识别重叠裁剪几何（对应 Android vm/FineRecognition.kt；不含图片解码）
  AllergyAdvisor.test.ts: 过敏/忌口匹配 6 个用例
  ConsultStarters.test.ts: 开场问题 6 个用例
  LabelSamples.test.ts: 示例解析与结论一致性 4 个用例
  TrustOrigin.test.ts: 来源映射与标注 5 个用例
  WriteGuard.test.ts: 写入守卫 3 个用例
  FineRecognition.test.ts: 裁剪几何 3 个用例
  WaterStats.ts: 饮水按天累加与默认杯量/目标（对应 Android vm/WaterStats.kt）
  WaterStats.test.ts: 饮水汇总与默认值 3 个用例
  WaterIntake.ts: 纯水识别与计水判定（对应 Android vm/WaterIntake.kt）
  WaterIntake.test.ts: 纯水与计水匹配 7 个用例
  MealItemsCodec.ts: 餐食草稿条目与 itemsJson 编解码（对应 Android vm/MealItemsCodec.kt）
  MealItemsCodec.test.ts: itemsJson 编解码往返与旧数据兼容 11 个用例
protocol: 变更时更新此头部，然后检查 web/CLAUDE.md
