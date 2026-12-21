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
pnpm smoke          # 另开终端运行：390×844 移动视口逐页冒烟（需本机 Chrome 与已启动的 preview）
```

浏览器冒烟脚本默认访问 `http://127.0.0.1:4180/`，可先用 `pnpm build && pnpm preview --port 4180` 启动；用环境变量 `NL_BASE_URL`、`NL_CHROME`、`NL_CDP_PORT` 覆盖默认值。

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
- 自动验证：`pnpm typecheck` 通过、`pnpm test` 971 个用例通过、`pnpm build` 生成含 Service Worker 的 `dist/`。
- 已做验证（2026-12-21，headless Chrome 390×844 移动视口，每轮全新 profile）：首页 → 记一杯水 → 饮食页 / 近 7 天周报 / 饮食模式 → 记餐菜单 → 咨询配置引导 → 「我的」各子页（记忆、身体指标、AI 用量、外观、关于、AI 设置）→ 记录页示例结果 → 速查与添加剂/食品标准/升糖三个百科页；外观切到极光玻璃 + 深色 + 大字号后刷新仍保持；Service Worker 接管后断网刷新仍能打开本地数据；`manifest` 为 `standalone`、192/512 图标齐全、Service Worker 已注册，控制台与页面异常 0 条。脚本见 `scripts/smoke.mjs`（`pnpm smoke`）。
- 已做验证补充（2026-12-21，同一脚本）：在临时 profile 注入一条 `kind=product` 历史记录后，走通「记录一餐 → 从识别记录加入 → 确认页 → 保存这一餐 → 今日饮食页」，周报入口随记录出现；在「我的」页导出 zip 备份并用文件选择器选回导入，toast 报出导入条数与跳过的重复项，设置按备份恢复。
- 自动用例补充：`captureMeal` / `recognizeMealText`（拍照与文字识别入餐）用注入的 AI 依赖覆盖成功入确认页、仅纯水直接记水并回饮食页、未配置提示、解析失败与请求失败复位；图片会真实写入 fake-indexeddb 并断言清理。
- 文字记餐未配置提示（2026-12-21，同一脚本）：首页「记录一餐 → 文字记录」输入「一碗米饭」点「开始识别」，错误提示留在弹窗内且不进入确认页；该步骤验证了前端 `recognizeMealText` 已接入 AppModel。
- 尚待人工验收：真机主屏安装（需要 HTTPS）、相机与相册图片识别、真实 AI 联网（咨询、图片识别、点评生成）、跨 profile 恢复备份。

## 已知限制

- AI Key 只存当前浏览器 localStorage（无后端）；换设备或清理站点数据后需重新填写/恢复备份。
- 备份为 Android 兼容 zip，经浏览器下载与文件选择导入；iOS 主屏 PWA 的存储可能被系统清理，重要数据请定期导出。
- 相机入口使用系统文件选择器（`capture="environment"`），不调用原生相机取景；桌面体验与手机不同。
