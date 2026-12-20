/**
 * [INPUT]: 不依赖其他模块
 * [OUTPUT]: 导出 Screen、TAB_ROOTS、ScreenBackStack、ScanMode、AiTopic
 * [POS]: 应用导航状态与返回栈的纯数据模型（对应 Android vm/MainViewModel.kt 的导航类型与 ScreenBackStack）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */

export enum Screen {
  // 底部导航主页面
  HOME = 'HOME',
  HISTORY = 'HISTORY',
  MEAL = 'MEAL',
  CONSULT = 'CONSULT',
  SETTINGS = 'SETTINGS',
  // 二级 / 全屏页面
  SCAN = 'SCAN',
  MEAL_SCAN = 'MEAL_SCAN',
  MEAL_CONFIRM = 'MEAL_CONFIRM',
  RESULT = 'RESULT',
  MANUAL = 'MANUAL',
  ABOUT = 'ABOUT',
  AI = 'AI',
  INGREDIENT_RESULT = 'INGREDIENT_RESULT',
  ADDITIVES = 'ADDITIVES',
  USAGE = 'USAGE',
  MEMORY = 'MEMORY',
  AI_SETTINGS = 'AI_SETTINGS',
  APPEARANCE = 'APPEARANCE',
  PRODUCT_RESULT = 'PRODUCT_RESULT',
  FOOD_STANDARDS = 'FOOD_STANDARDS',
  GLYCEMIC = 'GLYCEMIC',
  MEAL_WEEK = 'MEAL_WEEK',
  DIET_SCHOOL = 'DIET_SCHOOL',
  BODY_METRIC = 'BODY_METRIC'
}

/** 底部导航的根页面。 */
export const TAB_ROOTS: ReadonlySet<Screen> = new Set<Screen>([
  Screen.HOME,
  Screen.HISTORY,
  Screen.MEAL,
  Screen.CONSULT,
  Screen.SETTINGS
])

/**
 * 页面返回栈：只记录「从哪来」，不持有页面状态，方便单独测试。
 * 底部 tab 根页面不进栈；切到根页面时清空，tab 之间不叠加历史。
 */
export class ScreenBackStack {
  private readonly entries: Screen[] = []
  private readonly roots: ReadonlySet<Screen>

  constructor(roots: ReadonlySet<Screen> = TAB_ROOTS) {
    this.roots = roots
  }

  /** 记录一次 from→target 切换；replace 表示替换当前页，不留返回记录。 */
  record(from: Screen, target: Screen, replace = false): void {
    if (from === target) return
    if (replace || this.roots.has(target)) {
      this.entries.length = 0
      return
    }
    // 目标页正是栈顶页（A→B→A 的一步回退）：弹栈即可，不必再压一条重复项
    if (this.entries.length > 0 && this.entries[this.entries.length - 1] === target) {
      this.entries.pop()
      return
    }
    this.entries.push(from)
  }

  pop(): Screen | null {
    return this.entries.pop() ?? null
  }

  get size(): number {
    return this.entries.length
  }
}

export enum ScanMode {
  NUTRITION = 'NUTRITION',
  INGREDIENTS = 'INGREDIENTS',
  BARCODE = 'BARCODE'
}

export enum AiTopic {
  NUTRITION = 'NUTRITION',
  INGREDIENTS = 'INGREDIENTS',
  GENERAL = 'GENERAL'
}
