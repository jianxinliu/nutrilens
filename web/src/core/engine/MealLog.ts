import { MealFoodsData } from './MealFoodsData'

/** Approximate nutrition per 100 g of edible portion. Values are estimates, not clinical or authoritative measurements. */
export class FoodNutrition {
  readonly kcal: number
  readonly protein: number
  readonly fat: number
  readonly carbs: number
  readonly fiber: number
  readonly sodium: number

  constructor(kcal: number, protein: number, fat: number, carbs: number, fiber: number, sodium: number) {
    const values = [kcal, protein, fat, carbs, fiber, sodium]
    if (!values.every((value) => Number.isFinite(value) && value >= 0.0)) {
      throw new Error('Nutrition values must be finite and non-negative')
    }
    this.kcal = kcal
    this.protein = protein
    this.fat = fat
    this.carbs = carbs
    this.fiber = fiber
    this.sodium = sodium
  }

  plus(other: FoodNutrition): FoodNutrition {
    return new FoodNutrition(
      this.kcal + other.kcal,
      this.protein + other.protein,
      this.fat + other.fat,
      this.carbs + other.carbs,
      this.fiber + other.fiber,
      this.sodium + other.sodium
    )
  }

  times(factor: number): FoodNutrition {
    if (!Number.isFinite(factor) || factor < 0.0) {
      throw new Error('Nutrition scale must be finite and non-negative')
    }
    return new FoodNutrition(
      this.kcal * factor,
      this.protein * factor,
      this.fat * factor,
      this.carbs * factor,
      this.fiber * factor,
      this.sodium * factor
    )
  }

  static readonly ZERO = new FoodNutrition(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
}

export enum PortionTier {
  SMALL = 'SMALL',
  MEDIUM = 'MEDIUM',
  LARGE = 'LARGE'
}

/** Kotlin `PortionTier.factor` 的对照；TypeScript 枚举成员本身无法携带实例属性。 */
export const PORTION_TIER_FACTOR: Readonly<Record<PortionTier, number>> = {
  [PortionTier.SMALL]: 0.6,
  [PortionTier.MEDIUM]: 1.0,
  [PortionTier.LARGE]: 1.5
}

export class MealFood {
  readonly id: string
  readonly name: string
  readonly aliases: string[]
  readonly category: string
  /** Reference serving size used as the medium portion, in grams. */
  readonly baseGrams: number
  readonly per100g: FoodNutrition

  constructor(
    id: string,
    name: string,
    aliases: string[],
    category: string,
    baseGrams: number,
    per100g: FoodNutrition
  ) {
    if (id.trim().length === 0 || name.trim().length === 0) {
      throw new Error('Food id and name must not be blank')
    }
    if (!Number.isFinite(baseGrams) || baseGrams <= 0.0) {
      throw new Error('Base portion must be finite and positive')
    }
    this.id = id
    this.name = name
    this.aliases = aliases
    this.category = category
    this.baseGrams = baseGrams
    this.per100g = per100g
  }
}

export interface MealFoodMatch {
  food: MealFood
  matchedText: string
  score: number
}

export interface MealItem {
  foodId: string
  portion?: PortionTier
  /** 明确的克数（用户给了重量或能按碗量估算时），优先于档位。 */
  grams?: number | null
}

export interface MealNutritionTotal {
  nutrition: FoodNutrition
  itemCount: number
  unknownFoodIds: string[]
}

const NAME_PUNCTUATION = '，。；：、,.!?！？()（）[]【】-_/·'

function normalize(text: string): string {
  return [...text.toLowerCase()]
    .filter((char) => !/\s/.test(char) && !NAME_PUNCTUATION.includes(char))
    .join('')
}

function compareText(a: string, b: string): number {
  if (a < b) return -1
  if (a > b) return 1
  return 0
}

function nutritionFor(food: MealFood, portion: PortionTier, grams: number | null = null): FoodNutrition {
  const actual = grams !== null && grams > 0.0 ? grams : food.baseGrams * PORTION_TIER_FACTOR[portion]
  return food.per100g.times(actual / 100.0)
}

let foodsById: Map<string, MealFood> | null = null

function catalogById(): Map<string, MealFood> {
  if (foodsById === null) {
    foodsById = new Map(MealFoodsData.foods.map((food) => [food.id, food]))
  }
  return foodsById
}

/** Pure matching, portion scaling and meal aggregation helpers. */
export const MealLog = {
  get foods(): MealFood[] {
    return MealFoodsData.foods
  },

  resolveFood(id: string, foods?: MealFood[]): MealFood | null {
    if (foods === undefined) return catalogById().get(id) ?? null
    return foods.find((food) => food.id === id) ?? null
  },

  /** Exact name/alias matches rank first, followed by prefix and contained-name matches. */
  matchFoods(query: string, limit = 10, foods: MealFood[] = MealFoodsData.foods): MealFoodMatch[] {
    if (query.trim().length === 0 || limit <= 0) return []
    const q = normalize(query)
    const matches: MealFoodMatch[] = []
    for (const food of foods) {
      const candidates = [food.name, ...food.aliases]
        .map((candidate) => normalize(candidate))
        .filter((candidate) => candidate.length > 0)
      let best: { score: number; candidate: string } | null = null
      for (const candidate of candidates) {
        let score: number | null = null
        if (candidate === q) score = 100
        else if (candidate.startsWith(q) || q.startsWith(candidate)) score = 70
        else if (candidate.includes(q) || q.includes(candidate)) score = 40
        if (score !== null && (best === null || score > best.score)) {
          best = { score, candidate }
        }
      }
      if (best !== null) {
        matches.push({ food, matchedText: best.candidate, score: best.score })
      }
    }
    matches.sort((a, b) => b.score - a.score || compareText(a.food.name, b.food.name))
    return matches.slice(0, limit)
  },

  nutritionFor,

  /** Unknown ids are reported and excluded from totals; callers can present them for correction. */
  total(items: MealItem[], catalog: MealFood[] = MealFoodsData.foods): MealNutritionTotal {
    const byId = new Map<string, MealFood>()
    for (const food of catalog) byId.set(food.id, food)
    let nutrition = FoodNutrition.ZERO
    const unknown: string[] = []
    let counted = 0
    for (const item of items) {
      const food = byId.get(item.foodId)
      if (food === undefined) {
        unknown.push(item.foodId)
      } else {
        nutrition = nutrition.plus(nutritionFor(food, item.portion ?? PortionTier.MEDIUM, item.grams ?? null))
        counted++
      }
    }
    return { nutrition, itemCount: counted, unknownFoodIds: unknown }
  }
}

export enum ProfileSex {
  MALE = 'MALE',
  FEMALE = 'FEMALE'
}

export enum ActivityLevel {
  SEDENTARY = 'SEDENTARY',
  LIGHT = 'LIGHT',
  MODERATE = 'MODERATE',
  HIGH = 'HIGH',
  VERY_HIGH = 'VERY_HIGH'
}

/** Kotlin `ActivityLevel.multiplier` 的对照。 */
export const ACTIVITY_LEVEL_MULTIPLIER: Readonly<Record<ActivityLevel, number>> = {
  [ActivityLevel.SEDENTARY]: 1.2,
  [ActivityLevel.LIGHT]: 1.375,
  [ActivityLevel.MODERATE]: 1.55,
  [ActivityLevel.HIGH]: 1.725,
  [ActivityLevel.VERY_HIGH]: 1.9
}

export enum NutritionGoal {
  MAINTAIN = 'MAINTAIN',
  LOSE_WEIGHT = 'LOSE_WEIGHT',
  GAIN_WEIGHT = 'GAIN_WEIGHT'
}

export interface MealProfile {
  ageYears: number | null
  sex: ProfileSex | null
  heightCm: number | null
  weightKg: number | null
  activityLevel: ActivityLevel | null
  goal: NutritionGoal | null
}

export interface DailyNutritionTarget {
  kcal: number
  proteinGrams: number
  fatGrams: number
  carbsGrams: number
  fiberGrams: number
  sodiumMg: number
}

function containsAny(text: string, needles: string[]): boolean {
  const lowered = text.toLowerCase()
  return needles.some((needle) => lowered.includes(needle.toLowerCase()))
}

export const MealProfileExtractor = {
  /** Parses explicit profile facts in Chinese or simple English; absent or implausible facts remain null. */
  extract(text: string): MealProfile {
    const ageMatch = /(?:年龄\s*[:：]?\s*|\b)(\d{1,3})\s*(?:岁|years?\s*old)/i.exec(text)
    const parsedAge = ageMatch === null ? null : Number.parseInt(ageMatch[1], 10)
    const ageYears =
      parsedAge !== null && Number.isFinite(parsedAge) && parsedAge >= 1 && parsedAge <= 120 ? parsedAge : null

    const heightMatch = /(?:身高\s*[:：]?\s*)(\d{2,3}(?:\.\d+)?)\s*(?:cm|厘米)?/i.exec(text)
    const parsedHeight = heightMatch === null ? null : Number.parseFloat(heightMatch[1])
    const heightCm =
      parsedHeight !== null && Number.isFinite(parsedHeight) && parsedHeight >= 100.0 && parsedHeight <= 250.0
        ? parsedHeight
        : null

    const weightMatch = /(?:体重\s*[:：]?\s*)(\d{2,3}(?:\.\d+)?)\s*(?:kg|公斤|千克)?/i.exec(text)
    const parsedWeight = weightMatch === null ? null : Number.parseFloat(weightMatch[1])
    const weightKg =
      parsedWeight !== null && Number.isFinite(parsedWeight) && parsedWeight >= 25.0 && parsedWeight <= 350.0
        ? parsedWeight
        : null

    let sex: ProfileSex | null = null
    if (containsAny(text, ['女性', '女', 'female', 'woman'])) sex = ProfileSex.FEMALE
    else if (containsAny(text, ['男性', '男', 'male', 'man'])) sex = ProfileSex.MALE

    let activityLevel: ActivityLevel | null = null
    if (containsAny(text, ['高强度', '体力劳动', '每天剧烈运动', 'very active'])) {
      activityLevel = ActivityLevel.VERY_HIGH
    } else if (containsAny(text, ['高活动', '高活动量', '剧烈运动', 'high activity'])) {
      activityLevel = ActivityLevel.HIGH
    } else if (containsAny(text, ['中等活动', '适度运动', '每周运动', 'moderately active'])) {
      activityLevel = ActivityLevel.MODERATE
    } else if (containsAny(text, ['轻度活动', '轻度运动', '偶尔运动', 'lightly active'])) {
      activityLevel = ActivityLevel.LIGHT
    } else if (containsAny(text, ['久坐', '少运动', '不运动', 'sedentary'])) {
      activityLevel = ActivityLevel.SEDENTARY
    }

    let goal: NutritionGoal | null = null
    if (containsAny(text, ['减脂', '减重', '减肥', 'lose weight', 'weight loss'])) {
      goal = NutritionGoal.LOSE_WEIGHT
    } else if (containsAny(text, ['增肌', '增重', 'gain weight', 'muscle gain'])) {
      goal = NutritionGoal.GAIN_WEIGHT
    } else if (containsAny(text, ['维持体重', '保持体重', '维持', 'maintain weight'])) {
      goal = NutritionGoal.MAINTAIN
    }

    return { ageYears, sex, heightCm, weightKg, activityLevel, goal }
  }
}

export const DailyNutritionTargets = {
  /** Mifflin–St Jeor estimate; no target is returned for incomplete profiles or people under 18. */
  calculate(profile: MealProfile): DailyNutritionTarget | null {
    const age = profile.ageYears
    if (age === null || age < 18 || age > 120) return null

    const sex = profile.sex
    if (sex === null) return null

    const height = profile.heightCm
    if (height === null || !Number.isFinite(height) || height < 100.0 || height > 250.0) return null

    const weight = profile.weightKg
    if (weight === null || !Number.isFinite(weight) || weight < 25.0 || weight > 350.0) return null

    const bmr = 10.0 * weight + 6.25 * height - 5.0 * age + (sex === ProfileSex.MALE ? 5.0 : -161.0)
    const maintenance = bmr * ACTIVITY_LEVEL_MULTIPLIER[profile.activityLevel ?? ActivityLevel.SEDENTARY]
    let kcal: number
    switch (profile.goal) {
      case NutritionGoal.LOSE_WEIGHT:
        kcal = maintenance * 0.85
        break
      case NutritionGoal.GAIN_WEIGHT:
        kcal = maintenance * 1.10
        break
      default:
        kcal = maintenance
        break
    }
    kcal = Math.max(kcal, 1200.0)
    return {
      kcal,
      proteinGrams: (kcal * 0.20) / 4.0,
      fatGrams: (kcal * 0.30) / 9.0,
      carbsGrams: (kcal * 0.50) / 4.0,
      fiberGrams: 25.0,
      sodiumMg: 2000.0
    }
  },

  fromText(profileText: string): DailyNutritionTarget | null {
    return DailyNutritionTargets.calculate(MealProfileExtractor.extract(profileText))
  }
}
