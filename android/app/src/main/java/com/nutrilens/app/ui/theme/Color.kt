package com.nutrilens.app.ui.theme

import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
// 设计语言：健康 · 科学
// 主色取沉稳的深青绿（可信、专业），辅助色取冷调青蓝（数据/信息），
// 中性色用偏冷的 slate 灰，整体干净、克制、数据化。
// ─────────────────────────────────────────────────────────────

// 品牌青绿（主色）
val BrandGreen900 = Color(0xFF043F37)
val BrandGreen700 = Color(0xFF0E7C6B) // 主色：按钮、强调、选中
val BrandGreen600 = Color(0xFF12927E)
val BrandGreen500 = Color(0xFF16AB94)
val BrandGreen300 = Color(0xFF5EEAD4)
val BrandGreen100 = Color(0xFFD2F2EA)
val BrandGreen50  = Color(0xFFEDFBF7)

// 科学青蓝（数据/信息辅助）
val SciBlue700 = Color(0xFF0E7490)
val SciBlue500 = Color(0xFF0891B2)
val SciBlue100 = Color(0xFFD5F0F7)

// 语义色
val Success600 = Color(0xFF16A34A)
val Success100 = Color(0xFFDCFCE7)
val Warning600 = Color(0xFFD97706)
val Warning100 = Color(0xFFFEF3C7)
val Danger600  = Color(0xFFDC2626)
val Danger100  = Color(0xFFFEE2E2)

// 中性冷灰（slate）
val Ink900 = Color(0xFF0F172A)
val Ink700 = Color(0xFF334155)
val Ink500 = Color(0xFF64748B)
val Ink400 = Color(0xFF94A3B8)
val Line200 = Color(0xFFE2E8F0)
val Line100 = Color(0xFFEEF2F6)
val Paper   = Color(0xFFFFFFFF)
val Canvas  = Color(0xFFF4F8F7) // 页面底色：极浅冷灰，略带青

// 深色模式中性
val DarkCanvas   = Color(0xFF0A1513)
val DarkSurface  = Color(0xFF111E1B)
val DarkSurface2 = Color(0xFF182723)
val DarkLine     = Color(0xFF2A3B37)
val DarkInk900   = Color(0xFFE8EFEC)
val DarkInk500   = Color(0xFF9DB0AA)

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
