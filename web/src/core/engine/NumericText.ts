/**
 * 营养数值文本归一化。
 *
 * 包装标签上的逗号有两种含义：千分位（钠 1,200mg）和小数逗号（脂肪 0,5g）。
 * AI 识别文本与 OCR 文本都会经过这里，统一判定口径，避免同一份标签被读出
 * 相差三个数量级的结果。
 */

/** 形如 1,200 / 12,345,678：逗号后恰好三位数字，按千分位处理。 */
const THOUSANDS = /^\d{1,3}(,\d{3})+$/

/** 形如 0,5 / 12,5：逗号后一到两位数字，按小数逗号处理。 */
const DECIMAL_COMMA = /^\d+,\d{1,2}$/

/** 形如 0,500：千分位不会以 0 开头，前导 0 的三位小数按小数读。 */
const LEADING_ZERO_DECIMAL = /^0,\d{1,3}$/

function normalize(raw: string): string | null {
  const s = raw.trim().replace(/[.,]+$/, '')
  if (s.length === 0) return null
  let normalized: string
  if (s.includes(',') && s.includes('.')) {
    normalized = s.replaceAll(',', '')
  } else if (LEADING_ZERO_DECIMAL.test(s)) {
    normalized = s.replace(',', '.')
  } else if (THOUSANDS.test(s)) {
    normalized = s.replaceAll(',', '')
  } else if (DECIMAL_COMMA.test(s)) {
    normalized = s.replace(',', '.')
  } else if (s.includes(',')) {
    normalized = s.replaceAll(',', '')
  } else {
    normalized = s
  }
  return Number.isNaN(Number(normalized)) ? null : normalized
}

export const NumericText = { normalize }
