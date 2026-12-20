# Android → Web 移植约定

## 范围

- 以 `android/engine/src/main/kotlin/com/nutrilens/engine/` 为规格，逐文件移植到 `web/src/core/engine/`。
- 以 `android/engine/src/test/kotlin/com/nutrilens/engine/` 的每个 `@Test` 为一条 Vitest `test`，断言与输入保持一致。
- 中文提示、阈值、标准号、枚举字符串一律逐字保留。

## 命名

- 类型/接口/对象用 PascalCase，函数与属性用 camelCase，顶层常量用 SCREAMING_SNAKE_CASE。
- Kotlin `object Foo` → `export const Foo = { ... }`（无状态时）或 `export class Foo`（有状态时）。
- Kotlin `data class` → `export interface`；可空字段写 `| null`；默认参数 → TS 参数默认值。
- Kotlin `enum class` → `export enum`，成员名为 Kotlin 原名，字符串值沿用 Kotlin 的序列化键。
- Kotlin `Map<String, T>` → `Record<string, T>`（字符串键）；需要保持顺序时用对象字面量或 `Map`。
- Kotlin 扩展函数/成员 getter → 导出函数（如 `hasSevereIssue(result)`）。

## 行为

- 数值相等按 Kotlin 语义：`toFixed(n)` 对齐 `"%.nf".format`；`Math.round` 对齐 `roundToInt`（正数）。
- 正则使用同一模式的 JS 字面量；注意 JS `\b`、`.trim()` 与 Java 的差异（两者都是 Unicode 空白外的常见空白）。
- 日期用本地时区 `new Date(ms)`，对齐 `Calendar.getInstance()`；不用 UTC。
- 列表排序保持稳定；需要 `LinkedHashMap` 语义时用普通对象/Map 的插入顺序。
- 不要引入新的第三方依赖；只允许 TS 标准库与 `web/package.json` 中已有依赖。
- `web/src/core/**` 禁止依赖 React/DOM（数据层 IndexedDB 除外）。

## 分层对照

- `android/engine` → `web/src/core/engine/`（纯函数，Vitest 覆盖）
- `android/app/data` → `web/src/core/data/`（内存同步 DAO + IndexedDB 持久化）
- `android/app/ai` → `web/src/core/ai/`
- `android/app/vm` 的纯逻辑 → `web/src/core/logic/`；`MainViewModel.kt` → `web/src/core/app/AppModel.ts`
- `android/app/ui/theme` → `web/src/styles/`；`ui/components` 与共享卡片 → `web/src/ui/components/`；`ui/screens` → `web/src/features/<模块>/`
- Android `Screen` 枚举与返回栈在 Web 端由路由状态 + 浏览器返回配合实现；数据表、备份格式与文案保持一致。

## UI 目标

- 功能对齐 Android 1.3.42 全部页面与动作；视觉沿用暖色期刊风与三套视觉风格，但按移动端 Web 习惯重排交互，不做逐像素搬运。
- 页面主流程用 `useApp()` 读取同一份 `AppModel` 状态；参考 Android 页面源码取文案、信息层级与交互分支，布局用现有 CSS 令牌和 `web/src/ui/components/` 组件重建。
- 移动端优先：底部 5 tab（首页/记录/饮食/咨询/我的）、安全区、大触控目标、`active:` 点按反馈；桌面宽度居中限宽。

## AppModel 契约

- `web/src/core/app/AppModel.ts` 导出 `AppModel`，字段名与 `MainViewModel` 的 StateFlow 状态一致（如 `ui`、`history`、`meals`、`waters`、`ai`、`aiSettings` 等），方法名沿用 Kotlin 的驼峰命名。
- 状态用普通字段持有；每次变更后调用内部 `notify()`。`AppModel` 提供 `subscribe(listener)` 与 `getSnapshot()`，React 侧用 `useSyncExternalStore` 驱动重渲染（`web/src/app/AppContext.tsx` 的 `useApp()`）。
- UI 只通过 `app` 字段/方法读写状态，stub 与 mock 不进入 `src/features/`。
- 各 UI 模块可以声明自己需要的局部 `App` 接口（只含本模块用到的字段与方法，名称与 `MainViewModel` 一致），最终由 `useApp()` 提供的 `AppModel` 结构性满足；不得在页面内直接读写浏览器存储或调用 `AiClient`。
- AppModel 的方法保持 Kotlin 的同步语义（内部自行触发异步任务）；只有需要把结果交回 UI 的操作（备份文件、模型列表等）可以返回 Promise。


## 测试与交付

- 测试文件与源文件同目录，命名 `*.test.ts`；使用 `describe/test/expect`。
- 完成后在 `web/` 下运行 `pnpm test` 与 `pnpm typecheck`，全部通过再提交。
- 不修改 `package.json`、`vite.config.ts`、`tsconfig.json`；需要新增文件只在分配目录内。
