project: NutriLens Web - 移动优先纯静态 PWA（A 方案：无后端，AI Key 只存本机）
level: L1
parent: ../CLAUDE.md
stack: TypeScript 7 + React 19 + Vite 8 + vite-plugin-pwa + Vitest 5 + idb
directory:
  public/icons/: PWA 图标（192/512，由 Android 启动图标生成）
  public/splash/: iOS 主屏启动图（12 种 iPhone 尺寸 × 浅/深，由 scripts/gen-splash.mjs 生成）
  src/core/engine/: Android engine 模块的 TypeScript 对照移植，纯函数（L2：src/core/engine/CLAUDE.md）
  src/core/ai/: AI 协议、模型与提示词的 TypeScript 对照移植（L2：src/core/ai/CLAUDE.md）
  src/core/data/: 设置、实体、存储与备份的 TypeScript 移植（L2：src/core/data/CLAUDE.md）
  src/core/logic/: 应用层纯逻辑辅助函数（L2：src/core/logic/CLAUDE.md）
  src/core/app/: 导航与 AppModel 应用状态层（AppStore 实现：状态/动作/备份/记忆/AI 会话；L2：src/core/app/CLAUDE.md）
  src/ui/: 应用界面层（2 个子目录：app/、components/；页面在 src/features/）
  src/features/: 按页面分组的界面模块
  src/styles/: 设计令牌与基础样式（暖色期刊风）
  src/: 应用入口与五 tab 外壳
  scripts/: 本地浏览器冒烟、模拟 AI 与自用 HTTPS 预览脚本（L2：scripts/CLAUDE.md）
config:
  package.json: 依赖与 dev/build/test/typecheck 脚本
  vite.config.ts: Vite + PWA manifest 与 Service Worker 配置
  vitest.config.ts: Vitest 单测配置（node 环境）
  tsconfig.json: TypeScript 严格模式配置
  PORTING.md: Kotlin → TypeScript 移植约定
  wrangler.jsonc: Cloudflare Workers 纯静态资源部署配置（dist、单页回退、meal.sdx88.com 自定义域，已关闭 workers_dev）；public/_headers 提供缓存头
  index.html: 入口 HTML：PWA 元信息、iOS 主屏启动图链接（标记区间由 gen-splash 维护）、首帧主题内联脚本与启动画面（由 App 挂载替换）
build:
  install: cd web && pnpm install
  test: cd web && pnpm test
  typecheck: cd web && pnpm typecheck
  build: cd web && pnpm build
  serve_https: cd web && pnpm build && pnpm serve:https
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
