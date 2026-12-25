/* [INPUT]: 依赖 ./BodyMetrics、./MealLog、./DietWeek、./FoodFrequencyGuard、./MealCompanion、./SeasonalVegetables */
/* [OUTPUT]: 导出 UserHealthProfile、HealthGoalId、BodyMetricTrendSummary、WeeklyMicroExperiment、HealthProfile（档案编码/解码、最新体重联动每日目标、身体指标趋势摘要、AI 档案摘要与每周微实验建议） */
/* [POS]: core/engine 的「个人与家庭档案 → 身体指标 → 每日目标 → 周报微实验」闭环引擎，彻底打通数据孤岛 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

import { BodyMetricKind, BodyMetrics, type BodyMetricReading } from './BodyMetrics'
import type { DietWeekReport } from './DietWeek'
import type { FoodFrequencyReport } from './FoodFrequencyGuard'
import type { PersonalPattern } from './MealCompanion'
import {
  ActivityLevel,
  DailyNutritionTargets,
  MealProfileExtractor,
  NutritionGoal,
  ProfileSex,
  type DailyNutritionTarget,
  type MealProfile,
} from './MealLog'
import { SeasonalVegetables } from './SeasonalVegetables'

export type HealthGoalId =
  | 'balanced'
  | 'lose_fat'
  | 'gain_muscle'
  | 'blood_sugar'
  | 'blood_pressure'
  | 'gut_comfort'
  | 'pregnancy'

export interface HealthGoalOption {
  readonly id: HealthGoalId
  readonly label: string
  readonly shortHint: string
  readonly nutritionGoal: NutritionGoal
}

export const HEALTH_GOAL_OPTIONS: readonly HealthGoalOption[] = [
  { id: 'balanced', label: '均衡精力好', shortHint: '吃得多样、健康且美味', nutritionGoal: NutritionGoal.MAINTAIN },
  { id: 'lose_fat', label: '减脂不掉肌', shortHint: '温和热量缺口 + 够蛋白', nutritionGoal: NutritionGoal.LOSE_WEIGHT },
  { id: 'gain_muscle', label: '增肌提体力', shortHint: '略增能量 + 高品质蛋白', nutritionGoal: NutritionGoal.GAIN_WEIGHT },
  { id: 'blood_sugar', label: '稳餐后血糖', shortHint: '粗细搭配 + 先菜后饭', nutritionGoal: NutritionGoal.MAINTAIN },
  { id: 'blood_pressure', label: '控压减隐形钠', shortHint: '少盐提鲜 + 蔬果充足', nutritionGoal: NutritionGoal.MAINTAIN },
  { id: 'gut_comfort', label: '调脾胃更舒服', shortHint: '温热规律、少刺激生冷', nutritionGoal: NutritionGoal.MAINTAIN },
  { id: 'pregnancy', label: '备孕/孕哺期', shortHint: '营养充足 + 严守食安', nutritionGoal: NutritionGoal.MAINTAIN },
]

export const ACTIVITY_OPTIONS: ReadonlyArray<{ id: ActivityLevel; label: string }> = [
  { id: ActivityLevel.SEDENTARY, label: '久坐为主' },
  { id: ActivityLevel.LIGHT, label: '轻度活动（每周 1–2 次）' },
  { id: ActivityLevel.MODERATE, label: '适度运动（每周 3–4 次）' },
  { id: ActivityLevel.HIGH, label: '高频运动（每周 5 次+）' },
]

export interface UserHealthProfile {
  readonly sex: ProfileSex | null
  readonly ageYears: number | null
  readonly heightCm: number | null
  readonly weightKg: number | null
  readonly activityLevel: ActivityLevel | null
  readonly primaryGoal: HealthGoalId
  /** 个人口味或常吃地域偏好，如「江浙清淡」「喜辣爱吃热菜」。 */
  readonly tastePreference: string
  /** 家人同桌饮食约束，如「爸控盐控糖，娃不吃辣」。 */
  readonly familyNote: string
}

export interface BodyMetricTrendSummary {
  readonly kind: BodyMetricKind
  readonly label: string
  readonly latestText: string
  readonly latestAt: number
  readonly changeText: string | null
  readonly interpretText: string
  readonly count: number
}

export interface WeeklyMicroExperiment {
  readonly id: string
  readonly title: string
  readonly action: string
  readonly why: string
  readonly targetDays: number
}

export interface WeeklyExperimentProgress {
  readonly experimentId: string
  readonly doneDateKeys: readonly string[]
}

export const DEFAULT_HEALTH_PROFILE: UserHealthProfile = {
  sex: null,
  ageYears: null,
  heightCm: null,
  weightKg: null,
  activityLevel: null,
  primaryGoal: 'balanced',
  tastePreference: '',
  familyNote: '',
}

export interface BodyMetricLike {
  readonly id: number
  readonly kind: string
  readonly value: number
  readonly second: number | null
  readonly at: number
  readonly note: string
}

function normalizeReadings(readings: readonly BodyMetricLike[]): BodyMetricReading[] {
  const out: BodyMetricReading[] = []
  for (const r of readings) {
    const kind = BodyMetricKind.fromKey(r.kind)
    if (kind === null) continue
    out.push({ id: r.id, kind, value: r.value, second: r.second, at: r.at, note: r.note })
  }
  return out
}

function goalOptionOf(id: string | null | undefined): HealthGoalOption {
  return HEALTH_GOAL_OPTIONS.find((g) => g.id === id) ?? HEALTH_GOAL_OPTIONS[0]!
}

function finiteInRange(v: unknown, min: number, max: number): number | null {
  if (typeof v !== 'number' || !Number.isFinite(v)) return null
  return v >= min && v <= max ? v : null
}

function formatMetricValue(reading: BodyMetricReading): string {
  const unit = BodyMetricKind.unit(reading.kind)
  if (reading.kind === BodyMetricKind.BLOOD_PRESSURE) {
    return `${Math.round(reading.value)}/${Math.round(reading.second ?? 0)} ${unit}`
  }
  const num = Number.isInteger(reading.value) ? String(reading.value) : reading.value.toFixed(1)
  return `${num} ${unit}`
}

export const HealthProfile = {
  empty(): UserHealthProfile {
    return { ...DEFAULT_HEALTH_PROFILE }
  },

  /** 从 SettingsStore JSON 安全反序列化个人与家庭档案。 */
  decode(raw: string | null | undefined): UserHealthProfile {
    if (!raw || raw.trim() === '') return this.empty()
    try {
      const obj = JSON.parse(raw) as Record<string, unknown>
      const sex = obj.sex === ProfileSex.MALE || obj.sex === ProfileSex.FEMALE ? obj.sex : null
      const activity = Object.values(ActivityLevel).includes(obj.activityLevel as ActivityLevel)
        ? (obj.activityLevel as ActivityLevel)
        : null
      const primaryGoal = HEALTH_GOAL_OPTIONS.some((g) => g.id === obj.primaryGoal)
        ? (obj.primaryGoal as HealthGoalId)
        : 'balanced'
      return {
        sex,
        ageYears: finiteInRange(obj.ageYears, 1, 120),
        heightCm: finiteInRange(obj.heightCm, 100, 250),
        weightKg: finiteInRange(obj.weightKg, 25, 350),
        activityLevel: activity,
        primaryGoal,
        tastePreference: typeof obj.tastePreference === 'string' ? obj.tastePreference.trim().slice(0, 60) : '',
        familyNote: typeof obj.familyNote === 'string' ? obj.familyNote.trim().slice(0, 100) : '',
      }
    } catch {
      return this.empty()
    }
  },

  encode(profile: UserHealthProfile): string {
    return JSON.stringify(profile)
  },

  /** 有效体重：优先取「身体指标」里的最新体重，没有则用档案体重。 */
  effectiveWeightKg(
    profile: UserHealthProfile,
    bodyMetrics: readonly BodyMetricLike[],
  ): number | null {
    const latestWeight = normalizeReadings(bodyMetrics)
      .filter((m) => m.kind === BodyMetricKind.WEIGHT && Number.isFinite(m.value) && m.value >= 25 && m.value <= 350)
      .sort((a, b) => b.at - a.at || b.id - a.id)[0]
    if (latestWeight) return latestWeight.value
    return profile.weightKg
  },

  /**
   * 计算每日热量与宏量参考目标：
   * 1) 合并结构化档案、身体指标最新体重与记忆文本回退；
   * 2) 只要四项（性别/年龄/身高/体重）通过任意来源凑齐，就能稳定算出目标。
   */
  computeDailyTarget(
    profile: UserHealthProfile,
    bodyMetrics: readonly BodyMetricLike[],
    memoryFallbackText = '',
  ): DailyNutritionTarget | null {
    const fallback = memoryFallbackText.trim() !== '' ? MealProfileExtractor.extract(memoryFallbackText) : null
    const goalOpt = goalOptionOf(profile.primaryGoal)
    const merged: MealProfile = {
      ageYears: profile.ageYears ?? fallback?.ageYears ?? null,
      sex: profile.sex ?? fallback?.sex ?? null,
      heightCm: profile.heightCm ?? fallback?.heightCm ?? null,
      weightKg: this.effectiveWeightKg(profile, bodyMetrics) ?? fallback?.weightKg ?? null,
      activityLevel: profile.activityLevel ?? fallback?.activityLevel ?? ActivityLevel.SEDENTARY,
      goal:
        profile.primaryGoal !== 'balanced'
          ? goalOpt.nutritionGoal
          : (fallback?.goal ?? goalOpt.nutritionGoal),
    }
    return DailyNutritionTargets.calculate(merged)
  },

  /** 汇总各类身体指标的最新读数与较上次变化，供周报页与 AI 顾问使用。 */
  summarizeBodyMetrics(readings: readonly BodyMetricLike[]): BodyMetricTrendSummary[] {
    const normalized = normalizeReadings(readings)
    if (normalized.length === 0) return []
    const out: BodyMetricTrendSummary[] = []
    for (const kind of BodyMetricKind.entries) {
      const list = normalized
        .filter((r) => r.kind === kind)
        .sort((a, b) => b.at - a.at || b.id - a.id)
      if (list.length === 0) continue
      const latest = list[0]!
      const prev = list.length >= 2 ? list[1]! : null
      out.push({
        kind,
        label: BodyMetricKind.label(kind),
        latestText: formatMetricValue(latest),
        latestAt: latest.at,
        changeText: BodyMetrics.change(kind, latest, prev),
        interpretText: BodyMetrics.interpret(kind, latest.value, latest.second),
        count: list.length,
      })
    }
    return out
  },

  /** 给 AI 顾问注入的【个人与家庭档案】与【身体指标】紧凑摘要。 */
  digest(
    profile: UserHealthProfile,
    bodyMetrics: readonly BodyMetricLike[],
    target: DailyNutritionTarget | null = null,
  ): string {
    const parts: string[] = []
    const goalOpt = goalOptionOf(profile.primaryGoal)
    const basic: string[] = []
    if (profile.sex === ProfileSex.MALE) basic.push('男')
    else if (profile.sex === ProfileSex.FEMALE) basic.push('女')
    if (profile.ageYears !== null) basic.push(`${profile.ageYears} 岁`)
    if (profile.heightCm !== null) basic.push(`身高 ${profile.heightCm} cm`)
    const weight = this.effectiveWeightKg(profile, bodyMetrics)
    if (weight !== null) basic.push(`体重 ${weight} kg`)
    if (profile.activityLevel !== null) {
      const act = ACTIVITY_OPTIONS.find((a) => a.id === profile.activityLevel)?.label
      if (act) basic.push(act)
    }
    if (basic.length > 0) parts.push(`基本信息：${basic.join(' · ')}`)
    if (profile.primaryGoal !== 'balanced' || basic.length > 0) {
      parts.push(`核心目标：${goalOpt.label}（${goalOpt.shortHint}）`)
    }
    if (target !== null) {
      parts.push(`每日参考：约 ${Math.round(target.kcal)} kcal，蛋白质约 ${Math.round(target.proteinGrams)}g`)
    }
    if (profile.tastePreference !== '') {
      parts.push(`口味偏好：${profile.tastePreference}`)
    }
    if (profile.familyNote !== '') {
      parts.push(`家人同桌约束：${profile.familyNote}（给家常菜单或大包装采购建议时请兼顾「一锅同源、微调分吃」）`)
    }
    const metricSummaries = this.summarizeBodyMetrics(bodyMetrics)
    if (metricSummaries.length > 0) {
      const metricLine = metricSummaries
        .map((m) => `${m.label} ${m.latestText}${m.changeText ? `（${m.changeText}）` : ''}`)
        .join('；')
      parts.push(`近期身体指标：${metricLine}`)
    }
    return parts.join('\n')
  },

  /** 为 AI 本地工具 `list_body_metrics` 生成可读明细。 */
  formatBodyMetricsForTool(readings: readonly BodyMetricLike[], limit = 15): string {
    const normalized = normalizeReadings(readings)
    if (normalized.length === 0) {
      return '用户还没有在「身体指标」里记录过体重、腰围、血压、血糖或尿酸。'
    }
    const summaries = this.summarizeBodyMetrics(normalized)
    const lines: string[] = ['【身体指标汇总】']
    for (const s of summaries) {
      lines.push(`- ${s.label}：最新 ${s.latestText}${s.changeText ? `（${s.changeText}）` : ''}；${s.interpretText}`)
    }
    const recent = [...normalized]
      .sort((a, b) => b.at - a.at || b.id - a.id)
      .slice(0, Math.max(1, Math.min(30, limit)))
    lines.push('', '【最近记录】')
    for (const r of recent) {
      const d = new Date(r.at)
      const dateStr = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
      lines.push(
        `- ${dateStr} ${BodyMetricKind.label(r.kind)} ${formatMetricValue(r)}${r.note.trim() ? `（${r.note.trim()}）` : ''}`,
      )
    }
    return lines.join('\n')
  },

  /**
   * 生成「下周 1 个微实验」：不让人一次性全改，只挑 1 个最有即时体感反馈的具体动作做 5 天体验。
   */
  suggestWeeklyMicroExperiment(options: {
    weekReport: DietWeekReport
    frequencyReport: FoodFrequencyReport
    patterns: readonly PersonalPattern[]
    profile: UserHealthProfile
    nowMillis?: number
  }): WeeklyMicroExperiment {
    const month = SeasonalVegetables.currentMonth(options.nowMillis ?? Date.now())
    const seasonal = SeasonalVegetables.inSeasonForMonth(month).slice(0, 3).map((v) => v.name)

    // 1. 若有高频习惯告警：优先做「把频次拉疏」实验
    const habit = options.frequencyReport.habitAlerts[0]
    if (habit) {
      return {
        id: `exp_habit_${habit.foodName}`,
        title: `把「${habit.foodName}」从高频改回偶尔解馋`,
        action: `这周把「${habit.foodName}」控制在最多 1 次，其余想吃时换成：${habit.swapTip}`,
        why: `${habit.headline}——什么都可以吃，但拉疏频次才能避免养成负担习惯。`,
        targetDays: 5,
      }
    }

    // 2. 若有餐后犯困规律或控糖目标：做「先菜后饭」体感实验
    const sleepy = options.patterns.some((p) => p.id === 'sleepy_pattern')
    if (sleepy || options.profile.primaryGoal === 'blood_sugar') {
      return {
        id: 'exp_eat_order',
        title: '5 天「先菜 → 肉蛋豆 → 主食」进餐顺序实验',
        action: '午餐和晚餐先吃半盘蔬菜、再吃肉蛋豆腐，最后吃米面；每天顺手点一下餐后体感，看下午 3 点还犯不犯困。',
        why: sleepy
          ? '近期多次出现餐后犯困，调整进餐顺序是最不费力且体感变化最快的方法。'
          : '稳餐后血糖不必戒主食，改个下筷顺序就能让血糖曲线平缓很多。',
        targetDays: 5,
      }
    }

    // 3. 若有单一重复过多：做「换花样轮换」实验
    const repeat = options.frequencyReport.varietyAlerts[0]
    if (repeat) {
      return {
        id: `exp_rotate_${repeat.foodName}`,
        title: `给常吃的「${repeat.foodName}」换 2 种新搭档`,
        action: repeat.swapTip,
        why: `${repeat.headline}，同类轮换既补全微量营养素，也吃得更有新鲜感。`,
        targetDays: 5,
      }
    }

    // 4. 若控血压或近期油盐偏重：做「以鲜代盐」实验
    const saltyWeek = options.weekReport.concerns.some((w) => w.includes('油') || w.includes('盐'))
    if (saltyWeek || options.profile.primaryGoal === 'blood_pressure') {
      return {
        id: 'exp_umami_less_salt',
        title: '5 天「起锅放盐 + 天然提鲜」美味减钠实验',
        action: '做菜起锅前再放盐，或用番茄、香菇、葱姜蒜、陈醋提味；点外卖时少喝浓汤、酱汁另放。',
        why: '舌尖咸度几乎不变，却能悄悄少吃 1/3 的盐，水肿和血压压力都会轻很多。',
        targetDays: 5,
      }
    }

    // 5. 默认：当季深色蔬菜实验
    const vegHint = seasonal.length > 0 ? seasonal.join('、') : '菠菜、西兰花、油麦菜'
    return {
      id: `exp_seasonal_veg_${month}`,
      title: `本周尝遍 3 样 ${month} 月当季鲜菜`,
      action: `这周挑 ${vegHint} 轮着吃，用「先焯 30 秒再蒜蓉快炒或白灼」做法，脆嫩少油又好吃。`,
      why: '非淀粉类当季深色蔬菜属于可以放心多吃的基石，应季时味道最好、营养最足。',
      targetDays: 5,
    }
  },

  decodeExperimentProgress(raw: string | null | undefined): WeeklyExperimentProgress | null {
    if (!raw || raw.trim() === '') return null
    try {
      const obj = JSON.parse(raw) as Record<string, unknown>
      if (typeof obj.experimentId !== 'string' || !Array.isArray(obj.doneDateKeys)) return null
      return {
        experimentId: obj.experimentId,
        doneDateKeys: obj.doneDateKeys.filter((k): k is string => typeof k === 'string'),
      }
    } catch {
      return null
    }
  },

  /** 只保留近 7 天内的打卡日期，避免跨周无限累加。 */
  recentExperimentDays(doneDateKeys: readonly string[], todayDateKey: string): string[] {
    const todayMs = Date.parse(`${todayDateKey}T00:00:00Z`)
    if (!Number.isFinite(todayMs)) return [...new Set(doneDateKeys)].sort()
    return [...new Set(doneDateKeys)]
      .filter((k) => {
        const ms = Date.parse(`${k}T00:00:00Z`)
        if (!Number.isFinite(ms)) return false
        const diff = Math.round((todayMs - ms) / 86_400_000)
        return diff >= 0 && diff <= 6
      })
      .sort()
  },

  encodeExperimentProgress(progress: WeeklyExperimentProgress): string {
    return JSON.stringify(progress)
  },
}
