/* [INPUT]: 依赖 ./DietQuality（DietFood、FoodTag、FoodTagger）、./SeasonalVegetables（SeasonalVegetables），接收近 7–14 天餐食记录（dateKey + foods） */
/* [OUTPUT]: 导出 FoodHabitZone、FoodFrequencyItem、FoodFrequencyAlert、FoodFrequencyReport、GenerousFoodCategory、FoodFrequencyGuard（重复饮食与习惯守护分析、安心常吃清单、咨询摘要） */
/* [POS]: core/engine 的「什么都可以吃、别过量别养成高频习惯；哪些可以放心多吃」频次与轮换守护引擎，服务饮食页、周报页与 AI 顾问 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

import { FoodTag, FoodTagger, type DietFood } from './DietQuality'
import { SeasonalVegetables } from './SeasonalVegetables'

/** 食物在「频次与习惯管理」中的三档分类。 */
export type FoodHabitZone = 'generous' | 'moderate' | 'limit_habit'

export interface FrequencyMealSample {
  readonly dateKey: string
  readonly foods: readonly DietFood[]
}

export interface FoodFrequencyItem {
  readonly key: string
  readonly name: string
  readonly category: string
  readonly zone: FoodHabitZone
  /** 窗口内出现餐次（同餐同名去重）。 */
  readonly mealCount: number
  /** 窗口内出现天数。 */
  readonly dayCount: number
  /** 近 7 天出现次数。 */
  readonly recent7dCount: number
  /** 窗口内最长连续出现天数。 */
  readonly maxConsecutiveDays: number
  /** 最近出现日期（YYYY-MM-DD）。 */
  readonly lastDateKey: string
}

export interface FoodFrequencyAlert {
  readonly id: string
  readonly kind: 'habit_risk' | 'repeat_variety'
  readonly tone: 'WARN' | 'INFO'
  readonly foodName: string
  readonly category: string
  readonly mealCount: number
  readonly dayCount: number
  readonly recent7dCount: number
  readonly maxConsecutiveDays: number
  readonly headline: string
  readonly reason: string
  readonly swapTip: string
}

export interface GenerousFoodGuide {
  readonly id: string
  readonly title: string
  readonly examples: string
  readonly whyOk: string
  readonly boundary: string
}

export interface FoodFrequencyReport {
  readonly analyzedDays: number
  readonly totalMeals: number
  /** 高风险/重口/高糖高油食物出现高频或连续吃：偶尝无妨，提醒别养成习惯。 */
  readonly habitAlerts: readonly FoodFrequencyAlert[]
  /** 单一普通或健康食物吃得过于重复：提醒换换花样、营养更全。 */
  readonly varietyAlerts: readonly FoodFrequencyAlert[]
  /** 用户近期吃到的「安心多吃区」食物（正向肯定，多吃一点没问题）。 */
  readonly generousHits: readonly FoodFrequencyItem[]
  /** 窗口内偶发出现（1–2 次且未连续）的解馋类食物数量，用于强化「偶尝无妨」理念。 */
  readonly occasionalIndulgenceCount: number
  /** 一句话总评。 */
  readonly headline: string
  /** 简要说明。 */
  readonly summary: string
}

/** 哪些食物多吃一点通常没问题（面向普通健康成人的通用参考，慢病/特殊人群仍遵循个体医嘱）。 */
export const GENEROUS_FOOD_GUIDES: readonly GenerousFoodGuide[] = [
  {
    id: 'non_starchy_veg',
    title: '非淀粉类蔬菜（尤其深色绿叶 & 十字花科）',
    examples: '菠菜、油麦菜、菜心、西兰花、羽衣甘蓝、黄瓜、番茄、冬瓜、白萝卜',
    whyOk: '热量极低、富含膳食纤维、钾、叶酸与植物化学物，能稳血糖、增饱腹，一天吃到 300–500g 都非常友好。',
    boundary: '别用重油猛炒或浸在红油汤里；肾病需限钾者遵医嘱。',
  },
  {
    id: 'mushrooms_seaweed',
    title: '菌菇与海藻类',
    examples: '香菇、口蘑、金针菇、木耳、银耳、海带、裙带菜',
    whyOk: '自带天然鲜味（可替盐提鲜），可溶性膳食纤维与多糖丰富，热量低、几乎不升血糖。',
    boundary: '干木耳现泡现吃，别隔夜久泡；甲亢人群留意海带紫菜碘摄入。',
  },
  {
    id: 'soy_foods',
    title: '原生大豆制品',
    examples: '嫩豆腐、老豆腐、豆干、无糖豆浆、毛豆、千张',
    whyOk: '优质植物蛋白、不含胆固醇、饱腹感强，中式家常做法百搭，常吃对心血管和控重都很友好。',
    boundary: '避开油炸豆泡、高钠辣条/五香卤豆干过量；痛风急性期遵医嘱适量。',
  },
  {
    id: 'steamed_seafood',
    title: '清蒸/白灼鱼虾贝类',
    examples: '鲈鱼、鳕鱼、三文鱼、基围虾、蛤蜊、鱿鱼',
    whyOk: '高蛋白低饱和脂肪，还补充优质 ω-3 脂肪酸，比红肉和加工肉更轻盈。',
    boundary: '优选蒸煮白灼而非油炸干锅；高尿酸人群少喝海鲜浓汤。',
  },
  {
    id: 'plain_dairy_water',
    title: '白开水、淡茶与无糖奶类',
    examples: '白开水、绿茶、乌龙茶、大麦茶、纯牛奶、无糖原味酸奶',
    whyOk: '补水与补钙的主力，不带额外添加糖；用淡茶和无糖奶替代含糖饮料是最轻松的长期收益。',
    boundary: '浓茶咖啡别太晚喝以免影响睡眠；乳糖不耐受换舒化奶/无糖酸奶/豆浆。',
  },
]

const PORTION_PREFIX_RE = /^(?:一大?份|一小?份|半份|一碗|半碗|小碗|大碗|一杯|半杯|一瓶|一罐|一根|一条|一颗|一个|两?个|几片|几块|少许|适量)/
const WATER_ONLY_RE = /^(?:白开水|温水|热水|冷水|冰水|纯净水|矿泉水|苏打水|淡茶|绿茶|红茶|乌龙茶|普洱茶|白茶|大麦茶|花茶|黑咖啡|美式咖啡|美式)$/

const LIMIT_HABIT_KEYWORDS = [
  '奶茶', '果茶', '芝士茶', '可乐', '雪碧', '汽水', '果汁饮料', '功能饮料', '甜饮',
  '炸鸡', '薯条', '油条', '油饼', '麻花', '锅包肉', '糖醋里脊', '天妇罗', '煎饺', '炸串', '炸糕',
  '烧烤', '烤串', '烤肉', '麻辣烫', '冒菜', '火锅', '干锅', '酸菜鱼', '水煮肉片', '毛血旺',
  '火腿肠', '烤肠', '腊肉', '腊肠', '培根', '午餐肉', '香肠', '热狗', '肉松', '卤味', '鸭脖', '鸡爪', '猪蹄', '红烧肉', '扣肉',
  '泡面', '方便面', '螺蛳粉', '酸辣粉', '辣条', '薯片', '虾条', '锅巴', '爆米花', '威化',
  '蛋糕', '奶油', '蛋挞', '甜甜圈', '布丁', '冰淇淋', '雪糕', '巧克力派', '饼干', '曲奇', '月饼', '桃酥', '菠萝包', '可颂',
  '咸菜', '榨菜', '腐乳', '泡菜', '腌菜', '酸豆角', '梅菜', '酱菜', '咸鸭蛋',
  '猪肝', '鸡肝', '鸭血', '毛肚', '肥肠', '腰花', '脑花',
  '啤酒', '白酒', '红酒', '黄酒', '米酒', '鸡尾酒', '起泡酒',
]

const GENEROUS_KEYWORDS = [
  '菠菜', '油麦菜', '生菜', '菜心', '芥蓝', '空心菜', '茼蒿', '苋菜', '芹菜', '小白菜', '上海青', '娃娃菜', '大白菜', '包菜', '卷心菜',
  '西兰花', '花椰菜', '菜花', '羽衣甘蓝', '芦笋', '秋葵', '四季豆', '荷兰豆', '黄瓜', '番茄', '西红柿', '圣女果', '冬瓜', '丝瓜', '苦瓜', '西葫芦', '白萝卜', '胡萝卜', '茄子', '青椒', '彩椒', '洋葱', '豆芽',
  '香菇', '口蘑', '金针菇', '平菇', '杏鲍菇', '木耳', '银耳', '海带', '紫菜', '裙带菜',
  '豆腐', '嫩豆腐', '老豆腐', '豆干', '无糖豆浆', '豆浆', '毛豆', '千张', '腐竹',
  '清蒸鱼', '蒸鱼', '鲈鱼', '鳕鱼', '三文鱼', '白灼虾', '水煮虾', '基围虾', '大虾', '虾仁', '蛤蜊', '花蛤',
  '纯牛奶', '脱脂奶', '低脂奶', '无糖酸奶', '希腊酸奶', '燕麦', '糙米', '藜麦', '杂粮饭', '杂豆',
]

const STAPLE_REFINED_KEYWORDS = ['白米饭', '米饭', '白粥', '大米粥', '馒头', '花卷', '白面条', '阳春面', '拉面', '挂面', '白吐司', '白面包', '炒粉', '炒面', '米线', '河粉', '粉丝']

function normalizeFoodKey(raw: string): string {
  const cleaned = raw
    .trim()
    .replace(/[（(][^）)]*[）)]/g, '')
    .replace(PORTION_PREFIX_RE, '')
    .replace(/\s+/g, '')
    .toLowerCase()
  return cleaned
}

function dayDiff(earlierKey: string, laterKey: string): number {
  const a = Date.parse(`${earlierKey}T00:00:00Z`)
  const b = Date.parse(`${laterKey}T00:00:00Z`)
  if (!Number.isFinite(a) || !Number.isFinite(b)) return 999
  return Math.round((b - a) / 86_400_000)
}

function maxConsecutive(sortedDateKeys: readonly string[]): number {
  if (sortedDateKeys.length === 0) return 0
  let best = 1
  let cur = 1
  for (let i = 1; i < sortedDateKeys.length; i++) {
    if (dayDiff(sortedDateKeys[i - 1]!, sortedDateKeys[i]!) === 1) {
      cur += 1
      if (cur > best) best = cur
    } else {
      cur = 1
    }
  }
  return best
}

function classifyFoodZone(name: string, category: string, tags: ReadonlySet<FoodTag>, cooking: string | null): FoodHabitZone {
  const n = name.trim()
  if (
    tags.has(FoodTag.SUGARY_DRINK) ||
    tags.has(FoodTag.DESSERT) ||
    tags.has(FoodTag.FRIED) ||
    tags.has(FoodTag.PICKLED_SALTED) ||
    tags.has(FoodTag.PROCESSED_MEAT) ||
    cooking === 'fried' ||
    LIMIT_HABIT_KEYWORDS.some((kw) => n.includes(kw))
  ) {
    return 'limit_habit'
  }
  if (cooking === 'braised' && (n.includes('肉') || n.includes('排骨') || n.includes('蹄'))) {
    return 'limit_habit'
  }
  if (
    (tags.has(FoodTag.DARK_VEG) || tags.has(FoodTag.VEG) || tags.has(FoodTag.SOY) || tags.has(FoodTag.FISH)) &&
    cooking !== 'fried' &&
    !n.includes('油炸') &&
    !n.includes('腌')
  ) {
    return 'generous'
  }
  if (GENEROUS_KEYWORDS.some((kw) => n.includes(kw))) {
    return 'generous'
  }
  if (category === '蔬菜' && !n.includes('土豆丝') && !n.includes('拔丝') && !n.includes('地三鲜')) {
    return 'generous'
  }
  return 'moderate'
}

function swapTipForLimitFood(name: string, tags: ReadonlySet<FoodTag>, month: number): string {
  if (tags.has(FoodTag.SUGARY_DRINK) || name.includes('奶茶') || name.includes('可乐') || name.includes('汽水')) {
    return '嘴馋想喝带味道的，可以换成「鲜奶+无糖红茶/乌龙」或冰镇无糖气泡水加柠檬，保留仪式感但不囤糖习惯。'
  }
  if (tags.has(FoodTag.FRIED) || name.includes('炸') || name.includes('油条') || name.includes('薯条')) {
    return '想吃焦香酥脆，下次换成空气炸锅/烤制、白切配姜葱蘸料，或干煸少油做法，同样解馋但油脂少一半。'
  }
  if (tags.has(FoodTag.PROCESSED_MEAT) || name.includes('肠') || name.includes('培根') || name.includes('腊') || name.includes('卤')) {
    return '想吃咸香有嚼劲，轮换卤牛肉、白灼虾、酱香煎豆腐或茶叶蛋，鲜香不减、亚硝酸盐和钠负担低很多。'
  }
  if (tags.has(FoodTag.DESSERT) || name.includes('蛋糕') || name.includes('饼干') || name.includes('甜')) {
    return '下午想吃甜口，可以改配「无糖酸奶 + 莓果/少量坚果」或烤红薯、热银耳羹，满足甜味又稳血糖。'
  }
  if (tags.has(FoodTag.PICKLED_SALTED) || name.includes('咸菜') || name.includes('榨菜') || name.includes('腐乳')) {
    return '配粥/下饭想提味，换成新鲜蒜蓉拌木耳、醋溜豆芽或葱姜蘸料，清爽下饭且钠少一大截。'
  }
  if (name.includes('火锅') || name.includes('麻辣烫') || name.includes('烧烤') || name.includes('冒菜')) {
    return '下次解馋优先清汤/番茄/骨汤底、多拿绿叶菜和豆腐虾滑、油碟改蒜泥香醋小米辣，吃完下一顿清淡蔬果托底。'
  }
  const seasonal = SeasonalVegetables.inSeasonForMonth(month).slice(0, 2).map((v) => v.name)
  const vegHint = seasonal.length > 0 ? `顺手搭一盘当季${seasonal.join('或')}` : '顺手搭一盘清爽绿叶菜'
  return `这类食物偶尔吃完全没问题，隔几天吃一次就好；平时${vegHint}搭配清蒸/快炒蛋白，身体更轻松。`
}

function swapTipForRepeatFood(
  name: string,
  category: string,
  zone: FoodHabitZone,
  eatenKeys: ReadonlySet<string>,
  month: number,
): string {
  if (STAPLE_REFINED_KEYWORDS.some((kw) => name.includes(kw)) || category === '主食') {
    return '平时可以在白米里混三成糙米/燕麦/杂豆，或穿插蒸红薯、玉米、荞麦面，口感软糯又能把 B 族维生素和纤维补齐。'
  }
  if (category === '蔬菜' || zone === 'generous') {
    const seasonal = SeasonalVegetables.inSeasonForMonth(month)
      .filter((v) => !eatenKeys.has(normalizeFoodKey(v.name)) && !name.includes(v.name))
      .slice(0, 3)
      .map((v) => v.name)
    if (seasonal.length > 0) {
      return zone === 'generous'
        ? `这类食材多吃没问题，顺手轮换当下应季的 ${seasonal.join('、')}，颜色和营养更全面，也不容易吃腻。`
        : `这几天可以换换当季的 ${seasonal.join('、')}，营养素互补更均衡。`
    }
  }
  if (category === '肉蛋' || category === '蛋奶豆' || name.includes('鸡') || name.includes('蛋') || name.includes('肉')) {
    return '不同蛋白的铁、锌、ω-3 各有所长，建议在鱼虾、禽肉、瘦红肉、鸡蛋和豆腐之间轮换着吃。'
  }
  if (category === '水果') {
    return '不同颜色水果的抗氧化物质不同，下次可以换莓果、柑橘、猕猴桃或梨轮着吃。'
  }
  return '这道食物本身不错，换 1–2 样同品类食材交替吃，营养覆盖更广，也更有新鲜感。'
}

export const FoodFrequencyGuard = {
  /** 「哪些东西多吃一点没问题」的通用参考指南。 */
  generousGuides(): readonly GenerousFoodGuide[] {
    return GENEROUS_FOOD_GUIDES
  },

  /** 判断单个食物属于安心多吃、日常适量还是注意别养成高频习惯。 */
  classify(food: Pick<DietFood, 'name' | 'category' | 'tagHints' | 'cooking'>): FoodHabitZone {
    const tags = new Set<FoodTag>([...FoodTagger.tags(food.name, food.category), ...food.tagHints])
    return classifyFoodZone(food.name, food.category, tags, food.cooking)
  },

  /**
   * 分析近 7–14 天餐食中的食物重复频次与习惯倾向。
   * 原则：什么都可以吃，偶尝不批评；高频或连续出现才提醒别养成习惯，单一食材太重复提醒轮换，健康好食材正面肯定。
   */
  analyze(
    records: readonly FrequencyMealSample[],
    options: {
      todayDateKey?: string | null
      nowMillis?: number
      month?: number
    } = {},
  ): FoodFrequencyReport {
    const month = options.month ?? SeasonalVegetables.currentMonth(options.nowMillis ?? Date.now())
    if (records.length === 0) {
      return {
        analyzedDays: 0,
        totalMeals: 0,
        habitAlerts: [],
        varietyAlerts: [],
        generousHits: [],
        occasionalIndulgenceCount: 0,
        headline: '记录几餐后，帮你盯住常吃习惯',
        summary: '什么都可以偶尔吃，关键是别过量、别养成高频习惯；记录满几天会自动识别重复吃法与安心常吃食材。',
      }
    }

    const allDates = [...new Set(records.map((r) => r.dateKey))].sort()
    const latestDate = options.todayDateKey ?? allDates[allDates.length - 1]!

    interface Acc {
      key: string
      name: string
      category: string
      zone: FoodHabitZone
      tags: Set<FoodTag>
      mealCount: number
      recent7dCount: number
      dates: Set<string>
      perDayCounts: Map<string, number>
      lastDateKey: string
    }

    const map = new Map<string, Acc>()

    for (const meal of records) {
      const seenInMeal = new Set<string>()
      const isWithin7d = dayDiff(meal.dateKey, latestDate) >= 0 && dayDiff(meal.dateKey, latestDate) <= 6
      for (const food of meal.foods) {
        const rawName = food.name.trim()
        if (rawName === '' || WATER_ONLY_RE.test(rawName)) continue
        const key = normalizeFoodKey(rawName)
        if (key === '' || seenInMeal.has(key)) continue
        seenInMeal.add(key)

        const tags = new Set<FoodTag>([...FoodTagger.tags(rawName, food.category), ...food.tagHints])
        const zone = classifyFoodZone(rawName, food.category, tags, food.cooking)
        const existing = map.get(key)
        if (!existing) {
          map.set(key, {
            key,
            name: rawName,
            category: food.category,
            zone,
            tags,
            mealCount: 1,
            recent7dCount: isWithin7d ? 1 : 0,
            dates: new Set([meal.dateKey]),
            perDayCounts: new Map([[meal.dateKey, 1]]),
            lastDateKey: meal.dateKey,
          })
        } else {
          existing.mealCount += 1
          if (isWithin7d) existing.recent7dCount += 1
          existing.dates.add(meal.dateKey)
          existing.perDayCounts.set(meal.dateKey, (existing.perDayCounts.get(meal.dateKey) ?? 0) + 1)
          if (meal.dateKey > existing.lastDateKey) existing.lastDateKey = meal.dateKey
          for (const t of tags) existing.tags.add(t)
          // 如果其中有几次是油炸/重口做法，按更谨慎的 zone 处理
          if (zone === 'limit_habit') existing.zone = 'limit_habit'
        }
      }
    }

    const items: Array<{ item: FoodFrequencyItem; tags: Set<FoodTag>; maxInSingleDay: number }> = []
    for (const acc of map.values()) {
      const sortedDates = [...acc.dates].sort()
      let maxInSingleDay = 1
      for (const c of acc.perDayCounts.values()) {
        if (c > maxInSingleDay) maxInSingleDay = c
      }
      items.push({
        item: {
          key: acc.key,
          name: acc.name,
          category: acc.category,
          zone: acc.zone,
          mealCount: acc.mealCount,
          dayCount: sortedDates.length,
          recent7dCount: acc.recent7dCount,
          maxConsecutiveDays: maxConsecutive(sortedDates),
          lastDateKey: acc.lastDateKey,
        },
        tags: acc.tags,
        maxInSingleDay,
      })
    }

    const eatenKeys = new Set(items.map((x) => x.item.key))
    const habitAlerts: FoodFrequencyAlert[] = []
    const varietyAlerts: FoodFrequencyAlert[] = []
    const generousHits: FoodFrequencyItem[] = []
    let occasionalIndulgenceCount = 0

    for (const { item, tags, maxInSingleDay } of items) {
      if (item.zone === 'limit_habit') {
        const isHabitRisk =
          item.recent7dCount >= 3 ||
          item.maxConsecutiveDays >= 2 ||
          item.mealCount >= 4 ||
          (maxInSingleDay >= 2 && dayDiff(item.lastDateKey, latestDate) <= 6)
        if (isHabitRisk) {
          const streakText =
            item.maxConsecutiveDays >= 2
              ? `已连续 ${item.maxConsecutiveDays} 天吃到`
              : maxInSingleDay >= 2 && item.recent7dCount < 3
                ? `单日吃了 ${maxInSingleDay} 次`
                : `近 7 天吃了 ${item.recent7dCount} 次`
          habitAlerts.push({
            id: `habit_${item.key}`,
            kind: 'habit_risk',
            tone: 'WARN',
            foodName: item.name,
            category: item.category,
            mealCount: item.mealCount,
            dayCount: item.dayCount,
            recent7dCount: item.recent7dCount,
            maxConsecutiveDays: item.maxConsecutiveDays,
            headline: `「${item.name}」最近频次偏高（${streakText}）`,
            reason: `近期共记录 ${item.mealCount} 次（${item.dayCount} 天）。什么都可以偶尔解馋，但这类高糖/高油/重盐食物别单日叠加过量，也别吃成固定习惯。`,
            swapTip: swapTipForLimitFood(item.name, tags, month),
          })
        } else {
          occasionalIndulgenceCount += 1
        }
        continue
      }

      if (item.zone === 'generous') {
        generousHits.push(item)
        // 健康好食材多吃没问题；只有单一品种连续 >=4 天或近 7 天 >=5 次才温和建议同类换花样
        if (item.maxConsecutiveDays >= 4 || item.recent7dCount >= 5) {
          varietyAlerts.push({
            id: `variety_${item.key}`,
            kind: 'repeat_variety',
            tone: 'INFO',
            foodName: item.name,
            category: item.category,
            mealCount: item.mealCount,
            dayCount: item.dayCount,
            recent7dCount: item.recent7dCount,
            maxConsecutiveDays: item.maxConsecutiveDays,
            headline: `「${item.name}」常吃很好，顺手换换同类更全`,
            reason: `近 7 天吃了 ${item.recent7dCount} 次${item.maxConsecutiveDays >= 4 ? `（连吃 ${item.maxConsecutiveDays} 天）` : ''}。这类食材多吃无妨，轮换不同品种能让微量营养素更丰富。`,
            swapTip: swapTipForRepeatFood(item.name, item.category, item.zone, eatenKeys, month),
          })
        }
        continue
      }

      // moderate：日常食物如果单一重复过多（近 7 天 >=4 次或连吃 >=3 天），提醒轮换
      if (item.recent7dCount >= 4 || item.maxConsecutiveDays >= 3) {
        const isRefinedStaple = STAPLE_REFINED_KEYWORDS.some((kw) => item.name.includes(kw))
        const freqText =
          item.maxConsecutiveDays >= 3
            ? `已连续 ${item.maxConsecutiveDays} 天吃`
            : `近 7 天吃了 ${item.recent7dCount} 次`
        varietyAlerts.push({
          id: `variety_${item.key}`,
          kind: 'repeat_variety',
          tone: 'INFO',
          foodName: item.name,
          category: item.category,
          mealCount: item.mealCount,
          dayCount: item.dayCount,
          recent7dCount: item.recent7dCount,
          maxConsecutiveDays: item.maxConsecutiveDays,
          headline: `「${item.name}」近期重复较多（${freqText}）`,
          reason: isRefinedStaple
            ? `最近主食重复吃「${item.name}」较多，适当掺入全谷杂粮或薯类，既能换口感又能补膳食纤维。`
            : `这道食物本身没问题，但长期单一重复容易营养偏科，每隔几天换 1–2 样同类食材更稳妥。`,
          swapTip: swapTipForRepeatFood(item.name, item.category, item.zone, eatenKeys, month),
        })
      }
    }

    habitAlerts.sort(
      (a, b) =>
        b.maxConsecutiveDays - a.maxConsecutiveDays ||
        b.recent7dCount - a.recent7dCount ||
        b.mealCount - a.mealCount,
    )
    varietyAlerts.sort(
      (a, b) =>
        b.recent7dCount - a.recent7dCount ||
        b.maxConsecutiveDays - a.maxConsecutiveDays ||
        b.mealCount - a.mealCount,
    )
    generousHits.sort((a, b) => b.mealCount - a.mealCount || b.dayCount - a.dayCount)

    const topHabits = habitAlerts.slice(0, 4)
    const topVariety = varietyAlerts.slice(0, 3)
    const topGenerous = generousHits.slice(0, 6)

    let headline: string
    let summary: string
    if (topHabits.length > 0) {
      headline = `留意 ${topHabits.length} 样常吃食物，别养成高频习惯`
      summary = `「${topHabits.map((a) => a.foodName).slice(0, 2).join('、')}」近期出现较频——偶尔吃完全没关系，把频次拉疏一点更舒服。`
    } else if (topVariety.length > 0) {
      headline = `整体没踩高频雷，有 ${topVariety.length} 样可以换换花样`
      summary = `「${topVariety[0]!.foodName}」最近出现较频繁，试试穿插同类食材轮换着吃。`
    } else if (topGenerous.length > 0) {
      headline = '近期吃法很稳，常吃里有不少安心好食材'
      summary =
        occasionalIndulgenceCount > 0
          ? `偶有解馋但都没养成高频习惯，常吃的${topGenerous.slice(0, 3).map((g) => g.name).join('、')}都可以放心多吃一点。`
          : `常吃的${topGenerous.slice(0, 3).map((g) => g.name).join('、')}属于多吃一点也没问题的安心区，继续保持多样性就好。`
    } else {
      headline = '近期食物频次均衡，没发现重复过度的习惯'
      summary = '什么都可以适量尝鲜，继续保持多样轮换的节奏。'
    }

    return {
      analyzedDays: allDates.length,
      totalMeals: records.length,
      habitAlerts: topHabits,
      varietyAlerts: topVariety,
      generousHits: topGenerous,
      occasionalIndulgenceCount,
      headline,
      summary,
    }
  },

  /** 生成给 AI 顾问和工具使用的紧凑文本摘要。 */
  digest(report: FoodFrequencyReport): string {
    if (report.totalMeals === 0) return ''
    const lines: string[] = [`近 ${report.analyzedDays} 天（${report.totalMeals} 餐）食物频次观察：${report.headline}`]
    if (report.habitAlerts.length > 0) {
      lines.push(
        '需控制频次（偶尝无妨，勿养成习惯）：' +
          report.habitAlerts.map((a) => `${a.foodName}（近7天${a.recent7dCount}次，最长连吃${a.maxConsecutiveDays}天）`).join('、'),
      )
    }
    if (report.varietyAlerts.length > 0) {
      lines.push(
        '重复较多建议轮换：' +
          report.varietyAlerts.map((a) => `${a.foodName}（近7天${a.recent7dCount}次）`).join('、'),
      )
    }
    if (report.generousHits.length > 0) {
      lines.push(
        '常吃的安心好食材（多吃一点无妨）：' +
          report.generousHits.slice(0, 5).map((g) => g.name).join('、'),
      )
    }
    return lines.join('\n')
  },
}
