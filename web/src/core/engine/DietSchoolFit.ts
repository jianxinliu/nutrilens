import {
  AdvisorKnowledgeLibrary,
  AdvisorTopicKind,
  type AdvisorKnowledgeEntry,
} from './AdvisorKnowledge'
import { DietStatus, FoodTag, FoodTagger, type DietMeal } from './DietQuality'

/**
 * 用户所选饮食流派 vs 当日已记录食物的本地对照。
 *
 * 只做可解释的结构提醒（有/无、偏多偏少），不估热量、不诊断、不宣称「达标即健康」。
 * 食材可本土化替换：如地中海的橄榄油可用菜籽油/茶油理解，关键看模式而非品牌进口货。
 */
export interface DietSchoolGap {
  id: string
  title: string
  status: DietStatus
  detail: string
  advice: string
}

export function DietSchoolGap(
  id: string,
  title: string,
  status: DietStatus,
  detail: string,
  advice: string,
): DietSchoolGap {
  return { id, title, status, detail, advice }
}

export interface DietSchoolDayReport {
  schoolId: string
  schoolTitle: string
  gaps: DietSchoolGap[]
  notes: string[]
  readonly warnCount: number
  readonly summary: string
}

export function DietSchoolDayReport(
  schoolId: string,
  schoolTitle: string,
  gaps: DietSchoolGap[],
  notes: string[] = [],
): DietSchoolDayReport {
  return {
    schoolId,
    schoolTitle,
    gaps,
    notes,
    get warnCount(): number {
      return this.gaps.filter((it) => it.status === DietStatus.WARN).length
    },
    get summary(): string {
      const warn = this.gaps.find((it) => it.status === DietStatus.WARN)
      if (warn !== undefined) return `相对「${this.schoolTitle}」：${warn.detail}`
      const info = this.gaps.find((it) => it.status === DietStatus.INFO)
      if (info !== undefined) return `相对「${this.schoolTitle}」：${info.detail}`
      return `相对「${this.schoolTitle}」：今天记录与该模式大体贴近，继续保持。`
    },
  }
}

const DEFAULT_SCHOOL_ID = 'mediterranean'

/**
 * 可作为「日常饮食模式」选择的条目。
 *
 * 知识库里还有孕期膳食要点、减重药/GLP-1 用药期间饮食注意、弹性素食怎么吃够营养这类说明条目，
 * 它们是特定人群/特定情境的补充内容，不该被当成长期日常模式来对照，因此不进入选择列表。
 */
const SELECTABLE_IDS = [
  'eastern_balanced',
  'mediterranean',
  'dash',
  'low_carb',
  'keto',
  'intermittent_fasting',
  'vegetarian_flexitarian',
  'high_protein',
  'anti_inflammatory',
  'mind',
  'nordic',
  'low_fodmap',
]

export type DietSchoolGroup = 'chinese' | 'classic_west' | 'carb_rhythm' | 'focused'

const SCHOOL_GROUPS: Record<string, DietSchoolGroup> = {
  eastern_balanced: 'chinese',
  mediterranean: 'classic_west',
  dash: 'classic_west',
  nordic: 'classic_west',
  mind: 'classic_west',
  low_carb: 'carb_rhythm',
  keto: 'carb_rhythm',
  intermittent_fasting: 'carb_rhythm',
  vegetarian_flexitarian: 'focused',
  high_protein: 'focused',
  anti_inflammatory: 'focused',
  low_fodmap: 'focused',
}

/** 有专属对照规则的流派；其余 id 走中性通用对照。 */
const RULE_IDS = new Set(SELECTABLE_IDS)

class TagFacts {
  constructor(private readonly tagSets: Set<FoodTag>[]) {}

  any(...tags: FoodTag[]): boolean {
    return this.tagSets.some((s) => tags.some((tag) => s.has(tag)))
  }

  count(...tags: FoodTag[]): number {
    return this.tagSets.filter((s) => tags.some((tag) => s.has(tag))).length
  }
}

function need(
  id: string,
  title: string,
  ok: boolean,
  detailMiss: string,
  advice: string,
  soft = false,
): DietSchoolGap {
  return ok
    ? DietSchoolGap(id, title, DietStatus.GOOD, '已覆盖。', '')
    : DietSchoolGap(id, title, soft ? DietStatus.INFO : DietStatus.WARN, detailMiss, advice)
}

function warnIf(
  id: string,
  title: string,
  hit: boolean,
  detail: string,
  advice: string,
): DietSchoolGap {
  return hit
    ? DietSchoolGap(id, title, DietStatus.WARN, detail, advice)
    : DietSchoolGap(id, title, DietStatus.GOOD, '未见明显问题。', '')
}

function preferWholeGrain(f: TagFacts): DietSchoolGap {
  return f.any(FoodTag.REFINED_GRAIN) && !f.any(FoodTag.WHOLE_GRAIN)
    ? DietSchoolGap(
        'whole_grain',
        '全谷',
        DietStatus.INFO,
        '主食偏精制，还没有全谷。',
        '可把一部分白米面换成燕麦、糙米、杂粮；量不必一次改很大。',
      )
    : DietSchoolGap('whole_grain_ok', '全谷', DietStatus.GOOD, '全谷情况可接受。', '')
}

function limitProcessed(f: TagFacts): DietSchoolGap {
  return warnIf(
    'processed_meat',
    '加工肉',
    f.any(FoodTag.PROCESSED_MEAT),
    '出现了加工肉制品。',
    '能换成新鲜禽鱼肉或豆制品更好。',
  )
}

function limitSugarFried(f: TagFacts): DietSchoolGap {
  return warnIf(
    'sugar_fried',
    '糖油炸',
    f.any(FoodTag.SUGARY_DRINK, FoodTag.DESSERT, FoodTag.FRIED),
    '有含糖饮料、甜点或油炸。',
    '本周把油炸/甜饮频次降下来，比纠结单一食材品牌更有效。',
  )
}

function waterHint(waterMl: number): DietSchoolGap {
  if (waterMl <= 0) {
    return DietSchoolGap(
      'water',
      '饮水',
      DietStatus.INFO,
      '还没有饮水记录。',
      '记得喝水；拍照识别到水会自动记。',
    )
  }
  if (waterMl < 800) {
    return DietSchoolGap(
      'water_low',
      '饮水',
      DietStatus.INFO,
      `已记饮水约 ${waterMl}ml，还可再补一些。`,
      '少量多次即可。',
    )
  }
  return DietSchoolGap('water_ok', '饮水', DietStatus.GOOD, `饮水记录约 ${waterMl}ml。`, '')
}

function mediterranean(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'veg',
      '蔬菜',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG),
      '还没看到蔬菜。',
      '加一份绿叶菜或时令蔬菜；炒菜油可用菜籽油/茶油代替橄榄油。',
    ),
    need(
      'plant_fat_or_fish',
      '鱼/坚果',
      f.any(FoodTag.FISH, FoodTag.NUTS),
      '还没有鱼或坚果。',
      '本周安排鱼虾，或用一小把坚果作加餐；不必追求进口橄榄油品牌。',
      true,
    ),
    preferWholeGrain(f),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

function dash(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'veg_fruit',
      '蔬果',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG) && f.any(FoodTag.FRUIT),
      '蔬果还不够齐（最好蔬菜+水果都有）。',
      '正餐加蔬菜，再加一份水果；控盐比堆进口食材更重要。',
    ),
    need(
      'dairy',
      '奶类',
      f.any(FoodTag.DAIRY),
      '还没看到奶或酸奶。',
      '一杯奶或无糖酸奶即可；乳糖不耐受可用低乳糖/豆浆等替换并留意钙。',
      true,
    ),
    warnIf(
      'salt',
      '腌制偏咸',
      f.any(FoodTag.PICKLED_SALTED),
      '出现了腌制/咸香加工食品。',
      'DASH 更强调少钠：酱汁少蘸、腌菜换新鲜蔬菜。',
    ),
    preferWholeGrain(f),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

function lowCarb(f: TagFacts): DietSchoolGap[] {
  return [
    warnIf(
      'refined',
      '精制主食偏多',
      f.count(FoodTag.REFINED_GRAIN) >= 2 && !f.any(FoodTag.WHOLE_GRAIN),
      '精制主食较多、全谷很少。',
      '控碳日把白米饭/面条减半，用蔬菜和蛋白垫饱。',
    ),
    need(
      'protein_veg',
      '蛋白+蔬菜',
      f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY) &&
        f.any(FoodTag.VEG, FoodTag.DARK_VEG),
      '蛋白或蔬菜还不足。',
      '一餐至少有一份肉蛋鱼豆 + 一份蔬菜。',
    ),
    limitSugarFried(f),
  ]
}

function keto(f: TagFacts): DietSchoolGap[] {
  return [
    DietSchoolGap(
      'keto_scope',
      '生酮提醒',
      DietStatus.INFO,
      'App 无法从照片判断是否进入酮症，只提醒少糖少淀粉结构。',
      '医嘱或特殊需求外，长期生酮需专业评估；日常可用控碳思路替代极端限制。',
    ),
    warnIf(
      'carby',
      '淀粉/糖',
      f.any(FoodTag.REFINED_GRAIN, FoodTag.POTATO, FoodTag.SUGARY_DRINK, FoodTag.DESSERT),
      '记录里仍有精制主食、薯类、含糖饮料或甜点。',
      '若坚持生酮取向，先去掉含糖饮料与甜点，主食显著减少。',
    ),
    need(
      'protein',
      '蛋白',
      f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY),
      '还没看到明确蛋白来源。',
      '每餐保留蛋/鱼禽肉/豆腐等。',
    ),
  ]
}

function hourOf(epochMs: number): number {
  // 用本地默认时区的小时；引擎单测里用固定偏移即可。
  return new Date(epochMs).getHours()
}

function intermittentFasting(meals: DietMeal[]): DietSchoolGap[] {
  const times = meals.map((it) => it.eatenAt).sort((a, b) => a - b)
  if (times.length < 2) {
    return [
      DietSchoolGap(
        'if_data',
        '进食窗口',
        DietStatus.INFO,
        '记录餐次还少，暂时看不清进食时间跨度。',
        '轻断食看的是进食窗口；把每餐进食时间记全更有用。',
      ),
    ]
  }
  const spanH = (times[times.length - 1] - times[0]) / 3_600_000.0
  const late = meals.some((it) => hourOf(it.eatenAt) >= 22 || hourOf(it.eatenAt) < 5)
  const out: DietSchoolGap[] = []
  if (spanH > 12) {
    out.push(
      DietSchoolGap(
        'window',
        '进食窗口偏长',
        DietStatus.WARN,
        `今天从第一口到最后一口大约 ${Math.trunc(spanH)} 小时。`,
        '常见 16:8 把进食收在约 8 小时内；可先把夜宵提前或去掉。',
      ),
    )
  } else {
    out.push(
      DietSchoolGap(
        'window_ok',
        '进食窗口',
        DietStatus.GOOD,
        `进食跨度大约 ${Math.trunc(spanH)} 小时。`,
        '',
      ),
    )
  }
  if (late) {
    out.push(
      DietSchoolGap(
        'late',
        '过晚进食',
        DietStatus.INFO,
        '有深夜或凌晨进食记录。',
        '若在练轻断食，尽量把末餐提前到睡前 2–3 小时。',
      ),
    )
  }
  return out
}

function flexitarian(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'plant_protein',
      '植物蛋白',
      f.any(FoodTag.SOY, FoodTag.EGG, FoodTag.DAIRY, FoodTag.NUTS) ||
        f.count(FoodTag.FISH, FoodTag.POULTRY) >= 1,
      '植物蛋白（或蛋奶鱼禽）还不明显。',
      '少肉日用豆腐/豆浆/蛋奶顶上；有肉的日子也可以「肉减半、豆加倍」。',
    ),
    need(
      'veg',
      '蔬菜',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG),
      '蔬菜还不足。',
      '植物为主不等于只吃白米饭，请加上蔬菜。',
    ),
    warnIf(
      'processed',
      '加工肉',
      f.any(FoodTag.PROCESSED_MEAT),
      '出现了加工肉制品。',
      '弹性素食也建议少香肠火腿，换成新鲜禽鱼或豆制品。',
    ),
  ]
}

function highProtein(f: TagFacts, meals: DietMeal[]): DietSchoolGap[] {
  const proteinTags: FoodTag[] = [
    FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY,
  ]
  const mainMeals = meals.filter((it) => ['早餐', '午餐', '晚餐'].includes(it.mealType))
  const weakMains = mainMeals.filter((meal) =>
    !meal.foods.some((food) => {
      const tags = new Set<FoodTag>([
        ...FoodTagger.tags(food.name, food.category),
        ...food.tagHints,
      ])
      return proteinTags.some((it) => tags.has(it))
    }),
  ).length
  return [
    need(
      'protein_day',
      '全天蛋白',
      f.any(...proteinTags),
      '今天还没看到明确蛋白来源。',
      '每餐安排蛋/肉鱼虾/豆腐奶等。',
    ),
    mainMeals.length > 0 && weakMains > 0
      ? DietSchoolGap(
          'protein_meals',
          '有的正餐缺蛋白',
          DietStatus.WARN,
          `有 ${weakMains} 顿正餐几乎看不到蛋白。`,
          '增肌或高蛋白取向时，正餐都留一份蛋白更稳。',
        )
      : DietSchoolGap(
          'protein_meals_ok',
          '正餐蛋白',
          DietStatus.GOOD,
          '正餐蛋白分布还可以。',
          '',
        ),
  ]
}

function antiInflammatory(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'plants',
      '植物性食物',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG, FoodTag.FRUIT, FoodTag.WHOLE_GRAIN, FoodTag.NUTS),
      '蔬果全谷坚果还偏少。',
      '多一点深色蔬菜、水果或一小把坚果；烹调油可用菜籽油/茶油。',
    ),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

function mind(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'leafy',
      '绿叶菜',
      f.any(FoodTag.DARK_VEG),
      '还没看到深色/绿叶菜。',
      'MIND 很看重绿叶菜：菠菜、青菜、西兰花都行。',
    ),
    need(
      'berry_nut_fish',
      '浆果/坚果/鱼',
      f.any(FoodTag.FRUIT, FoodTag.NUTS, FoodTag.FISH),
      '浆果、坚果或鱼还没出现。',
      '用当季水果/浆果、坚果或鱼虾点一下即可，不必全进口。',
      true,
    ),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

function nordic(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'whole_or_root',
      '全谷/根茎',
      f.any(FoodTag.WHOLE_GRAIN, FoodTag.POTATO),
      '全谷或薯类根茎还不足。',
      '燕麦、糙米、土豆/红薯都符合北欧骨架；油可用菜籽油。',
      true,
    ),
    need(
      'fish_or_veg',
      '鱼或蔬菜',
      f.any(FoodTag.FISH) || f.any(FoodTag.VEG, FoodTag.DARK_VEG),
      '鱼和蔬菜都偏少。',
      '优先鱼虾 + 时令蔬菜。',
    ),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

function lowFodmap(): DietSchoolGap[] {
  return [
    DietSchoolGap(
      'fodmap_scope',
      '低 FODMAP 边界',
      DietStatus.INFO,
      '低 FODMAP 是阶段性医疗营养工具，App 不会根据菜名自动判你「违规」。',
      '若在专业指导下执行，请按营养师清单记录耐受；缓解后应扩大食物多样性。',
    ),
  ]
}

/**
 * 没有专属规则时的中性对照：只讲通用膳食结构，且全部用 INFO，不冒充该流派的判断标准。
 */
function generic(f: TagFacts): DietSchoolGap[] {
  return [
    DietSchoolGap(
      'generic_scope',
      '通用对照',
      DietStatus.INFO,
      '该模式暂无专属对照规则，下面只按通用膳食结构给提示。',
      '可在「模式说明」里看它的原则，再自行对照。',
    ),
    need(
      'generic_veg',
      '蔬菜',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG),
      '还没看到蔬菜。',
      '每餐尽量留一份蔬菜。',
      true,
    ),
    need(
      'generic_protein',
      '蛋白',
      f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
      '还没看到明确的蛋白来源。',
      '每餐留一份蛋/肉鱼/豆制品。',
      true,
    ),
    limitSugarFried(f),
  ]
}

function pregnancy(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'protein',
      '优质蛋白',
      f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
      '优质蛋白还不明显。',
      '肉蛋鱼虾豆奶保证做熟；补剂与检查遵产科医嘱。',
    ),
    need(
      'veg_dairy',
      '蔬菜与奶',
      f.any(FoodTag.VEG, FoodTag.DARK_VEG) || f.any(FoodTag.DAIRY),
      '深色蔬菜或奶类还可以再补。',
      '每天争取深色蔬菜 + 奶或酸奶。',
      true,
    ),
    warnIf(
      'alcohol_sugar_fried',
      '油炸/含糖',
      f.any(FoodTag.FRIED, FoodTag.SUGARY_DRINK),
      '出现了油炸或含糖饮料。',
      '孕期更建议少油炸、少含糖饮料，酒精应避免。',
    ),
  ]
}

function glp1(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'protein',
      '蛋白优先',
      f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
      '食欲下降时更容易吃得过素，今天蛋白偏少。',
      '小份也要先吃到蛋白；用药方案只听处方医生。',
    ),
    warnIf(
      'heavy',
      '油腻重口',
      f.any(FoodTag.FRIED, FoodTag.PROCESSED_MEAT),
      '油炸或加工肉可能加重胃肠不适。',
      '用药期间更宜清蒸炖煮、少一次吃太撑。',
    ),
  ]
}

function easternBalanced(f: TagFacts): DietSchoolGap[] {
  return [
    need(
      'veg',
      '时令蔬菜',
      f.any(FoodTag.DARK_VEG, FoodTag.VEG),
      '今天还没记录到蔬菜。',
      '东方膳食讲求「餐餐有蔬菜」：添一盘蒜蓉白灼绿叶菜或当季清炒时蔬，清香又下饭。',
    ),
    need(
      'fish_or_soy',
      '鱼虾/豆制品',
      f.any(FoodTag.FISH, FoodTag.SOY),
      '今天蛋白里还没看到鱼虾或豆制品。',
      '用清蒸鱼、白灼虾、嫩豆腐或无糖豆浆穿插替代一部分红肉，更轻盈贴合江南/东方膳食。',
      true,
    ),
    need(
      'dairy_or_nuts',
      '奶类/坚果',
      f.any(FoodTag.DAIRY, FoodTag.NUTS),
      '还没看到奶类或原味坚果。',
      '加一杯纯奶/无糖酸奶，或一小把原味坚果补足钙和不饱和脂肪。',
      true,
    ),
    preferWholeGrain(f),
    warnIf(
      'salt_pickled',
      '腌制/重口',
      f.any(FoodTag.PICKLED_SALTED),
      '记录里有腌制偏咸食材。',
      '中式菜最容易超隐形钠：用了酱油蚝油就减盐，起锅前再放盐，用香菇番茄葱姜提鲜。',
    ),
    limitProcessed(f),
    limitSugarFried(f),
  ]
}

/** 介绍页可展示的本土化说明。 */
function localizationNote(schoolId: string): string {
  switch (schoolId) {
    case 'eastern_balanced':
      return '本土优势：菜市场日常的当季绿叶菜、菌菇、豆腐、鲈鱼、基围虾、菜籽油/山茶油就是核心食材，无需额外购买进口货，重点是蒸煮快炒、减隐形钠与粗细搭配。'
    case 'mediterranean':
    case 'mind':
    case 'anti_inflammatory':
      return '本土化：橄榄油可用菜籽油、茶油等常见植物油替代；鱼类用国内常见海鱼/河鱼即可，不必强求进口三文鱼。'
    case 'nordic':
      return '本土化：北欧的菜籽油、燕麦、浆果可用国内菜籽油、燕麦片、当季浆果/猕猴桃等替换，看模式不看产地标签。'
    case 'dash':
      return '本土化：控盐优先——少腌菜酱汁；钾来自国内常见蔬果即可，有肾病等限制时遵医嘱。'
    case 'vegetarian_flexitarian':
    case 'flexitarian_detail':
      return '本土化：豆腐、豆浆、蛋奶、毛豆都是顺手的植物蛋白，不必改成西式沙拉才能叫弹性素。'
    case 'low_carb':
    case 'keto':
      return '本土化：主食可换成杂粮少量或蔬菜垫饱；用油用国内常见烹饪油即可，重点是少糖少精制粉。'
    default:
      return '建议用你常吃、好买的食物做等价替换，而不是照搬外文食谱里的小众食材。'
  }
}

/**
 * 用户所选饮食模式与当日餐食的本地对照。
 */
export const DietSchoolFit = {
  DEFAULT_SCHOOL_ID,

  /** 全部可选饮食流派（知识库 DIET_SCHOOL 中可作日常模式的部分，中西流派并存）。 */
  schools(): AdvisorKnowledgeEntry[] {
    const map = new Map(
      AdvisorKnowledgeLibrary.byKind(AdvisorTopicKind.DIET_SCHOOL).map((it) => [it.id, it]),
    )
    return SELECTABLE_IDS.map((id) => map.get(id)).filter(
      (it): it is AdvisorKnowledgeEntry => it !== undefined,
    )
  },

  /** 流派所属风格分组（便于界面按中式/西式/控碳/专项浏览）。 */
  groupOf(schoolId: string): DietSchoolGroup {
    return SCHOOL_GROUPS[schoolId] ?? 'focused'
  },

  /** 流派风格的简短展示标签。 */
  groupLabel(schoolId: string): string {
    switch (SCHOOL_GROUPS[schoolId]) {
      case 'chinese':
        return '中式平衡'
      case 'classic_west':
        return '西式经典'
      case 'carb_rhythm':
        return '控碳与节律'
      default:
        return '专项调理'
    }
  },

  /** 解析任意 DIET_SCHOOL 条目（含不可选的说明条目），用于展示介绍内容。 */
  schoolOrDefault(id: string | null | undefined): AdvisorKnowledgeEntry {
    const raw = id?.trim() ?? ''
    const byId = AdvisorKnowledgeLibrary.byId(raw)
    const chosen = byId !== null && byId.kind === AdvisorTopicKind.DIET_SCHOOL ? byId : null
    return (
      chosen ??
      AdvisorKnowledgeLibrary.byId(DEFAULT_SCHOOL_ID) ??
      this.schools()[0]
    )
  },

  /** 把持久化的 id 归一为可选模式；不在白名单内的一律回落默认。 */
  resolveId(id: string | null | undefined): string {
    const raw = id?.trim() ?? ''
    return SELECTABLE_IDS.includes(raw) ? raw : DEFAULT_SCHOOL_ID
  },

  /**
   * 对照当日餐食。无餐食时只给 INFO，避免空数据吓用户。
   */
  analyzeDay(
    schoolId: string | null | undefined,
    meals: DietMeal[],
    waterMl = 0,
  ): DietSchoolDayReport {
    return this.analyzeDayFor(this.schoolOrDefault(schoolId), meals, waterMl)
  },

  /**
   * 对照指定的知识条目。抽成独立入口，便于单测覆盖「知识库新增条目但还没写专属规则」的兜底路径。
   */
  analyzeDayFor(
    school: AdvisorKnowledgeEntry,
    meals: DietMeal[],
    waterMl = 0,
  ): DietSchoolDayReport {
    const foods = meals.flatMap((it) => it.foods)
    if (foods.length === 0) {
      return DietSchoolDayReport(
        school.id,
        school.title,
        [
          DietSchoolGap(
            'empty',
            '先记一餐',
            DietStatus.INFO,
            `今天还没有食物记录，记一餐后才能看是否贴近「${school.title}」。`,
            '拍照或描述一餐即可；对照只看结构，不要求买齐进口食材。',
          ),
        ],
        [localizationNote(school.id)],
      )
    }

    const tagSets = foods.map(
      (f) => new Set<FoodTag>([...FoodTagger.tags(f.name, f.category), ...f.tagHints]),
    )
    const facts = new TagFacts(tagSets)
    let gaps: DietSchoolGap[]
    switch (school.id) {
      case 'eastern_balanced':
        gaps = easternBalanced(facts)
        break
      case 'mediterranean':
        gaps = mediterranean(facts)
        break
      case 'dash':
        gaps = dash(facts)
        break
      case 'low_carb':
        gaps = lowCarb(facts)
        break
      case 'keto':
        gaps = keto(facts)
        break
      case 'intermittent_fasting':
        gaps = intermittentFasting(meals)
        break
      case 'vegetarian_flexitarian':
      case 'flexitarian_detail':
        gaps = flexitarian(facts)
        break
      case 'high_protein':
        gaps = highProtein(facts, meals)
        break
      case 'anti_inflammatory':
        gaps = antiInflammatory(facts)
        break
      case 'mind':
        gaps = mind(facts)
        break
      case 'nordic':
        gaps = nordic(facts)
        break
      case 'low_fodmap':
        gaps = lowFodmap()
        break
      case 'pregnancy_diet':
        gaps = pregnancy(facts)
        break
      case 'glp1_diet_notes':
        gaps = glp1(facts)
        break
      // 没有专属规则时给中性提示，不借用其他流派的判断标准
      default:
        gaps = generic(facts)
        break
    }

    const withWater = [...gaps, waterHint(waterMl)]
    const notes: string[] = [localizationNote(school.id)]
    if (!RULE_IDS.has(school.id)) {
      notes.push('该模式暂无专属对照规则，仅按通用膳食结构提示。')
    }
    const practice = school.howToPractice.length > 0 ? school.howToPractice[0] : undefined
    if (practice !== undefined) notes.push(`模式提示：${practice}`)
    return DietSchoolDayReport(
      school.id,
      school.title,
      withWater.filter((it) => it.status !== DietStatus.GOOD),
      notes,
    )
  },

  /** 介绍页可展示的本土化说明。 */
  localizationNote,

  /** 返回该饮食流派的典型一餐俯拍餐盘图路径。 */
  imageUrl(schoolId: string): string {
    if (RULE_IDS.has(schoolId)) return `/schools/${schoolId}.jpg`
    return '/schools/balanced.jpg'
  },
}
