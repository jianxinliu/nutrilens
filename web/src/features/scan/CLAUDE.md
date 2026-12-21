module: src/features/scan/
level: L2
parent: ../CLAUDE.md
members:
  ScanScreenView.tsx: 识别包装入口页（文件/相机替代拍照与相册多选、示例图、文字入口、AI 未配置提示、识别 loading 与提示）
  MealScanScreenView.tsx: 拍餐页（多图选择/示例、补充说明、文字记餐弹窗走 recognizeMealText）
  ScanComponents.tsx: 本地共享组件 TrustBadge、TrustNote、MemoryAlertCard、ModalDialog、ImageLightbox、ScanImagePreview、ImageDraftGrid
  useImageDraft.ts: 待识别图片草稿管理（读取、去重上限、移除）
  imageUtils.ts: 图片上限常量、data URL 转换、示例图资源地址与错误文案
  imageUtils.test.ts: takeSelectedFiles 先拷贝再清空、同一图片可再次选取 2 个用例
  types.ts: 扫描/拍餐页的局部 AppModel 接口（不导入 AppModel 实现）
  scan.css: 扫描/拍餐样式及 .nl-tone--*、.nl-lightbox 共享类
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
