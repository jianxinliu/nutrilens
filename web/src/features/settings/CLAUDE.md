module: src/features/settings/
level: L2
parent: ../../../CLAUDE.md
members:
  ProfileScreenView.tsx: 「我的」根页，聚合记忆入口、身体指标、AI 设置、用量、备份导出/导入（iOS 与主屏应用先弹「备份已生成」再选分享或下载）、外观与关于
  AppearanceScreenView.tsx: 外观页，切换主题模式、视觉风格、字号并保留桌面图标偏好，附实时预览
  AiSettingsScreenView.tsx: AI 设置页，编辑服务商、Base URL、API Key、模型列表与回答偏好并保存/测试连接
  MemoryScreenView.tsx: 我的记忆页，分类列表、编辑/删除/清空、版本冲突取舍、立即整理与记忆开关
  UsageScreenView.tsx: AI 费用与用量页，周期筛选、汇总、按用途/按天明细、近 14 天柱状图与清空确认
  AboutScreenView.tsx: 关于食鉴页，版本、简介、主屏安装引导、隐私说明与免责声明
  InstallGuideCard.tsx: 主屏安装引导卡片（iOS Safari 分享步骤 / 微信等第三方浏览器提示 / Android Chrome 安装弹窗按钮），依赖 core/logic/InstallGuidance
  SettingsSupport.tsx: 本分组共用的二级页骨架、返回、开关、焦点收口弹窗与记忆开启确认框
  backupDelivery.ts: 备份 zip 交付出口：prefersShare 判定、backupDeliveryEnvironment 读取浏览器的 share/canShare、deliverBackupFile 分享或退回下载、downloadBackupFile
  backupDelivery.test.ts: 分享优先/取消/失败回落与平台判定 8 个用例
  settingsLogic.ts: 备份/版本/外观/用量/AI 设置表单的纯函数与常量，对齐 Android 文案与计算口径
  settingsLogic.test.ts: 上述纯函数的 Vitest 用例（node 环境，不依赖 DOM）
  app-types.ts: 本分组依赖的 AppModel 局部视图接口（状态与动作），不导入 AppModel 实现
  settings.css: 本分组 6 个页面、弹窗、表单、记忆、用量与外观的移动优先样式，仅引用 theme.css 令牌
protocol: 变更时更新此头部，然后检查 ../../../CLAUDE.md
