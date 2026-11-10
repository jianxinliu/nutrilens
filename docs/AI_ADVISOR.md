# AI 解读与健康顾问（v1.2）

> 目标：在完全离线的 OCR + 营养分析之上，提供一个**可选**的 AI 解读与健康顾问能力。
> 原则：**默认关闭、用户主动启用、只发文字不发照片、所有观点必须有权威出处。**

## 1. 定位与边界

| 能力 | 是否本地 | 说明 |
| --- | --- | --- |
| 拍照 / 相册识别 | ✅ 本地 | PP-OCRv4 ONNX，模型内置，完全离线 |
| 营养解析与风险分析 | ✅ 本地 | 纯 Kotlin 规则引擎，依据 GB 28050 / 中国居民膳食指南 |
| AI 解读 / 健康顾问 | ⚙️ 可选 · 联网 | 仅在用户配置 Provider 并主动点击时调用 |

- AI **默认关闭**（`AiProviders.OFF`）。关闭时应用不需要网络，也不会发起任何请求。
- AI 调用**只发送**：当前食品的营养数据、供能比、风险提示、每日建议上限，以及标签原始文字；**绝不上传照片**。
- API Key 仅保存在本机 DataStore（`nutrilens_settings`），不写入日志、不上传。

## 2. Provider 配置（设置页）

支持任意 **OpenAI 兼容** 的 Chat Completions 接口：

| 预设 | Base URL | 默认模型 |
| --- | --- | --- |
| OpenAI | `https://api.openai.com/v1` | `gpt-4o-mini` |
| DeepSeek | `https://api.deepseek.com/v1` | `deepseek-chat` |
| 通义千问 | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `qwen-plus` |
| Kimi（月之暗面） | `https://api.moonshot.cn/v1` | `moonshot-v1-8k` |
| 自定义 | 用户填写 | 用户填写 |

可配置项：Provider、Base URL、API Key、Model、Temperature（默认 0.2，偏保守）、Max tokens（默认 1000）。
设置页提供 **测试连接** 按钮，直接请求 `/chat/completions` 验证配置是否可用。

## 3. 系统提示词（System Prompt）要点

`ai/HealthAdvisorPrompt.kt` 中的 `SYSTEM_PROMPT` 明确写清了三件事：

1. **功能**：解读营养成分表 / 做健康饮食建议 / 回答一般营养问题。
2. **责任**：
   - 健康无小事，不能编造；
   - 区分「标签事实」「指南建议」「推断」；
   - 说明 AI 能力边界，必要时建议就医；
   - 保护用户隐私。
3. **硬性原则**：
   - 不做诊断、不开处方、不推荐药物或剂量；
   - 不预测个人疾病风险；
   - 孕妇、婴幼儿、儿童、老人、慢性病患者等特殊人群建议咨询医生；
   - 不做品牌营销；
   - 引用指南必须给出**完整名称 + 年份**，禁止编造章节或页码。

**可引用的权威来源白名单**（写死在提示词内）：

- 《中国居民膳食指南（2022）》
- 《中国居民膳食营养素参考摄入量（2023 版）》
- GB 28050-2011《预包装食品营养标签通则》
- WHO *Guideline: Sugars intake for adults and children* (2015)
- WHO *Guideline: Sodium intake for adults and children* (2012)
- WHO *Healthy diet* 事实清单
- 《中国 2 型糖尿病防治指南（2020 年版）》
- 《中国血脂管理指南（2023 年）》
- 《中国高血压防治指南（2018 年修订版）》
- 《中国成人超重和肥胖预防控制指南（2021）》
- 《中国食物成分表（第 6 版）》
- 《柳叶刀》（The Lancet）可核验的综述或指南性文章

**输出结构**（强制）：

```
【结论】
【关键依据】
【食用建议】
【需要特别注意的人】
【参考来源】
```

## 4. 交互流程

1. 扫描 / 手动输入 → 得到 `AnalysisResult`。
2. 结果页出现「AI 健康解读」卡片：
   - 未配置 → 按钮「去配置 Provider」跳转设置页；
   - 已配置 → 按钮「生成 AI 解读」进入 AI 顾问页并自动发起一次解读。
3. AI 顾问页支持继续追问（如「那我今天还能吃多少？」），保留会话上下文。
4. 请求构造：`[system prompt] + [contextMessage(分析结果+标签文字)] + [历史对话/追问]`。
5. 失败可重试；可一键清空会话。

## 5. 代码结构

```
app/src/main/java/com/nutrilens/app/
├── ai/
│   ├── AiClient.kt            # HttpURLConnection 调用 /chat/completions
│   ├── AiChatState.kt         # 会话状态（messages/loading/error）
│   └── HealthAdvisorPrompt.kt # 系统提示词 + 上下文/请求构造
├── data/
│   ├── AiSettings.kt          # Provider 预设与配置模型
│   └── SettingsRepository.kt  # DataStore 持久化
└── ui/screens/
    ├── SettingsScreen.kt      # Provider 配置 + 测试连接 + 查看提示词
    └── AiAdvisorScreen.kt     # 对话界面
```

## 6. 免责声明

AI 输出仅供参考，不构成医疗建议、诊断或治疗方案。任何健康决策请以医生或注册营养师的意见为准。若 AI 输出与权威指南冲突，以权威指南原文为准。
