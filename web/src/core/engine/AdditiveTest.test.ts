import { describe, expect, test } from 'vitest'
// @ts-expect-error -- web 不依赖 @types/node；Vitest 在 Node 中运行，运行时存在。
import { readFileSync } from 'node:fs'
import { AdditiveLibrary } from './Additives'
import { IngredientParser } from './IngredientParser'

function fixture(name: string): string {
  return readFileSync(
    new URL(`../../../../android/engine/src/test/resources/ocr/${name}`, import.meta.url),
    'utf8'
  )
}

/** 食品添加剂库与配料表解析测试。 */
describe('Additive', () => {
  test('searchByName', () => {
    const r = AdditiveLibrary.search('苯甲酸钠')
    expect(r.some((it) => it.id === 'sodium-benzoate')).toBe(true)
  })

  test('searchByInsAndCategory', () => {
    expect(AdditiveLibrary.search('E951').some((it) => it.id === 'aspartame')).toBe(true)
    expect(AdditiveLibrary.search('防腐剂').some((it) => it.category.includes('防腐剂'))).toBe(true)
  })

  test('searchByCommonFood', () => {
    const r = AdditiveLibrary.search('饮料')
    expect(r.length).toBeGreaterThan(0)
    expect(r.some((it) => it.commonFoods.some((f) => f.includes('饮料')))).toBe(true)
  })

  test('parsePlainIngredientList', () => {
    const a = IngredientParser.parse('配料：水、白砂糖、柠檬酸、苯甲酸钠、食用香精')
    expect(a.ok).toBe(true)
    expect(a.items.length).toBe(5)
    expect(new Set(a.additives.map((it) => it.id))).toEqual(
      new Set(['citric-acid', 'sodium-benzoate', 'food-flavoring'])
    )
    expect(a.verdictLevel).toBe('low')
  })

  test('parseAdditivesInsideParentheses', () => {
    const a = IngredientParser.parse(
      '配料：饮用水、白砂糖、乳粉、食品添加剂（卡拉胶、单双甘油脂肪酸酯、安赛蜜）、食用香精'
    )
    const ids = new Set(a.additives.map((it) => it.id))
    for (const id of ['carrageenan', 'mono-diglycerides', 'acesulfame-k', 'food-flavoring']) {
      expect(ids.has(id)).toBe(true)
    }
    expect(a.verdictLevel).toBe('note')
  })

  test('parseNitriteIsCaution', () => {
    const a = IngredientParser.parse('配料：猪肉、食用盐、白砂糖、亚硝酸钠、异抗坏血酸钠、谷氨酸钠')
    expect(a.verdictLevel).toBe('caution')
    expect(a.additives.some((it) => it.id === 'sodium-nitrite')).toBe(true)
    expect(a.additives.some((it) => it.id === 'sodium-erythorbate')).toBe(true)
  })

  test('noAdditivesStillOk', () => {
    const a = IngredientParser.parse('配料：水、小麦粉、食用盐')
    expect(a.ok).toBe(true)
    expect(a.items.length).toBe(3)
    expect(a.additives.length).toBe(0)
    expect(a.verdictLevel).toBe('unknown')
  })

  test('quickScoreDetectsIngredientText', () => {
    const score = IngredientParser.quickScore('配料：水、白砂糖、柠檬酸、苯甲酸钠、食用香精')
    expect(score).toBeGreaterThanOrEqual(5)
  })

  test('longNamePriorityAvoidsFalseMatch', () => {
    const ids = AdditiveLibrary.findAllIn('亚硝酸钠').map((it) => it.id)
    expect(ids).toEqual(['sodium-nitrite'])
    const ids2 = AdditiveLibrary.findAllIn('山梨酸钾').map((it) => it.id)
    expect(ids2).toEqual(['potassium-sorbate'])
  })

  // ---------- 真机多栏包装：配料与其它栏目被 OCR 拼在同一行（盒马甜菜根粉 / 复合姜黄粉实拍） ----------
  test('multiColumnPackage_beet', () => {
    const t = [
      '青海*甜菜根粉（固体饮料）',
      '配料只有甜菜根',
      '营养成分表 产品名称：青海甜菜根粉',
      '项目 每100克 NRV% 产品类型：蔬菜粉固体饮料 配料：甜菜根',
      '能量 1309干焦 16% 甜菜根汁含量100%',
      '蛋白质 12.0克 20% 执行标准：GB/T29602'
    ].join('\n')
    const a = IngredientParser.parse(t)
    expect(a.ok).toBe(true)
    expect(a.items.map((it) => it.text)).toEqual(['甜菜根'])
  })

  test('missingColon_turmeric', () => {
    const t = [
      '钙 571毫克 71%',
      '产品名称：复合姜黄粉',
      '产品类型：香辛料调味品',
      '配料姜黄（添加量46%），肉桂，姜，',
      '黑胡椒，肉豆蔻，丁香',
      '执行标准：Q/XHCH0005S',
      '净含量：90克（3克×30）'
    ].join('\n')
    const a = IngredientParser.parse(t)
    expect(a.items.map((it) => it.text)).toEqual([
      '姜黄（添加量46%）',
      '肉桂',
      '姜',
      '黑胡椒',
      '肉豆蔻',
      '丁香'
    ])
  })

  // ---------- 配料本身的判断 ----------
  test('judge_sugarFirstIsWarnNotReject', () => {
    const a = IngredientParser.parse('配料：白砂糖、小麦粉、氢化植物油、全脂乳粉、鸡蛋、食用盐、碳酸氢钠')
    const i = a.insights
    expect(i.level).toBe('warn')
    expect(i.flags.some((f) => f.level === 'warn' && f.title.includes('糖是第一位配料'))).toBe(true)
    expect(i.sugarSources).toContain('白砂糖')
    expect(i.transFatRisk).toContain('氢化植物油')
    expect(Object.keys(i.allergens)).toEqual(
      expect.arrayContaining(['含麸质谷物', '乳及乳制品', '蛋类'])
    )
  })

  test('judge_simpleIsGood', () => {
    const i = IngredientParser.parse('配料：甜菜根').insights
    expect(i.level).toBe('good')
    expect(i.flags[0]!.title.includes('配料简单')).toBe(true)
    expect(Object.keys(i.allergens).length).toBe(0)
  })

  test('judge_sweetenerNotSugar', () => {
    const i = IngredientParser.parse('配料：水、赤藓糖醇、三氯蔗糖、柠檬酸、乳酸钙、食用香精').insights
    expect(i.sugarSources).toEqual([])
    for (const name of ['赤藓糖醇', '三氯蔗糖']) {
      expect(i.sweeteners).toContain(name)
    }
    expect(i.allergens).not.toHaveProperty('乳及乳制品')
  })

  test('judge_multipleSugars', () => {
    const i = IngredientParser.parse('配料：水、牛奶、白砂糖、果葡糖浆、可可粉、卡拉胶').insights
    expect(i.sugarSources).toEqual(['白砂糖', '果葡糖浆'])
    expect(i.flags.some((f) => f.level === 'warn' && f.title.includes('2 种添加糖'))).toBe(true)
    expect(i.allergens).not.toHaveProperty('大豆')
  })

  test('judge_milkSugarIsNotAddedSugar', () => {
    const i = IngredientParser.parse('配料：生牛乳、乳粉、白砂糖、乳清蛋白粉').insights
    expect(i.sugarSources).toEqual(['白砂糖'])
  })

  test('judge_nutsFatIsNaturalNotWarned', () => {
    const i = IngredientParser.parse('配料：花生、核桃仁、腰果、食用盐').insights
    expect(i.flags.some((f) => f.level === 'warn' && f.title.includes('油脂'))).toBe(false)
    expect(i.flags.some((f) => f.title.includes('天然食材'))).toBe(true)
  })

  test('judge_100PercentCocoaIsGood', () => {
    const i = IngredientParser.parse('配料：可可液块、可可脂、白砂糖、大豆磷脂').insights
    expect(i.level).not.toBe('bad')
  })

  test('judge_partiallyHydrogenatedIsBad', () => {
    const i = IngredientParser.parse('配料：小麦粉、部分氢化植物油、白砂糖、食用盐').insights
    expect(i.level).toBe('bad')
    expect(i.flags.some((f) => f.level === 'bad' && f.title.includes('部分氢化'))).toBe(true)
  })

  test('judge_niacinamideOrDefaultAdditiveNotAlarming', () => {
    const i = IngredientParser.parse('配料：水、白砂糖、柠檬酸、柠檬酸钠、维生素C、食用香精').insights
    expect(i.flags.some((f) => f.level === 'bad')).toBe(false)
    expect(i.level).not.toBe('bad')
  })

  test('judge_saltCondimentReminderIsNotRejection', () => {
    const i = IngredientParser.parse('配料：水、大豆、小麦粉、食用盐').insights
    expect(i.level).not.toBe('bad')
  })

  /** 真机 OCR 原文（盒马姜黄粉），配料标题漏了冒号。 */
  test('realOcr_turmeric', () => {
    const a = IngredientParser.parse(fixture('ing_turmeric.txt'))
    expect(a.items.map((it) => it.text)).toEqual([
      '姜黄（添加量46%）',
      '肉桂',
      '姜',
      '黑胡椒',
      '肉豆蔻',
      '丁香'
    ])
  })

  /** 真机 OCR 原文（羽衣甘蓝粉）。 */
  test('realOcr_kale', () => {
    const a = IngredientParser.parse(fixture('ing_kale.txt'))
    expect(a.items.map((it) => it.text)).toEqual(['羽衣甘蓝'])
  })

  /** 真机 OCR 原文（可可粉），「配」和「料：可可豆」被拆成两行；以前把整张包装 82 行都当成配料。 */
  test('realOcr_cocoa_splitHeader', () => {
    const a = IngredientParser.parse(fixture('ing_cocoa.txt'))
    expect(a.items.map((it) => it.text)).toEqual(['可可豆'])
  })

  /** 整张包装文字里没有「配料」标题时，不能把产品名、地址等当成配料。 */
  test('noHeader_wholePackage_isNotOk', () => {
    const t = '天然生可可粉\n营养成分表\n能量 1484千焦\n生产商：某某公司\n地址：江苏\n净含量：100克\n保质期：18个月'
    expect(IngredientParser.parse(t).ok).toBe(false)
  })

  /** 手动粘贴、没有标题的短配料表仍然能用。 */
  test('noHeader_shortPasted_isOk', () => {
    const a = IngredientParser.parse('水、白砂糖、柠檬酸')
    expect(a.items.map((it) => it.text)).toEqual(['水', '白砂糖', '柠檬酸'])
  })
})
