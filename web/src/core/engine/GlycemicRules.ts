import { DietStatus, FoodTag, FoodTagger, type DietFood, type DietMeal } from './DietQuality'
import { GlycemicGrade, GlycemicIndex, type GlycemicFood } from './GlycemicIndex'
import { CookingMethod } from './MealNutritionEstimator'

/**
 * 「升糖倾向」维度的本地规则。
 *
 * 思路：先用 GlycemicIndex 把餐食里的食物对到具体的 GI 表项，再叠加 GI 表本身覆盖不到的两件事——
 * 含糖饮料的糖量与吸收速度、甜点的糖油组合。对不上表项的食物不猜数值，只由做法/标签参与油盐维度。
 *
 * 这不是血糖预测：份量、同餐搭配与个人代谢都会改变实际反应，所以结果只用于「同类替换」的比较。
 */

export interface Finding {
  status: DietStatus
  detail: string
  advice: string
}

/** 单餐升糖负担（定性血糖负荷）结果。 */
export interface MealBurden {
  grade: GlycemicGrade | null
  detail: string
}

const ADVICE = '主食换一部分糙米、燕麦或杂豆，先吃菜和蛋白再吃主食；少油炸甜饮，粥别熬太烂。'

/** 阈值：单份高 GI 主食只算留意，一天出现两次高 GI（或高 GI + 中 GI + 甜饮）才提示注意。 */
const WARN_SCORE = 4

interface Hit {
  food: DietFood
  ref: GlycemicFood | null
  tags: Set<FoodTag>
}

function gradeOf(hit: Hit): GlycemicGrade | null {
  return hit.ref ? hit.ref.grade : null
}

function isDrink(hit: Hit): boolean {
  return hit.tags.has(FoodTag.SUGARY_DRINK)
}

function isDessert(hit: Hit): boolean {
  return hit.tags.has(FoodTag.DESSERT)
}

/** 含糖饮料即使 GI 不高，糖多、吸收快，也单独计一分。 */
function sugarLoad(hit: Hit): boolean {
  return isDrink(hit) || (isDessert(hit) && gradeOf(hit) !== GlycemicGrade.HIGH)
}

function tagsOf(food: DietFood): Set<FoodTag> {
  return new Set<FoodTag>([...FoodTagger.tags(food.name, food.category), ...food.tagHints])
}

function assess(meals: DietMeal[]): Finding {
  if (meals.length === 0) {
    return { status: DietStatus.INFO, detail: '今天还没有记录。', advice: ADVICE }
  }
  const hits: Hit[] = meals.flatMap((m) =>
    m.foods.map((f): Hit => ({
      food: f,
      ref: GlycemicIndex.find(f.name),
      tags: tagsOf(f),
    })),
  )
  const refs = hits.flatMap((hit) => (hit.ref ? [{ hit, ref: hit.ref }] : []))
  const score = hits.reduce((sum, hit) => {
    const grade = gradeOf(hit)
    const base = grade === GlycemicGrade.HIGH ? 2 : grade === GlycemicGrade.MEDIUM ? 1 : 0
    return sum + base + (sugarLoad(hit) ? 1 : 0)
  }, 0)
  const status =
    score >= WARN_SCORE ? DietStatus.WARN : score >= 1 ? DietStatus.INFO : DietStatus.GOOD
  return {
    status,
    detail: detail(status, hits, refs, bufferedSameMeal(meals)),
    advice: ADVICE,
  }
}

/** 只认「同一餐」里的蛋白质/蔬菜，避免午餐的青菜给晚餐的米饭背书。 */
function bufferedSameMeal(meals: DietMeal[]): boolean {
  return meals.some((m) => {
    const tags = m.foods.map((it) => tagsOf(it))
    const hasCarb = m.foods.some((it) => {
      const r = GlycemicIndex.find(it.name)
      return r !== null && (r.grade === GlycemicGrade.HIGH || r.grade === GlycemicGrade.MEDIUM)
    })
    const buffer = new Set<FoodTag>([
      FoodTag.VEG,
      FoodTag.DARK_VEG,
      FoodTag.EGG,
      FoodTag.FISH,
      FoodTag.POULTRY,
      FoodTag.RED_MEAT,
      FoodTag.SOY,
      FoodTag.DAIRY,
      FoodTag.NUTS,
    ])
    return hasCarb && tags.some((t) => t.size > 0 && [...t].some((tag) => buffer.has(tag)))
  })
}

function distinctRefs(refs: Array<{ hit: Hit; ref: GlycemicFood }>): Array<{ hit: Hit; ref: GlycemicFood }> {
  const seen = new Set<string>()
  return refs.filter(({ ref }) => {
    if (seen.has(ref.id)) return false
    seen.add(ref.id)
    return true
  })
}

function names(refs: Array<{ hit: Hit; ref: GlycemicFood }>): string {
  return refs
    .slice(0, 2)
    .map(({ hit, ref }) => {
      const trimmed = hit.food.name.trim()
      const label = trimmed === '' ? ref.name : trimmed
      return `${label}（GI ${GlycemicIndex.formatGi(ref.gi)}）`
    })
    .join('、')
}

function hasHeavyCooking(hits: Hit[]): boolean {
  return hits.some((hit) => {
    const cooking = CookingMethod.fromKey(hit.food.cooking)
    return cooking === CookingMethod.DEEP_FRIED || cooking === CookingMethod.BRAISED
  })
}

function detail(
  status: DietStatus,
  hits: Hit[],
  refs: Array<{ hit: Hit; ref: GlycemicFood }>,
  buffered: boolean,
): string {
  const high = distinctRefs(refs.filter((it) => it.ref.grade === GlycemicGrade.HIGH))
  const medium = distinctRefs(refs.filter((it) => it.ref.grade === GlycemicGrade.MEDIUM))
  const low = distinctRefs(refs.filter((it) => it.ref.grade === GlycemicGrade.LOW))
  const noted = distinctRefs([...high, ...medium])

  if (noted.length === 0) {
    if (hits.some((hit) => sugarLoad(hit))) {
      // 可乐、甜点这类 GI 不高但糖量/吸收速度不低的情况，单独说清楚，避免「低 GI 就能多喝」。
      return '含糖饮料或甜点 GI 未必高，但糖多、吸收快，仍算升糖负担。'
    }
    if (low.length === 0) return '今天没有记录到明显的主食、水果或含糖饮料。'
    return `记录到的主食或水果多为低 GI：${names(low)}。`
  }

  const head =
    status === DietStatus.WARN
      ? `今天高 GI 食物偏多：${names(noted)}，加起来负担不小。`
      : `偏高的有${names(noted)}。`
  const tail = hasHeavyCooking(hits)
    ? '做法偏油炸/红烧，脂肪会拖慢消化，但热量更高。'
    : buffered
      ? '同餐有蛋白质或蔬菜，通常比单吃主食稳一些。'
      : ''
  return head + tail
}

/**
 * 单餐负担：GI 说明「升多快」，这一餐吃进去的碳水说明「升多少」。
 * 用 GI × 可利用碳水 ÷ 100 得到血糖负荷的量级，只映射成低/中/高三档，不显示精确数字。
 * 碳水缺失或对不上 GI 表时返回 GlycemicGrade 为 null 的结果，不猜。
 */
function mealBurden(foods: DietFood[], carbsG: number | null): MealBurden {
  if (foods.length === 0) return { grade: null, detail: '这一餐没有记录食物。' }
  const carbs = carbsG !== null && Number.isFinite(carbsG) && carbsG > 0.0 ? carbsG : null
  if (carbs === null) {
    return { grade: null, detail: '这一餐的碳水还估不出来，暂时无法判断负担。' }
  }
  const seen = new Set<string>()
  const refs: Array<{ ref: GlycemicFood; tags: Set<FoodTag> }> = []
  for (const f of foods) {
    const ref = GlycemicIndex.find(f.name)
    if (!ref || seen.has(ref.id)) continue
    seen.add(ref.id)
    refs.push({ ref, tags: tagsOf(f) })
  }
  if (refs.length === 0) {
    return { grade: null, detail: '这一餐的食物不在 GI 参考表里，换一种说法或补查后再看。' }
  }

  const avgGi = refs.reduce((sum, it) => sum + it.ref.gi, 0) / refs.length
  const load = (avgGi * carbs) / 100.0
  const grade =
    load <= 10.0
      ? GlycemicGrade.LOW
      : load <= 19.0
        ? GlycemicGrade.MEDIUM
        : GlycemicGrade.HIGH
  const band = grade === GlycemicGrade.LOW ? '低' : grade === GlycemicGrade.MEDIUM ? '中' : '高'
  const tail = grade === GlycemicGrade.HIGH ? '；主食减半或换一部分粗粮会更稳' : ''
  return {
    grade,
    detail: `按碳水约 ${Math.trunc(carbs)} g、参考 GI ${Math.trunc(avgGi)} 估算，这一餐升糖负担${band}${tail}。`,
  }
}

export const GlycemicRules = { ADVICE, assess, mealBurden }
