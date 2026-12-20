# NutriLens Web

移动优先的纯静态 PWA：把 Android 版食鉴的解析、评估、AI 咨询与记录能力搬到浏览器，无后端，AI Key 只存在当前设备。

## 开发

```bash
cd web
pnpm install        # 首次
pnpm typecheck      # tsc --noEmit
pnpm test           # Vitest（node 环境）
pnpm dev            # http://localhost:5173，同时监听局域网地址
pnpm build          # 产出 dist/（含 manifest 与 Service Worker）
pnpm preview        # 预览构建产物
```

## 目录

- `src/core/engine`：Android engine 的逐文件移植，纯函数。
- `src/core/ai`：AI 协议、提示词、工具定义、AiClient 与本地工具（AgentTools）。
- `src/core/data`：IndexedDB 快照、图片 Blob、设置、与 Android 兼容的备份 zip。
- `src/core/logic`：Android `vm/` 里可脱离 Android 的纯逻辑。
- `src/core/app`：导航与 AppModel（对应 Android `MainViewModel`）。
- `src/ui`：主题令牌与通用组件。
- `src/features`：按页面分组的界面。

具体接口与约定见 `PORTING.md` 与 `docs/APP_MODEL_CONTRACT.md`。

## 手机使用

- 同一 Wi-Fi 下用局域网地址打开（`pnpm dev` 会打印）。浏览器直接使用不需要 HTTPS。
- 安装到主屏幕（PWA）与离线缓存需要 HTTPS。把 `web/dist` 部署到任意静态托管即可。
- 数据只在当前浏览器/设备的 IndexedDB 与 localStorage 中；清除站点数据会丢失，请用应用内「我的 → 备份与恢复」导出 zip 备份。

## 状态

- Android 1.3.42 的引擎、数据层、AI 协议与提示词、应用逻辑、AppModel 与全部页面已移植为 TypeScript + React；`AppModel` 由 `AppShell` 接入，24 个页面按 `ui.screen` 渲染。
- 自动验证：`pnpm typecheck` 通过、`pnpm test` 964 个用例通过、`pnpm build` 生成含 Service Worker 的 `dist/`。
- 已做验证：桌面 Chrome 打开首页可见示例记录与速查入口；iPhone 14 视口模拟（390×844）。整站逐页点击巡检、真机主屏安装、离线缓存、图片识别/相机、备份 zip 与真实 AI 联网尚待人工验收。

## 已知限制

- AI Key 只存当前浏览器 localStorage（无后端）；换设备或清理站点数据后需重新填写/恢复备份。
- 备份为 Android 兼容 zip，经浏览器下载与文件选择导入；iOS 主屏 PWA 的存储可能被系统清理，重要数据请定期导出。
- 相机入口使用系统文件选择器（`capture="environment"`），不调用原生相机取景；桌面体验与手机不同。
