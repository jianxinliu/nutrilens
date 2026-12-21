/* [INPUT]: 依赖 HistoryEntity、ScanSessions.displayName、ProductRecord 与 Analyzer/IngredientParser */
/* [OUTPUT]: 导出 ProductCompare（两款商品同屏 PK 对比纯函数，含逐项优胜与一句话推荐结论） */
/* [POS]: core/engine 的商品横向对比引擎，零网络成本，供记录页 PK 对比弹层与 AI 对比提问复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

import type { HistoryEntity } from '../data/Entities'
import { ScanSessions } from '../data/ScanSessions'
import { decodeProductRecord } from '../ai/ProductRecord'
import { Analyzer } from './Analyzer'
import { IngredientParser } from './IngredientParser'
import { LabelParser } from './LabelParser'

export type CompareWinner = 'a' | 'b' | 'tie' | 'none'

export interface CompareRow {
  id: string
  label: string
  aText: string
  bText: string
  winner: CompareWinner
  note?: string
}

export interface ProductCompareResult {
  aName: string
  bName: string
  aVerdict: string
  bVerdict: string
  rows: CompareRow[]
  winner: CompareWinner
  headline: string
  summary: string
  askPrompt: string
}

interface ExtractedMetrics {
  name: string
  verdictTitle: string
  verdictScore: number
  energyKJ: number | null
  proteinG: number | null
  fatG: number | null
  sugarG: number | null
  sodiumMg: number | null
  additiveCount: number | null
}

function verdictScore(level: string): number {
  const l = level.trim().toLowerCase()
  if (l === 'good' || l === 'great' || l === 'pass') return 4
  if (l === 'ok' || l === 'info' || l === 'neutral') return 3
  if (l === 'warn' || l === 'warning') return 2
  if (l === 'bad' || l === 'danger' || l === 'high') return 1
  return 0
}

function positiveOrNull(n: number | null | undefined): number | null {
  return typeof n === 'number' && Number.isFinite(n) && n > 0 ? n : null
}

function nonNegOrNull(n: number | null | undefined): number | null {
  return typeof n === 'number' && Number.isFinite(n) && n >= 0 ? n : null
}

function extractMetrics(item: HistoryEntity): ExtractedMetrics {
  const name = ScanSessions.displayName(item)
  const verdictTitle = ScanSessions.displayVerdictTitle(item.verdictTitle) || '—'
  let energyKJ: number | null = null
  let sugarG: number | null = null
  let sodiumMg: number | null = null
  let proteinG: number | null = null
  let fatG: number | null = null
  let additiveCount: number | null = null

  // 优先解析 rawText 的 per100：rawText 里「未标注」是 undefined、「真为 0（如无糖）」是 0，无歧义。
  if (item.kind === 'product' && item.rawText.trim() !== '') {
    const rec = decodeProductRecord(item.rawText)
    if (rec !== null) {
      if (rec.nutritionText.trim() !== '') {
        const analysis = Analyzer.analyze(LabelParser.parse(rec.nutritionText))
        if (analysis.ok) {
          energyKJ = nonNegOrNull(analysis.per100['energy'])
          proteinG = nonNegOrNull(analysis.per100['protein'])
          fatG = nonNegOrNull(analysis.per100['fat'])
          sugarG = nonNegOrNull(analysis.per100['sugar'])
          sodiumMg = nonNegOrNull(analysis.per100['sodium'])
        }
      }
      if (rec.ingredientsRaw.trim() !== '') {
        const ing = IngredientParser.parse(rec.ingredientsRaw)
        if (ing.ok) additiveCount = ing.additives.length
      }
    }
  } else if (item.kind === 'nutrition' && item.rawText.trim() !== '') {
    const analysis = Analyzer.analyze(LabelParser.parse(item.rawText))
    if (analysis.ok) {
      energyKJ = nonNegOrNull(analysis.per100['energy'])
      proteinG = nonNegOrNull(analysis.per100['protein'])
      fatG = nonNegOrNull(analysis.per100['fat'])
      sugarG = nonNegOrNull(analysis.per100['sugar'])
      sodiumMg = nonNegOrNull(analysis.per100['sodium'])
    }
  } else if ((item.kind === 'ingredients' || item.kind === 'ingredient') && item.rawText.trim() !== '') {
    const ing = IngredientParser.parse(item.rawText)
    if (ing.ok) additiveCount = ing.additives.length
  }

  // rawText 缺失或未解析出营养项时，再回退顶层数值列。
  if (energyKJ === null) energyKJ = positiveOrNull(item.energyKJ)
  if (sugarG === null) sugarG = positiveOrNull(item.sugarG)
  if (sodiumMg === null) sodiumMg = positiveOrNull(item.sodiumMg)

  return {
    name,
    verdictTitle,
    verdictScore: verdictScore(item.verdictLevel),
    energyKJ,
    proteinG,
    fatG,
    sugarG,
    sodiumMg,
    additiveCount,
  }
}

function fmt(n: number | null, unit: string, digits = 1): string {
  if (n === null) return '—'
  const rounded = Number(n.toFixed(digits))
  return `${rounded} ${unit}`
}

function pickLower(a: number | null, b: number | null, minDiff: number): CompareWinner {
  if (a === null || b === null) return 'none'
  if (Math.abs(a - b) < minDiff) return 'tie'
  return a < b ? 'a' : 'b'
}

function pickHigher(a: number | null, b: number | null, minDiff: number): CompareWinner {
  if (a === null || b === null) return 'none'
  if (Math.abs(a - b) < minDiff) return 'tie'
  return a > b ? 'a' : 'b'
}

export const ProductCompare = {
  compare(aItem: HistoryEntity, bItem: HistoryEntity): ProductCompareResult {
    const a = extractMetrics(aItem)
    const b = extractMetrics(bItem)

    const verdictWinner: CompareWinner =
      a.verdictScore === 0 || b.verdictScore === 0
        ? 'none'
        : a.verdictScore === b.verdictScore
          ? 'tie'
          : a.verdictScore > b.verdictScore
            ? 'a'
            : 'b'

    const rows: CompareRow[] = [
      {
        id: 'verdict',
        label: '综合结论',
        aText: a.verdictTitle,
        bText: b.verdictTitle,
        winner: verdictWinner,
      },
      {
        id: 'energy',
        label: '能量 / 100g',
        aText: fmt(a.energyKJ, 'kJ', 0),
        bText: fmt(b.energyKJ, 'kJ', 0),
        winner: pickLower(a.energyKJ, b.energyKJ, 120),
        note: '参考值，低脂高蛋白并非绝对',
      },
      {
        id: 'protein',
        label: '蛋白质 / 100g',
        aText: fmt(a.proteinG, 'g', 1),
        bText: fmt(b.proteinG, 'g', 1),
        winner: pickHigher(a.proteinG, b.proteinG, 1.5),
      },
      {
        id: 'sugar',
        label: '糖 / 100g',
        aText: fmt(a.sugarG, 'g', 1),
        bText: fmt(b.sugarG, 'g', 1),
        winner: pickLower(a.sugarG, b.sugarG, 1.5),
      },
      {
        id: 'sodium',
        label: '钠 / 100g',
        aText: fmt(a.sodiumMg, 'mg', 0),
        bText: fmt(b.sodiumMg, 'mg', 0),
        winner: pickLower(a.sodiumMg, b.sodiumMg, 60),
      },
      {
        id: 'additives',
        label: '添加剂数',
        aText: a.additiveCount === null ? '—' : `${a.additiveCount} 种`,
        bText: b.additiveCount === null ? '—' : `${b.additiveCount} 种`,
        winner: pickLower(a.additiveCount, b.additiveCount, 1),
      },
    ].filter((r) => r.aText !== '—' || r.bText !== '—')

    // 计分：综合结论权重 2，糖/钠/蛋白/添加剂各权重 1（能量不计硬胜负避免误伤坚果/全脂奶）
    let scoreA = 0
    let scoreB = 0
    const reasonsA: string[] = []
    const reasonsB: string[] = []
    for (const r of rows) {
      if (r.id === 'energy') continue
      const w = r.id === 'verdict' ? 2 : 1
      const labelShort =
        r.id === 'verdict'
          ? '综合结论更优'
          : r.id === 'protein'
            ? '蛋白更高'
            : r.id === 'sugar'
              ? '糖更低'
              : r.id === 'sodium'
                ? '钠更低'
                : '添加剂更少'
      if (r.winner === 'a') {
        scoreA += w
        reasonsA.push(labelShort)
      } else if (r.winner === 'b') {
        scoreB += w
        reasonsB.push(labelShort)
      }
    }

    let winner: CompareWinner = 'tie'
    let headline = '两款各有侧重，按需求选择'
    let summary = '营养和配料各有优劣，可结合控糖、控钠或补蛋白的目标决定。'
    if (scoreA > scoreB) {
      winner = 'a'
      headline = `更推荐「${a.name}」`
      summary = reasonsA.length > 0 ? `优势：${reasonsA.join('、')}。` : '整体表现更均衡。'
    } else if (scoreB > scoreA) {
      winner = 'b'
      headline = `更推荐「${b.name}」`
      summary = reasonsB.length > 0 ? `优势：${reasonsB.join('、')}。` : '整体表现更均衡。'
    }

    const askPrompt = `帮我对比这两款食品，结合我的健康目标直接告诉我选哪款更合适：\n1) ${a.name}（${a.verdictTitle}，能量 ${fmt(a.energyKJ, 'kJ', 0)}，糖 ${fmt(a.sugarG, 'g', 1)}，钠 ${fmt(a.sodiumMg, 'mg', 0)}）\n2) ${b.name}（${b.verdictTitle}，能量 ${fmt(b.energyKJ, 'kJ', 0)}，糖 ${fmt(b.sugarG, 'g', 1)}，钠 ${fmt(b.sodiumMg, 'mg', 0)}）`

    return {
      aName: a.name,
      bName: b.name,
      aVerdict: a.verdictTitle,
      bVerdict: b.verdictTitle,
      rows,
      winner,
      headline,
      summary,
      askPrompt,
    }
  },
}
