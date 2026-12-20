/**
 * [INPUT]: 依赖 ../ai/MealVision 的 MealFoodTags
 * [OUTPUT]: 导出 WaterIntake（isWaterName、countsAsHydration）
 * [POS]: 饮水的纯水识别与计水判定（对应 Android vm/WaterIntake.kt），识别分流与确认保存时调用
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { MealFoodTags } from '../ai/MealVision'

const WATER_WORDS = [
  '矿泉水', '纯净水', '饮用水', '天然水', '山泉水', '山泉', '弱碱水', '冰川水',
  '苏打水', '气泡水', '凉白开', '白开水', '蒸馏水',
  '白水', '开水', '温水', '热水', '冰水', '水杯', '玻璃杯水',
]

const WATER_EXACT = new Set(['水', '一杯水', '一杯白水', '杯子里的水', '杯装水'])

/** 清水基质饮品常见名；不含奶咖、含糖汽水、汤粥。 */
const HYDRATING_DRINK_WORDS = [
  '蜂蜜水', '柠檬水', '柠檬片水', '泡柠檬',
  '淡茶', '清茶', '绿茶', '红茶', '乌龙茶', '普洱茶', '花茶', '菊花茶',
  '无糖茶', '茶水', '热茶', '温茶',
]

const HYDRATING_DRINK_EXACT = new Set(['茶', '一杯茶', '一壶茶'])

/** 明确非清水类：即使 AI 误标 hydrating 也不计。 */
const HARD_EXCLUDE_WORDS = [
  '奶茶', '果茶', '酥油茶', '珍珠奶', '波霸', '茶蛋', '茶树菇', '茶点', '茶油',
  '汽水', '可乐', '雪碧', '果汁', '咖啡', '拿铁', '卡布', '豆浆',
]

/** 仅挡住本地名称兜底，不压过 AI 的 hydrating。 */
const LOCAL_EXCLUDE_WORDS = ['汤', '粥', '羹', '水煮']

/** 带茶种名的固态食物，避免「绿茶饼干」被本地兜底计成饮水。 */
const SOLID_FOOD_WORDS = [
  '饼干', '蛋糕', '点心', '面包', '糖果', '月饼', '酥', '瓜子',
  '酱', '面条', '米饭', '炒', '煮蛋', '蛋卷',
]

/**
 * 饮水判定：
 * - isWaterName：明确的「纯水」，记入 water_log 后从餐食项剔除，不进确认页。
 * - countsAsHydration：清水类饮品（纯水 + 蜂蜜水/淡茶等），用于决定是否写入 water_log；
 *   非纯水项仍保留在餐食里（双记），便于含糖等结构评估继续生效。
 */
export const WaterIntake = {
  isWaterName(name: string, stdName: string | null = null): boolean {
    const candidates: string[] = []
    if (name != null) candidates.push(name.trim())
    if (stdName != null) candidates.push(stdName.trim())
    return candidates.some(
      (c) => WATER_EXACT.has(c) || WATER_WORDS.some((w) => c.includes(w)),
    )
  },

  /**
   * 是否应计入当天水分摄入。
   * 硬排除优先；再认 AI 的 MealFoodTags.HYDRATING；最后用本地常见名与纯水名兜底。
   */
  countsAsHydration(
    name: string,
    tags: readonly string[] = [],
    stdName: string | null = null,
  ): boolean {
    const candidates: string[] = []
    if (name != null) candidates.push(name.trim())
    if (stdName != null) candidates.push(stdName.trim())
    const nonEmpty = candidates.filter((c) => c.length > 0)
    if (nonEmpty.some((c) => HARD_EXCLUDE_WORDS.some((ex) => c.includes(ex)))) return false
    if (tags.includes(MealFoodTags.HYDRATING)) return true
    if (WaterIntake.isWaterName(name, stdName)) return true
    return nonEmpty.some(matchesHydratingDrinkName)
  },
}

function matchesHydratingDrinkName(name: string): boolean {
  if (HYDRATING_DRINK_EXACT.has(name)) return true
  if (LOCAL_EXCLUDE_WORDS.some((it) => name.includes(it))) return false
  if (SOLID_FOOD_WORDS.some((it) => name.includes(it))) return false
  return HYDRATING_DRINK_WORDS.some((it) => name.includes(it))
}
