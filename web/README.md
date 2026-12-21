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
pnpm serve:https    # 自用本地 HTTPS + 证书下载页（先 pnpm build；默认 4443 / 4080）
pnpm smoke          # 另开终端运行：390×844 移动视口逐页冒烟（需本机 Chrome 与已启动的站点）
pnpm mock:ai        # 可选：本地 OpenAI 兼容模拟服务（127.0.0.1:4599），用于验证浏览器端真实 fetch + SSE
```

浏览器冒烟脚本默认访问 `http://127.0.0.1:4180/`，可先用 `pnpm build && pnpm preview --port 4180` 启动；用环境变量 `NL_BASE_URL`、`NL_CHROME`、`NL_CDP_PORT`、`NL_CHROME_FLAGS` 覆盖默认值。

设置 `NL_MOCK_AI_URL=http://127.0.0.1:4599/v1` 再运行 `pnpm smoke` 时，会追加第 29 步「本地模拟 AI 流式咨询」：写入本机占位 AI 配置，从咨询页发送问题，经真实 `fetch` + SSE 收到模拟回答与追问卡片（只访问本机回环模拟服务，不联网，也不需要真实 Key）。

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

- 同一 Wi-Fi 下用局域网地址打开即可浏览（`pnpm dev` 或 `pnpm preview` 会打印地址）；仅浏览不需要 HTTPS。
- 安装到主屏幕（PWA）与离线缓存需要 HTTPS，两种方式任选：
  - **本机自用（无需账号）**：在 Mac 上执行 `cd web && pnpm build && pnpm serve:https`，终端会打印 HTTPS 地址与安装说明页（默认 `http://<局域网IP>:4080/`）。iPhone 用 Safari 打开说明页 → 下载本地根证书 → 设置里安装描述文件 → 设置 → 通用 → 关于本机 → 证书信任设置 → 对「NutriLens Local CA」开启完全信任 → 打开 `https://<局域网IP>:4443/` → 分享 → 添加到主屏幕。证书在 `web/.certs/`，已 gitignore，**`ca.key` 只留本机不要外传**；不用时在 iPhone 上删除该描述文件。Mac 需保持服务运行；IP 变化会自动重签服务器证书，不用重新信任根证书。
  - **Cloudflare Workers（推荐公网使用）**：见下一节，配置已随仓库提供；也可把 `web/dist` 部署到任意 HTTPS 静态托管（GitHub Pages 等），无需服务端。
- 数据只在当前浏览器/设备的 IndexedDB 与 localStorage 中；清除站点数据会丢失，请用应用内「我的 → 备份与恢复」导出 zip 备份。换 HTTPS 域名/端口后数据不互通：先在旧地址导出备份 zip，在新地址导入。

## 部署到 Cloudflare Workers

当前线上地址：<https://meal.sdx88.com>（自定义域名，2026-12-21 部署）；备用地址 <https://nutrilens.jianxin-liu2017.workers.dev>。

纯静态资源，不需要 Worker 代码或后端，`wrangler.jsonc` 已配置好 `dist` 目录、单页回退、`meal.sdx88.com` 自定义域路由与 `workers_dev`：

```bash
cd web
pnpm install
pnpm build
npx wrangler login    # 首次，浏览器里登录 Cloudflare
npx wrangler deploy   # 上传 dist，终端会给出 https://<name>.<subdomain>.workers.dev
```

- 自定义域由 `wrangler.jsonc` 的 `routes`（`custom_domain: true`）声明，部署时 Cloudflare 自动创建 DNS 记录与证书；`sdx88.com` 的 DNS 托管在 Cloudflare。也可把仓库接入 Workers Builds（构建命令 `cd web && pnpm install && pnpm build`，输出目录 `web/dist`）。
- `public/_headers` 会被 Vite 原样复制到 `dist/`，Workers Assets 部署时自动生效：`index.html`、`sw.js`、`manifest.webmanifest` 每次重新校验，`/assets/*` 长缓存。若改用 Pages，可在同文件里使用相同规则。
- 换到新地址后浏览器存储按 origin 隔离：先在旧地址「我的 → 备份与恢复」导出 zip，在新地址导入，再重新填写 AI Key（Key 默认包含在备份里，可在导出对话框取消）。
- 部署后先确认 HTTPS 证书正常、主屏安装可用；Service Worker 首次加载后才会接管离线访问。

## 状态

- 移动端手感（2026-12-21）：五个 tab 各自记住滚动位置，点当前 tab 平滑回顶，切页带 160ms 淡入；去掉整页橡皮筋、点击高亮与控件长按选中；触屏输入控件统一 16px 防 iOS 聚焦放大；适配横向安全区，全局轻提示在 tab 页抬到底栏上方；页面左右留白统一 16px，顶部只叠加一层安全区，底部 tab 栏贴屏幕底边并延伸到安全区。`pnpm typecheck`、971 用例、构建与 26 步冒烟通过。
- Android 1.3.42 的引擎、数据层、AI 协议与提示词、应用逻辑、AppModel 与全部页面已移植为 TypeScript + React；`AppModel` 由 `AppShell` 接入，24 个页面按 `ui.screen` 渲染。
- 自动验证：`pnpm typecheck` 通过、`pnpm test` 971 个用例通过、`pnpm build` 生成含 Service Worker 的 `dist/`。
- 浏览器冒烟（`pnpm smoke`，2026-12-21，headless Chrome 390×844 移动视口，每轮全新 profile，26 步、覆盖全部 24 个页面、控制台与页面异常 0 条）：
  - 首页（记一杯水、速查、记餐菜单）与「我的」各子页：记忆、身体指标、AI 用量、外观、关于、AI 设置；外观切到极光玻璃 + 深色 + 大字号后刷新仍保持。
  - 记录页：示例营养结果与配料结果；注入一条 `kind=product` 记录后的商品结果页（未配置时显示「请先在配置模型」且不发请求）。
  - 识别：识别包装 standby、手动输入页、拍餐页；未配置 AI 时「解析示例配料」走本地解析生成一条配料记录。
  - 饮食：注入商品记录后走通「记录一餐 → 从识别记录加入 → 确认页 → 保存 → 今日饮食页」；近 7 天周报、饮食模式。
  - 咨询：空态 → 去配置 AI → 返回；未配置时文字记餐的错误留在弹窗内且不跳页。
  - AI 解读页：写入临时占位 AI 配置后，从配料记录进入「生成 AI 解读」，CDP 拦截 `api.deepseek.com` 请求，验证页面标题与失败提示（不真实联网）。
  - 拍餐选图：拍餐页真实 `input[type=file]` 选一张示例图（`DOM.setFileInputFiles`），断言出现缩略图且「完成识别（1 张）」按钮可用，覆盖 `FileList` 清空后读不到文件的回归。
  - 备份：「我的」页导出 zip 并用文件选择器选回导入，toast 报出导入条数与跳过去的重复项，设置按备份恢复。
  - Service Worker：接管后断网刷新仍能打开本地数据；manifest 为 `standalone`、192/512 图标齐全。
- HTTPS 冒烟（2026-12-21）：`NL_BASE_URL=https://127.0.0.1:4443/ NL_CHROME_FLAGS=--ignore-certificate-errors NODE_EXTRA_CA_CERTS=$PWD/.certs/ca.pem pnpm smoke` 在本地自签 HTTPS 下同样 28 步全绿（含拍餐页真实 file input 选图），Service Worker 注册与离线刷新为 true（Chrome 用 `--ignore-certificate-errors`；iPhone 上需信任根证书）。
同一命令再加 `NL_MOCK_AI_URL=http://127.0.0.1:4599/v1` 时 29 步全绿，HTTPS 页面下真实 `fetch` + SSE 流式咨询同样通过。
- 自动用例补充：`captureMeal` / `recognizeMealText`（拍照与文字识别入餐）用注入的 AI 依赖覆盖成功入确认页、仅纯水直接记水并回饮食页、未配置提示、解析失败与请求失败复位；图片会真实写入 fake-indexeddb 并断言清理。共新增 7 个用例，当前全量 971 项。
- 模拟 AI 流式冒烟（2026-12-21）：先 `pnpm mock:ai`，再 `NL_MOCK_AI_URL=http://127.0.0.1:4599/v1 pnpm smoke` → 29 步全绿、控制台与页面异常 0 条；验证浏览器端真实 `fetch` + SSE 流式回答（`LOCAL_MOCK_REPLY_OK`）与追问卡片渲染，`AiClient` 的流式解析与咨询页更新链路被浏览器端覆盖。
- 尚待人工验收：真机主屏安装（需按上面步骤信任本地根证书或使用公网 HTTPS）、相机与相册图片识别、真实 AI 联网（咨询、图片识别、点评生成）、跨设备/跨浏览器恢复备份。
- 冒烟脚本会自动选空闲端口、用全新 profile、结束清理 Chrome；首次使用需本机具备 Chrome 与 Node 22+。

## 已知限制

- AI Key 只存当前浏览器 localStorage（无后端）；换设备或清理站点数据后需重新填写/恢复备份。
- 备份为 Android 兼容 zip，经浏览器下载与文件选择导入；iOS 主屏 PWA 的存储可能被系统清理，重要数据请定期导出。
- 相机入口使用系统文件选择器（`capture="environment"`），不调用原生相机取景；桌面体验与手机不同。
