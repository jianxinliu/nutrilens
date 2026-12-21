module: web/scripts/
level: L2
parent: ../CLAUDE.md
members:
  smoke.mjs: 390×844 移动视口 headless Chrome CDP 逐页冒烟，26 步覆盖全部 24 个页面：五 tab 与参考页/结果页、示例配料本地解析、注入 product 历史后的记餐确认/保存、文字记餐未配置提示、外观切换与刷新保持、占位 AI 配置下拦截请求验证 AI 解读页、备份 zip 导出与选回导入、Service Worker 离线刷新；自动选空闲端口、全新 profile、失败时清理 Chrome 并非零退出
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
