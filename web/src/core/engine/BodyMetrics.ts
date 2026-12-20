/**
 * 体重/腰围/血压/血糖/尿酸的本地记录与解释。
 *
 * 只做「这次读数落在常用参考范围的哪一段」和「比上次变化多少」，不做诊断、不给用药建议。
 * 参考范围取常见成人标准：腰围男 <90 cm、女 <85 cm（这里按更严格的 85 做提示），
 * 血压 <130/85 mmHg 为常用家庭自测参考，空腹血糖 3.9–6.1 mmol/L，尿酸 <420 μmol/L。
 */

/** 枚举值沿用 Kotlin 的 key（持久化与展示用）。 */
export enum BodyMetricKind {
  WEIGHT = 'weight',
  WAIST = 'waist',
  BLOOD_PRESSURE = 'bp',
  GLUCOSE = 'glucose',
  URIC = 'uric'
}

/** 对应 Kotlin 枚举构造参数 key/label/unit/hint。 */
export interface BodyMetricKindInfo {
  key: string
  label: string
  unit: string
  hint: string
}

export const BODY_METRIC_KIND_INFO: Record<BodyMetricKind, BodyMetricKindInfo> = {
  [BodyMetricKind.WEIGHT]: { key: 'weight', label: '体重', unit: 'kg', hint: '晨起空腹、同一台秤更可比' },
  [BodyMetricKind.WAIST]: { key: 'waist', label: '腰围', unit: 'cm', hint: '肚脐水平一圈，别收腹' },
  [BodyMetricKind.BLOOD_PRESSURE]: { key: 'bp', label: '血压', unit: 'mmHg', hint: '静坐 5 分钟后测，填收缩压/舒张压' },
  [BodyMetricKind.GLUCOSE]: { key: 'glucose', label: '空腹血糖', unit: 'mmol/L', hint: '空腹 8 小时以上' },
  [BodyMetricKind.URIC]: { key: 'uric', label: '尿酸', unit: 'μmol/L', hint: '以化验单为准' }
}

export namespace BodyMetricKind {
  /** Kotlin `entries` 的顺序。 */
  export const entries: readonly BodyMetricKind[] = [
    BodyMetricKind.WEIGHT,
    BodyMetricKind.WAIST,
    BodyMetricKind.BLOOD_PRESSURE,
    BodyMetricKind.GLUCOSE,
    BodyMetricKind.URIC
  ]

  export function fromKey(key: string): BodyMetricKind | null {
    return entries.find((it) => it === key) ?? null
  }

  export function key(kind: BodyMetricKind): string {
    return kind
  }

  export function label(kind: BodyMetricKind): string {
    return BODY_METRIC_KIND_INFO[kind].label
  }

  export function unit(kind: BodyMetricKind): string {
    return BODY_METRIC_KIND_INFO[kind].unit
  }

  export function hint(kind: BodyMetricKind): string {
    return BODY_METRIC_KIND_INFO[kind].hint
  }
}

export interface BodyMetricReading {
  id: number
  kind: BodyMetricKind
  value: number
  /** 血压的舒张压；其他指标为 null。 */
  second: number | null
  at: number
  note: string
}

function signed(v: number): string {
  const text = Number.isFinite(v) && v === Math.trunc(v) ? String(Math.trunc(v)) : v.toFixed(1)
  return v > 0 ? `+${text}` : text
}

export const BodyMetrics = {
  /** 读数解释：只说落在哪一段与要不要复测，不替代检查。 */
  interpret(kind: BodyMetricKind, value: number, second: number | null = null): string {
    switch (kind) {
      case BodyMetricKind.WEIGHT:
        return '单次体重受水分和进食影响，看一周趋势比看一天更准。'
      case BodyMetricKind.WAIST:
        if (value < 85.0) return '在常用参考范围内（男 <90、女 <85 cm）。'
        if (value < 90.0) return '接近常用上限，继续留意腰围变化。'
        return '高于常用参考（男 <90、女 <85 cm），建议结合体重与运动一起看。'
      case BodyMetricKind.BLOOD_PRESSURE: {
        const dia = second ?? Number.NaN
        if (!Number.isFinite(dia)) return '请同时记录舒张压，单看收缩压意义有限。'
        if (value >= 140.0 || dia >= 90.0) return '偏高。建议安静休息后复测，并带着记录咨询医生。'
        if (value >= 130.0 || dia >= 85.0) return '略高于常用家庭参考（<130/85），可连续几天同一时间再测。'
        if (value < 90.0 || dia < 60.0) return '偏低。若有头晕乏力，建议咨询医生。'
        return '在常用家庭参考范围内。'
      }
      case BodyMetricKind.GLUCOSE:
        if (value < 3.9) return '偏低。若伴随心慌出汗，及时补充碳水并咨询医生。'
        if (value <= 6.1) return '在常用空腹参考范围内（3.9–6.1 mmol/L）。'
        if (value <= 7.0) return '略高于常用空腹参考，建议复查空腹血糖。'
        return '明显高于常用空腹参考，建议尽快就医确认。'
      case BodyMetricKind.URIC:
        return value <= 420.0
          ? '在常用参考范围内（<420 μmol/L）。'
          : '高于常用参考（<420 μmol/L），建议结合饮食与医生意见看。'
    }
  },

  /** 与上一条同类记录比较；没有上一条或类型不同就返回 null。 */
  change(kind: BodyMetricKind, latest: BodyMetricReading, previous: BodyMetricReading | null): string | null {
    if (previous === null || previous.kind !== kind) return null
    if (kind === BodyMetricKind.BLOOD_PRESSURE) {
      const d1 = latest.value - previous.value
      const d2 = (latest.second ?? 0.0) - (previous.second ?? 0.0)
      if (d1 === 0.0 && d2 === 0.0) return '与上次持平'
      return `较上次 ${signed(d1)}/${signed(d2)} mmHg`
    }
    const diff = latest.value - previous.value
    if (diff === 0.0) return '与上次持平'
    const unit = BodyMetricKind.unit(kind).length === 0 ? '' : ` ${BodyMetricKind.unit(kind)}`
    return `较上次 ${signed(diff)}${unit}`
  }
}
