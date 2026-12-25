/* [INPUT]: 依赖 ./DietQuality（DietDayReport、DietStatus、DietQuality）、./SeasonalVegetables（SeasonalVegetables）、./MealLog（DailyNutritionTarget、FoodNutrition） */
/* [OUTPUT]: 导出 MealDecisionScene、FlavorMealIdea、CravingPreset、PreMealPromptInput、FlavorAndDecision（4 场景美味下一餐推荐、中式风味技巧、解馋救场方案与餐前决策 AI 提问构造器） */
/* [POS]: core/engine 的「健康且美味 + 餐前决策」引擎，让下一餐建议脱离寡淡水煮模板，并支撑首页/饮食页「餐前帮我选」弹层 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

import { DietQuality, DietStatus, type DietDayReport } from './DietQuality'
import type { DailyNutritionTarget, FoodNutrition } from './MealLog'
import { SeasonalVegetables } from './SeasonalVegetables'

export type MealDecisionScene = 'home_cook' | 'takeout' | 'canteen' | 'craving'

export interface SceneTabSpec {
  readonly id: MealDecisionScene
  readonly label: string
  readonly shortHint: string
}

export const MEAL_DECISION_SCENES: readonly SceneTabSpec[] = [
  { id: 'home_cook', label: '在家快手', shortHint: '15 分钟热菜，少油也香' },
  { id: 'takeout', label: '点外卖', shortHint: '照抄不踩雷的点单法' },
  { id: 'canteen', label: '食堂/堂食', shortHint: '打菜顺序与选菜技巧' },
  { id: 'craving', label: '想解馋', shortHint: '吃爽但帮下一顿托底' },
]

export interface FlavorMealIdea {
  readonly scene: MealDecisionScene
  readonly sceneLabel: string
  /** 具体有烟火气的搭配菜单。 */
  readonly menu: string
  /** 一句中式风味技巧（如何减盐减油依然好吃）。 */
  readonly flavorTip: string
  /** 本月顺手可搭的当季菜名。 */
  readonly seasonalVegs: readonly string[]
}

export interface CravingPreset {
  readonly id: string
  readonly label: string
  readonly howToOrder: string
  readonly balanceTip: string
}

export const CRAVING_PRESETS: readonly CravingPreset[] = [
  {
    id: 'hotpot',
    label: '火锅',
    howToOrder: '选清汤/番茄/菌汤/骨汤底（鸳鸯锅清汤涮菜）；先涮绿叶菜和菌菇垫底，再涮虾滑、鲜牛肉、冻豆腐；蘸料换「蒜泥 + 香醋 + 小米辣 + 少许香油」比纯麻酱油碟轻一半。',
    balanceTip: '饮料换无糖茶或气泡水；下一顿清淡蒸煮补深色菜，不熬夜多喝温水。',
  },
  {
    id: 'bbq',
    label: '烧烤',
    howToOrder: '肉串选瘦牛肉、鸡脆骨、鲜虾、生蚝扇贝，避开刷厚糖浆和烤肥肠/烤五花连串；一定要配烤茄子/烤口蘑/烤青椒/拍黄瓜解腻增纤维。',
    balanceTip: '烤焦发黑处拨掉不吃；配无糖茶或柠檬水，不和含糖碳酸饮料叠加。',
  },
  {
    id: 'malatang',
    label: '麻辣烫/冒菜',
    howToOrder: '选骨汤或番茄清汤底、麻酱减半多加醋和蒜泥；夹 3 份绿叶菜/菌菇 + 2 份豆腐/虾滑/牛肉/鹌鹑蛋 + 1 份玉米/红薯粉/荞麦面，少拿淀粉丸子和油炸面筋。',
    balanceTip: '汤底盐和油集中，只吃菜肉不喝汤，整碗立马变身优质平衡餐。',
  },
  {
    id: 'milktea',
    label: '奶茶/甜饮',
    howToOrder: '选真茶+真鲜奶基底（避开植脂末/奶精）、三分糖或不额外加糖、去掉芝士奶盖与双份糖浆小料，可选少量纯茶冻/芋圆解馋。',
    balanceTip: '放在饭后或下午喝，当天正餐主食少吃几口，晚上清淡收口，偶尔一杯完全没压力。',
  },
  {
    id: 'heavy_chinese',
    label: '川湘菜/红烧',
    howToOrder: '硬菜点 1 道过瘾的（如水煮鱼/红烧肉/毛血旺），另 2 道配清炒时蔬或白灼青菜 + 菌菇豆腐汤；重油菜夹出来在清汤或热水碗里轻涮一下油汁。',
    balanceTip: '按「先菜 → 再肉 → 最后米饭」顺序吃，别拿重油菜汤拌整碗白米饭。',
  },
  {
    id: 'dessert',
    label: '蛋糕/甜品',
    howToOrder: '和朋友分半块，或选黑巧/酸奶杯/鲜果为主的款，少选起酥层层叠的人造奶油甜点；配一杯无糖美式或乌龙茶解腻。',
    balanceTip: '紧接着正餐后少量吃比空腹单吃血糖稳得多；本周其余几天把甜食频次拉疏即可。',
  },
]

const FLAVOR_TIPS = {
  umami: '提鲜减盐：用番茄、香菇、口蘑或少量虾皮出鲜，出锅前再放盐，盐减 1/3 咸度体感几乎不变。',
  blanch: '省油脆嫩：绿叶菜滴几滴油沸水焯 30 秒再蒜蓉快炒或白灼淋热炝葱丝，吸油少一半且更翠绿。',
  aroma: '以香代油：起锅淋几滴芝麻油、花椒油或撒白胡椒/葱花，香气瞬间拉满，不用靠厚底油。',
  acid: '酸香解腻：陈醋、米醋或柠檬汁能放大咸鲜味、同时略微平缓餐后血糖上升。',
  order: '稳糖顺口：同一桌菜按「先吃几口蔬菜 → 再吃肉蛋豆 → 最后吃主食」，饭后明显不那么犯困。',
}

export interface PreMealPromptInput {
  readonly mode: 'menu_photo' | 'fridge' | 'craving' | 'family'
  readonly mealLabel: string
  readonly ingredientsText?: string
  readonly cravingId?: string
  readonly familyNote?: string
  readonly seasonalVegs?: readonly string[]
  readonly gapSummary?: string
}

export const FlavorAndDecision = {
  /** 根据今日结构缺口、余量、流派与当前月份，输出 4 种真实场景的好吃方案（纯本地，零网络）。 */
  ideasForNextMeal(options: {
    report: DietDayReport
    consumed?: FoodNutrition | null
    target?: DailyNutritionTarget | null
    schoolId?: string | null
    isVegetarian?: boolean
    nowMillis?: number
    month?: number
    eatenNames?: Iterable<string>
  }): Record<MealDecisionScene, FlavorMealIdea> {
    const month = options.month ?? SeasonalVegetables.currentMonth(options.nowMillis ?? Date.now())
    const seasonalPicks = SeasonalVegetables.recommendForMeal({
      month,
      eatenNames: options.eatenNames,
      needDarkVeg: true,
      limit: 2,
    }).map((v) => v.name)
    const vegText = seasonalPicks.length > 0 ? seasonalPicks.join('或') : '西兰花/油麦菜'

    const warnIds = new Set(options.report.dimensions.filter((d) => d.status === DietStatus.WARN).map((d) => d.id))
    const heavyOilSalt = warnIds.has(DietQuality.ID_OIL_SALT)
    const highGlycemic = warnIds.has(DietQuality.ID_GLYCEMIC)
    const isLowCarb = options.schoolId === 'keto' || options.schoolId === 'low_carb'
    const isVeg = Boolean(options.isVegetarian || options.schoolId === 'vegetarian_flexitarian')
    const tightBudget =
      options.target != null &&
      options.consumed != null &&
      options.consumed.kcal > 0 &&
      options.target.kcal - options.consumed.kcal < 450

    const homeCookMenu = isVeg
      ? isLowCarb
        ? `香菇煎嫩豆腐 + 蒜蓉白灼${vegText} + 番茄滑蛋汤`
        : `番茄口蘑焖豆腐 + 蒜蓉清炒${vegText} + 小半碗二米杂粮饭`
      : heavyOilSalt || tightBudget
        ? isLowCarb
          ? `姜葱清蒸鲈鱼/白灼虾 + 蒜蓉白灼${vegText} + 菌菇豆腐汤`
          : `番茄虾仁滑蛋 + 蒜蓉白灼${vegText} + 半碗杂粮饭或蒸红薯`
        : isLowCarb
          ? `黑椒口蘑煎鸡腿肉/牛柳 + 清炒${vegText} + 嫩豆腐味噌/紫菜汤`
          : `葱姜滑鸡/番茄炖牛腩 + 蒜蓉${vegText} + 七三软杂粮饭`

    const takeoutMenu = isVeg
      ? `菌菇番茄锅麻辣烫（多拿${vegText}、冻豆腐、鲜腐竹、鹌鹑蛋，麻酱减半加醋）或清炒双蔬豆干套餐`
      : heavyOilSalt
        ? `潮汕鲜牛肉粿条/清汤鸡丝面（汤喝一半、加份白灼青菜）或清蒸鱼/白切鸡套餐（姜葱蘸料单放）`
        : isLowCarb
          ? `烤鸡腿/酱牛肉温沙拉配油醋汁，或骨汤麻辣烫（多拿绿叶菜、牛肉卷、虾滑、豆腐，不喝汤）`
          : `白切鸡/卤牛肉/蒸鱼套餐 + 单点一份白灼绿叶菜（备注少油酱汁分装），米饭吃六七分`

    const canteenMenu = isVeg
      ? `打 2 份非油炸素菜（优先${vegText}、菌菇、凉拌木耳）+ 1 份家常豆腐/番茄炒蛋 + 半份粗粮/玉米`
      : `两素一荤铁律：选 1 份深色绿叶菜 + 1 份菌菇/豆腐 + 1 份非裹粉油炸的肉鱼（如白切、清炖、滑炒），重油菜夹出沥汤，先菜后肉最后吃饭`

    const cravingMenu = highGlycemic
      ? `想吃重口选「清汤/番茄底火锅或烧烤」：多点绿叶菜、菌菇、鲜牛肉、虾，饮料换无糖茶；主食和甜饮别同时叠加`
      : `想解馋就去吃一顿喜欢的（火锅/麻辣烫/川菜/奶茶选三分糖鲜奶），核心是不吃撑、不连吃两天，把油碟换成蒜泥香醋小米辣，下一顿蒸煮蔬果托底`

    return {
      home_cook: {
        scene: 'home_cook',
        sceneLabel: '在家快手',
        menu: homeCookMenu,
        flavorTip: heavyOilSalt ? FLAVOR_TIPS.umami : FLAVOR_TIPS.blanch,
        seasonalVegs: seasonalPicks,
      },
      takeout: {
        scene: 'takeout',
        sceneLabel: '点外卖',
        menu: takeoutMenu,
        flavorTip: highGlycemic ? FLAVOR_TIPS.order : FLAVOR_TIPS.acid,
        seasonalVegs: seasonalPicks,
      },
      canteen: {
        scene: 'canteen',
        sceneLabel: '食堂/堂食',
        menu: canteenMenu,
        flavorTip: FLAVOR_TIPS.order,
        seasonalVegs: seasonalPicks,
      },
      craving: {
        scene: 'craving',
        sceneLabel: '想解馋',
        menu: cravingMenu,
        flavorTip: FLAVOR_TIPS.aroma,
        seasonalVegs: seasonalPicks,
      },
    }
  },

  /** 构造「餐前帮我选」发给 AI 顾问的精准提示语。 */
  buildPreMealPrompt(input: PreMealPromptInput): string {
    const seasonalLine =
      input.seasonalVegs && input.seasonalVegs.length > 0
        ? `当下应季蔬菜参考：${input.seasonalVegs.join('、')}。`
        : ''
    const gapLine = input.gapSummary && input.gapSummary.trim() !== '' ? `今日已记录结构：${input.gapSummary.trim()}。` : ''
    const familyLine = input.familyNote && input.familyNote.trim() !== '' ? `同桌家人情况：${input.familyNote.trim()}。` : ''

    if (input.mode === 'menu_photo') {
      return (
        `这是我准备点单的菜单/外卖页面，帮我规划${input.mealLabel}怎么点最合适：既要好吃满足，又要贴合我的健康目标和今日结构。` +
        `${gapLine}${familyLine}请直接给 1 套推荐点单组合 + 1 句避坑或吃法顺序建议。`
      )
    }
    if (input.mode === 'fridge') {
      const items = (input.ingredientsText ?? '').trim() || '家里常见蔬菜、鸡蛋和豆腐'
      return (
        `我冰箱/厨房现在有：${items}。请帮我用这些食材设计 ${input.mealLabel} 的 2 个 15 分钟快手家常搭法，` +
        `要求少油少盐但下饭好吃（给 1 句提鲜/烹饪小技巧）。${gapLine}${seasonalLine}${familyLine}`
      )
    }
    if (input.mode === 'craving') {
      const preset = CRAVING_PRESETS.find((p) => p.id === input.cravingId)
      const target = preset?.label ?? (input.ingredientsText?.trim() || '重口大餐/甜食')
      return (
        `我${input.mealLabel}特别想解馋吃「${target}」。我认同什么都可以偶尔吃、不养成高频习惯的理念，` +
        `请直接告诉我：1）怎么点/选最爽又相对稳；2）配什么菜或蘸料能减负担；3）下一顿怎么轻松托底。${gapLine}`
      )
    }
    // family
    const note = (input.familyNote ?? input.ingredientsText ?? '').trim() || '一家老小同桌吃饭，有人控盐控糖、有人需要补蛋白'
    return (
      `今晚一家人同桌吃${input.mealLabel}，成员需求不同（${note}）。请给一套「一锅同源、微调分吃」的中式家常菜单（2–3 菜 1 汤 + 主食），` +
      `说明怎么通过先盛出/蘸料分开/主食混搭让全家都能吃得香、吃得对。${seasonalLine}`
    )
  },
}
