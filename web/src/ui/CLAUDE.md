module: src/ui/
level: L2
parent: ../../CLAUDE.md
members:
  app/AppContext.tsx: AppStore 契约、AppProvider、useApp 与 useAppState，页面与 AppModel 的唯一连接点
  app/AppShell.tsx: 按 ui.screen 渲染 24 页、五 tab 贴底底栏、主题同步、浏览器返回、全局提示/错误/调试/工具确认/处理中浮层与前台恢复（.app-main 不再加 padding，页面根容器自留安全区）
  app/AppShell.css: 外壳级浮层与启动态样式，消费 theme.css 变量
  app/keyboardViewport.ts: 键盘可视区换算纯函数，把 visualViewport 映射为 --nl-vv-height/--nl-vv-top 与打开标记
  app/keyboardViewport.test.ts: 键盘落差、平移、双指缩放与阈值边界用例
  app/lastTab.ts: 上次停留 tab 的存取：只接受五个 tab 根页，存储异常回落 HOME
  app/lastTab.test.ts: 根页解析、二级页拒绝、存储读写与异常回落用例
  app/lockZoom.ts: 阻止页面缩放：拦截 gesturestart/gesturechange 与多指 touch，入口挂载前启用
  app/lockZoom.test.ts: 事件注册选项、单指不拦截、卸载移除 3 个用例
  app/swUpdate.ts: Service Worker 更新监听：已有 controller 时新 SW 接管（controllerchange）触发一次，回到前台（visibilitychange）主动 update()
  app/swUpdate.test.ts: 更新通知一次、就绪后立即回调、首次访问不通知 3 个用例
  components/: 通用组件（L2：components/CLAUDE.md，由组件移植任务维护）
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
