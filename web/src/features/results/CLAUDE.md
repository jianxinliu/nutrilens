module: src/features/results/
level: L2
parent: ../CLAUDE.md
members:
  ResultScreenView.tsx: 营养成分结果页（结论、重点关注、记忆提醒、原图、AI 解读、供能比/风险/每日上限/营养表/建议）
  IngredientResultScreenView.tsx: 配料结果页（结论、配料解读、AI 解读、成分清单、添加剂条目、科学看待添加剂）
  ProductResultScreenView.tsx: 商品结果页（综合判断、关键信息、糖脂分档、NOVA、选购卡、产品详情、底部动作与速查弹层）
  resultTypes.ts: 三个结果页的局部 AppModel 接口（ResultApp、IngredientResultApp、ProductResultApp）
  resultHelpers.ts: 判定色/文案映射、数值格式、每日上限附注、加工度徽章与综合判断槽位纯函数
  resultHelpers.test.ts: resultHelpers 的 node 环境单测
  results.css: 结果页排版、营养表、综合判断卡、速查底部弹层与空态样式
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
