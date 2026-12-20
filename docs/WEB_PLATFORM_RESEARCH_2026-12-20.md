# 移动端 Web 承接 Android 功能可行性调研（2026-12-20）

## 结论

移动端 Web（PWA）可以承接 NutriLens Android v1.3.42 的全部核心业务功能，无必须保留原生 Android 才能实现的核心能力。差异集中在三处：相机交互形态降级、本地存储需改用 IndexedDB 并依赖备份兜底、AI Key 只能放在设备端或需要一个轻代理。桌面图标切换属于 Android 专属外观能力，Web 不承接。

前提条件：站点走 HTTPS（实时相机、Service Worker、PWA 安装都要求安全上下文）；用户使用手机浏览器或「添加到主屏幕」的 PWA。

## 功能承接矩阵

| 功能域 | 移动端 Web | 说明 |
|---|---|---|
| 标签/配料/商品 AI 看图识别（多图） | 可承接 | `<input accept="image/*" multiple>` 多选相册，或 `capture="environment"` 调系统相机逐张拍；前端 canvas 压缩后直连 AI |
| 营养成分/配料/商品结果页与建议 | 可承接 | 纯前端规则引擎移植为 TS |
| 条码查询 | 可承接（降级） | Safari 的 BarcodeDetector 仍只在 flag 后（Safari 17 起），改用 WASM 解码库实时扫或拍照后本地解码；OpenFoodFacts 允许 CORS |
| 餐食拍照/文字识别、确认页、四层估算、点评、周报 | 可承接 | AI 识别 + 本地规则；数据表原样移植 |
| 饮水、身体指标、记忆、GI、食品标准、添加剂、用量 | 可承接 | 纯浏览器本地数据 |
| AI 咨询（流式、工具循环、提问卡片、历史、标题、开场） | 可承接 | fetch SSE + 客户端工具循环；文本、图片上传均可 |
| 备份/恢复（完整、增量、去重） | 可承接 | 浏览器生成/解析 zip + 下载与文件选择；iOS Safari 下载进「文件」 |
| 离线使用 | 可承接 | Service Worker 缓存应用壳；数据落 IndexedDB；AI 需联网 |
| 首页/记录/我的/外观 | 可承接 | 响应式布局 + 底部导航 + 安全区 |
| 首页/桌面图标样式切换 | 不承接 | Android 专属；PWA 图标固定 |
| 实时相机变焦/补光/点按对焦/自定义取景框 | 降级 | 系统相机 UI 或有限 getUserMedia 能力；不影响识别流程 |
| 主动通知 | 当前无 | 当前产品无主动通知；如需推送，iOS 16.4+ 仅「主屏幕 Web App」支持 |

## 关键约束与依据

1. **相机**：`getUserMedia` 需要 HTTPS 或 localhost。iOS Safari 的 `<input capture>` 一次只能拍一张，多图需要多次拍或相册多选；实时条码用 WASM 解码。依据：MDN BCD `BarcodeDetector`（Safari 17 起需 flag，Safari iOS 沿用同一版本）。
2. **本地存储**：Room → IndexedDB + Blob（照片）。Safari 17+ 完整支持 Storage API（estimate 与持久化请求），主屏幕 Web App 与浏览器同配额；WebKit 明确说明默认是 best-effort，存储压力或长期未交互时可能回收。必须提供导出备份并定期提醒。依据：[WebKit Updates to Storage Policy](https://webkit.org/blog/14403/updates-to-storage-policy/)。
3. **AI 接口**：2026-12-20 实测 `api.deepseek.com` 的 OPTIONS 预检返回 `access-control-allow-origin: <请求 Origin>`、允许 `authorization,content-type` 与 POST；OpenFoodFacts 返回 `access-control-allow-origin: *`。浏览器可直连 OpenAI 兼容接口，SSE 流式在 iOS Safari 可用。API Key 存设备端（IndexedDB/localStorage）只适合自用；多设备或更强保护需要轻代理。
4. **PWA**：iOS 通过 Safari 分享→「添加到主屏幕」安装；没有安装横幅。Web Push 在 iOS 16.4+ 仅主屏幕 Web App 支持，当前功能不需要。依据：[Apple 发送 Web Push 通知](https://developer.apple.com/cn/documentation/UserNotifications/sending-web-push-notifications-in-web-apps-and-browsers)、MDN BCD `PushManager`。
5. **生命周期**：Android 的「回到前台整理记忆/提示备份/刷新周报」在 Web 用 `visibilitychange` 等价实现；没有后台常驻任务，与当前 Android 行为一致。

## 架构建议

- 推荐 TypeScript + React + Vite 的 PWA，移动优先、桌面可用；`vite-plugin-pwa` 生成 manifest 与 Service Worker。
- 引擎与 AppModel 以 Android 的 27 个测试文件为可执行规格，移植为 TS 并用 Vitest 覆盖；IndexedDB（如 idb 或 Dexie）存实体与照片。
- 页面沿用 Android 的 24 个 Screen 与信息层级，用 Web 语义化组件重写；设计令牌转 CSS 变量。
- 兼容 Android 备份 zip 导入，作为从安卓迁移历史数据的路径。

## 待拍板

- **A. 纯静态 PWA（推荐起步）**：无后端；API Key 只存当前设备；部署到任意 HTTPS 静态托管（Cloudflare Pages/Vercel）或家里的 Mac/NAS + Tailscale Serve。
- **B. 静态 PWA + 轻量代理**：代理放服务端环境变量里的 Key（可选访问口令）；多设备共用、Key 不暴露给浏览器；多一个部署与运维单元。
