package com.nutrilens.app.ui.theme

import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
// 设计语言：温暖食物杂志风（Warm Food Editorial）
// 底色取暖纸米白，主色取温润鼠尾草绿，点缀陶土橘与燕麦暖灰，
// 降低工具感与压迫感，让食物照片和核心结论成为视觉主角。
// ─────────────────────────────────────────────────────────────

// 品牌鼠尾草绿（主色）。浅色模式用更亮的绿，避免按钮和强调色发闷。
val BrandGreen900 = Color(0xFF163626)
val BrandGreen700 = Color(0xFF3A8A64) // 主色：按钮、强调、选中
val BrandGreen600 = Color(0xFF46A074)
val BrandGreen500 = Color(0xFF5BB488)
val BrandGreen300 = Color(0xFF9AD4B6)
val BrandGreen100 = Color(0xFFE6F6ED)
val BrandGreen50  = Color(0xFFF4FBF7)

// 陶土暖橘（餐食 / 温暖点缀）
val Terracotta900 = Color(0xFF5B230E)
val Terracotta700 = Color(0xFFE06A38)
val Terracotta500 = Color(0xFFF08458)
val Terracotta300 = Color(0xFFF7B392)
val Terracotta100 = Color(0xFFFFF1EA)
val Terracotta50  = Color(0xFFFFF8F4)

// 柔和青蓝（信息与饮水辅助）
val SciBlue700 = Color(0xFF2F6D7A)
val SciBlue500 = Color(0xFF478996)
val SciBlue100 = Color(0xFFE1EFF2)

// 语义色（暖调调和，避免刺眼）
val Success600 = Color(0xFF2E7D4F)
val Success100 = Color(0xFFE1F2E7)
val Warning600 = Color(0xFFB86A12)
val Warning100 = Color(0xFFFFF6E8)
val Danger600  = Color(0xFFC94A38)
val Danger100  = Color(0xFFFCE6E2)

// 暖纸与炭褐中性色。正文比旧炭灰更深，次级字不再发灰。
val Ink900  = Color(0xFF1A1613)
val Ink700  = Color(0xFF3A332C)
val Ink500  = Color(0xFF5E554C)
val Ink400  = Color(0xFF8C8176)
val Line200 = Color(0xFFE6E0D8)
val Line100 = Color(0xFFF7F4F0)
val Paper   = Color(0xFFFFFFFF) // 卡片面：纯白，和暖底拉开
val Canvas  = Color(0xFFFBF9F6) // 页面底：暖纸白，不走奶油黄
val CameraScrim = Color(0xFF141210) // 相机未开启时的暖炭底，对齐深色画布
val OnCamera = Color(0xFFF6F1EA) // 相机控件上的暖白字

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
