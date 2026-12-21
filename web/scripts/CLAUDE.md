module: web/scripts/
level: L2
parent: ../CLAUDE.md
members:
  smoke.mjs: 390×844 移动视口 headless Chrome CDP 逐页冒烟，默认 28 步覆盖全部 24 个页面（刷新会恢复到上次停留的 tab 根页，需要首页的步骤先点回首页）：记录页真实触摸左滑「记一餐 / 删除」与取消删除确认、长按菜单抬手不误关、五 tab 与参考页/结果页、示例配料本地解析、注入 product 历史后的记餐确认/保存、拍餐页真实 file input 选图后缩略图与「完成识别」可用、文字记餐未配置提示、外观切换与刷新保持、占位 AI 配置下拦截请求验证 AI 解读页、备份 zip 导出与选回导入、Service Worker 离线刷新、关于页主屏安装引导步骤（≥2 条）；设置 NL_MOCK_AI_URL 时追加第 29 步经真实 fetch + SSE 验证咨询流式回答与追问卡片；自动选空闲端口、全新 profile、失败时清理 Chrome 并非零退出
  mock-ai-server.mjs: 仅监听 127.0.0.1 的 OpenAI 兼容模拟服务（默认 4599）：/v1/chat/completions 流式与非流式、/v1/models、/health、CORS；系统提示含「开场问题按钮文案」时返回开场问题 JSON，其余回复以 LOCAL_MOCK_REPLY_OK 开头并带 <cards> 追问卡片，仅用于 smoke 的 NL_MOCK_AI_URL 模式
  gen-splash.mjs: 用本机 headless Chrome 按 iPhone 尺寸×浅/深渲染启动画面到 public/splash/，并把 apple-touch-startup-image 链接写回 index.html 标记区间（尺寸列表在 DEVICES）
  serve-https.mjs: 本地 HTTPS 预览（自用）：用 openssl 生成根 CA 与含当前局域网 IP SAN 的服务器证书，HTTPS 托管 dist 并在并行 HTTP 端口提供 CA 下载与 iPhone 安装说明；仅取 en0 等真实局域网网卡、跳过回环/虚拟网桥/VPN 与代理网段
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
