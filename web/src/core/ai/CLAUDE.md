module: src/core/ai/
level: L2
parent: ../../../CLAUDE.md
members:
  MiniJson.ts: 极简 JSON 解析器，对齐 Android MiniJson 的数值与错误语义
  AskQuestion.ts: 结构化提问工具定义、参数解析、回答编码与会话摘要（对应 AskQuestion.kt）
  AskQuestions.test.ts: 结构化提问 10 个用例
  AiModels.ts: AI 消息/工具调用/来源/调用记录/用途与默认值工厂（对应 AiModels.kt）
  AiParams.ts: 按用途温度策略（对应 AiParams.kt）
  AiParams.test.ts: 温度策略 5 个用例
  ToolText.ts: 工具结果文本清洗、标题整理与链接校验（对应 ToolText.kt）
  ToolText.test.ts: 文本清洗与标题展示 10 个用例
protocol: 变更时更新此头部，然后检查 ../../../CLAUDE.md
