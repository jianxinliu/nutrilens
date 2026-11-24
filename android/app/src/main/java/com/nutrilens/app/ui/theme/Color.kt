package com.nutrilens.app.ui.theme

import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
// 设计语言：温暖食物杂志风（Warm Food Editorial）
// 底色取暖纸米白，主色取温润鼠尾草绿，点缀陶土橘与燕麦暖灰，
// 降低工具感与压迫感，让食物照片和核心结论成为视觉主角。
// ─────────────────────────────────────────────────────────────

// 品牌鼠尾草绿（主色）
val BrandGreen900 = Color(0xFF163626)
val BrandGreen700 = Color(0xFF2F6B4F) // 主色：按钮、强调、选中
val BrandGreen600 = Color(0xFF3A7D5D)
val BrandGreen500 = Color(0xFF4C9572)
val BrandGreen300 = Color(0xFF8BC7A6)
val BrandGreen100 = Color(0xFFE0EFE6)
val BrandGreen50  = Color(0xFFF1F7F3)

// 陶土暖橘（餐食 / 温暖点缀）
val Terracotta900 = Color(0xFF5B230E)
val Terracotta700 = Color(0xFFC85D32)
val Terracotta500 = Color(0xFFDF7549)
val Terracotta300 = Color(0xFFF2A482)
val Terracotta100 = Color(0xFFFBEDE5)
val Terracotta50  = Color(0xFFFDF6F1)

// 柔和青蓝（信息与饮水辅助）
val SciBlue700 = Color(0xFF2F6D7A)
val SciBlue500 = Color(0xFF478996)
val SciBlue100 = Color(0xFFE1EFF2)

// 语义色（暖调调和，避免刺眼）
val Success600 = Color(0xFF2E7D4F)
val Success100 = Color(0xFFE1F2E7)
val Warning600 = Color(0xFFC87A19)
val Warning100 = Color(0xFFFEF1DC)
val Danger600  = Color(0xFFC94A38)
val Danger100  = Color(0xFFFCE6E2)

// 暖纸与炭褐中性色
val Ink900  = Color(0xFF231F1C)
val Ink700  = Color(0xFF463F39)
val Ink500  = Color(0xFF766C63)
val Ink400  = Color(0xFFA59A8F)
val Line200 = Color(0xFFEAE2D7)
val Line100 = Color(0xFFF3EDE4)
val Paper   = Color(0xFFFFFDF9) // 卡片面：微暖象牙白
val Canvas  = Color(0xFFFAF7F2) // 页面底：暖亚麻纸白

// 深色模式暖炭黑中性
val DarkCanvas   = Color(0xFF141210)
val DarkSurface  = Color(0xFF1D1A17)
val DarkSurface2 = Color(0xFF26221E)
val DarkLine     = Color(0xFF36302A)
val DarkInk900   = Color(0xFFF3EDE5)
val DarkInk500   = Color(0xFFABA196)

// ── 兼容旧引用（迁移期保留，新代码统一走 MaterialTheme / AppExtraColors）─
val Teal700 = BrandGreen700
val Teal500 = BrandGreen500
val Teal100 = BrandGreen100
val Good = Success600
val Warn = Warning600
val Bad = Danger600
val Surf = Paper
val BgColor = Canvas
val OnSurf = Ink900
val Muted = Ink500
val CardBorder = Line200
