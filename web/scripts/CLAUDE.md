module: web/scripts/
level: L2
parent: ../CLAUDE.md
members:
  smoke.mjs: 390×844 移动视口 headless Chrome CDP 逐页冒烟，26 步覆盖全部 24 个页面：五 tab 与参考页/结果页、示例配料本地解析、注入 product 历史后的记餐确认/保存、文字记餐未配置提示、外观切换与刷新保持、占位 AI 配置下拦截请求验证 AI 解读页、备份 zip 导出与选回导入、Service Worker 离线刷新；自动选空闲端口、全新 profile、失败时清理 Chrome 并非零退出
  serve-https.mjs: 本地 HTTPS 预览（自用）：用 openssl 生成根 CA 与含当前局域网 IP SAN 的服务器证书，HTTPS 托管 dist 并在并行 HTTP 端口提供 CA 下载与 iPhone 安装说明；仅取 en0 等真实局域网网卡、跳过回环/虚拟网桥/VPN 与代理网段
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
