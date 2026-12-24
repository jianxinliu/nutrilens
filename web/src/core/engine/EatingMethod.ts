/* [INPUT]: 无外部依赖；仅依赖餐食时间戳（eatenAt）与本地日期计算 */
/* [OUTPUT]: 导出 EatingMethodId、EATING_METHODS、EatingScheduleInput、EatingMealPlan、EatingMethod（当日窗口评估、餐次计划推导、7 天达标汇总、AI 摘要） */
/* [POS]: core/engine 的进食方法/节律引擎，与「饮食流派（吃什么）」正交，管「什么时候吃/怎么吃」，并作为 MealClock / DietQuality / MealCompanion / AI 提示词的统一节律依据 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

export type EatingMethodId =
  | 'none'
  | 'tre_16_8'
  | 'tre_14_10'
  | 'tre_12_12'
  | 'no_late_snack'
  | 'eat_order'

export interface EatingMethodSpec {
  id: EatingMethodId
  title: string
  shortLabel: string
  subtitle: string
  /** 允许的进食窗口小时数；null 表示不以窗口时长考核（如睡前禁食/进餐顺序）。 */
  windowHours: number | null
  /** 目标空腹小时数（与 windowHours 互补）。 */
  fastingHours: number | null
  /** 默认窗口开始小时（本地 0-23）。 */
  defaultStartHour: number
  /** 睡前禁食的默认最晚进食小时（本地 0-23）。 */
  cutoffHour?: number
  tips: readonly string[]
  caution?: string
}

export const EATING_METHODS: readonly EatingMethodSpec[] = [
  {
    id: 'none',
    title: '不设进食节律',
    shortLabel: '未启用',
    subtitle: '只按三餐规律与膳食结构看，不额外限制进食时间窗。',
    windowHours: null,
    fastingHours: null,
    defaultStartHour: 8,
    tips: ['随时可在饮食页开启 16+8、14+10 或睡前禁食等方法。'],
  },
  {
    id: 'tre_16_8',
    title: '16+8 限时进食',
    shortLabel: '16+8',
    subtitle: '每天在 8 小时内完成进食，其余 16 小时只喝水、无糖茶或黑咖啡。',
    windowHours: 8,
    fastingHours: 16,
    defaultStartHour: 11,
    tips: [
      '常见安排：早吃型 08:00–16:00（不吃晚餐）或晚吃型 11:00–19:00（不吃早餐），可自由设定起止时间。',
      '窗口内仍要吃够蛋白质与蔬菜，避免掉肌肉或暴食反弹。',
      '纯水、无糖茶、黑咖啡不破窗。',
    ],
    caution: '有低血糖史、孕期/哺乳期、青少年、胃溃疡或进食障碍倾向人群不建议 16+8，优先选择 12+12 规律三餐。',
  },
  {
    id: 'tre_14_10',
    title: '14+10 温和轻断食',
    shortLabel: '14+10',
    subtitle: '每天 10 小时进食、14 小时夜间空腹，更容易长期坚持。',
    windowHours: 10,
    fastingHours: 14,
    defaultStartHour: 9,
    tips: [
      '例如 09:00–19:00 或 08:00–18:00，兼顾三餐或早收口与夜间消化休息。',
      '适合刚尝试限时进食、或上午需要用脑/训练的人。',
    ],
    caution: '若上午容易头晕心慌，可把窗口提前或放宽至 12+12。',
  },
  {
    id: 'tre_12_12',
    title: '12+12 昼夜规律',
    shortLabel: '12+12',
    subtitle: '12 小时内规律三餐，夜间保留 12 小时消化休息。',
    windowHours: 12,
    fastingHours: 12,
    defaultStartHour: 8,
    tips: [
      '例如 08:00–20:00，适合绝大多数人长期执行，温和改善夜间代谢负担。',
    ],
  },
  {
    id: 'no_late_snack',
    title: '睡前 3 小时不进食',
    shortLabel: '戒夜宵',
    subtitle: '按作息设定最晚进食时间（默认 20:00），睡前 3 小时不再摄入含热量食物。',
    windowHours: null,
    fastingHours: null,
    defaultStartHour: 8,
    cutoffHour: 20,
    tips: [
      '有助于减少胃食管反流、改善夜间睡眠质量与次日空腹血糖。',
      '晚间嘴馋优先喝温水或淡茶。',
    ],
  },
  {
    id: 'eat_order',
    title: '进餐顺序（菜→肉→饭）',
    shortLabel: '控糖顺序',
    subtitle: '先吃蔬菜，再吃蛋肉豆制品，最后吃主食，平缓餐后血糖曲线。',
    windowHours: null,
    fastingHours: null,
    defaultStartHour: 8,
    tips: [
      '同样一顿饭，调整进食顺序就能明显减轻餐后犯困与血糖尖峰。',
      '细嚼慢咽 15–20 分钟，更容易感知七八分饱。',
    ],
  },
]

export interface MealTimeSample {
  eatenAt: number
}

/** 统一的进食时间配置输入，兼容旧版整点小时与新版分钟级自定义时间。 */
export interface EatingScheduleInput {
  methodId: string | null | undefined
  /** 窗口开始时间（距 00:00 的分钟数，0–1439）。 */
  startMinutes?: number | null
  /** 兼容旧版：窗口开始整点小时（0–23）；当 startMinutes 未提供时回退使用。 */
  startHour?: number | null
  /** 睡前禁食（no_late_snack）的最晚进食分钟数（默认 20:00 = 1200）。 */
  cutoffMinutes?: number | null
  /** 可选：当前选中的饮食流派 id（如 'intermittent_fasting'），用于补充节律理解。 */
  dietSchoolId?: string | null
}

export type EatingWindowStatus = 'idle' | 'fasting' | 'in_window' | 'completed' | 'over_window'

export type EatingWindowPhase =
  | 'none'
  | 'before_window'
  | 'in_window'
  | 'closing_soon'
  | 'after_window'
  | 'past_cutoff'

export interface EatingDayEvaluation {
  method: EatingMethodSpec
  /** 目标窗口起止文本，例如 "08:00–16:00" 或 "20:00 前结束晚餐"；非时间窗方法为 null。 */
  targetWindowText: string | null
  firstMealAt: number | null
  lastMealAt: number | null
  /** 今日首餐到末餐（或当前时间）的进食跨度（分钟）。 */
  spanMinutes: number
  /** 距离最近一餐已经空腹的分钟数（今日未进食时取昨日末餐）。 */
  fastingMinutes: number | null
  /** 窗口进度（0..1），超窗时封顶 1。 */
  progress: number
  status: EatingWindowStatus
  /** 是否满足当日该方法目标（无记录时为 null）。 */
  met: boolean | null
  headline: string
  detail: string
}

/** 由「进食方法 × 自定义窗口/截止时间 × 今日已吃记录 × 当前时刻」推导的餐次节律计划。 */
export interface EatingMealPlan {
  method: EatingMethodSpec
  active: boolean
  isTimeRestricted: boolean
  /** 生效窗口起止分钟（跨日时 endMinutes >= 1440）；非窗口模式为 null。 */
  windowStartMinutes: number | null
  windowEndMinutes: number | null
  targetWindowText: string | null
  cutoffMinutes: number | null
  /** 常规包含的主餐集合（['早餐','午餐','晚餐'] 的子集）。 */
  expectedMainMeals: readonly string[]
  /** 因进食窗口安排主动跳过的主餐（如 ['晚餐'] 或 ['早餐']）。 */
  skippedMainMeals: readonly string[]
  /** 每日规律达标参考正餐数（如 16+8 为 2，常规三餐为 3）。 */
  expectedMainMealCount: number
  /** 明日开窗首餐称呼（跳过早餐时为「明日首餐（午餐）」，否则「明日早餐」）。 */
  tomorrowFirstMealLabel: string
  windowPhase: EatingWindowPhase
  remainingWindowMinutes: number | null
  /** 今日进食是否已收口（关窗、超窗、或已过戒夜宵截止时间）。 */
  eatingClosedToday: boolean
  /** 今日尚未开窗、正处于空腹期。 */
  fastingBeforeOpen: boolean
  /** 简短中文节律描述，供设置弹层实时预览。 */
  scheduleSummary: string
  /** 饮食流派是否为间歇性禁食（即使未单独开启进食方法也需尊重 2 餐节奏）。 */
  isFastingSchool: boolean
}

export interface EatingWeekSummary {
  method: EatingMethodSpec
  trackedDays: number
  metDays: number
}

const HOUR_MS = 3_600_000
const MIN_MS = 60_000
const DAY_MINUTES = 24 * 60
const DEFAULT_CUTOFF_MINUTES = 20 * 60
const ALL_MAIN_MEALS = ['早餐', '午餐', '晚餐'] as const

function pad2(n: number): string {
  return String(Math.max(0, Math.trunc(n))).padStart(2, '0')
}

export function formatClock(ms: number): string {
  const d = new Date(ms)
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

export function formatMinutes(totalMinutes: number): string {
  const norm = ((Math.round(totalMinutes) % DAY_MINUTES) + DAY_MINUTES) % DAY_MINUTES
  const h = Math.floor(norm / 60)
  const m = norm % 60
  return `${pad2(h)}:${pad2(m)}`
}

export function parseTimeMinutes(value: string): number | null {
  const m = /^(\d{1,2}):(\d{2})$/.exec(value.trim())
  if (!m) return null
  const hh = Number(m[1])
  const mm = Number(m[2])
  if (!Number.isInteger(hh) || !Number.isInteger(mm) || hh < 0 || hh > 23 || mm < 0 || mm > 59) return null
  return hh * 60 + mm
}

export function formatDuration(minutes: number): string {
  const m = Math.max(0, Math.round(minutes))
  const h = Math.floor(m / 60)
  const rem = m % 60
  if (h <= 0) return `${rem} 分钟`
  if (rem === 0) return `${h} 小时`
  return `${h} 小时 ${rem} 分`
}

function localDayKey(ms: number): string {
  const d = new Date(ms)
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

function localMinutesOfDay(ms: number): number {
  const d = new Date(ms)
  return d.getHours() * 60 + d.getMinutes()
}

function resolveStartMinutesInput(
  spec: EatingMethodSpec,
  startOrConfig: number | EatingScheduleInput | null | undefined,
): number {
  const fallback = spec.defaultStartHour * 60
  if (typeof startOrConfig === 'number') {
    if (!Number.isFinite(startOrConfig)) return fallback
    // 兼容旧调用：传入 0..23 视为整点小时；>= 24 视为分钟数。
    if (startOrConfig >= 0 && startOrConfig <= 23) return EatingMethod.clampStartMinutes(Math.round(startOrConfig) * 60, fallback)
    return EatingMethod.clampStartMinutes(startOrConfig, fallback)
  }
  if (startOrConfig && typeof startOrConfig === 'object') {
    if (typeof startOrConfig.startMinutes === 'number' && Number.isFinite(startOrConfig.startMinutes)) {
      return EatingMethod.clampStartMinutes(startOrConfig.startMinutes, fallback)
    }
    if (typeof startOrConfig.startHour === 'number' && Number.isFinite(startOrConfig.startHour)) {
      return EatingMethod.clampStartMinutes(Math.round(startOrConfig.startHour) * 60, fallback)
    }
  }
  return fallback
}

function resolveCutoffMinutesInput(
  spec: EatingMethodSpec,
  startOrConfig: number | EatingScheduleInput | null | undefined,
): number {
  const fallback = (spec.cutoffHour ?? 20) * 60
  if (startOrConfig && typeof startOrConfig === 'object') {
    if (typeof startOrConfig.cutoffMinutes === 'number' && Number.isFinite(startOrConfig.cutoffMinutes)) {
      return EatingMethod.clampCutoffMinutes(startOrConfig.cutoffMinutes, fallback)
    }
  }
  return fallback
}

/** 按进食窗口 [winStart, winEnd]（分钟，跨日时 winEnd >= 1440）推导常规涵盖与主动跳过的主餐。 */
function deriveMainMealsForWindow(
  winStart: number,
  winEnd: number,
): { expected: string[]; skipped: string[] } {
  const expected: string[] = []
  // 早餐通常落在 05:30–10:30；开窗不晚于 10:30 且至少延续到 07:00 视为包含早餐。
  if (winStart <= 10 * 60 + 30 && winEnd >= 7 * 60) {
    expected.push('早餐')
  }
  // 午餐通常落在 11:00–14:30。
  if (winStart <= 14 * 60 + 30 && winEnd >= 11 * 60) {
    expected.push('午餐')
  }
  // 晚餐通常落在 17:30–21:00；关窗早于 17:30（如 08:00–16:00、09:00–17:00）视为不吃晚餐。
  if (winEnd >= 17 * 60 + 30 && winStart <= 21 * 60) {
    expected.push('晚餐')
  }
  const skipped = ALL_MAIN_MEALS.filter((m) => !expected.includes(m))
  return { expected, skipped }
}

function formatWindowRange(startMinutes: number, windowHours: number): string {
  const start = EatingMethod.clampStartMinutes(startMinutes, 8 * 60)
  const endRaw = start + windowHours * 60
  const startText = formatMinutes(start)
  const endText = formatMinutes(endRaw)
  return endRaw >= DAY_MINUTES ? `${startText}–次日 ${endText}` : `${startText}–${endText}`
}

function buildScheduleSummary(
  method: EatingMethodSpec,
  targetWindowText: string | null,
  expectedMainMeals: readonly string[],
  skippedMainMeals: readonly string[],
  windowEndMinutes: number | null,
  cutoffMinutes: number | null,
): string {
  if (method.id === 'none') return '按常规三餐评估，不额外限制进食时间。'
  if (method.id === 'eat_order') return '正常安排餐次，每餐按「先菜 → 再蛋肉豆 → 最后主食」顺序吃。'
  if (method.id === 'no_late_snack') {
    const cut = formatMinutes(cutoffMinutes ?? DEFAULT_CUTOFF_MINUTES)
    if (skippedMainMeals.includes('晚餐')) {
      return `以${expectedMainMeals.join('、')}为主，${cut} 后不再进食。`
    }
    return `正常三餐，${cut} 前结束晚餐，之后不再加餐或吃夜宵。`
  }
  const endText = windowEndMinutes !== null ? formatMinutes(windowEndMinutes) : ''
  const nextDayEnd = windowEndMinutes !== null && windowEndMinutes >= DAY_MINUTES ? `次日 ${endText}` : endText
  if (expectedMainMeals.length === 0) {
    return `按 ${targetWindowText} 进食（自定义时段），仅在窗口内安排进餐，其余 ${method.fastingHours} 小时只喝水/无糖茶。`
  }
  if (skippedMainMeals.length > 0) {
    return `以${expectedMainMeals.join('、')}为主，不吃${skippedMainMeals.join('、')}；${nextDayEnd} 关窗后只喝水或无糖茶。`
  }
  if (method.windowHours !== null && method.windowHours <= 8) {
    return `${targetWindowText} 窗口内安排 2–3 餐（早收口），${nextDayEnd} 关窗后不再进食。`
  }
  return `${targetWindowText} 窗口内安排${expectedMainMeals.join('、')}，${nextDayEnd} 关窗后不再进食。`
}

export const EatingMethod = {
  resolveId(raw: string | null | undefined): EatingMethodId {
    const found = EATING_METHODS.find((m) => m.id === raw)
    return found ? found.id : 'none'
  },

  spec(id: string | null | undefined): EatingMethodSpec {
    const resolved = EatingMethod.resolveId(id)
    return EATING_METHODS.find((m) => m.id === resolved) ?? EATING_METHODS[0]!
  },

  clampStartHour(hour: number | null | undefined, fallback: number): number {
    if (typeof hour !== 'number' || !Number.isFinite(hour)) return fallback
    return Math.max(0, Math.min(23, Math.round(hour)))
  },

  clampStartMinutes(minutes: number | null | undefined, fallback: number): number {
    if (typeof minutes !== 'number' || !Number.isFinite(minutes)) return fallback
    const rounded = Math.round(minutes)
    return Math.max(0, Math.min(DAY_MINUTES - 1, rounded))
  },

  clampCutoffMinutes(minutes: number | null | undefined, fallback = DEFAULT_CUTOFF_MINUTES): number {
    if (typeof minutes !== 'number' || !Number.isFinite(minutes)) return fallback
    return Math.max(15 * 60, Math.min(23 * 60 + 30, Math.round(minutes)))
  },

  /** 兼容旧签名（接受整点小时）与新分钟数。 */
  windowText(spec: EatingMethodSpec, startHourOrMinutes: number, cutoffMinutes?: number | null): string | null {
    if (spec.windowHours === null) {
      if (spec.id === 'no_late_snack') {
        const cut = EatingMethod.clampCutoffMinutes(cutoffMinutes, (spec.cutoffHour ?? 20) * 60)
        return cut < 17 * 60 + 30 ? `${formatMinutes(cut)} 前结束进食` : `${formatMinutes(cut)} 前结束晚餐`
      }
      return null
    }
    const startMin =
      startHourOrMinutes >= 0 && startHourOrMinutes <= 23
        ? Math.round(startHourOrMinutes) * 60
        : startHourOrMinutes
    return formatWindowRange(startMin, spec.windowHours)
  },

  windowTextMinutes(spec: EatingMethodSpec, startMinutes: number, cutoffMinutes?: number | null): string | null {
    if (spec.windowHours === null) {
      if (spec.id === 'no_late_snack') {
        const cut = EatingMethod.clampCutoffMinutes(cutoffMinutes, (spec.cutoffHour ?? 20) * 60)
        return cut < 17 * 60 + 30 ? `${formatMinutes(cut)} 前结束进食` : `${formatMinutes(cut)} 前结束晚餐`
      }
      return null
    }
    return formatWindowRange(startMinutes, spec.windowHours)
  },

  /**
   * 推导用户的餐次节律计划：哪些正餐在窗口内、哪些主动跳过、当前是否已关窗/尚未开窗。
   * 当今日已记录首餐且处于限时进食模式时，实时收口时间跟随实际首餐 + 窗口时长。
   */
  plan(
    schedule: EatingScheduleInput | null | undefined,
    mealsToday: readonly MealTimeSample[] = [],
    now: number | null = null,
  ): EatingMealPlan {
    const method = EatingMethod.spec(schedule?.methodId)
    const isFastingSchool = schedule?.dietSchoolId === 'intermittent_fasting'

    if (method.id === 'none') {
      return {
        method,
        active: false,
        isTimeRestricted: false,
        windowStartMinutes: null,
        windowEndMinutes: null,
        targetWindowText: null,
        cutoffMinutes: null,
        expectedMainMeals: [...ALL_MAIN_MEALS],
        skippedMainMeals: [],
        expectedMainMealCount: isFastingSchool ? 2 : 3,
        tomorrowFirstMealLabel: '明日早餐',
        windowPhase: 'none',
        remainingWindowMinutes: null,
        eatingClosedToday: false,
        fastingBeforeOpen: false,
        scheduleSummary: buildScheduleSummary(method, null, ALL_MAIN_MEALS, [], null, null),
        isFastingSchool,
      }
    }

    const times = mealsToday
      .map((m) => m.eatenAt)
      .filter((t) => Number.isFinite(t) && t > 0)
      .sort((a, b) => a - b)
    const firstMealAt = times.length > 0 ? times[0]! : null
    const lastMealAt = times.length > 0 ? times[times.length - 1]! : null

    // 1. 限时进食窗口类（16+8 / 14+10 / 12+12）
    if (method.windowHours !== null && method.fastingHours !== null) {
      const targetStart = resolveStartMinutesInput(method, schedule)
      const targetEnd = targetStart + method.windowHours * 60
      const targetWindowText = formatWindowRange(targetStart, method.windowHours)

      // 目标配置决定的常规餐次（用于明日首餐与设置预览摘要，避免因今日某顿漏记导致自相矛盾）。
      const targetMeals = deriveMainMealsForWindow(targetStart, targetEnd)
      // 若今天已经吃了第一餐，今日实际关窗时间按「首餐 + windowHours」计算。
      const effectiveStart = firstMealAt !== null ? localMinutesOfDay(firstMealAt) : targetStart
      const effectiveEnd = effectiveStart + method.windowHours * 60
      const { expected, skipped } = deriveMainMealsForWindow(effectiveStart, effectiveEnd)
      const tomorrowFirstMealLabel = targetMeals.expected.includes('早餐')
        ? '明日早餐'
        : targetMeals.expected.includes('午餐')
          ? '明日首餐（午餐）'
          : '下次开窗首餐'

      let windowPhase: EatingWindowPhase = 'in_window'
      let remainingWindowMinutes: number | null = null
      let eatingClosedToday = false
      let fastingBeforeOpen = false

      if (now !== null && Number.isFinite(now)) {
        const limitMinutes = method.windowHours * 60
        if (firstMealAt !== null && lastMealAt !== null) {
          const actualSpan = Math.max(0, Math.round((lastMealAt - firstMealAt) / MIN_MS))
          const closeAt = firstMealAt + method.windowHours * HOUR_MS
          if (actualSpan > limitMinutes || now >= closeAt) {
            windowPhase = 'after_window'
            eatingClosedToday = true
            remainingWindowMinutes = 0
          } else {
            const left = Math.max(0, Math.round((closeAt - now) / MIN_MS))
            remainingWindowMinutes = left
            windowPhase = left <= 30 ? 'closing_soon' : 'in_window'
          }
        } else {
          const nowMin = localMinutesOfDay(now)
          if (targetEnd <= DAY_MINUTES) {
            if (nowMin < targetStart) {
              windowPhase = 'before_window'
              fastingBeforeOpen = true
            } else if (nowMin >= targetEnd) {
              windowPhase = 'after_window'
              eatingClosedToday = true
              remainingWindowMinutes = 0
            } else {
              const left = targetEnd - nowMin
              remainingWindowMinutes = left
              windowPhase = left <= 30 ? 'closing_soon' : 'in_window'
            }
          } else {
            // 跨午夜窗口（如 18:00–次日 02:00）
            const endWrap = targetEnd - DAY_MINUTES
            const inside = nowMin >= targetStart || nowMin < endWrap
            if (inside) {
              const left = nowMin >= targetStart ? targetEnd - nowMin : endWrap - nowMin
              remainingWindowMinutes = left
              windowPhase = left <= 30 ? 'closing_soon' : 'in_window'
            } else {
              windowPhase = 'before_window'
              fastingBeforeOpen = true
            }
          }
        }
      }

      const expectedMainMealCount =
        expected.length === 0
          ? 2
          : method.windowHours <= 8
            ? Math.min(2, expected.length)
            : expected.length

      return {
        method,
        active: true,
        isTimeRestricted: true,
        windowStartMinutes: effectiveStart,
        windowEndMinutes: effectiveEnd,
        targetWindowText,
        cutoffMinutes: null,
        expectedMainMeals: expected,
        skippedMainMeals: skipped,
        expectedMainMealCount,
        tomorrowFirstMealLabel,
        windowPhase,
        remainingWindowMinutes,
        eatingClosedToday,
        fastingBeforeOpen,
        scheduleSummary: buildScheduleSummary(
          method,
          targetWindowText,
          targetMeals.expected,
          targetMeals.skipped,
          targetEnd,
          null,
        ),
        isFastingSchool,
      }
    }

    // 2. 睡前 3 小时不进食
    if (method.id === 'no_late_snack') {
      const cutoff = resolveCutoffMinutesInput(method, schedule)
      const targetWindowText = EatingMethod.windowTextMinutes(method, 8 * 60, cutoff)
      const expected = cutoff < 17 * 60 + 30 ? ['早餐', '午餐'] : [...ALL_MAIN_MEALS]
      const skipped = ALL_MAIN_MEALS.filter((m) => !expected.includes(m))
      let windowPhase: EatingWindowPhase = 'in_window'
      let remainingWindowMinutes: number | null = null
      let eatingClosedToday = false
      if (now !== null && Number.isFinite(now)) {
        const nowMin = localMinutesOfDay(now)
        if (nowMin >= cutoff || nowMin < 5 * 60) {
          windowPhase = 'past_cutoff'
          eatingClosedToday = true
          remainingWindowMinutes = 0
        } else {
          remainingWindowMinutes = cutoff - nowMin
          windowPhase = remainingWindowMinutes <= 30 ? 'closing_soon' : 'in_window'
        }
      }
      return {
        method,
        active: true,
        isTimeRestricted: false,
        windowStartMinutes: null,
        windowEndMinutes: null,
        targetWindowText,
        cutoffMinutes: cutoff,
        expectedMainMeals: expected,
        skippedMainMeals: skipped,
        expectedMainMealCount: expected.length,
        tomorrowFirstMealLabel: '明日早餐',
        windowPhase,
        remainingWindowMinutes,
        eatingClosedToday,
        fastingBeforeOpen: false,
        scheduleSummary: buildScheduleSummary(method, targetWindowText, expected, skipped, null, cutoff),
        isFastingSchool,
      }
    }

    // 3. 进餐顺序（菜 → 肉 → 饭）
    return {
      method,
      active: true,
      isTimeRestricted: false,
      windowStartMinutes: null,
      windowEndMinutes: null,
      targetWindowText: '每餐先菜 → 再蛋肉豆 → 最后主食',
      cutoffMinutes: null,
      expectedMainMeals: [...ALL_MAIN_MEALS],
      skippedMainMeals: [],
      expectedMainMealCount: isFastingSchool ? 2 : 3,
      tomorrowFirstMealLabel: '明日早餐',
      windowPhase: 'none',
      remainingWindowMinutes: null,
      eatingClosedToday: false,
      fastingBeforeOpen: false,
      scheduleSummary: buildScheduleSummary(method, null, ALL_MAIN_MEALS, [], null, null),
      isFastingSchool,
    }
  },

  evaluateDay(
    mealsToday: readonly MealTimeSample[],
    lastMealBeforeTodayAt: number | null,
    methodId: string | null | undefined,
    startInput: number | EatingScheduleInput | null | undefined,
    now: number,
  ): EatingDayEvaluation {
    const method = EatingMethod.spec(methodId)
    const startMinutes = resolveStartMinutesInput(method, startInput)
    const cutoffMinutes = resolveCutoffMinutesInput(method, startInput)
    const targetWindowText = EatingMethod.windowTextMinutes(method, startMinutes, cutoffMinutes)

    const times = mealsToday
      .map((m) => m.eatenAt)
      .filter((t) => Number.isFinite(t) && t > 0)
      .sort((a, b) => a - b)

    const firstMealAt = times.length > 0 ? times[0]! : null
    const lastMealAt = times.length > 0 ? times[times.length - 1]! : null
    // 超过 36 小时无记录视为断记，不再按旧记录算出荒谬的「已空腹几百小时」。
    const validPrev =
      lastMealBeforeTodayAt !== null &&
      now >= lastMealBeforeTodayAt &&
      now - lastMealBeforeTodayAt <= 36 * HOUR_MS
        ? lastMealBeforeTodayAt
        : null
    const latestAny = lastMealAt ?? validPrev
    const fastingMinutes =
      latestAny !== null && now >= latestAny ? Math.round((now - latestAny) / MIN_MS) : null

    if (method.id === 'none') {
      return {
        method,
        targetWindowText: null,
        firstMealAt,
        lastMealAt,
        spanMinutes: firstMealAt !== null && lastMealAt !== null ? Math.round((lastMealAt - firstMealAt) / MIN_MS) : 0,
        fastingMinutes,
        progress: 0,
        status: 'idle',
        met: null,
        headline: '未启用进食节律',
        detail: '可在下方选择 16+8、14+10 或睡前禁食等方法。',
      }
    }

    // 1. 限时进食类（16+8 / 14+10 / 12+12）
    if (method.windowHours !== null && method.fastingHours !== null) {
      const limitMinutes = method.windowHours * 60
      if (firstMealAt === null || lastMealAt === null) {
        const fastGoalMin = method.fastingHours * 60
        const fastProgress = fastingMinutes !== null ? Math.min(1, fastingMinutes / fastGoalMin) : 0
        const remain = fastingMinutes !== null ? Math.max(0, fastGoalMin - fastingMinutes) : null
        return {
          method,
          targetWindowText,
          firstMealAt: null,
          lastMealAt: null,
          spanMinutes: 0,
          fastingMinutes,
          progress: fastProgress,
          status: 'fasting',
          met: null,
          headline:
            fastingMinutes !== null
              ? `已空腹 ${formatDuration(fastingMinutes)}`
              : `目标窗口 ${targetWindowText}`,
          detail:
            remain === null
              ? `建议 ${targetWindowText} 内进食，纯水与无糖茶不破窗。`
              : remain === 0
                ? `已达标 ${method.fastingHours} 小时空腹，可以安心开启今日第一餐。`
                : `距 ${method.fastingHours} 小时目标还差 ${formatDuration(remain)}，纯水与无糖茶不破窗。`,
        }
      }

      const actualSpan = Math.max(0, Math.round((lastMealAt - firstMealAt) / MIN_MS))
      const liveSpan = Math.max(actualSpan, Math.round((Math.max(now, lastMealAt) - firstMealAt) / MIN_MS))
      const closeAt = firstMealAt + method.windowHours * HOUR_MS
      const over = actualSpan > limitMinutes
      const progress = Math.min(1, liveSpan / limitMinutes)

      if (over) {
        return {
          method,
          targetWindowText,
          firstMealAt,
          lastMealAt,
          spanMinutes: actualSpan,
          fastingMinutes,
          progress: 1,
          status: 'over_window',
          met: false,
          headline: `今日进食跨度 ${formatDuration(actualSpan)}（超出 ${formatDuration(actualSpan - limitMinutes)}）`,
          detail: `首餐 ${formatClock(firstMealAt)} · 末餐 ${formatClock(lastMealAt)}。偶尔超窗很正常，明天把末餐时间微调回窗口内即可。`,
        }
      }

      if (now <= closeAt) {
        const left = Math.max(0, Math.round((closeAt - now) / MIN_MS))
        return {
          method,
          targetWindowText,
          firstMealAt,
          lastMealAt,
          spanMinutes: actualSpan,
          fastingMinutes,
          progress,
          status: 'in_window',
          met: true,
          headline: `窗口内 · 距关窗还剩 ${formatDuration(left)}`,
          detail: `首餐 ${formatClock(firstMealAt)}，建议 ${formatClock(closeAt)} 前结束末餐，记得吃够蛋白和蔬菜。`,
        }
      }

      return {
        method,
        targetWindowText,
        firstMealAt,
        lastMealAt,
        spanMinutes: actualSpan,
        fastingMinutes,
        progress: 1,
        status: 'completed',
        met: true,
        headline: `今日窗口达标（${formatDuration(actualSpan)} / ${method.windowHours} 小时）`,
        detail: `首餐 ${formatClock(firstMealAt)} · 末餐 ${formatClock(lastMealAt)}${fastingMinutes !== null ? ` · 已进入空腹 ${formatDuration(fastingMinutes)}` : ''}。`,
      }
    }

    // 2. 睡前 3 小时不进食
    if (method.id === 'no_late_snack') {
      const cutText = formatMinutes(cutoffMinutes)
      if (lastMealAt === null) {
        return {
          method,
          targetWindowText,
          firstMealAt: null,
          lastMealAt: null,
          spanMinutes: 0,
          fastingMinutes,
          progress: 0,
          status: 'idle',
          met: null,
          headline: `目标：${targetWindowText}`,
          detail: '记下今天餐食后会自动核对末餐时间。',
        }
      }
      const lastMinutesOfDay = localMinutesOfDay(lastMealAt)
      // 凌晨 00:00–04:59 视为夜间夜宵，不判为达标。
      const ok = lastMinutesOfDay >= 5 * 60 && lastMinutesOfDay <= cutoffMinutes + 15
      return {
        method,
        targetWindowText,
        firstMealAt,
        lastMealAt,
        spanMinutes: firstMealAt !== null ? Math.round((lastMealAt - firstMealAt) / MIN_MS) : 0,
        fastingMinutes,
        progress: 1,
        status: ok ? 'completed' : 'over_window',
        met: ok,
        headline: ok
          ? `末餐 ${formatClock(lastMealAt)}，符合睡前禁食`
          : `末餐 ${formatClock(lastMealAt)}，偏晚于 ${cutText}`,
        detail: ok
          ? '夜间不再加餐，有助于睡眠与代谢恢复。'
          : '晚间进食偏晚时尽量选清淡小份，明天可适当提前末餐时间。',
      }
    }

    // 3. 进餐顺序（菜 → 肉 → 饭）
    return {
      method,
      targetWindowText: '每餐先菜 → 再蛋肉豆 → 最后主食',
      firstMealAt,
      lastMealAt,
      spanMinutes: firstMealAt !== null && lastMealAt !== null ? Math.round((lastMealAt - firstMealAt) / MIN_MS) : 0,
      fastingMinutes,
      progress: times.length > 0 ? Math.min(1, times.length / 3) : 0,
      status: times.length > 0 ? 'in_window' : 'idle',
      met: times.length > 0 ? true : null,
      headline: times.length > 0 ? `今日已记 ${times.length} 餐 · 记得先菜后饭` : '每餐先菜 → 再蛋白 → 最后主食',
      detail: '先吃蔬菜和蛋白质能明显平缓餐后血糖波动，减少下午犯困。',
    }
  },

  /** 统计近 7 天中，有餐食记录的天数里满足进食方法目标的天数。 */
  weekSummary(
    mealsLast7Days: readonly MealTimeSample[],
    methodId: string | null | undefined,
    cutoffMinutes?: number | null,
  ): EatingWeekSummary {
    const method = EatingMethod.spec(methodId)
    if (method.id === 'none') return { method, trackedDays: 0, metDays: 0 }
    const cutoff = EatingMethod.clampCutoffMinutes(cutoffMinutes, (method.cutoffHour ?? 20) * 60)
    const byDay = new Map<string, MealTimeSample[]>()
    for (const m of mealsLast7Days) {
      if (!Number.isFinite(m.eatenAt) || m.eatenAt <= 0) continue
      const key = localDayKey(m.eatenAt)
      const list = byDay.get(key)
      if (list) list.push(m)
      else byDay.set(key, [m])
    }
    let trackedDays = 0
    let metDays = 0
    for (const dayMeals of byDay.values()) {
      trackedDays += 1
      const times = dayMeals.map((m) => m.eatenAt).sort((a, b) => a - b)
      const first = times[0]!
      const last = times[times.length - 1]!
      if (method.windowHours !== null) {
        if ((last - first) / MIN_MS <= method.windowHours * 60) metDays += 1
      } else if (method.id === 'no_late_snack') {
        const mins = localMinutesOfDay(last)
        if (mins >= 5 * 60 && mins <= cutoff + 15) metDays += 1
      } else {
        metDays += 1
      }
    }
    return { method, trackedDays, metDays }
  },

  /** 静态进食方法偏好（放入稳定前缀，不含当前分钟，不破坏前缀缓存）。 */
  staticDigestNote(
    methodOrSchedule: string | EatingScheduleInput | null | undefined,
    startHourInput?: number | null,
  ): string | null {
    const schedule: EatingScheduleInput =
      typeof methodOrSchedule === 'object' && methodOrSchedule !== null
        ? methodOrSchedule
        : { methodId: methodOrSchedule, startHour: startHourInput }
    const plan = EatingMethod.plan(schedule, [], null)
    if (!plan.active) {
      if (plan.isFastingSchool) {
        return '饮食流派为间歇性禁食/轻断食：每日两餐或限时进食属正常节奏，不要把未吃的餐次当成漏餐，也不要强推三餐以外的加餐。'
      }
      return null
    }
    if (plan.isTimeRestricted) {
      const parts = [`进食方法：${plan.method.title}（目标窗口 ${plan.targetWindowText}，${plan.scheduleSummary}）`]
      if (plan.skippedMainMeals.length > 0) {
        parts.push(
          `硬性约束：用户的进食安排不包含${plan.skippedMainMeals.join('、')}——不要把${plan.skippedMainMeals.join('、')}当成漏餐，也绝对不要建议安排${plan.skippedMainMeals.join('、')}。`,
        )
      }
      parts.push('窗口内重点保障优质蛋白与蔬菜；窗口关闭后只建议纯水、无糖茶或黑咖啡，不推荐任何含热量加餐。')
      return parts.join('\n')
    }
    if (plan.method.id === 'no_late_snack') {
      const cut = formatMinutes(plan.cutoffMinutes ?? DEFAULT_CUTOFF_MINUTES)
      const skipPart =
        plan.skippedMainMeals.length > 0
          ? `不安排${plan.skippedMainMeals.join('、')}，`
          : `晚餐需在 ${cut} 前结束，`
      return `进食方法：${plan.method.title}（目标 ${plan.targetWindowText}）。${skipPart}${cut} 后不再推荐进食或夜宵。`
    }
    return `进食方法：${plan.method.title}。给饮食搭配建议时，顺带提醒按「先吃蔬菜 → 再吃蛋肉豆 → 最后吃主食」的顺序进餐。`
  },

  /** 动态实时窗口状态（必须放在 compact(history) 之后的尾注，避免分钟变化打坏前缀缓存）。 */
  liveDigestNote(ev: EatingDayEvaluation, plan?: EatingMealPlan | null): string | null {
    if (ev.method.id === 'none') return null
    if (!plan) return `今日进食窗口状态：${ev.headline}`
    if (plan.eatingClosedToday) {
      return `今日进食窗口状态：${ev.headline}。今日进食已收口（处于空腹/禁食期）：现在不要推荐今天再吃晚餐或加餐，只建议补水/无糖茶；如需补齐营养缺口，请把建议安排在${plan.tomorrowFirstMealLabel}。`
    }
    if (plan.fastingBeforeOpen) {
      return `今日进食窗口状态：${ev.headline}。当前处于开窗前空腹期，不要催促现在马上进食，建议可围绕今日开窗后的餐次来给。`
    }
    if (plan.windowPhase === 'closing_soon') {
      return `今日进食窗口状态：${ev.headline}。距离今日关窗不足 30 分钟，如已吃够不建议硬加餐，缺口可留到${plan.tomorrowFirstMealLabel}。`
    }
    if (plan.skippedMainMeals.length > 0) {
      return `今日进食窗口状态：${ev.headline}。当前仍在进食窗口内，只围绕窗口内剩余时间给建议（不要安排${plan.skippedMainMeals.join('、')}）。`
    }
    return `今日进食窗口状态：${ev.headline}`
  },

  /** 给单次总结（如当日 AI 点评 / 一日食谱样例）使用的完整摘要。 */
  digestNote(ev: EatingDayEvaluation): string | null {
    if (ev.method.id === 'none') return null
    const parts = [`进食方法：${ev.method.title}`]
    if (ev.targetWindowText) parts.push(`目标 ${ev.targetWindowText}`)
    parts.push(ev.headline)
    return parts.join('；')
  },
}

