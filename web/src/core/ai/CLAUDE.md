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
  AgentPrompt.ts: 统一静态系统提示词、风格/语言规则与追问卡片拆分（对应 AgentPrompt.kt）
  AiChatState.ts: AI 咨询页瞬时状态与 hasAnswer 判定（对应 AiChatState.kt）
  BaseUrlPolicy.ts: 服务地址规范化与 http/https/内网校验（对应 BaseUrlPolicy.kt）
  ChatContext.ts: 咨询历史压缩摘要、关键词提权与卡片/文本清理（对应 ChatContext.kt）
  HealthAdvisorPrompt.ts: 营养标签解读系统提示词与上下文构造（对应 HealthAdvisorPrompt.kt）
  IngredientAdvisorPrompt.ts: 配料表解读系统提示词与上下文构造（对应 IngredientAdvisorPrompt.kt）
  LabelVision.ts: 标签看图识别提示词、JSON 解析与产品名清洗（对应 LabelVision.kt）
  MealReview.ts: 当日饮食小结提示词、用户文本与缓存键（对应 MealReview.kt）
  MealVision.ts: 餐食识别提示词、白名单标签/分类与 JSON 解析（对应 MealVision.kt）
  OpenFoodFacts.ts: OFF 条码查询 JSON 转换与异步 lookup（对应 OpenFoodFacts.kt）
  ProductInfo.ts: 包装产品信息模型与空白判定（对应 ProductInfo.kt）
  ProductRecord.ts: 标签识别记录 history.rawText 的编码/解码（对应 ProductRecord.kt）
  SessionStatus.ts: 本会话工具/资料动作状态栏（对应 SessionStatus.kt）
  StreamGuard.ts: 流式回答截断判定（对应 StreamGuard.kt）
  ToolPolicy.ts: 工具准入/运行类别与循环上限（对应 ToolPolicy.kt）
  UrlPolicy.ts: http(s) URL 合法性、主机名与内网地址判定（对应 UrlPolicy.kt）
  AdvisorCapabilities.ts: 本次咨询能力说明文本（对应 AdvisorCapabilities.kt）
  SessionCostGuard.ts: 单次咨询会话成本软上限与降级说明（对应 SessionCostGuard.kt）
  AiSettingsDraft.ts: 设置页编辑态转待保存配置，保留未编辑字段并裁剪数值（对应 AiSettingsDraft.kt）
  ConsultChatCodec.ts: 咨询会话消息持久化编解码（对应 ConsultChatCodec.kt）
  ConsultDigest.ts: 咨询记录摘要与问答对压缩（对应 ConsultDigest.kt）
  AiSettingsDraft.test.ts: 编辑态草稿 2 个用例
  ConsultChatCodec.test.ts: 会话消息编解码 4 个用例
  ConsultDigest.test.ts: 咨询摘要 4 个用例
  SessionCostGuard.test.ts: 会话成本软上限 4 个用例
  AgentEval.test.ts: 提示词约束与卡片解析等 25 个用例
protocol: 变更时更新此头部，然后检查 ../../../CLAUDE.md
