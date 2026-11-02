# OCR 集成说明（全端侧 / 离线，已实现）

本 App 的 OCR **完全在手机本地运行、不联网、不上传图片**。
引擎为 **PaddleOCR PP-OCRv4 移动版（百度开源，Apache-2.0）**，通过 `paddle2onnx` 导出为
ONNX，由 **ONNX Runtime for Android** 在本机推理。模型随 APK 打包，无任何网络请求。

---

## 一、模型与体积

| 文件 | 位置 | 说明 | 体积 |
|------|------|------|------|
| `det.onnx` | `app/src/main/assets/models/` | 文本检测（DB / DBNet）,输出概率图 | 2.4 MB (FP16) |
| `rec.onnx` | `app/src/main/assets/models/` | 文本识别（CRNN + CTC） | 5.3 MB (FP16) |
| `ppocr_keys_v1.txt` | `app/src/main/assets/models/` | 识别字典（6623 字符 + 空格类） | 26 KB |

- 采用 **FP16** 权重（IO 仍为 FP32），体积约为 FP32 的一半，识别结果与 FP32 一致。
- `app/build.gradle.kts` 已配置 `androidResources { noCompress += listOf("onnx") }`，
  避免模型被压缩、便于 ONNX Runtime 直接映射。

## 二、推理管线（`app/.../ocr/OnnxOcrEngine.kt`，已完整实现）

1. **检测预处理**：ARGB 像素 → `Bitmap`，等比缩放到最长边 ≤1600（兜底重跑/图块为 ≤2400）且为 32 的倍数 →
   NCHW `[1,3,H,W]`，按 `mean=[0.485,0.456,0.406] / std=[0.229,0.224,0.225]` 归一化。
2. **检测（det）**：输出概率图 → 二值化阈值 0.3 → 连通域（4 邻域洪泛）→
   取外接框并按 `unclip_ratio≈1.6` 外扩 → 过滤微小/低置信区域 → 映射回原图坐标。
3. **识别预处理**：按框裁剪 → 高度归一化到 48、宽度等比且 ≤320（右侧 0 填充）→
   `(x/255-0.5)/0.5` 归一化。
4. **识别（rec）**：输出 `[1,T,C]`（C=6625）→ **CTC 贪心解码**（逐帧 argmax、去重、去 blank=0）
   → 按字典映射（`dict[best-1]`）拼字符串。
5. **文本重组（多列营养表关键）**：两种方式分别拼文本并择优 —— ① 按行聚类（cy 容差 `max(8, 0.6·平均字高)`，行内按 x）；
   ② 按列对齐（x 聚类分列，最左列为基准，每列搜索整数行偏移 s∈[-3,3]）。两种文本都交给
   `LabelParser.parseNutritionLabel`，取解析营养素更多的一种，拼成 `OcrResult(lines, fullText, engine, debug)`。

### 二·补 多级兜底（v1.1.2，解决真机「零文字」）
1. **自动放大**：解析 <8 项时，用检测框并集（外扩 6%）裁出表格区域放大重跑。
2. **旋转兜底**：完全无文字时，旋转 90°/180°/270° 重跑（2400px 基准），应对相机方向/EXIF 导致文字倒置。
3. **高分倍率**：按长边 2400px 重跑整图（减少远处拍摄小字丢失）。
4. **分区放大**：解析仍 <6 项时，把大图切成最多 3×3、20% 重叠的图块，逐块按 2400px 检测识别，取最优；
   若表格跨图块边界，则对所有图块检测框并集（外扩 8%）裁切后再识别一次。
5. **低阈值**：仍无文字时二值化阈值降到 0.2/0.12、置信下限 0.08（低对比/过曝）。
6. **诊断**：`OcrResult.debug` 记录 `img=WxH; pass1 boxes=…; zoom…; rot…; hiRes…; tile…`，
   失败弹窗在无文字时显示「未识别到任何文字。诊断：…」，便于无 adb 时远程排查。

## 三、正确性验证

- **转换验证（Python 参考实现 `ref_ocr.py`）**：对 `nutriscan/samples/label_en.png`（760×620）
  检测出 10 个文本框，识别出 `Nutrition Facts / Serving Size 30g / Energy 200 kcal / Protein 5 g /
  Fat 10 g / Saturated Fat 4 g / Carbohydrate 20 g / Sugars 8 g / Dietary Fiber 2 g / Sodium 200 mg`，
  置信度 0.96–1.00。
- **Kotlin 算法复现验证（桌面 ONNX Runtime 运行同一套 Kotlin 算法）**：用 FP16 模型在
  `label_en.png` 上得到**完全相同的 10 行文本**（`[00]…[14]`），证明 Kotlin 版的
  检测后处理 / 裁剪 / CTC 解码 / 字典映射与参考实现一致。

## 四、为什么不用其它方案

- **云端 OCR**：需求明确「OCR 用本地，不要线上」，故排除百度云/腾讯云等。
- **ML Kit**：功能可用，但其 native 库（`libmlkit_google_ocr_pipeline.so`）较大，
  打包后 APK 偏大；改用 PaddleOCR 小模型 + 通用 ONNX Runtime 后 APK 明显变小（见下方）。
- **PaddleOCR-VL (0.9B)**：文档解析大模型，需 GPU / vLLM 服务，不适合手机端，不采用。

## 五、体积对比

| 版本 | OCR 方案 | Release APK |
|------|----------|-------------|
| 旧 | ML Kit 中文（bundled） | ~52 MB |
| 新 | PaddleOCR PP-OCRv4（ONNX，FP16） | **~28.5 MB**（v1.1.2） |

## 六、扩展：接入新引擎

任何新引擎只要实现 `com.nutrilens.engine.OcrEngine` 接口：

```kotlin
interface OcrEngine {
    val name: String
    fun recognize(image: OcrInput): OcrResult
    fun close() {}
}
```

然后在 `OcrEngineProvider` 中返回即可，界面层无需改动。
