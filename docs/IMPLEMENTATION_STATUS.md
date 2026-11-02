# 实现进度 / 交付说明（v1.3）

> 记录从「设计（DESIGN.md）」到「可构建的原生 Android 工程」的落地情况。
> **历史文档**：本地 OCR 已于 2026-11-02 移除，识别改为 AI 看图（见 AGENTS.md 第 4 节）。以下保留当时记录。

> v0.4：OCR 改为 **PaddleOCR PP-OCRv4（自转换 ONNX，端侧离线）**，APK 体积从约 52MB 降至约 28MB。
> v1.2：新增**可选**的 AI 解读 / 健康顾问（自带 Provider 配置与权威出处约束），OCR 与分析仍全程本地。
> v1.3：新增**配料表识别**与**73 种食品添加剂百科/辨别**（「添加剂」Tab 可查询），强调不能抛开剂量谈毒性。

## 一、需求 → 实现映射

| 需求 | 实现位置 | 状态 |
|------|----------|------|
| ① 识别营养素组成 | `engine/LabelParser.kt` + `Analyzer.kt`（解析 17 项营养素、每100g 归一化） | ✅ 完成 |
| ② 识别食品标签 | `ocr/OnnxOcrEngine.kt`（PaddleOCR PP-OCRv4 端侧离线 OCR）+ `camera/CameraScanner.kt`（CameraX 预览截帧） | ✅ 完成 |
| ③ 实时预览取帧 + 判断比例/超标 + 每日上限建议 | 预览+点击截帧 → `Analyzer.analyze()` 供能比分析、高钠/糖/脂警示、`buildDailyLimit` 每日可食克数、`buildSuggestions` | ✅ 完成 |
| OCR 用本地、不联网 | PaddleOCR 模型随 APK 打包，ONNX Runtime 本机推理；OCR/分析全程本地，不联网。INTERNET 权限仅用于用户**主动开启**的 AI 解读，且绝不上传照片 | ✅ 满足 |
| AI 解读 / 健康顾问（可选） | `ai/HealthAdvisorPrompt.kt` + `ai/AiClient.kt` + `ui/screens/{Settings,AiAdvisor}Screen.kt`；详见 `docs/AI_ADVISOR.md` | ✅ 完成 |
| 图标用建筑设计制图法（圆规+直尺）几何构造 | `docs/icons/gen_icon_d_res.mjs` + `docs/ICON_GEOMETRY_ARCH.md`（方案 D 蓝图线稿，用户选定），自适应图标全套密度 | ✅ 完成 |
| 配料表识别 + 添加剂辨别/百科 | `engine/IngredientParser.kt` + `engine/Additives.kt`（73 条）+ `ocr/OnnxOcrEngine.kt` 的 `OcrMode.INGREDIENTS` + `ui/screens/{IngredientResult,AdditiveLibrary}Screen.kt`；详见 `docs/INGREDIENT_ADDITIVES.md` | ✅ 完成 |

## 二、已通过的验证

- **纯 Kotlin 引擎**：`nutriscan/android/engine` 编译通过；`EngineTest` + `AdditiveTest` **27/27 通过**
  （含新增 `case6_valueOnPrevLine`，与 web 原型 `nutriscan/tests/run-tests.mjs` 用例等价）。
- **OCR 模型转换验证（Python `ref_ocr.py`）**：`samples/label_en.png` 检测 10 框，
  识别 `Nutrition Facts / Serving Size 30g / Energy 200 kcal / Protein 5 g / Fat 10 g /
  Saturated Fat 4 g / Carbohydrate 20 g / Sugars 8 g / Dietary Fiber 2 g / Sodium 200 mg`，置信 0.96–1.00。
- **OCR 算法复现验证（Kotlin + 桌面 ONNX Runtime）**：同一套 Kotlin 算法 + FP16 模型在 `label_en.png`
  上得到**逐行一致**的 10 行文本，证明 Kotlin 的 DB 后处理 / 裁剪 / CTC 解码 / 字典映射正确。
- **图标几何**：像素统计校验（青底 ~20.5 万 px；三色弧各约 7.4–7.6 千 px，三等分；叶形 vesica 比例正确）。

## 三、构建验证（本机已产出真实 APK）

服务器临时安装 JDK17 + Gradle 8.7 + Android SDK（platform-34 / build-tools 34）后成功构建：

- `./gradlew :app:assembleDebug` → **BUILD SUCCESSFUL**，`app-debug.apk` 约 **46 MB**。
- `./gradlew :app:assembleRelease` → **BUILD SUCCESSFUL**，`app-release.apk` 约 **28 MB**（R8 混淆 + 资源收缩 + 仅 arm64-v8a）。
- `./gradlew :engine:test` → **BUILD SUCCESSFUL（27/27）**。
- `aapt dump badging`：package `com.nutrilens.app`，v1.3.0，minSdk 24，targetSdk 34，label「食鉴」，launcher `MainActivity`，native-code 仅 `arm64-v8a`。
- 权限 `CAMERA` + `INTERNET`（后者仅用于可选的 AI 解读；OCR/分析仍本地离线，且不上传照片）。
- `apksigner verify` → 证书 `CN=NutriLens, OU=App, O=NutriLens`（自签名发布证书，**演示密钥，正式上架请更换**）。
- 发布签名：`nutriscan/android/keystore/nutrilens-release.jks` + `keystore.properties`（均 gitignore）。

产物：`nutriscan/dist/`（`NutriLens-release.apk` 28MB / `NutriLens-debug.apk` 46MB / `SHA256SUMS.txt`）。

### 体积构成（release, arm64）
`libonnxruntime.so` 17.6MB + `libonnxruntime4j_jni.so` 0.87MB + PaddleOCR 模型 `det.onnx` 2.4MB / `rec.onnx` 5.5MB
+ 其余（Compose/CameraX/Room 等）≈ 1.5MB。可继续优化：换 ONNX Runtime Mobile、模型 INT8 量化（本次 INT8 因
paddle2onnx 导出 Conv 权重非 initializer 未能成功，暂用 FP16）。

## 四、工程清单（`nutriscan/android/`）

- **engine（纯 Kotlin）**：`NutritionData` / `Models` / `LabelParser` / `Analyzer` + `EngineTest`。
- **app.data**：`HistoryEntity` / `HistoryDao` / `AppDatabase`(Room) / `SettingsRepository`(DataStore) / `AiSettings`(Provider 预设)。
- **app.ocr**：`BitmapMapper` / `OnnxOcrEngine`（PP-OCRv4 全管线，已实现）/ `OcrEngineProvider`。
- **app.camera**：`CameraScanner`（Preview + ImageCapture 截帧）。
- **app.vm**：`MainViewModel`（`enum Screen` + StateFlow + 落库）。
- **app.ai**：`HealthAdvisorPrompt`（系统提示词 + 上下文构造）/ `AiClient`（OpenAI 兼容 Chat Completions）/ `AiChatState`。
- **app.ui**：`theme/*` / `Common` / `AppRoot` / `screens/{Scan,Result,History,ManualEntry,About,Settings,AiAdvisor}Screen`。
- **app**：`NutriLensApp` / `MainActivity`。
- 资源：`assets/models/{det.onnx,rec.onnx,ppocr_keys_v1.txt}`、自适应图标（mipmap-anydpi-v26 + 各密度 PNG）、`values/*`。

## 五、完成度

所有既定功能均已实现，无遗留桩代码。剩余仅需**真机验证**（本机无 /dev/kvm，无法跑模拟器）：
相机取景、截帧识别、结果展示、历史记录等 UI 交互建议在 Android 真机上走查一遍。

## 六、构建方式

- 推荐：Android Studio 打开 `nutriscan/android/` → Sync → Run（真机试相机）。
- 命令：`./gradlew :engine:test` / `./gradlew :app:assembleDebug` / `./gradlew :app:assembleRelease`。
- Gradle 依赖已配置腾讯云 Maven 镜像 `https://mirrors.cloud.tencent.com/nexus/repository/maven-public/`（在 `google()`/`mavenCentral()` 之前），在中国网络下更快、更稳。

## 七、后续可迭代（非 MVP）

- 联网查商品条码数据库补充「商品营养素」（当前纯标签识别，不联网）。
- 每日累计摄入追踪（历史记录按天汇总 vs 每日上限）。
- 报告导出 / 家庭成员档案。
- APK 进一步瘦身（ONNX Runtime Mobile / INT8 量化）。

## 八、v1.1.0（2026-11-01）真机识别问题修复

用户反馈：对着真实「营养成分表」拍照识别失败。定位到两个根因并修复：

1. **多列文本顺序错乱**：DB 检测框按 `y0/10` 粗略排序，同一行的「项目 / 数值 / NRV%」因高度略差被拆散，
   解析器拿不到数值。现改为两种重组并择优：① 按行聚类（cy 容差 `max(8, 0.6·平均字高)`，行内按 x 排序）；
   ② 按列对齐（x 聚类分列，以最左列为基准，每列搜索整数行偏移 s∈[-3,3] 使 y 对齐数最多）。
   两种文本分别送 `LabelParser`，取解析出营养素更多的一种。
2. **营养表在整张照片里太小**：首轮检测后若解析营养素 < 8 项，用所有检测框的并集（外扩 6%）裁出表格区域，
   放大到 1600 再跑一遍「检测+识别」（自动对焦放大），两轮取更优。检测长边也从 1280 提升到 **1600**。

实测（桌面同算法复现）：远景照片（3000×4000，表格仅占 9% 画面）首轮只解析出 6 项且脂肪误读为 1.0；
裁剪放大后 8 项全对（含钠 600mg）。合成中文标签 8/8 全对，英文标签 8/8 全对。

同时新增 **App 内调试弹窗**：识别失败时弹出「未能解析，识别到的文字如下」，可长按选择复制原始 OCR 文本，
便于没有 adb 时远程排查。版本号 1.1.0 / versionCode 2。

**v1.1.1 / versionCode 3**：启动图标正式采用用户选定的 **方案 C（白底徽章 + 三段供能比彩环 + 叶）**，
已按 mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi 生成 `ic_launcher` / `ic_launcher_round` / `ic_launcher_foreground`
（自适应前景白徽章直径 64dp，落在 66dp 安全区内）。方案 B、D 保留在 `nutriscan/docs/icons/v3/`。

## 九、v1.1.2（2026-11-02）零识别兜底 + 图标改为方案 D

用户复测 v1.1.1 仍显示「未识别到任何文字」（`fullText` 为空，说明检测阶段一个框都没出，而非解析失败）。
针对「真机照片可能旋转、模糊、营养表在画面中占比小」增加多级兜底，并加入诊断信息：

1. **旋转兜底**：整图无文字时，依次旋转 90°/180°/270°（基于 2400px 基准图）重跑，取更优结果
   （应对相机 EXIF/方向导致画面倒置、DB 检测对倒置文字失效）。
2. **高分倍率兜底**：整图按长边 **2400px** 重跑（而非 1600），减少远处拍摄时小字被缩放丢失。
3. **分区放大兜底（关键）**：若仍解析不足 6 项，把大图切成最多 3×3、20% 重叠的图块，逐块按 2400px 检测识别，
   并对「跨图块边界」的检测框做并集裁切后再识别一次。桌面复现验证：远景 3000×4000 照片（营养表仅占 9%）中，
   含表格的图块可独立识别出 8 项全部关键行（能量/蛋白质/脂肪/饱和脂肪/碳水化合物/糖/膳食纤维/钠）。
4. **低阈值兜底**：仍无文字时把检测二值化阈值降到 0.2 / 0.12、置信下限 0.08（应对低对比/过曝照片）。
5. **诊断可视化**：`OcrResult` 增加 `debug` 字段，记录 `img=WxH; pass1 boxes=…; zoom …; rot…; hiRes…; tile…`。
   识别失败弹窗在无文字时显示「未识别到任何文字。诊断：…」，便于用户截图反馈定位。
6. **`android:largeHeap="true"`**：高分辨率照片 `getPixels` 占用较大，开启大堆避免 OOM。
7. **图标改为方案 D（制图蓝图线稿）**：用户选定 D。深色底 `#0B3B37→#072C29`，白色圆规圆 + 45° 手柄 +
   虚线构造圆/十字轴线 + 三段供能比弧 + vesica 叶线稿；`docs/icons/gen_icon_d_res.mjs` 生成全套密度，
   自适应背景色 `#0A322E`，前景内容直径 247px（432 画布）落在 66dp 安全区内。

版本 **1.1.2 / versionCode 4**；release `NutriLens-release.apk` 28,501,753B，
sha256 `632ae610e8d7e5a29ad2ca8fafd567c8b21e3fc0d453e7b577b545c24c733157`（见 `nutriscan/dist/SHA256SUMS.txt`）。

## 十、v1.2.0（2026-11-02）AI 解读 / 健康顾问（可选联网）

按需求「增加 AI 解读支持，以及作为健康顾问；设置页支持设置 Provider；system prompt 要写清楚功能/责任/原则；
健康的事没有小事，不能编造，给出的观点和建议都要有权威出处」实现：

1. **设置页 Provider 配置**：支持 OpenAI / DeepSeek / 通义千问 / Kimi / 自定义（任意 OpenAI 兼容 Chat Completions），
   可填 Base URL、API Key、Model、Temperature、Max tokens，并提供「测试连接」。API Key 仅存本机 DataStore。
2. **系统提示词**（`ai/HealthAdvisorPrompt.kt`）：写明功能、责任、硬性原则；内置**权威出处白名单**
   （《中国居民膳食指南（2022）》《中国居民膳食营养素参考摄入量（2023 版）》、GB 28050-2011、WHO 糖/钠指南、
   中国 2 型糖尿病/血脂/高血压/超重肥胖相关指南、《中国食物成分表（第 6 版）》）；要求输出
   【结论】【关键依据】【食用建议】【需要特别注意的人】【参考来源】，禁止编造、禁止诊断/开药/剂量/疾病预测。
3. **结果页 AI 入口**：新增「AI 健康解读」卡片；未配置时引导去设置，已配置则生成解读并进入顾问对话，可继续追问。
4. **隐私边界**：AI 默认关闭（`AiProviders.OFF`）；只有用户主动点击才联网，且**只发送营养数据与标签文字，绝不上传照片**。
5. **权限**：`AndroidManifest.xml` 增加 `INTERNET`（仅 AI 用），仍保留 `CAMERA`；OCR/分析本地离线不变。

版本 **1.2.0 / versionCode 5**；release `NutriLens-release.apk` 28,535,381B，
sha256 `47c6760396bd77916ab641977a588bf80ee9a2de7d3480dc190970bbdc187bec`；
debug `NutriLens-debug.apk` 46,506,788B，sha256 `c99005b3a71559dcf80a57985bc65912659ae61642a82514d822cb63d2d7c099`。
ABI `arm64-v8a`；`aapt` 校验 label 食鉴、权限 CAMERA + INTERNET；`apksigner verify` OK（demo 证书 CN=NutriLens）；`zipalign` OK。
详见 `docs/AI_ADVISOR.md`。

## 十一、v1.3.0（2026-11-02）配料表识别 + 食品添加剂百科

按需求「OCR 再增加识别配料表；帮用户辨别是否有不合适的添加剂；对常用食品添加剂做整理，有界面查询了解；
科学对待、不能抛开剂量谈毒性；不同产品添加剂不同也要标示，例如某添加剂常用于饮料」实现：

1. **扫描模式切换**：`ScanScreen` 顶部胶囊「营养成分表 / 配料表」；相机截帧、相册、手动输入均按当前模式分派
   （`processBitmap` / `processIngredientBitmap`、`processText` / `processIngredientText`）。底部新增「添加剂」Tab。
2. **新的纯 Kotlin 引擎**（无 Android 依赖、可单测）：
   - `engine/Additives.kt`：`Additive` 模型 + `AdditiveLibrary`（**73 条**常用添加剂，覆盖防腐剂/甜味剂/着色剂/
     增稠乳化/酸度膨松/增味/抗氧化/抗结等；每条含别名、E/INS 编号、功能、常见食品、ADI、使用与安全说明、
     敏感人群、依据来源）；`findAllIn` 长别名优先匹配，避免「硝酸钠 / 亚硝酸钠」类误命中。
   - `engine/IngredientParser.kt`：定位配料段、按顶层顿号/逗号拆分（保留括号复配）、匹配添加剂、给出
     `caution / note / low / unknown` 判定与说明；`quickScore` 用于 OCR 候选排序。
3. **OCR 模式**：`OcrMode.NUTRITION / INGREDIENTS`；`OnnxOcrEngine.chooseText` 按模式分别用
   `LabelParser` 营养素数量或 `IngredientParser.quickScore` 评分，保留原有缩放/旋转/高清/3×3 分块兜底。
4. **新界面**：`ui/screens/IngredientResultScreen.kt`（判定卡、成分清单、识别到的添加剂逐条说明、科学看待添加剂）；
   `ui/screens/AdditiveLibraryScreen.kt`（按名称/别名/E 编号/食品类别搜索，点开看 ADI、使用与安全说明、来源）。
5. **科学性口径**：所有页面与文案强调「**不能抛开剂量谈毒性**」「按 GB 2760 范围与限量使用通常安全」「识别结果
   不等于产品有害/不合规」；添加剂资料依据 **GB 2760-2024** 与 **JECFA/EFSA** 公开评估整理，不替代专业判断。
6. **测试**：`AdditiveTest` 9 个 + `EngineTest` 18 个，合计 **27/27 通过**。

版本 **1.3.0 / versionCode 6**；release `NutriLens-release.apk` **28,568,149B**，
sha256 `f21c65cb0758795d27480ec0501fdc65a9f43cbf3e0206623a1ef68532b2021c`；
debug `NutriLens-debug.apk` **46,603,957B**，sha256 `306c300db74b3032631f938fac93c50422e4a95a5b184883070813b85ba73a0e`。
ABI `arm64-v8a`；`aapt` 校验 label 食鉴、权限 CAMERA + INTERNET；`apksigner verify` OK（demo 证书 CN=NutriLens）；`zipalign` OK。
详见 `docs/INGREDIENT_ADDITIVES.md`。


