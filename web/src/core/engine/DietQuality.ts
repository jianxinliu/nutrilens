import { MemoryCategory, type MemoryEntry } from './Memory'
import { MealClock } from './MealClock'
import { EatingMethod, type EatingMealPlan, type EatingScheduleInput } from './EatingMethod'
import { CookingMethod } from './MealNutritionEstimator'
import { GlycemicRules } from './GlycemicRules'

/**
 * 餐食里的一个食物项：名称与大致分类，外加可选的属性标签提示。
 *
 * tagHints 来自识别模型对「做法/加工方式」的判断（如油炸、腌制、含糖），它比只靠菜名关键词更准；
 * 结构引擎会把它与本地规则推断的标签合并使用。这里仍然不含任何营养或份量数值。
 */
export interface DietFood {
  name: string
  category: string
  tagHints: Set<FoodTag>
  /** 做法 key（steamed/stir_fry/braised/fried），用于判断油盐与升糖；未知为 null。 */
  cooking: string | null
}

/** Kotlin data class 构造器：校验名称非空。 */
export function DietFood(
  name: string,
  category: string,
  tagHints: Set<FoodTag> = new Set(),
  cooking: string | null = null,
): DietFood {
  if (name.trim() === '') throw new Error('food name must not be blank')
  return { name, category, tagHints, cooking }
}

/** 一天里的一餐。 */
export interface DietMeal {
  mealType: string
  eatenAt: number
  foods: DietFood[]
}

export function DietMeal(mealType: string, eatenAt: number, foods: DietFood[]): DietMeal {
  return { mealType, eatenAt, foods }
}

/** 单个膳食维度的判断结果。 */
export const DietStatus = {
  GOOD: 'GOOD',
  INFO: 'INFO',
  WARN: 'WARN',
} as const

export type DietStatus = (typeof DietStatus)[keyof typeof DietStatus]

/**
 * 膳食结构的一个维度。detail 是「当天实际看到了什么」，advice 是「指南怎么建议」，
 * 两者分开，避免把标准当成对用户的实际测量。
 */
export interface DietDimension {
  id: string
  title: string
  status: DietStatus
  detail: string
  advice: string
}

export function DietDimension(
  id: string,
  title: string,
  status: DietStatus,
  detail: string,
  advice: string,
): DietDimension {
  return { id, title, status, detail, advice }
}

/** 膳食指南里的特定人群。用户命中其中一类时追加针对性关注点。 */
export const SpecialGroup = {
  PREGNANCY: 'PREGNANCY',
  LACTATION: 'LACTATION',
  ELDERLY: 'ELDERLY',
  CHILD: 'CHILD',
  TEEN: 'TEEN',
  VEGETARIAN: 'VEGETARIAN',
} as const

export type SpecialGroup = (typeof SpecialGroup)[keyof typeof SpecialGroup]

/** 一天的膳食结构评估结果。不含任何热量或营养素数值。 */
export interface DietDayReport {
  foodKinds: number
  foodKindTarget: number
  dimensions: DietDimension[]
  /** 命中特定人群时追加的关注点（与常规 10 个维度分开，便于界面单列）。 */
  special: DietDimension[]
  /** 针对需注意维度给出的「今天怎么补」简短可执行建议（本地规则，不含数值）。 */
  tips: string[]
  /** 评估的是今天还是过去某天，决定文案说「今天」还是「这天」。 */
  isToday: boolean
  /** 记录到的正餐（早、午、晚）顿数。 */
  mainMealCount: number
  /**
   * 过去某天的正餐不足 DietQuality.COMPLETE_DAY_MAIN_MEALS 顿：缺这缺那多半是没记，
   * 所以各维度不判「需补」，周级汇总也不计入。只在调用方打开开关时判断，今天不按这条判断。
   */
  recordIncomplete: boolean
  readonly warnCount: number
  readonly hasWarn: boolean
  readonly specialWarnCount: number
  /** 一句话摘要：先给结论，再点出最值得注意的一点。 */
  readonly summary: string
}

export function DietDayReport(
  foodKinds: number,
  foodKindTarget: number,
  dimensions: DietDimension[],
  special: DietDimension[] = [],
  tips: string[] = [],
  isToday = true,
  mainMealCount = 0,
  recordIncomplete = false,
): DietDayReport {
  const report: DietDayReport = {
    foodKinds,
    foodKindTarget,
    dimensions,
    special,
    tips,
    isToday,
    mainMealCount,
    recordIncomplete,
    get warnCount(): number {
      return this.dimensions.filter((it) => it.status === DietStatus.WARN).length
    },
    get hasWarn(): boolean {
      return this.warnCount > 0
    },
    get specialWarnCount(): number {
      return this.special.filter((it) => it.status === DietStatus.WARN).length
    },
    get summary(): string {
      if (this.foodKinds === 0) {
        return this.isToday ? '今天还没有记录，先记一餐看看结构吧。' : '这天没有记录。'
      }
      if (this.recordIncomplete) {
        const recorded = this.mainMealCount === 0 ? '只记了加餐' : `只记了 ${this.mainMealCount} 顿正餐`
        return `这天${recorded}，记录不全，不逐项评估。`
      }
      const head = `${this.isToday ? '今天' : '这天'}吃了 ${this.foodKinds} 种食物。`
      const warn = this.dimensions.find((it) => it.status === DietStatus.WARN)
      if (warn !== undefined) return head + warn.detail
      const info = this.dimensions.find(
        (it) => it.status === DietStatus.INFO && it.id !== DietQuality.ID_DIVERSITY,
      )
      return head + (info !== undefined ? info.detail : '结构基本齐全，继续保持。')
    },
  }
  return report
}

/**
 * 食物属性标签。值为 Kotlin enum name.lowercase() 的序列化键，便于直接与识别输出的字符串对齐。
 */
const FOOD_TAG_VALUES = {
  WHOLE_GRAIN: 'whole_grain',
  REFINED_GRAIN: 'refined_grain',
  POTATO: 'potato',
  DARK_VEG: 'dark_veg',
  VEG: 'veg',
  FRUIT: 'fruit',
  DAIRY: 'dairy',
  SOY: 'soy',
  NUTS: 'nuts',
  EGG: 'egg',
  FISH: 'fish',
  POULTRY: 'poultry',
  RED_MEAT: 'red_meat',
  PROCESSED_MEAT: 'processed_meat',
  FRIED: 'fried',
  PICKLED_SALTED: 'pickled_salted',
  SUGARY_DRINK: 'sugary_drink',
  DESSERT: 'dessert',
} as const

export type FoodTag = (typeof FOOD_TAG_VALUES)[keyof typeof FOOD_TAG_VALUES]

const FOOD_TAG_KEYS = new Set<string>(Object.values(FOOD_TAG_VALUES))

export const FoodTag = {
  ...FOOD_TAG_VALUES,

  /** 供外部（如识别模型输出的字符串）映射到标签；未知或空返回 null。 */
  fromKey(raw: string | null | undefined): FoodTag | null {
    if (raw == null) return null
    const key = raw.trim().toLowerCase()
    return FOOD_TAG_KEYS.has(key) ? (key as FoodTag) : null
  },
}

const DARK_VEG_WORDS = [
  '菠菜', '油菜', '青菜', '小白菜', '芥蓝', '西兰花', '西蓝花', '胡萝卜',
  '番茄', '西红柿', '南瓜', '紫甘蓝', '苋菜', '韭菜', '青椒', '彩椒', '茄子',
  '秋葵', '空心菜', '豆苗', '西洋菜', '茼蒿', '红萝卜',
]
const VEG_WORDS = [
  '蔬', '菜', '菌', '菇', '萝卜', '黄瓜', '冬瓜', '丝瓜', '苦瓜', '莲藕',
  '藕', '豆角', '四季豆', '芹菜', '洋葱', '莴笋', '竹笋', '芦笋', '木耳', '海带', '紫菜',
]
const FRUIT_WORDS = [
  '水果', '苹果', '香蕉', '橙', '橘', '葡萄', '西瓜', '梨', '桃', '莓', '柚',
  '荔枝', '芒果', '猕猴桃', '火龙果', '菠萝', '龙眼', '樱桃', '哈密瓜', '柠檬', '蓝莓',
]
const WHOLE_GRAIN_WORDS = [
  '全麦', '全谷', '燕麦', '糙米', '杂粮', '玉米', '小米', '荞麦', '黑米', '薏米',
  '紫米', '高粱', '藜麦', '红豆', '绿豆', '黑豆', '麦片',
]
const REFINED_GRAIN_WORDS = [
  '米饭', '白米', '白饭', '馒头', '面条', '拉面', '面包', '粥', '饼', '粉', '年糕',
  '饺子', '包子', '花卷', '油条', '米线', '河粉', '粉丝', '汤圆', '饭', '面',
]
const POTATO_WORDS = ['红薯', '紫薯', '土豆', '马铃薯', '山药', '芋头', '薯']
const DAIRY_WORDS = ['牛奶', '酸奶', '奶酪', '芝士', '奶油', '奶', '乳']
const SOY_WORDS = ['豆腐', '豆浆', '豆干', '腐竹', '素鸡', '黄豆', '豆皮', '豆花', '毛豆']
const NUTS_WORDS = ['花生', '核桃', '杏仁', '腰果', '瓜子', '芝麻', '坚果', '开心果', '榛子', '巴旦木', '松子']
const EGG_WORDS = ['蛋', '鸡蛋', '鸭蛋', '蛋羹', '蒸蛋', '鹌鹑蛋']
const POULTRY_WORDS = ['鸡', '鸭', '鹅', '鸽']
const FISH_WORDS = ['鱼', '虾', '蟹', '贝', '蛤', '鱿鱼', '三文鱼', '鳕鱼', '牡蛎', '扇贝']
const RED_MEAT_WORDS = ['猪', '牛', '羊', '肉']
const PROCESSED_MEAT_WORDS = ['香肠', '火腿', '培根', '腊肠', '腊肉', '午餐肉', '热狗', '肉干', '肉脯', '贡丸']
// 只认明确油炸/煎炸制品；不放「煎」——煎蛋、煎饺等日常轻烹也会误伤。
const FRIED_WORDS = ['炸', '油条', '薯条', '薯片', '天妇罗', '酥炸', '麻花', '春卷', '油炸']
// 不放单独的「咸」——咸味炒菜、咸鸭蛋也会误伤；保留腌制/酱腌类明确词。
const PICKLED_SALTED_WORDS = ['腌', '酱菜', '榨菜', '泡菜', '腊', '卤', '咸鱼', '梅干菜', '酸菜', '腌制']
const SUGARY_DRINK_WORDS = ['奶茶', '果汁', '可乐', '雪碧', '汽水', '含糖', '饮料', '蜂蜜', '糖水', '酸梅汤', '果茶']
const DESSERT_WORDS = ['蛋糕', '饼干', '甜点', '冰淇淋', '雪糕', '糖果', '巧克力', '布丁', '蛋挞', '派', '泡芙', '甜甜圈', '糖']

const INGREDIENT_TAGS = new Set<FoodTag>([
  FoodTag.WHOLE_GRAIN, FoodTag.REFINED_GRAIN, FoodTag.POTATO, FoodTag.DARK_VEG,
  FoodTag.VEG, FoodTag.FRUIT, FoodTag.DAIRY, FoodTag.SOY, FoodTag.NUTS,
  FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT,
])

function hits(text: string, words: string[]): boolean {
  return words.some((w) => text.includes(w))
}

/**
 * 从食物名称与粗分类推导「属性标签」，供膳食结构评估使用。
 *
 * 之所以放在本地规则里而不是让模型输出：标签要每次口径一致、可复现、可单测，
 * 模型只负责识别食物，判断交给确定性规则。规则按「先具体后宽泛」的顺序匹配。
 */
export const FoodTagger = {
  /** 依据名称与分类推断属性标签（集合，可能为空）。 */
  tags(name: string, category: string): Set<FoodTag> {
    const n = name.trim()
    const tags = new Set<FoodTag>()

    // 加工与烹饪方式：与食材本身独立，先判断，便于提示油盐糖。
    if (hits(n, FRIED_WORDS)) tags.add(FoodTag.FRIED)
    if (hits(n, PICKLED_SALTED_WORDS)) tags.add(FoodTag.PICKLED_SALTED)
    if (hits(n, PROCESSED_MEAT_WORDS)) tags.add(FoodTag.PROCESSED_MEAT)
    if (hits(n, SUGARY_DRINK_WORDS)) tags.add(FoodTag.SUGARY_DRINK)
    if (hits(n, DESSERT_WORDS)) tags.add(FoodTag.DESSERT)

    // 主食类
    if (hits(n, WHOLE_GRAIN_WORDS)) tags.add(FoodTag.WHOLE_GRAIN)
    if (hits(n, POTATO_WORDS)) tags.add(FoodTag.POTATO)
    if (hits(n, REFINED_GRAIN_WORDS)) tags.add(FoodTag.REFINED_GRAIN)

    // 蔬菜
    if (hits(n, DARK_VEG_WORDS)) tags.add(FoodTag.DARK_VEG)
    if (hits(n, VEG_WORDS)) tags.add(FoodTag.VEG)

    // 水果、奶、豆、坚果
    if (hits(n, FRUIT_WORDS)) tags.add(FoodTag.FRUIT)
    if (hits(n, DAIRY_WORDS)) tags.add(FoodTag.DAIRY)
    if (hits(n, SOY_WORDS)) tags.add(FoodTag.SOY)
    if (hits(n, NUTS_WORDS)) tags.add(FoodTag.NUTS)

    // 蛋白来源
    if (hits(n, EGG_WORDS)) tags.add(FoodTag.EGG)
    if (hits(n, FISH_WORDS)) tags.add(FoodTag.FISH)
    if (hits(n, POULTRY_WORDS)) tags.add(FoodTag.POULTRY)
    if (hits(n, RED_MEAT_WORDS)) tags.add(FoodTag.RED_MEAT)

    // 名称判不出来时，用分类兜底，保证结构评估不至于完全漏判。
    if (![...tags].some((tag) => INGREDIENT_TAGS.has(tag))) {
      switch (category.trim()) {
        case '蔬菜':
          tags.add(FoodTag.VEG)
          break
        case '水果':
          tags.add(FoodTag.FRUIT)
          break
        case '奶类':
        case '奶饮':
          tags.add(FoodTag.DAIRY)
          break
        case '蛋白质':
          tags.add(FoodTag.RED_MEAT)
          break
        case '主食':
          tags.add(FoodTag.REFINED_GRAIN)
          break
      }
    }
    return tags
  },
}

const PREGNANT_WORDS = ['孕期', '怀孕', '孕妇', '妊娠', '备孕']
const LACTATION_WORDS = ['哺乳', '母乳', '喂奶', '哺乳期']
const DIET_VEG_WORDS = ['素食', '吃素', '全素', '蛋奶素', 'vegan', 'vegetarian']
const AGE_REGEX = /(\d{1,3})\s*(?:周)?岁/

const ORDERED_GROUPS: SpecialGroup[] = [
  SpecialGroup.PREGNANCY, SpecialGroup.LACTATION, SpecialGroup.ELDERLY,
  SpecialGroup.CHILD, SpecialGroup.TEEN, SpecialGroup.VEGETARIAN,
]

/**
 * 从本地记忆判断用户是否属于膳食指南的特定人群。
 * 只读取「个人信息 / 身体阶段 / 饮食限制」三类，避免把家人信息误当成用户本人。
 */
export const DietGroupRules = {
  label(g: SpecialGroup): string {
    switch (g) {
      case SpecialGroup.PREGNANCY:
        return '孕期'
      case SpecialGroup.LACTATION:
        return '哺乳期'
      case SpecialGroup.ELDERLY:
        return '老年人'
      case SpecialGroup.CHILD:
        return '儿童'
      case SpecialGroup.TEEN:
        return '青少年'
      case SpecialGroup.VEGETARIAN:
        return '素食'
    }
  },

  detect(entries: MemoryEntry[]): Set<SpecialGroup> {
    const groups = new Set<SpecialGroup>()
    for (const e of entries) {
      const text = e.content
      switch (e.category) {
        case MemoryCategory.STAGE:
          if (PREGNANT_WORDS.some((w) => text.includes(w))) groups.add(SpecialGroup.PREGNANCY)
          if (LACTATION_WORDS.some((w) => text.includes(w))) groups.add(SpecialGroup.LACTATION)
          break
        case MemoryCategory.PROFILE: {
          const match = AGE_REGEX.exec(text)
          if (match !== null) {
            const age = Number.parseInt(match[1], 10)
            if (Number.isFinite(age)) {
              if (age >= 65) groups.add(SpecialGroup.ELDERLY)
              else if (age >= 12 && age <= 17) groups.add(SpecialGroup.TEEN)
              else if (age >= 1 && age <= 11) groups.add(SpecialGroup.CHILD)
            }
          }
          if (PREGNANT_WORDS.some((w) => text.includes(w))) groups.add(SpecialGroup.PREGNANCY)
          if (LACTATION_WORDS.some((w) => text.includes(w))) groups.add(SpecialGroup.LACTATION)
          break
        }
        case MemoryCategory.DIET:
          if (DIET_VEG_WORDS.some((w) => text.toLowerCase().includes(w.toLowerCase()))) {
            groups.add(SpecialGroup.VEGETARIAN)
          }
          break
      }
    }
    return groups
  },

  ordered(groups: Set<SpecialGroup>): SpecialGroup[] {
    return ORDERED_GROUPS.filter((g) => groups.has(g))
  },
}

const ID_DIVERSITY = 'diversity'
const ID_VEG_FRUIT = 'veg_fruit'
const ID_DAIRY_SOY_NUTS = 'dairy_soy_nuts'
const ID_WHOLE_GRAIN = 'whole_grain'
const ID_PROTEIN = 'protein'
const ID_OIL_SALT = 'oil_salt'
const ID_SUGAR = 'sugar'
const ID_GLYCEMIC = 'glycemic'
const ID_REGULARITY = 'regularity'
const ID_WATER = 'water'

const FOOD_KIND_TARGET = 12

/** 过去某天至少记了这么多顿正餐，才把它当作记录完整的一天来评估和算日均。 */
const COMPLETE_DAY_MAIN_MEALS = 2

const WATER_TARGET_ML = 1500
const WATER_LOW_ML = 800

const MAIN_MEALS = ['早餐', '午餐', '晚餐']

interface Facts {
  tagSets: Set<FoodTag>[]
}

function factsAny(facts: Facts, ...tags: FoodTag[]): boolean {
  return facts.tagSets.some((s) => tags.some((tag) => s.has(tag)))
}

function factsCount(facts: Facts, ...tags: FoodTag[]): number {
  return facts.tagSets.filter((s) => tags.some((tag) => s.has(tag))).length
}

/** 记录到的正餐（早、午、晚）顿数，同一餐次记了多条只算一顿。 */
function mainMealCount(meals: DietMeal[]): number {
  const types = new Set(meals.map((it) => it.mealType.trim()))
  return MAIN_MEALS.filter((it) => types.has(it)).length
}

/** 记录不全时，把「需补」降为「留意」：说明里的事实保留，但不据此下缺口结论。 */
function withoutWarn(d: DietDimension): DietDimension {
  return d.status === DietStatus.WARN
    ? DietDimension(d.id, d.title, DietStatus.INFO, d.detail, d.advice)
    : d
}

/** 把需注意的维度翻译成「今天可以这样补」的短句，最多 3 条。 */
function tipsFor(dims: DietDimension[], plan?: EatingMealPlan | null): string[] {
  const regularityTip =
    plan && (plan.isTimeRestricted || plan.isFastingSchool)
      ? '在设定的进食窗口内规律吃够正餐，保证蛋白和蔬菜'
      : '尽量按点吃三餐，别漏餐'
  const map: Record<string, string> = {
    [ID_DIVERSITY]: '再加 1–2 样不同食物（水果、坚果等），凑够 12 种',
    [ID_VEG_FRUIT]: '加一份深色蔬菜或一份水果',
    [ID_DAIRY_SOY_NUTS]: '补一杯奶、一份豆制品或一小把坚果',
    [ID_WHOLE_GRAIN]: '主食里换一份全谷杂粮或薯类',
    [ID_PROTEIN]: '蛋白换成鱼、禽、蛋或豆制品，少选加工肉',
    [ID_OIL_SALT]: '下一餐清淡些，少油炸、少腌制',
    [ID_SUGAR]: '含糖饮料换成白水或无糖茶',
    [ID_GLYCEMIC]: '主食掺点糙米、燕麦或杂豆，先吃菜和蛋白',
    [ID_REGULARITY]: regularityTip,
    [ID_WATER]: '记得补水，一天 1500 ml 左右',
  }
  return dims
    .filter((it) => it.status === DietStatus.WARN)
    .map((it) => map[it.id])
    .filter((tip): tip is string => tip !== undefined)
    .slice(0, 3)
}

function specialDimensions(facts: Facts, groups: Set<SpecialGroup>): DietDimension[] {
  if (groups.size === 0) return []
  const out: DietDimension[] = []
  for (const g of DietGroupRules.ordered(groups)) {
    switch (g) {
      case SpecialGroup.PREGNANCY: {
        const dairy = factsAny(facts, FoodTag.DAIRY)
        const ironRich = factsAny(
          facts,
          FoodTag.DARK_VEG, FoodTag.RED_MEAT, FoodTag.POULTRY, FoodTag.FISH, FoodTag.EGG,
        )
        out.push(
          DietDimension(
            'g_pregnancy_nutrition',
            '孕期营养重点',
            dairy && ironRich ? DietStatus.GOOD : DietStatus.INFO,
            [
              dairy ? '有奶类可补钙' : '奶类偏少',
              ironRich ? '有深色蔬菜或肉蛋鱼可补叶酸、铁' : '深色蔬菜和肉蛋鱼偏少',
            ].join('，') + '。',
            '孕中晚期每天奶类 300–500g、鱼禽蛋瘦肉 150–200g，注意叶酸、铁、钙、碘；少咖啡因和含糖饮料',
          ),
        )
        out.push(
          DietDimension(
            'g_pregnancy_safety',
            '孕期饮食安全',
            DietStatus.INFO,
            '注意食材新鲜、彻底煮熟。',
            '避免生食、未煮熟的肉蛋和生冷海鲜，少吃高汞鱼类，不饮酒',
          ),
        )
        break
      }
      case SpecialGroup.LACTATION: {
        const enough =
          factsAny(facts, FoodTag.DAIRY) &&
          factsAny(facts, FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY)
        out.push(
          DietDimension(
            'g_lactation',
            '哺乳期营养',
            enough ? DietStatus.GOOD : DietStatus.INFO,
            enough ? '奶类和优质蛋白都有，注意补水。' : '可增加奶类、鱼蛋瘦肉等优质蛋白。',
            '哺乳期增加优质蛋白与饮水（每天约 +500ml），奶类 300–500g，注意 DHA、钙和铁',
          ),
        )
        break
      }
      case SpecialGroup.ELDERLY: {
        const protein = factsCount(
          facts,
          FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY,
        )
        out.push(
          DietDimension(
            'g_elderly',
            '老年人膳食',
            protein >= 2 ? DietStatus.GOOD : protein === 1 ? DietStatus.INFO : DietStatus.WARN,
            protein >= 2 ? '优质蛋白来源较多，不错。' : '优质蛋白偏少，注意补充。',
            '老年人保证优质蛋白（鱼禽蛋瘦肉、奶、豆），食物细软易咀嚼，少盐少油，注意钙和维生素D，避免过度节食',
          ),
        )
        break
      }
      case SpecialGroup.CHILD:
        out.push(
          DietDimension(
            'g_child',
            '儿童膳食',
            DietStatus.INFO,
            '按孩子年龄调整份量。',
            '保证奶类、蛋、瘦肉和蔬果，少含糖饮料和零食，三餐规律',
          ),
        )
        break
      case SpecialGroup.TEEN:
        out.push(
          DietDimension(
            'g_teen',
            '青少年膳食',
            DietStatus.INFO,
            '生长发育期，能量和营养需求高。',
            '保证钙、铁和优质蛋白，多吃蔬果，少含糖饮料，早餐要吃好',
          ),
        )
        break
      case SpecialGroup.VEGETARIAN: {
        const balanced =
          factsAny(facts, FoodTag.SOY) && factsAny(facts, FoodTag.WHOLE_GRAIN, FoodTag.POTATO)
        out.push(
          DietDimension(
            'g_vegetarian',
            '素食搭配',
            balanced ? DietStatus.GOOD : DietStatus.INFO,
            balanced ? '有大豆制品和全谷，搭配不错。' : '注意大豆制品和全谷的搭配。',
            '素食以大豆制品和全谷物互补，注意补充铁、锌、维生素B12 和钙',
          ),
        )
        break
      }
    }
  }
  return out
}

function diversity(kinds: number, isToday: boolean): DietDimension {
  const status =
    kinds >= FOOD_KIND_TARGET
      ? DietStatus.GOOD
      : kinds >= 6
        ? DietStatus.INFO
        : DietStatus.WARN
  const detail =
    status === DietStatus.GOOD
      ? `${isToday ? '今天' : '这天'}吃了 ${kinds} 种食物，种类够丰富。`
      : isToday
        ? `今天只吃了 ${kinds} 种食物，可以再多添几样。`
        : `这天只吃了 ${kinds} 种食物，种类偏少。`
  return DietDimension(ID_DIVERSITY, '食物多样性', status, detail, '每天 12 种以上、每周 25 种以上')
}

function vegFruit(hasVeg: boolean, hasDark: boolean, hasFruit: boolean): DietDimension {
  const status = !hasVeg && !hasFruit
    ? DietStatus.WARN
    : !hasVeg || !hasFruit
      ? DietStatus.INFO
      : DietStatus.GOOD
  const detail = hasDark && hasFruit
    ? '有蔬菜且含深色蔬菜，也有水果。'
    : hasDark
      ? '有蔬菜且含深色蔬菜，但没记录到水果。'
      : hasVeg && hasFruit
        ? '有蔬菜和水果，但没看到深色蔬菜。'
        : hasVeg
          ? '有蔬菜，但没看到深色蔬菜，也没记录到水果。'
          : hasFruit
            ? '有水果，但没记录到蔬菜。'
            : '没记录到蔬菜和水果。'
  return DietDimension(
    ID_VEG_FRUIT,
    '蔬菜与水果',
    status,
    detail,
    '每天蔬菜 300–500g（深色占一半）、水果 200–350g',
  )
}

function dairySoyNuts(hasDairy: boolean, hasSoy: boolean, hasNuts: boolean, day: string): DietDimension {
  const count = [hasDairy, hasSoy, hasNuts].filter((it) => it).length
  const status = count >= 2 ? DietStatus.GOOD : count === 1 ? DietStatus.INFO : DietStatus.WARN
  const present: string[] = []
  if (hasDairy) present.push('奶类')
  if (hasSoy) present.push('大豆制品')
  if (hasNuts) present.push('坚果')
  const detail = present.length === 0
    ? `${day}没有奶类、大豆或坚果。`
    : `${day}有${present.join('、')}。`
  return DietDimension(
    ID_DAIRY_SOY_NUTS,
    '奶类·大豆·坚果',
    status,
    detail,
    '每天奶及奶制品 300–500g，大豆和坚果 25–35g',
  )
}

function wholeGrain(hasWhole: boolean, hasRefined: boolean, day: string): DietDimension {
  const status = hasWhole ? DietStatus.GOOD : DietStatus.INFO
  const detail = hasWhole
    ? '主食里有全谷物或薯类，比纯精制主食更好。'
    : hasRefined
      ? '主食以精制米面为主，可以掺点杂粮或薯类。'
      : `${day}没记录到明显的主食。`
  return DietDimension(ID_WHOLE_GRAIN, '全谷与薯类', status, detail, '全谷物和杂豆 50–150g，薯类 50–100g')
}

function protein(sources: number, hasProcessed: boolean, day: string): DietDimension {
  const status = hasProcessed ? DietStatus.WARN : sources >= 2 ? DietStatus.GOOD : DietStatus.INFO
  const detail = hasProcessed
    ? '有加工肉（香肠、火腿、腊肉等），建议少吃。'
    : sources >= 2
      ? `优质蛋白来源有 ${sources} 种，比较多样。`
      : sources === 1
        ? '蛋白来源比较单一，可以换着吃。'
        : `${day}没记录到明显的蛋白来源。`
  return DietDimension(
    ID_PROTEIN,
    '鱼禽蛋瘦肉',
    status,
    detail,
    '鱼、禽、蛋、瘦肉适量，少加工肉',
  )
}

function oilSalt(foods: DietFood[], facts: Facts): DietDimension {
  const offenders: string[] = []
  let score = 0
  foods.forEach((f, i) => {
    const s = facts.tagSets[i]
    // 炸与腌各计 1；单次出现只提示，≥2 次才标「注意」，避免一顿煎炸或一份酱菜就整日告警。
    // 做法为红烧/油炸时同样计入：名称里没有「炸」或「腌」的红烧肉、干锅菜，油其实不少。
    const method = CookingMethod.fromKey(f.cooking)
    const oily =
      s.has(FoodTag.FRIED) ||
      method === CookingMethod.DEEP_FRIED ||
      method === CookingMethod.BRAISED
    const salty = s.has(FoodTag.PICKLED_SALTED)
    if (oily || salty) {
      score += 1
      offenders.push(f.name)
    }
  })
  const status = score >= 2 ? DietStatus.WARN : score === 1 ? DietStatus.INFO : DietStatus.GOOD
  const detail = offenders.length > 0
    ? `偏油或偏咸的：${[...new Set(offenders)].join('、')}。`
    : '没看到明显的油炸或腌制做法。'
  return DietDimension(
    ID_OIL_SALT,
    '油盐倾向',
    status,
    detail,
    '少盐少油，每天盐 <5g、油 25–30g，少油炸腌制',
  )
}

function sugar(hasSugar: boolean, day: string): DietDimension {
  const status = hasSugar ? DietStatus.WARN : DietStatus.GOOD
  const detail = hasSugar ? `${day}有含糖饮料或甜点。` : '没看到含糖饮料或甜点。'
  return DietDimension(ID_SUGAR, '添加糖', status, detail, '添加糖每天 <25–50g，少含糖饮料和甜点')
}

function regularity(meals: DietMeal[], now: number | null, plan: EatingMealPlan | null): DietDimension {
  const types = new Set(meals.map((it) => it.mealType.trim()))
  const mainCount = MAIN_MEALS.filter((it) => types.has(it)).length
  let spanHours = 0
  if (meals.length >= 2) {
    const times = meals.map((it) => it.eatenAt)
    spanHours = Math.trunc((Math.max(...times) - Math.min(...times)) / 3_600_000)
  }
  if (now !== null) return partialDayRegularity(meals, types, now, plan)

  if (plan && (plan.isTimeRestricted || plan.isFastingSchool || plan.skippedMainMeals.length > 0)) {
    const targetCount = Math.max(1, plan.expectedMainMealCount)
    const expectedSet = plan.expectedMainMeals
    const coveredCount =
      expectedSet.length > 0
        ? expectedSet.filter((m) => types.has(m)).length
        : meals.length
    const effectiveCovered = Math.max(coveredCount, plan.isFastingSchool ? mainCount : coveredCount)
    const status =
      effectiveCovered >= targetCount
        ? DietStatus.GOOD
        : effectiveCovered >= targetCount - 1 && effectiveCovered >= 1
          ? DietStatus.INFO
          : DietStatus.WARN
    const methodDesc = plan.active
      ? `（${plan.method.title}${plan.targetWindowText ? ` ${plan.targetWindowText}` : ''}）`
      : '（间歇性禁食）'
    const spanText = spanHours > 0 ? `，跨约 ${spanHours} 小时` : ''
    const detail = `这天记录了 ${meals.length} 餐${methodDesc}${spanText}。`
    const advice =
      plan.active && plan.targetWindowText
        ? `按「${plan.method.title}」（${plan.targetWindowText}）规律进餐，窗口内吃够蛋白和蔬菜`
        : '按个人轻断食节奏规律进餐，窗口内吃够蛋白和蔬菜'
    return DietDimension(ID_REGULARITY, '规律进餐', status, detail, advice)
  }

  const status = mainCount >= 3 ? DietStatus.GOOD : mainCount === 2 ? DietStatus.INFO : DietStatus.WARN
  // 走到这里说明 now 为空，评估的是过去的日子。
  const detail = spanHours > 0
    ? `这天记录了 ${meals.length} 餐，三主餐覆盖 ${mainCount} 餐，跨约 ${spanHours} 小时。`
    : `这天记录了 ${meals.length} 餐，三主餐覆盖 ${mainCount} 餐。`
  return DietDimension(ID_REGULARITY, '规律进餐', status, detail, '三餐规律，定时定量')
}

/**
 * 今天还没过完时的规律判断：只拿「已经过了用餐时间」且属于用户计划内的正餐当分母，
 * 还没到时间或因进食窗口（如 16+8 不吃晚餐/不吃早餐）主动跳过的餐次不参与判断，也不会被说成漏餐。
 */
function partialDayRegularity(
  meals: DietMeal[],
  types: Set<string>,
  now: number,
  plan: EatingMealPlan | null,
): DietDimension {
  const activePlan = plan && plan.active ? plan : null
  const phase = MealClock.phaseOf(now, activePlan)
  const due = phase.dueMainMeals
  const coveredDue = due.filter((it) => types.has(it)).length
  const recorded = MAIN_MEALS.filter((it) => types.has(it))

  let status: DietStatus
  if (activePlan && activePlan.isTimeRestricted && activePlan.expectedMainMealCount <= 2 && recorded.length >= 2) {
    status = DietStatus.GOOD
  } else if (plan && plan.isFastingSchool && recorded.length >= 2) {
    status = DietStatus.GOOD
  } else if (due.length === 0) {
    status = recorded.length > 0 ? DietStatus.GOOD : DietStatus.INFO
  } else if (coveredDue >= due.length) {
    status = DietStatus.GOOD
  } else if (coveredDue === due.length - 1) {
    status = DietStatus.INFO
  } else {
    status = DietStatus.WARN
  }

  const parts: string[] = []
  parts.push(`现在 ${MealClock.timeLabel(now)}（${phase.label}）`)
  parts.push(
    recorded.length === 0
      ? `今天记录 ${meals.length} 餐，还没记录正餐`
      : `今天已记录${recorded.join('、')}`,
  )
  const missing = due.filter((it) => !types.has(it))
  // 16+8（如 10:00–18:00）里只要已覆盖目标正餐数（2 顿），不再把第 3 顿报成「没记录」。
  const targetMet =
    (activePlan !== null && activePlan.isTimeRestricted && recorded.length >= activePlan.expectedMainMealCount) ||
    (plan !== null && plan.isFastingSchool && recorded.length >= 2)
  if (missing.length > 0 && !targetMet) {
    parts.push(`${missing.join('、')}已过用餐时间还没记录`)
  }
  if (activePlan && activePlan.eatingClosedToday) {
    parts.push(`今日进食窗口已收口（${activePlan.method.shortLabel}）`)
  } else {
    // 提前吃了的餐次已经列在「已记录」里，不算进「还没到时候」。
    const notYet = phase.upcomingMainMeals.filter((it) => !types.has(it))
    if (notYet.length > 0) parts.push(`${notYet.join('、')}还没到时候，不算漏餐`)
  }
  const advice =
    activePlan && activePlan.targetWindowText
      ? `按「${activePlan.method.title}」（${activePlan.targetWindowText}）规律进餐`
      : plan && plan.isFastingSchool
        ? '按个人轻断食节奏规律进餐，窗口内吃够蛋白和蔬菜'
        : '三餐规律，定时定量'
  return DietDimension(
    ID_REGULARITY,
    '规律进餐',
    status,
    parts.join('，') + '。',
    advice,
  )
}

/**
 * logMayBePartial：回看过去的日子时，记到的水很少多半是没记全。这时不判「需补」，
 * 否则记了一杯的日子比一杯没记的日子评价更差。
 */
function water(waterMl: number, isToday: boolean, logMayBePartial: boolean): DietDimension {
  const sparse = waterMl >= 1 && waterMl < WATER_LOW_ML
  const status =
    waterMl <= 0
      ? DietStatus.INFO
      : waterMl >= WATER_TARGET_ML
        ? DietStatus.GOOD
        : !sparse || logMayBePartial
          ? DietStatus.INFO
          : DietStatus.WARN
  const detail =
    sparse && logMayBePartial
      ? `这天只记了约 ${waterMl} ml 饮水，可能没记全。`
      : waterMl > 0
        ? `${isToday ? '今天' : '这天'}饮水约 ${waterMl} ml。`
        : isToday
          ? '今天还没有饮水记录。'
          : '这天没有饮水记录。'
  return DietDimension(ID_WATER, '饮水', status, detail, '每天饮水约 1500–1700ml')
}

/**
 * 膳食结构评估：按《中国居民膳食指南（2022）》的核心建议，把一天的食物归到几个结构维度上，
 * 只判断「有没有 / 是否单一 / 是否偏多」，不估算个人热量与营养素克数。
 *
 * 纯函数、不依赖 Android，便于单测，也保证同一份记录每次评估口径一致。
 * 各维度的 advice 是标准表述（参考 2022 版指南），具体数值以指南原文为准。
 */
export const DietQuality = {
  ID_DIVERSITY,
  ID_VEG_FRUIT,
  ID_DAIRY_SOY_NUTS,
  ID_WHOLE_GRAIN,
  ID_PROTEIN,
  ID_OIL_SALT,
  ID_SUGAR,
  ID_GLYCEMIC,
  ID_REGULARITY,
  ID_WATER,

  FOOD_KIND_TARGET,
  COMPLETE_DAY_MAIN_MEALS,

  /**
   * 评估一天的膳食结构。
   *
   * now 非空表示「这一天就是今天、而且还没过完」：规律进餐只按已经过了用餐时间的正餐判断，
   * 还没到时间的餐次既不算漏餐也不用来下结论。历史日期或完整一天传 null，文案说「这天」。
   *
   * flagIncompleteRecord 为 true 且 now 为空时，正餐不足 COMPLETE_DAY_MAIN_MEALS 顿的日子
   * 标为记录不全（见 DietDayReport.recordIncomplete），记到的饮水很少时也只标「留意」。
   * 默认关闭：调用方传 null 时未必是过去的日子，也可能是它认定的完整一天，
   * 只有周报这类明确在看「过去几天」的调用方才打开。
   */
  analyzeDay(
    meals: DietMeal[],
    waterMl = 0,
    groups: Set<SpecialGroup> = new Set(),
    now: number | null = null,
    flagIncompleteRecord = false,
    eatingSchedule?: EatingScheduleInput | null,
  ): DietDayReport {
    const isToday = now !== null
    const day = isToday ? '今天' : '这天'
    if (meals.length === 0) {
      return DietDayReport(
        0,
        FOOD_KIND_TARGET,
        [
          DietDimension(
            ID_DIVERSITY,
            '食物多样性',
            DietStatus.INFO,
            isToday ? '今天还没有记录。' : '这天没有记录。',
            '每天 12 种以上、每周 25 种以上',
          ),
        ],
        [],
        [],
        isToday,
      )
    }

    const plan = eatingSchedule ? EatingMethod.plan(eatingSchedule, meals, now) : null
    const foods = meals.flatMap((it) => it.foods)
    const kinds = new Set(
      foods.map((it) => it.name.trim()).filter((name) => name !== ''),
    ).size
    const facts: Facts = {
      tagSets: foods.map(
        (it) => new Set<FoodTag>([...FoodTagger.tags(it.name, it.category), ...it.tagHints]),
      ),
    }

    const dims: DietDimension[] = []
    dims.push(diversity(kinds, isToday))
    dims.push(
      vegFruit(
        factsAny(facts, FoodTag.DARK_VEG, FoodTag.VEG),
        factsAny(facts, FoodTag.DARK_VEG),
        factsAny(facts, FoodTag.FRUIT),
      ),
    )
    dims.push(
      dairySoyNuts(
        factsAny(facts, FoodTag.DAIRY),
        factsAny(facts, FoodTag.SOY),
        factsAny(facts, FoodTag.NUTS),
        day,
      ),
    )
    dims.push(
      wholeGrain(
        factsAny(facts, FoodTag.WHOLE_GRAIN, FoodTag.POTATO),
        factsAny(facts, FoodTag.REFINED_GRAIN),
        day,
      ),
    )
    dims.push(
      protein(
        factsCount(facts, FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY),
        factsAny(facts, FoodTag.PROCESSED_MEAT),
        day,
      ),
    )
    dims.push(oilSalt(foods, facts))
    dims.push(sugar(factsAny(facts, FoodTag.SUGARY_DRINK, FoodTag.DESSERT), day))
    const glycemic = GlycemicRules.assess(meals)
    // GlycemicRules 的文案按当天写成「今天…」，评估过去的日子时换成「这天」。
    const glycemicDetail = isToday
      ? glycemic.detail
      : glycemic.detail.replaceAll('今天', '这天')
    dims.push(DietDimension(ID_GLYCEMIC, '升糖倾向', glycemic.status, glycemicDetail, glycemic.advice))
    dims.push(regularity(meals, now, plan))
    dims.push(water(waterMl, isToday, flagIncompleteRecord && !isToday))

    const mainCount = mainMealCount(meals)
    const incomplete = flagIncompleteRecord && !isToday && mainCount < COMPLETE_DAY_MAIN_MEALS
    const special = specialDimensions(facts, groups)
    return DietDayReport(
      kinds,
      FOOD_KIND_TARGET,
      incomplete ? dims.map(withoutWarn) : dims,
      incomplete ? special.map(withoutWarn) : special,
      incomplete ? [] : tipsFor(dims, plan),
      isToday,
      mainCount,
      incomplete,
    )
  },

  /** 记录到的正餐（早、午、晚）顿数，同一餐次记了多条只算一顿。 */
  mainMealCount,
}
