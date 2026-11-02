# 食鉴 NutriLens · Android 工程

一个**端侧离线**的食品标签识别与评估 App。扫描（或手动输入）食品营养成分表，
自动解析营养素、判断供能比是否合理、是否高钠/高糖/高脂，给出每日建议摄入上限与食用提示；
也可以扫描**配料表**，拆出成分并标出常见食品添加剂，并在「添加剂」页查询 73 种常用添加剂的作用、
常见食品、ADI 与安全说明。所有识别与分析都在手机本地完成，**不上传任何图片或数据到服务器**。

> v1.3 新增**配料表识别 + 食品添加剂百科**：扫描模式可在「营养成分表 / 配料表」间切换，底部「添加剂」Tab 可按名称/别名/E 编号/食品类别查询；详见 [`../docs/INGREDIENT_ADDITIVES.md`](../docs/INGREDIENT_ADDITIVES.md)。

> v1.2 新增**可选**的 AI 解读 / 健康顾问：在「设置」中自行配置 Provider（OpenAI / DeepSeek / 通义千问 / Kimi / 自定义）后，
> 可让 AI 结合权威膳食指南做进一步解读与追问。AI 默认关闭，只有用户主动点击才联网，且**只发送营养数据与标签文字，绝不上传照片**。
> 详见 [`../docs/AI_ADVISOR.md`](../docs/AI_ADVISOR.md)。

> 功能：① 识别商品的营养素组成 ② 识别食品标签 ③ 实时预览取帧识别标签 → 判断营养素比例是否合理/超标 → 超标给出建议与「一天最多吃多少」 ④ 配料表识别 + 食品添加剂辨别/百科（不能抛开剂量谈毒性）。

---

## 1. 技术栈

| 层 | 选型 |
|----|------|
| UI | Jetpack Compose + Material 3（单 Activity） |
| 架构 | MVVM + StateFlow（`MainViewModel`），界面用 `enum Screen` 状态切换 |
| 相机 | CameraX：`Preview` 实时预览 + `ImageCapture` 点击截帧 |
| OCR | **PaddleOCR PP-OCRv4（检测+识别）→ ONNX → ONNX Runtime Android**，模型随 APK 内置，**完全离线、不联网、不上传**，无需任何下载 |
| 持久化 | Room（历史记录）+ DataStore（设置 / AI Provider 配置） |
| 引擎 | 纯 Kotlin 模块 `:engine`（无 Android 依赖，可独立跑单元测试） |
| AI（可选） | OpenAI 兼容 Chat Completions（`HttpURLConnection` + `org.json`，无额外网络库）；默认关闭 |

- `minSdk 24` / `targetSdk 34` / `compileSdk 34`，JDK 17。

---

## 2. 工程结构

```
nutriscan/android/
├── settings.gradle.kts            # 模块声明：:app, :engine
├── build.gradle.kts               # 顶层插件（AGP 8.5.2 / Kotlin 2.0.21 / KSP）
├── gradle.properties
├── app/                           # Android 应用模块
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml    # CAMERA + INTERNET 权限 + MainActivity
│       ├── java/com/nutrilens/app/
│       │   ├── NutriLensApp.kt            # Application：数据库/设置的懒单例
│       │   ├── MainActivity.kt            # Compose 入口
│       │   ├── data/                      # Room 实体/DAO/DB + DataStore 设置 + AI Provider 配置
│       │   ├── ai/                        # 系统提示词 + OpenAI 兼容客户端 + 会话状态
│       │   ├── ocr/                       # Bitmap 桥接 + PP-OCRv4 ONNX 引擎 + Provider
│       │   ├── camera/CameraScanner.kt    # CameraX 预览 + 截帧控制器
│       │   ├── vm/MainViewModel.kt        # 状态机 + 处理流程 + 落库
│       │   └── ui/                        # theme / AppRoot / Common + screens/*
│       └── res/                           # 自适应图标(mipmap-anydpi-v26) + values
└── engine/                        # 纯 Kotlin 分析引擎（JVM 单元测试通过 27/27）
    └── src/
        ├── main/kotlin/com/nutrilens/engine/
        │   ├── NutritionData.kt   # NRV / 能量系数 / 声称阈值 / 每日建议 / 供能比范围
        │   ├── Models.kt          # 数据模型 + OcrEngine 抽象 + OcrMode
        │   ├── LabelParser.kt     # 营养成分表文本 → ParsedLabel
        │   ├── Analyzer.kt        # ParsedLabel → 每100g/供能比/警示/每日上限/判定
        │   ├── Additives.kt       # 73 种常用食品添加剂知识库 + 匹配
        │   └── IngredientParser.kt# 配料表文本 → 成分/添加剂/判定
        └── test/kotlin/com/nutrilens/engine/                # EngineTest + AdditiveTest（27 个测试）
```

---

## 3. 用 Android Studio 构建（推荐）

1. 安装 **Android Studio Hedgehog (2023.1.1) 或更新**（自带 JDK 17 与 Gradle）。
2. `File → Open`，选择本目录 **`nutriscan/android/`**（即包含 `settings.gradle.kts` 的目录）。
3. 等待首次 Gradle Sync（会联网下载 AGP / Compose / CameraX / ONNX Runtime 等依赖，需耐心）。
   - 若提示 SDK 34 未安装，按提示点击安装即可。
4. 连接一台 **Android 7.0（API 24）及以上**的真机（相机扫描需真机；模拟器也可跑手动输入）。
5. 点击 ▶ Run 运行 `app`。

首次启动会请求相机权限；拒绝后仍可使用「从相册」和「手动输入」。

---

## 4. 命令行构建（可选）

若你已装好 Android SDK（`ANDROID_SDK_ROOT` 指向 SDK），可以：

```bash
cd nutriscan/android

# 只跑纯 Kotlin 引擎单测（无需 Android SDK）
./gradlew :engine:test --console=plain

# 打 Debug APK
./gradlew :app:assembleDebug --console=plain
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

> 本仓库所在环境没有 Android SDK，无法在服务端直接产出 APK；请在 Android Studio 或已配置 SDK 的机器上构建。

---

## 5. OCR 引擎说明（为什么满足「本地、不联网」）

> 说明：v1.2 起应用声明了 `INTERNET` 权限，但仅用于用户**主动开启**的 AI 解读（只发送文字，不发送照片）；
> OCR 与营养分析始终在本地完成，不联网。AI 默认关闭。

- **OCR 引擎：PaddleOCR PP-OCRv4 + ONNX Runtime（内置）**
  - 检测模型 `det.onnx`、识别模型 `rec.onnx`（FP16）与字典 `ppocr_keys_v1.txt` 均随 APK 打包在
    `app/src/main/assets/models/`，**无需联网、无需下载，开箱即用**。
  - 识别完全在设备端由 ONNX Runtime 推理，图片不上传。
  - 模型由百度 PaddleOCR 官方移动模型经 `paddle2onnx` 转换而来（Apache-2.0）。
  - 推理管线（DB 检测后处理 + CTC 识别解码）见 [`../docs/OCR_INTEGRATION.md`](../docs/OCR_INTEGRATION.md)。

---

## 6. 界面

底部四个 Tab：**扫描 / 记录 / 设置 / 关于**。

- **扫描**：CameraX 实时预览 → 点圆形按钮截取当前帧 → 识别 → 分析结果；也可从相册选图、手动输入文本。
- **结果**：综合判定卡 + AI 健康解读入口 + 供能比分析 + 风险提示 + 每日建议上限 + 营养成分表（含声称）+ 建议。
- **记录**：历史扫描（Room 持久化），可点开重看、删除、清空。
- **设置**：AI Provider（预设 / Base URL / API Key / 模型 / 温度 / 最大 tokens）+ 测试连接 + 查看系统提示词 + 隐私说明。
- **AI 健康顾问**（从结果页进入）：首次自动生成解读，可继续多轮追问、重试、清空；未配置时引导去设置。
- **关于**：识别引擎说明、隐私说明、免责声明。

---

## 7. 免责声明

本应用依据《预包装食品营养标签通则》(GB 28050) 与膳食指南进行估算，结果仅供参考，
不能替代医生或注册营养师的专业建议。
