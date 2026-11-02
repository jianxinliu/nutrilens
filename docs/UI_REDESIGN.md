# NutriLens UI 设计系统与页面改造约定

> 本文件是 UI 重构（ui-redesign 分支）的唯一规范来源。所有页面改造都必须遵守，避免风格分裂。
> 目标：对标成熟 App 的视觉与交互——健康、科学、克制、信息有主次；浅色/深色双主题自适应。

## 1. 设计基调
- 品牌主色：深青绿（健康、科学）。主色 `colorScheme.primary`，辅助 `secondary`。
- 中性冷灰文字/背景；数据与结论用语义色（成功/警示/危险）。
- 大圆角、留白充足、克制的描边；不做重阴影。
- 字体统一走 `MaterialTheme.typography`（自定义字阶），不要写死 `sp`（除非极小徽标 ≤11sp 的辅助标记，尽量也用 typography.labelSmall）。
- **绝不使用旧色常量**（`Teal700/Teal500/Muted/BgColor/Surf/CardBorder/OnSurf/Good/Warn/Bad`）。它们只有浅色值，深色模式下会刺眼、错色。改用 `MaterialTheme.colorScheme.*` 与 `MaterialTheme.extraColors.*`。

## 2. 令牌（ui/theme/Dimens.kt）
- `Spacing`：xxs=2 xs=4 sm=8 md=12 lg=16 xl=20 xxl=24 xxxl=32 screenH=20 screenV=16 cardGap=12 rowGap=10
- `Radius`：sm=10 md=12 lg=16 xl=20 xxl=28 pill=100；`Radius.smShape/mdShape/lgShape/xlShape/xxlShape/pillShape`
- `Sizes`：tabBar=64 touch=44 rowMin=56 button=52 iconTile=38
- 页面横向统一 `Spacing.screenH`，底部滚动留白 `Spacing.xxxl`。

## 3. 语义色
- `MaterialTheme.extraColors`：success/onSuccess/successContainer/onSuccessContainer、warning/…、danger/…、info/…、brandSoft。
- `severityTone(level)`（good/warn/bad→SUCCESS/WARNING/DANGER）配合 `StatusBadge` 使用。

## 4. 通用组件（ui/components/Components.kt，package com.nutrilens.app.ui.components）
```kotlin
AppCard(modifier=Modifier, onClick:(()->Unit)?=null, contentPadding:Dp=Spacing.lg,
        containerColor:Color=colorScheme.surface, border:Boolean=true, content: @Composable ColumnScope.()->Unit)
SectionHeader(title:String, modifier=Modifier, subtitle:String?=null, trailing:(@Composable ()->Unit)?=null)
IconTile(icon:ImageVector, modifier=Modifier, tint=primary, container=primaryContainer, size=Dp=Sizes.iconTile)
SettingRow(title, modifier=Modifier, subtitle:String?=null, icon:ImageVector?=null,
           iconTint=primary, iconContainer=primaryContainer, onClick:(()->Unit)?=null,
           showChevron:Boolean=onClick!=null, trailing:(@Composable ()->Unit)?=null)
SegmentedControl(options:List<String>, selectedIndex:Int, onSelect:(Int)->Unit, modifier=Modifier)
PrimaryButton(text, onClick, modifier=Modifier, enabled=true, icon:ImageVector?=null)
SecondaryButton(text, onClick, modifier=Modifier, enabled=true, icon:ImageVector?=null)
enum class StatusTone { SUCCESS, WARNING, DANGER, INFO, NEUTRAL }
fun severityTone(level:String):StatusTone
StatusBadge(text:String, tone:StatusTone, modifier=Modifier)
AppTopBar(title, modifier=Modifier, subtitle:String?=null, onBack:(()->Unit)?=null, actions:(@Composable RowScope.()->Unit)?=null)
EmptyState(icon:ImageVector, title:String, modifier=Modifier, subtitle:String?=null, action:(@Composable ()->Unit)?=null)
AppDivider(modifier=Modifier)
```
页面骨架统一：
```kotlin
Column(Modifier.fillMaxSize()) {
    AppTopBar(title = "…", subtitle = "…", onBack = onBack,
        actions = { /* 可选：清空/操作 IconButton */ })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = Spacing.screenH).padding(bottom = Spacing.xxxl)) { … }
}
```
带列表的页面用 `LazyColumn(Modifier.fillMaxSize().padding(horizontal = Spacing.screenH), contentPadding = PaddingValues(bottom = Spacing.xxxl))`，区块之间 `Spacer(Modifier.height(Spacing.md))`。

## 5. 文案规范（用户明确要求）
- 一句话能说清就不要两句；标题有主次（eyebrow 小标签 + 主标题 + 一句副文案）。
- 说明类文字精简到一行以内、口语化、不用感叹号堆叠。免责/隐私保留必要信息但压缩冗余。
- 字段标签简短（如「模型」「密钥」而非「请输入模型名称」）。

## 6. 交互规范
- 可点区域：卡片整块可点（AppCard onClick），行点击有 ripple。
- 返回：统一 `AppTopBar(onBack=…)` 或系统返回（MainViewModel.back() 已处理）。
- 空态：用 `EmptyState`，给一句可操作提示。
- 危险操作（清空/删除）用文字按钮或图标，配确认对话框，文字用 danger 色。
- 不要新增底部导航；导航只有 4 tab：首页 / 记录 / 咨询 / 我的。

## 7. 信息架构（已定）
- 底部 4 tab：首页(HOME) / 记录(HISTORY) / 咨询(CONSULT) / 我的(SETTINGS)。
- 首页：拍照识别大按钮 + 快捷入口(健康咨询/添加剂百科) + 最近记录。
- 我的：我的记忆、AI 设置、费用与用量、外观、关于。
- 添加剂百科从首页工具和配料结果页进入（不在 tab 里）。
- 扫描：从首页进入，全屏相机，左上角「返回」。

## 8. 页面改造要求
- 全部改用 `AppTopBar` + `AppCard` + `SectionHeader` + 语义色 + typography + Spacing/Radius。
- 保留原有业务行为与参数签名；如需给页面加 `onBack` 参数，需同步 AppRoot.kt 调用（Lead 负责 AppRoot，如改了签名请告知 Lead）。
- 深色模式必须正常：只用主题色，不自造颜色。
- 编译由 Lead 统一负责；改造时不要运行 `./gradlew`（会与 Lead 的构建抢锁）。改完报告改了哪些文件、做了什么、有无签名变化。
