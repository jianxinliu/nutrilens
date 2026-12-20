import { describe, expect, test } from 'vitest'
import { ToolText } from './ToolText'

describe('ToolText', () => {
  test('cleanText_stripsHighlightTags', () => {
    expect(ToolText.cleanText('<em>粉皮</em>的热量')).toBe('粉皮的热量')
  })

  test('cleanText_decodesEntitiesAndCollapsesSpace', () => {
    expect(ToolText.cleanText('A &amp; B&nbsp;·&#32;100g')).toBe('A & B · 100g')
    expect(ToolText.cleanText('钙 &lt; 钠 &gt; 钾')).toBe('钙 < 钠 > 钾')
  })

  test('cleanText_dropsScriptAndTableMarkup', () => {
    expect(ToolText.cleanText('<script>x()</script>营养成分<table><tr><td>能量</td></tr></table>')).toBe(
      '营养成分 能量',
    )
  })

  test('usableUrl_requiresAbsoluteHttpHost', () => {
    expect(ToolText.isUsableUrl('https://www.msdmanuals.cn/home/xyz')).toBe(true)
    expect(ToolText.isUsableUrl('http://who.int/news')).toBe(true)
    expect(ToolText.isUsableUrl('/redirect?u=1')).toBe(false)
    expect(ToolText.isUsableUrl('javascript:void(0)')).toBe(false)
    expect(ToolText.isUsableUrl('https://localhost')).toBe(false)
  })

  test('clipWithNotice_keepsShortText', () => {
    expect(ToolText.clipWithNotice('短文', 100)).toBe('短文')
  })

  test('clipWithNotice_appendsExplicitNotice', () => {
    const raw = '配料'.repeat(200)
    const out = ToolText.clipWithNotice(raw, 40)
    expect(out.startsWith('配料'.repeat(20).slice(0, 40).trimEnd()) || out.startsWith(raw.slice(0, 40).trimEnd())).toBe(true)
    expect(out).toContain('已截断')
    expect(out).toContain(`共 ${raw.length} 字`)
    expect(out).toContain('前 40 字')
    expect(out).toContain('后续内容未提供')
    expect(out).not.toContain('指定范围')
  })
})

describe('ToolTextDisplayTitle', () => {
  test('dateOnlyTitle_fallsBackToSite', () => {
    expect(ToolText.displayTitle('26 November 2026', 'European Food Safety Authority')).toBe('European Food Safety Authority')
  })

  test('latexFragmentIsStripped', () => {
    const t = ToolText.displayTitle(String.raw`MINUTES OF THE \(\30^{\text{th}}\) PLENARY MEETING`, 'EFSA')
    expect(t).not.toContain('\\(')
    expect(t).toContain('MINUTES')
  })

  test('personListTitle_fallsBackToSite', () => {
    expect(ToolText.displayTitle('– Working Group Members: Gabriele Aquilina, Vasileios', 'EFSA')).toBe('EFSA')
  })

  test('normalTitle_keepsAndTruncates', () => {
    expect(ToolText.displayTitle('BHT 的安全性评估', 'EFSA')).toBe('BHT 的安全性评估')
    expect(ToolText.displayTitle('x'.repeat(200), 'EFSA').endsWith('…')).toBe(true)
  })
})
