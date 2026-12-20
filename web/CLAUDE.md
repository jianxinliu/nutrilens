project: NutriLens Web - 移动优先纯静态 PWA（A 方案：无后端，AI Key 只存本机）
level: L1
parent: ../CLAUDE.md
stack: TypeScript 7 + React 19 + Vite 8 + vite-plugin-pwa + Vitest 5 + idb
directory:
  public/icons/: PWA 图标（192/512，由 Android 启动图标生成）
  src/core/engine/: Android engine 模块的 TypeScript 对照移植，纯函数（L2：src/core/engine/CLAUDE.md）
  src/core/data/: Android app 数据层（内存 DAO + IndexedDB 快照、图片、备份、设置、会话/记忆仓库）（L2：src/core/data/CLAUDE.md）
  src/styles/: 设计令牌与基础样式（暖色期刊风）
  src/: 应用入口与五 tab 外壳
config:
  package.json: 依赖与 dev/build/test/typecheck 脚本
  vite.config.ts: Vite + PWA manifest 与 Service Worker 配置
  vitest.config.ts: Vitest 单测配置（node 环境）
  tsconfig.json: TypeScript 严格模式配置
  PORTING.md: Kotlin → TypeScript 移植约定
build:
  install: cd web && pnpm install
  test: cd web && pnpm test
  typecheck: cd web && pnpm typecheck
  build: cd web && pnpm build
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
