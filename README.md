# NutriLens

拍一张食品包装，看清它到底有什么。

NutriLens 是一款 Android 应用：用相机拍下包装上的「营养成分表」和「配料表」，自动识别、分析，并给出直白的健康提示；需要更深入的解读时，可以接入大模型做 AI 健康咨询。

> 研究 / 学习用途，不构成医疗或营养建议。

## 核心功能

- **营养标签识别**：拍照或从相册选图，识别能量、蛋白质、脂肪、碳水、糖、钠、膳食纤维、维生素与矿物质等（营养素库覆盖 GB 28050 附录 A 的 39 项）。
- **配料表识别与解读**：自动定位配料段，识别添加剂并匹配本地添加剂库（约 75 条），判断糖/油/盐的排序、反式脂肪风险、甜味剂、致敏物质，给出「配料干净 / 需注意」等结论。
- **准确性校验**：能量与三大营养素是否自洽、子项是否超过父项、NRV% 是否对得上；发现明显矛盾时自动复核。
- **AI 看图识别**：配置支持看图的模型后，优先由模型直接读标签，本地 OCR 作为兜底；结果页会标注来源。
- **AI 健康咨询**：精简回答（先结论、几句话讲清），可展开的内容做成可多选的追问卡片；支持看标签照片、深度思考、联网检索权威资料，并给出出处。
- **健康 agent 能力**：可查询你的历史扫描记录、添加剂库、营养素参考值；每次 AI 调用的 token 与费用都会记录，可在「AI 费用与用量」页查看统计。
- **历史记录**：按扫描批次（时间簇）分组，保留原始照片，支持「AI 点评这组」。
- **记忆（规划中）**：记住你的健康状况、饮食目标、过敏与偏好，扫到相关食物时提醒；数据全部存本机，可随时查看修改。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 界面 | Kotlin + Jetpack Compose + Material 3 |
| 相机 | CameraX（取景框、变焦、点按对焦、补光） |
| 本地 OCR | PaddleOCR PP-OCRv4（ONNX）+ ONNX Runtime Android |
| 业务逻辑 | 纯 Kotlin JVM 模块 `:engine`，可独立单测 |
| 存储 | Room（历史记录、AI 用量）+ DataStore（设置） |
| AI | DeepSeek `deepseek-flash`（OpenAI 兼容协议，SSE 流式 + 工具调用），也支持自定义 provider |

## 目录结构

```
android/
  engine/            纯 Kotlin 业务逻辑（解析、分析、判断、定价），JUnit5 单测
  app/               Android 应用
    src/main/java/com/nutrilens/app/
      ai/            AI 客户端、提示词、工具、上下文压缩
      camera/        相机与拍照
      ocr/           本地 ONNX OCR 引擎
      data/          Room、DataStore、图片存储
      ui/            Compose 界面与主题
      vm/            MainViewModel（状态与流程编排）
    src/main/assets/models/   det.onnx / rec.onnx / 字典
docs/                设计文档（OCR、AI 顾问、配料与添加剂、图标等）
samples/             真实标签测试图片
```

## 构建与运行

前置：JDK 17、Android SDK（compileSdk 34）。

```bash
cd android
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew :engine:test :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` 里写 `sdk.dir=<Android SDK 路径>`。release 包需要自备 `keystore.properties`。

## 配置 AI（可选）

不配置也能用：本地 OCR + 本地规则分析完全离线可用。

配置后可用 AI 看图识别和健康咨询：在「设置」里选择服务商（默认 DeepSeek），填入 API Key，点「测试连接」；模型名称可从服务商实时拉取的下拉列表中选择。API Key 只保存在本机，只会发送给你所配置的服务商。

## 隐私

- 照片识别默认在本机完成；只有开启「AI 看图识别」或主动使用 AI 咨询时，图片 / 文本才会发送给你配置的 AI 服务商。
- 记忆与历史记录都存在本机应用数据目录，可随时删除。
- 不做疾病诊断，不提供药物或治疗方案。

## 文档

- [AGENTS.md](AGENTS.md)：项目知识库与工程约定（构建、真机调试、架构决策、待办）。
- `docs/`：OCR 集成、AI 顾问设计、配料与添加剂、实现状态等。

## 免责声明

本应用提供的分析结果仅供参考，不构成医疗建议。饮食相关的健康问题请咨询医生或注册营养师。
