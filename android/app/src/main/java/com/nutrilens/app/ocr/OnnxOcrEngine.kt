package com.nutrilens.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.IngredientParser
import com.nutrilens.engine.LabelParser
import com.nutrilens.engine.OcrMode
import com.nutrilens.engine.OcrEngine
import com.nutrilens.engine.OcrInput
import com.nutrilens.engine.OcrLine
import com.nutrilens.engine.OcrResult
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 端侧 OCR：PaddleOCR PP-OCRv4（百度开源）移动版模型，经 paddle2onnx 导出为 ONNX，
 * 再由 ONNX Runtime Mobile 在本机推理，完全离线、不联网、不上传。
 *
 * 管线（与工具链 .tools/ocr/ref_ocr.py 的参考实现逐行对应）：
 *   1) DB 文本检测（det.onnx）→ 概率图 → 阈值 0.3 → 连通域 → 边框外扩(unclip)
 *   2) 按框裁剪 → 高度归一化 48、宽按比例（≥320，≤2400）、归一化 (x/255-0.5)/0.5
 *   3) CTC 识别（rec.onnx）→ greedy 解码 + 字典(ppocr_keys_v1)映射
 *   4) 按坐标排序，组装 OcrResult
 *
 * 模型置于 app/src/main/assets/models/{det.onnx,rec.onnx}，字典 ppocr_keys_v1.txt。
 * 模型为 FP16（体积约为 FP32 的一半），IO 保持 FP32。
 */
class OnnxOcrEngine(private val context: Context) : OcrEngine {

    override val name: String = "PP-OCRv4（ONNX Runtime，端侧离线）"

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply {
        // 大核数量通常为 4，2 线程会让检测阶段明显变慢
        setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }

    /** 提前在后台加载模型，避免首次识别额外等待。 */
    fun warmUp() { runCatching { ensureLoaded() } }

    private var det: OrtSession? = null
    private var rec: OrtSession? = null
    private var dict: List<String> = emptyList()
    private val loadLock = Any()

    /** 延迟到首次识别时（后台线程）再加载模型，避免在主线程构造时占用过多时间。 */
    private fun ensureLoaded() {
        if (det != null && rec != null && dict.isNotEmpty()) return
        synchronized(loadLock) {
            if (det == null) det = loadSession("models/det.onnx")
            if (rec == null) rec = loadSession("models/rec.onnx")
            if (dict.isEmpty()) dict = loadDict()
        }
    }

    private fun loadSession(assetPath: String): OrtSession =
        context.assets.open(assetPath).use { env.createSession(it.readBytes(), opts) }

    private fun loadDict(): List<String> {
        val lines = context.assets.open("models/ppocr_keys_v1.txt")
            .bufferedReader(Charsets.UTF_8).readLines()
            .map { it.trimEnd('\r') }
        // PaddleOCR 的 use_space_char 会在字典末尾追加一个空格类（对应最后一类）
        return if (lines.size == 6623) lines + " " else lines
    }

    /** 仅快速检查模型是否随包提供（不加载会话，避免主线程耗时）。 */
    val available: Boolean
        get() = runCatching {
            context.assets.open("models/det.onnx").close()
            context.assets.open("models/rec.onnx").close()
            context.assets.open("models/ppocr_keys_v1.txt").close()
            true
        }.getOrDefault(false)

    private companion object { const val FALLBACK_BUDGET_MS = 10_000L; const val MIN_GOOD_SCORE = 5; const val MAX_REC_WIDTH = 2400 }

    private data class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val score: Float)

    /** 识别结果按“文本行/列”重组用的中间结构。 */
    private data class GroupItem(val text: String, val conf: Float, val cy: Float, val x0: Int, val h: Int, val cx: Float)

    /** 一次完整检测+识别：返回框、行结构、OcrLine。 */
    private data class Pass(val boxes: List<Box>, val items: List<GroupItem>, val lines: List<OcrLine>)
    private data class Candidate(val text: String, val score: Int)

    override fun recognize(image: OcrInput): OcrResult {
        ensureLoaded()
        check(det != null && rec != null) { "OCR 模型未加载" }
        val src = Bitmap.createBitmap(image.argb, image.width, image.height, Bitmap.Config.ARGB_8888)
        val mode = image.mode
        val dbg = StringBuilder("img=${image.width}x${image.height}; mode=$mode")
        val t0 = System.currentTimeMillis()
        // 兜底步骤总耗时上限：超过后不再继续尝试，避免用户等待几十秒
        fun timeLeft() = System.currentTimeMillis() - t0 < FALLBACK_BUDGET_MS
        val p1 = process(src)
        var chosen = chooseText(p1.items, mode)
        var chosenLines = p1.lines
        var chosenBoxes: List<Box> = p1.boxes
        dbg.append("; pass1 boxes=${p1.boxes.size} score=${chosen.score} len=${chosen.text.length}")

        // 自适应分辨率：首轮检测输入（长边 1600）里文字高度中位数太小（<14px，桌面标定的漏检拐点）时，
        // 直接按长边 2400 重跑整图，避免小字表格在缩放后糊成一片。
        val longSide = max(src.width, src.height)
        val detScale1 = min(1.0, 1600.0 / longSide)
        val p1TextPx = p1.boxes.map { it.y1 - it.y0 }.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }
        var hiResDone = false
        var zoomSource: List<Box> = p1.boxes
        val smallText = p1TextPx > 0 && p1TextPx * detScale1 < 14.0
        if (longSide > 1800 && (smallText || chosen.score < MIN_GOOD_SCORE) && chosen.score < 8 && timeLeft()) {
            val hp = process(src, 0.3f, 0.25f, 2400)
            val hc = chooseText(hp.items, mode)
            if (hp.boxes.size > p1.boxes.size) zoomSource = hp.boxes
            dbg.append("; adaptive(${"%.1f".format(p1TextPx * detScale1)}px) hiRes boxes=${hp.boxes.size} score=${hc.score} len=${hc.text.length}")
            if (hc.score > chosen.score || (chosen.text.isBlank() && hc.text.isNotBlank())) {
                chosen = hc; chosenLines = hp.lines; chosenBoxes = hp.boxes
            }
            hiResDone = true
        }

        // 若首轮解析出的营养素不足（典型营养表有 8 项左右），说明营养表在整张照片里可能太小：
        // 用首轮检测框的并集把表区域裁出来、放大到 1600 再识别一遍（相当于自动对焦放大）。
        // 国标强制标示「4+1」（能量/蛋白质/脂肪/碳水/钠），已拿到 5 项以上就不必再放大重跑（省约 4s）。
        if (chosen.score < MIN_GOOD_SCORE && timeLeft()) {
            val bb = unionBox(zoomSource, src.width, src.height)
            if (bb != null) {
                val cw = bb[2] - bb[0]; val ch = bb[3] - bb[1]
                if (cw > 64 && ch > 64 && cw.toDouble() * ch < 0.8 * src.width * src.height) {
                    val m = (max(cw, ch) * 0.06f).toInt()
                    val x0 = (bb[0] - m).coerceIn(0, src.width - 1)
                    val y0 = (bb[1] - m).coerceIn(0, src.height - 1)
                    val x1 = (bb[2] + m).coerceIn(x0 + 1, src.width)
                    val y1 = (bb[3] + m).coerceIn(y0 + 1, src.height)
                    val cropBmp = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0)
                    // 按裁剪图原生分辨率检测（小图放大到 1600），真正“放大”表格区域
                    val p2 = process(cropBmp, 0.3f, 0.25f, max(1600, min(2400, max(cropBmp.width, cropBmp.height))), upscale = true)
                    val c2 = chooseText(p2.items, mode)
                    dbg.append("; zoom boxes=${p2.boxes.size} score=${c2.score} len=${c2.text.length}")
                    if (c2.score > chosen.score) { chosen = c2; chosenLines = p2.lines; chosenBoxes = p2.boxes }
                    cropBmp.recycle()
                }
            }
        }

        // 兜底 1：完全没读到文字时，可能是相机方向/EXIF 导致画面旋转，逐一尝试旋转 90/180/270。
        var baseCache: Bitmap? = null
        fun baseBmp(): Bitmap {
            val b = baseCache
            if (b != null) return b
            val s = if (max(src.width, src.height) > 2400) scaleTo(src, 2400) else src
            baseCache = s
            return s
        }
        if (chosen.text.isBlank() && timeLeft()) {
            for (d in intArrayOf(90, 180, 270)) {
                val base = baseBmp()
                val rb = rotate(base, d)
                val rp = process(rb, 0.3f, 0.3f, 2400)
                val rc = chooseText(rp.items, mode)
                dbg.append("; rot$d boxes=${rp.boxes.size} score=${rc.score} len=${rc.text.length}")
                if (rc.score > chosen.score || (chosen.text.isBlank() && rc.text.isNotBlank())) {
                    chosen = rc; chosenLines = rp.lines; chosenBoxes = rp.boxes
                }
                if (rb !== base) rb.recycle()
                if (rc.text.isNotBlank() || !timeLeft()) break
            }
        }

        // 兜底 2：仍无文字，逐步降低检测阈值/置信度再试（针对模糊、低对比照片）。
        if (chosen.text.isBlank() && timeLeft()) {
            for (th in floatArrayOf(0.2f, 0.12f)) {
                val lp = process(baseBmp(), th, 0.08f, 2400)
                val lc = chooseText(lp.items, mode)
                dbg.append("; lowthr=$th boxes=${lp.boxes.size} score=${lc.score} len=${lc.text.length}")
                if (lc.text.isNotBlank() && (lc.score > chosen.score || chosen.text.isBlank())) {
                    chosen = lc; chosenLines = lp.lines; chosenBoxes = lp.boxes
                }
                if (lc.text.isNotBlank() || !timeLeft()) break
            }
        }
        // 兜底 3：解析不足（营养表可能只占照片一小块）→ 按更高分辨率重跑整图。
        if (chosen.score < 6 && !hiResDone && timeLeft()) {
            val hp = process(src, 0.3f, 0.25f, 2400)
            val hc = chooseText(hp.items, mode)
            dbg.append("; hiRes boxes=${hp.boxes.size} score=${hc.score} len=${hc.text.length}")
            if (hc.score > chosen.score || (chosen.text.isBlank() && hc.text.isNotBlank())) {
                chosen = hc; chosenLines = hp.lines; chosenBoxes = hp.boxes
            }
        }

        // 兜底 4：把大图切成带重叠的若干块逐块识别（分区放大），最适合“离得较远拍营养成分表”。
        if (chosen.score < 6 && timeLeft()) {
            var ti = 0
            val tileBoxes = ArrayList<Box>()
            for (r in tileRects(src.width, src.height)) {
                val t = Bitmap.createBitmap(src, r[0], r[1], r[2] - r[0], r[3] - r[1])
                val tp = process(t, 0.3f, 0.25f, 2400)
                val tc = chooseText(tp.items, mode)
                dbg.append("; tile$ti(${r[2] - r[0]}x${r[3] - r[1]}) boxes=${tp.boxes.size} score=${tc.score} len=${tc.text.length}")
                tp.boxes.forEach { b ->
                    tileBoxes.add(Box(b.x0 + r[0], b.y0 + r[1], b.x1 + r[0], b.y1 + r[1], b.score))
                }
                if (tc.score > chosen.score || (chosen.text.isBlank() && tc.text.isNotBlank())) {
                    chosen = tc; chosenLines = tp.lines; chosenBoxes = tp.boxes
                }
                t.recycle(); ti++
                if (chosen.score >= 8 || !timeLeft()) break
            }
            // 若表格正好跨在两个图块的交界处，单块都只识别到一半：把所有图块的检测框并集裁出来再识别一次。
            if (chosen.score < 8 && tileBoxes.isNotEmpty() && timeLeft()) {
                val ub = unionBox(tileBoxes, src.width, src.height)
                if (ub != null) {
                    val cw = ub[2] - ub[0]; val ch = ub[3] - ub[1]
                    if (cw > 64 && ch > 64 && cw.toDouble() * ch < 0.95 * src.width * src.height) {
                        val m = (max(cw, ch) * 0.08f).toInt()
                        val x0 = (ub[0] - m).coerceIn(0, src.width - 1)
                        val y0 = (ub[1] - m).coerceIn(0, src.height - 1)
                        val x1 = (ub[2] + m).coerceIn(x0 + 1, src.width)
                        val y1 = (ub[3] + m).coerceIn(y0 + 1, src.height)
                        val uc = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0)
                        val up = process(uc, 0.3f, 0.25f, 2400)
                        val ucnt = chooseText(up.items, mode)
                        dbg.append("; unionCrop(${x1 - x0}x${y1 - y0}) boxes=${up.boxes.size} score=${ucnt.score} len=${ucnt.text.length}")
                        if (ucnt.score > chosen.score) { chosen = ucnt; chosenLines = up.lines; chosenBoxes = up.boxes }
                        uc.recycle()
                    }
                }
            }
        }

        // 拍摄质量信号：最终采用的那一轮文字框高度中位数 + 平均置信度
        // 用检测框（单行文字）而非合并后的行，所有轮次均未缩放裁剪图，坐标与 src 同尺度
        val hs: List<Int> = chosenBoxes.map { b -> b.y1 - b.y0 }.sorted()
        val medianTextPx = if (hs.isEmpty()) 0 else hs[hs.size / 2]
        val meanConf = if (chosenLines.isEmpty()) 0f else chosenLines.map { it.confidence }.average().toFloat()
        dbg.append("; textPx=$medianTextPx conf=${"%.2f".format(meanConf)}")
        dbg.append("; total=${System.currentTimeMillis() - t0}ms")
        return OcrResult(chosenLines, chosen.text, name, dbg.toString(), medianTextPx, meanConf)
    }

    /** 把大图切成最多 3×3 块（带重叠），每块不超过约 1800px；小图不切。 */
    private fun tileRects(w: Int, h: Int): List<IntArray> {
        if (w.toLong() * h < 1_600_000L) return emptyList()
        val target = 1800
        var cols = Math.ceil(w.toDouble() / target).toInt().coerceIn(1, 3)
        var rows = Math.ceil(h.toDouble() / target).toInt().coerceIn(1, 3)
        if (cols == 1 && rows == 1) { cols = 2; rows = 2 }
        val tw = w / cols; val th = h / rows
        val ox = (tw * 0.2).toInt(); val oy = (th * 0.2).toInt()
        val out = ArrayList<IntArray>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val x0 = (c * tw - ox).coerceAtLeast(0)
            val y0 = (r * th - oy).coerceAtLeast(0)
            val x1 = (x0 + tw + 2 * ox).coerceAtMost(w)
            val y1 = (y0 + th + 2 * oy).coerceAtMost(h)
            out.add(intArrayOf(x0, y0, x1, y1))
        }
        return out
    }

    private fun process(bmp: Bitmap, th: Float = 0.3f, minScore: Float = 0.5f, maxSidePx: Int = 1600, upscale: Boolean = false): Pass {
        val all = detect(bmp, th, minScore, maxSidePx, upscale)
        // 低阈值兜底可能产生大量噪声框：按置信度取前 240 个，避免逐框识别过慢。
        val raw = if (all.size > 240) all.sortedByDescending { it.score }.take(240) else all
        val boxes = splitTallBoxes(raw)
        val lines = ArrayList<OcrLine>(boxes.size)
        val items = ArrayList<GroupItem>(boxes.size)
        for (b in boxes) {
            val c = crop(bmp, b) ?: continue
            val (text, conf) = recognizeBox(c)
            c.recycle()
            if (text.isNotBlank()) {
                lines.add(
                    OcrLine(
                        text, conf,
                        listOf(
                            Pair(b.x0, b.y0), Pair(b.x1, b.y0),
                            Pair(b.x1, b.y1), Pair(b.x0, b.y1)
                        )
                    )
                )
                items.add(GroupItem(text, conf, (b.y0 + b.y1) / 2f, b.x0, b.y1 - b.y0, (b.x0 + b.x1) / 2f))
            }
        }
        return Pass(boxes, items, lines)
    }

    /**
     * 营养表首列常是单字（钠/钾/钙/铁…），行距小时 DB 会把整列粘成一个竖长框，识别只剩 1 个字，
     * 右侧数值就失去了名称。按右侧横排邻框的行位置把竖长框切成逐行小框。
     */
    private fun splitTallBoxes(boxes: List<Box>): List<Box> {
        val out = ArrayList<Box>(boxes.size)
        for (b in boxes) {
            val bw = b.x1 - b.x0; val bh = b.y1 - b.y0
            // 1.8：两三个单字粘在一起（如月饼的「糖/钠」）也是竖长框，2.5 会漏掉
            if (bh < 1.8f * bw) { out.add(b); continue }
            val cand = boxes.filter { o ->
                o !== b && o.x0 > b.x1 - 5 && o.x0 - b.x1 < 6 * bw &&
                    o.y0 >= b.y0 - 10 && o.y1 <= b.y1 + 10 && (o.x1 - o.x0) > (o.y1 - o.y0)
            }
            // 只用紧挨着的那一列（数值列）定行；更右边的 NRV% 列行位常错开半行
            val nearX = cand.minOfOrNull { it.x0 } ?: 0
            val rows = cand.filter { it.x0 <= nearX + bw }.sortedBy { (it.y0 + it.y1) / 2 }
            val pieces = ArrayList<Box>()
            for (o in rows) {
                val cy = (o.y0 + o.y1) / 2; val hh = o.y1 - o.y0
                val last = pieces.lastOrNull()
                if (last != null && kotlin.math.abs((last.y0 + last.y1) / 2 - cy) < hh / 2) continue
                pieces.add(Box(b.x0, max(b.y0, cy - hh / 2), b.x1, min(b.y1, cy + hh / 2), b.score))
            }
            if (pieces.size >= 2) out.addAll(pieces) else out.add(b)
        }
        return out
    }

    /** 生成两种重组文本，取更符合当前识别目标（营养表/配料表）的那个。 */
    private fun chooseText(items: List<GroupItem>, mode: OcrMode): Candidate {
        val row = groupByRows(items)
        val col = groupByColumns(items)
        var best = Candidate(row.joinToString("\n"), -1)
        for (cand in listOf(row, col)) {
            val t = cand.joinToString("\n")
            val s = when (mode) {
                // 不只数个数：按列重组常把数值错配给别的营养素（能量=8、碳水=2411），按合理性打分
                OcrMode.NUTRITION ->
                    runCatching { LabelParser.plausibilityScore(LabelParser.parseNutritionLabel(t)) }.getOrDefault(0)
                OcrMode.INGREDIENTS -> IngredientParser.quickScore(t)
            }
            if (s > best.score) best = Candidate(t, s)
        }
        return best
    }

    private fun unionBox(boxes: List<Box>, w: Int, h: Int): IntArray? {
        if (boxes.isEmpty()) return null
        var x0 = w; var y0 = h; var x1 = 0; var y1 = 0
        for (b in boxes) {
            if (b.x0 < x0) x0 = b.x0; if (b.y0 < y0) y0 = b.y0
            if (b.x1 > x1) x1 = b.x1; if (b.y1 > y1) y1 = b.y1
        }
        return intArrayOf(x0, y0, x1, y1)
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun scaleTo(src: Bitmap, maxSide: Int): Bitmap {
        val m = max(src.width, src.height)
        if (m <= maxSide) return src
        val s = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(
            src,
            (src.width * s).roundToInt().coerceAtLeast(1),
            (src.height * s).roundToInt().coerceAtLeast(1),
            true
        )
    }

    /** 方案一：按垂直中心把同一视觉行的框聚到一起，行内按 x 排序。 */
    private fun groupByRows(items: List<GroupItem>): List<String> {
        val sorted = items.sortedBy { it.cy }
        val out = ArrayList<String>()
        var cur = ArrayList<GroupItem>()
        fun flush() {
            if (cur.isNotEmpty()) {
                cur.sortBy { it.x0 }
                out.add(cur.joinToString(" ") { it.text })
                cur = ArrayList()
            }
        }
        for (it in sorted) {
            if (cur.isEmpty()) { cur.add(it); continue }
            val meanCy = cur.sumOf { c -> c.cy.toDouble() }.toFloat() / cur.size
            val meanH = cur.sumOf { c -> c.h.toDouble() }.toFloat() / cur.size
            if (kotlin.math.abs(it.cy - meanCy) <= max(8f, 0.6f * meanH)) cur.add(it)
            else { flush(); cur.add(it) }
        }
        flush()
        return out
    }

    /**
     * 方案二：按 x 聚成列 → 每列按 y 排序 → 以最左列为基准，为每列选一个整数行偏移对齐
     * （跨列表题或缺失单元格会被自动丢弃/忽略）。
     */
    private fun groupByColumns(items: List<GroupItem>): List<String> {
        if (items.isEmpty()) return emptyList()
        val meanH = items.map { it.h }.average().toFloat().coerceAtLeast(1f)
        val cols = ArrayList<MutableList<GroupItem>>()
        var lastCx = -1e9f
        for (it in items.sortedBy { it.cx }) {
            if (cols.isEmpty() || it.cx - lastCx > 1.5f * meanH) cols.add(ArrayList())
            cols.last().add(it); lastCx = it.cx
        }
        cols.forEach { it.sortBy { c -> c.cy } }
        val ref = cols[0]
        val diffs = ArrayList<Float>()
        for (i in 1 until ref.size) diffs.add(ref[i].cy - ref[i - 1].cy)
        val pitch = if (diffs.isEmpty()) meanH else diffs.sorted()[diffs.size / 2].coerceAtLeast(8f)
        val shifts = IntArray(cols.size)
        val titles = ArrayList<GroupItem>()
        for (ci in 1 until cols.size) {
            val c = cols[ci]
            var bestS = 0
            var bestScore = -1
            for (s in -3..3) {
                var score = 0
                for (i in ref.indices) {
                    val j = i + s
                    if (j in c.indices && kotlin.math.abs(c[j].cy - ref[i].cy) <= 0.6f * pitch) score++
                }
                if (score > bestScore) { bestScore = score; bestS = s }
            }
            shifts[ci] = bestS
            for (j in c.indices) { val i = j - bestS; if (i !in ref.indices) titles.add(c[j]) }
        }
        val out = ArrayList<String>()
        titles.sortedBy { it.cy }.forEach { out.add(it.text) }
        for (i in ref.indices) {
            val parts = ArrayList<String>()
            parts.add(ref[i].text)
            for (ci in 1 until cols.size) {
                val j = i + shifts[ci]
                cols[ci].getOrNull(j)?.text?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            }
            out.add(parts.joinToString(" "))
        }
        return out
    }

    // ---------------- 1) DB 检测 ----------------
    private fun detect(bmp: Bitmap, th: Float = 0.3f, minScore: Float = 0.5f, maxSidePx: Int = 1600, upscale: Boolean = false): List<Box> {
        val maxSide = maxSidePx.toDouble()
        val scale = min(if (upscale) 2.0 else 1.0, maxSide / max(bmp.width, bmp.height))
        var rw = (bmp.width * scale).roundToInt().coerceAtLeast(32); rw = (rw / 32) * 32
        var rh = (bmp.height * scale).roundToInt().coerceAtLeast(32); rh = (rh / 32) * 32
        rw = max(32, rw); rh = max(32, rh)

        val scaled = Bitmap.createScaledBitmap(bmp, rw, rh, true)
        val px = IntArray(rw * rh)
        scaled.getPixels(px, 0, rw, 0, 0, rw, rh)

        val n = rw * rh
        val chw = FloatArray(3 * n)
        val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std = floatArrayOf(0.229f, 0.224f, 0.225f)
        for (i in 0 until n) {
            val c = px[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            chw[i] = (r - mean[0]) / std[0]
            chw[n + i] = (g - mean[1]) / std[1]
            chw[2 * n + i] = (b - mean[2]) / std[2]
        }
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), longArrayOf(1, 3, rh.toLong(), rw.toLong()))
        val session = det!!
        val result = session.run(mapOf(session.inputNames.first() to tensor))
        val out = result.get(0) as OnnxTensor
        val fb = out.floatBuffer; fb.rewind()
        val pred = FloatArray(fb.remaining()); fb.get(pred)
        result.close(); tensor.close(); scaled.recycle()

        return dbPostprocess(pred, rw, rh, bmp.width, bmp.height, th, minScore)
    }

    private fun dbPostprocess(pred: FloatArray, w: Int, h: Int, origW: Int, origH: Int, th: Float, minScore: Float): List<Box> {
        val visited = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val boxes = ArrayList<Box>()
        val sx = origW.toFloat() / w
        val sy = origH.toFloat() / h
        for (start in 0 until w * h) {
            if (visited[start] || pred[start] <= th) continue
            var sp = 0
            stack[sp++] = start; visited[start] = true
            var minx = w; var maxx = 0; var miny = h; var maxy = 0
            var cnt = 0; var sum = 0f
            while (sp > 0) {
                val p = stack[--sp]
                val x = p % w; val y = p / w
                cnt++; sum += pred[p]
                if (x < minx) minx = x; if (x > maxx) maxx = x
                if (y < miny) miny = y; if (y > maxy) maxy = y
                if (x > 0) { val q = p - 1; if (!visited[q] && pred[q] > th) { visited[q] = true; stack[sp++] = q } }
                if (x < w - 1) { val q = p + 1; if (!visited[q] && pred[q] > th) { visited[q] = true; stack[sp++] = q } }
                if (y > 0) { val q = p - w; if (!visited[q] && pred[q] > th) { visited[q] = true; stack[sp++] = q } }
                if (y < h - 1) { val q = p + w; if (!visited[q] && pred[q] > th) { visited[q] = true; stack[sp++] = q } }
            }
            val bw = maxx - minx + 1
            val bh = maxy - miny + 1
            if (bw < 8 || bh < 8 || cnt < 8) continue
            val score = sum / cnt
            if (score < minScore) continue
            val ratio = 1.6f
            val peri = 2f * (bw + bh)
            val d = (bw.toFloat() * bh) * ratio / peri
            var x0 = ((minx - d) * sx).toInt()
            var y0 = ((miny - d) * sy).toInt()
            var x1 = ((maxx + 1 + d) * sx).toInt()
            var y1 = ((maxy + 1 + d) * sy).toInt()
            x0 = x0.coerceIn(0, origW - 1); y0 = y0.coerceIn(0, origH - 1)
            x1 = x1.coerceIn(0, origW); y1 = y1.coerceIn(0, origH)
            if (x1 - x0 >= 3 && y1 - y0 >= 3) boxes.add(Box(x0, y0, x1, y1, score))
        }
        // 按阅读顺序（先上后下、先左后右）排序，最多保留 96 个
        boxes.sortWith(compareBy({ it.y0 / 10 }, { it.x0 }))
        return if (boxes.size > 96) boxes.subList(0, 96) else boxes
    }

    private fun crop(src: Bitmap, b: Box): Bitmap? {
        val x0 = b.x0.coerceIn(0, src.width - 1)
        val y0 = b.y0.coerceIn(0, src.height - 1)
        val x1 = b.x1.coerceIn(x0 + 1, src.width)
        val y1 = b.y1.coerceIn(y0 + 1, src.height)
        val w = x1 - x0; val h = y1 - y0
        if (w < 2 || h < 2) return null
        return Bitmap.createBitmap(src, x0, y0, w, h)
    }

    // ---------------- 2/3) 裁剪预处理 + CTC 识别 ----------------
    private fun recognizeBox(crop: Bitmap): Pair<String, Float> {
        // 宽度按原比例动态取值（模型输入宽度是动态维度）。
        // 以前固定 320，长行配料会被压扁成乱码；最小 320 与 Paddle 训练设置一致，上限防止极端长框占内存。
        val imgH = 48
        val w = crop.width; val h = crop.height
        val rw = (imgH * w.toFloat() / h).roundToInt().coerceIn(1, MAX_REC_WIDTH)
        val imgW = maxOf(320, (rw + 7) / 8 * 8)
        val resized = Bitmap.createScaledBitmap(crop, rw, imgH, true)
        val px = IntArray(rw * imgH)
        resized.getPixels(px, 0, rw, 0, 0, rw, imgH)

        val plane = imgH * imgW
        val chw = FloatArray(3 * plane) // 0 填充（归一化后对应灰底 127），与 Paddle 一致
        for (y in 0 until imgH) {
            val row = y * imgW
            val srcRow = y * rw
            for (x in 0 until rw) {
                val c = px[srcRow + x]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                chw[row + x] = (r - 0.5f) / 0.5f
                chw[plane + row + x] = (g - 0.5f) / 0.5f
                chw[2 * plane + row + x] = (b - 0.5f) / 0.5f
            }
        }
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(chw), longArrayOf(1, 3, imgH.toLong(), imgW.toLong()))
        val session = rec!!
        val result = session.run(mapOf(session.inputNames.first() to tensor))
        val out = result.get(0) as OnnxTensor
        val dims = out.info.shape
        val fb = out.floatBuffer; fb.rewind()
        val arr = FloatArray(fb.remaining()); fb.get(arr)
        result.close(); tensor.close(); resized.recycle()

        if (dims.size != 3) return Pair("", 0f)
        val T = dims[1].toInt(); val C = dims[2].toInt()
        val sb = StringBuilder()
        var prev = -1
        var sum = 0f; var cnt = 0
        for (t in 0 until T) {
            val base = t * C
            var best = 0; var bestV = arr[base]
            for (k in 1 until C) { val v = arr[base + k]; if (v > bestV) { bestV = v; best = k } }
            if (best != 0 && best != prev) {
                val di = best - 1
                if (di in dict.indices) { sb.append(dict[di]); sum += bestV; cnt++ }
            }
            prev = best
        }
        return Pair(sb.toString(), if (cnt > 0) sum / cnt else 0f)
    }

    override fun close() {
        runCatching { det?.close() }
        runCatching { rec?.close() }
        det = null; rec = null
    }
}
