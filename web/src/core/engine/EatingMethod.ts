/* [INPUT]: 无外部依赖；仅依赖餐食时间戳（eatenAt）与本地日期计算 */
/* [OUTPUT]: 导出 EatingMethodId、EATING_METHODS、EatingMethod（当日窗口评估、7 天达标汇总、AI 摘要） */
/* [POS]: core/engine 的进食方法/节律引擎，与「饮食流派（吃什么）」正交，管「什么时候吃/怎么吃」 */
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
  /** 睡前禁食的建议最晚进食小时（本地 0-23）。 */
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
      '常见安排：11:00–19:00 或 10:00–18:00，重点是去掉夜宵而不是硬饿。',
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
      '例如 09:00 早餐、19:00 前结束晚餐，兼顾早饭与夜间消化休息。',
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
    subtitle: '晚餐尽量在 20:00 前结束，睡前 3 小时不再进食含热量食物。',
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

export type EatingWindowStatus = 'idle' | 'fasting' | 'in_window' | 'completed' | 'over_window'

export interface EatingDayEvaluation {
  method: EatingMethodSpec
  /** 目标窗口起止文本，例如 "11:00–19:00"；非时间窗方法为 null。 */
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

export interface EatingWeekSummary {
  method: EatingMethodSpec
  trackedDays: number
  metDays: number
}

const HOUR_MS = 3_600_000
const MIN_MS = 60_000

function pad2(n: number): string {
  return String(Math.max(0, Math.trunc(n))).padStart(2, '0')
}

export function formatClock(ms: number): string {
  const d = new Date(ms)
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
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
    return Math.max(5, Math.min(16, Math.round(hour)))
  },

  windowText(spec: EatingMethodSpec, startHour: number): string | null {
    if (spec.windowHours === null) {
      if (spec.cutoffHour !== undefined) return `${pad2(spec.cutoffHour)}:00 前结束晚餐`
      return null
    }
    const endHour = (startHour + spec.windowHours) % 24
    return `${pad2(startHour)}:00–${pad2(endHour)}:00`
  },

  evaluateDay(
    mealsToday: readonly MealTimeSample[],
    lastMealBeforeTodayAt: number | null,
    methodId: string | null | undefined,
    startHourInput: number | null | undefined,
    now: number,
  ): EatingDayEvaluation {
    const method = EatingMethod.spec(methodId)
    const startHour = EatingMethod.clampStartHour(startHourInput, method.defaultStartHour)
    const targetWindowText = EatingMethod.windowText(method, startHour)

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
          detail: `首餐 ${formatClock(firstMealAt)} · 末餐 ${formatClock(lastMealAt)}。偶尔超窗很正常，明天把晚间加餐提前即可。`,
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
      const cutoff = method.cutoffHour ?? 20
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
          headline: `目标：${pad2(cutoff)}:00 前结束晚餐`,
          detail: '记下今天三餐后会自动核对末餐时间。',
        }
      }
      const lastDate = new Date(lastMealAt)
      const lastMinutesOfDay = lastDate.getHours() * 60 + lastDate.getMinutes()
      // 凌晨 00:00–04:59 视为夜间夜宵，不判为达标。
      const ok = lastMinutesOfDay >= 5 * 60 && lastMinutesOfDay <= cutoff * 60 + 15
      return {
        method,
        targetWindowText,
        firstMealAt,
        lastMealAt,
        spanMinutes: firstMealAt !== null ? Math.round((lastMealAt - firstMealAt) / MIN_MS) : 0,
        fastingMinutes,
        progress: ok ? 1 : 1,
        status: ok ? 'completed' : 'over_window',
        met: ok,
        headline: ok
          ? `末餐 ${formatClock(lastMealAt)}，符合睡前禁食`
          : `末餐 ${formatClock(lastMealAt)}，偏晚于 ${pad2(cutoff)}:00`,
        detail: ok
          ? '夜间不再加餐，有助于睡眠与代谢恢复。'
          : '晚间进食偏晚时尽量选清淡小份，明天可提前晚餐时间。',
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
  weekSummary(mealsLast7Days: readonly MealTimeSample[], methodId: string | null | undefined): EatingWeekSummary {
    const method = EatingMethod.spec(methodId)
    if (method.id === 'none') return { method, trackedDays: 0, metDays: 0 }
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
        const d = new Date(last)
        const mins = d.getHours() * 60 + d.getMinutes()
        if (mins >= 5 * 60 && mins <= (method.cutoffHour ?? 20) * 60 + 15) metDays += 1
      } else {
        metDays += 1
      }
    }
    return { method, trackedDays, metDays }
  },

  /** 静态进食方法偏好（放入稳定前缀，不破坏前缀缓存）。 */
  staticDigestNote(methodId: string | null | undefined, startHourInput: number | null | undefined): string | null {
    const method = EatingMethod.spec(methodId)
    if (method.id === 'none') return null
    const startHour = EatingMethod.clampStartHour(startHourInput, method.defaultStartHour)
    const targetWindowText = EatingMethod.windowText(method, startHour)
    return targetWindowText ? `进食方法：${method.title}（目标 ${targetWindowText}）` : `进食方法：${method.title}`
  },

  /** 动态实时窗口状态（必须放在 compact(history) 之后的尾注，避免分钟变化打坏前缀缓存）。 */
  liveDigestNote(ev: EatingDayEvaluation): string | null {
    if (ev.method.id === 'none') return null
    return `今日进食窗口状态：${ev.headline}`
  },

  /** 给单次总结使用的完整单行摘要。 */
  digestNote(ev: EatingDayEvaluation): string | null {
    if (ev.method.id === 'none') return null
    const parts = [`进食方法：${ev.method.title}`]
    if (ev.targetWindowText) parts.push(`目标 ${ev.targetWindowText}`)
    parts.push(ev.headline)
    return parts.join('；')
  },
}
