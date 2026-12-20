/**
 * [INPUT]: 依赖 vitest、引擎数据/规则库（Additives/FoodStandards/GlycemicIndex/BodyMetrics）、ScanMode 与 ./referenceUtils 导出
 * [OUTPUT]: 覆盖添加剂检索/初始命中、标准检索/分组/徽标、GI 筛选/分组、指标解析/格式化/历史分组与手动输入分派的纯函数单测
 * [POS]: features/reference 的纯逻辑回归测试，node 环境运行，不挂载 React 或 DOM
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { AdditiveLibrary, AdditiveRisk } from '../../core/engine/Additives'
import { FoodStandardLibrary } from '../../core/engine/FoodStandards'
import { GlycemicGrade, GlycemicIndex } from '../../core/engine/GlycemicIndex'
import { BodyMetricKind } from '../../core/engine/BodyMetrics'
import { ScanMode } from '../../core/app/Navigation'
import type { BodyMetricEntity } from '../../core/data/Entities'
import {
  ADDITIVE_RISK_LABEL,
  ADDITIVE_RISK_ORDER,
  BODY_METRIC_KINDS,
  GI_GRADE_ORDER,
  MANUAL_SAMPLE_INGREDIENTS,
  MANUAL_SAMPLE_NUTRITION,
  METRIC_NOTE_MAX,
  STANDARD_NOTE_DEFAULT,
  additiveRiskTone,
  browseGlycemicSections,
  browseStandardSections,
  clampMetricNote,
  filterAdditives,
  filterGlycemic,
  formatMetricAt,
  formatMetricReading,
  glycemicGradeTone,
  glycemicMatchLabel,
  groupBodyMetrics,
  initialAdditiveId,
  initialStandardExpanded,
  initialStandardQuery,
  isGlycemicGrouped,
  isStandardSearching,
  manualCopy,
  manualSubmitKind,
  metricChange,
  metricHint,
  metricInputError,
  metricInterpretation,
  metricLabel,
  metricSecondFieldLabel,
  metricUnit,
  metricValueFieldLabel,
  nextGlycemicGrade,
  parseDecimal,
  parseMetricInput,
  relatedStandards,
  sanitizeDecimalInput,
  searchStandards,
  standardKindLabel,
  standardKindTone,
  standardNote,
  toggleAdditiveRisk,
} from './referenceUtils'

let nextId = 1

function metricRow(
  kind: BodyMetricKind | string,
  value: number,
  second: number | null,
  at: number,
  note = '',
): BodyMetricEntity {
  return { id: nextId++, kind, value, second, at, note }
}

describe('添加剂百科纯函数', () => {
  test('空查询返回整库，关键字与风险筛选同时生效', () => {
    const all = filterAdditives('', null)
    expect(all).toHaveLength(AdditiveLibrary.all.length)

    const matched = filterAdditives('苯甲酸', null)
    expect(matched.length).toBeGreaterThan(0)
    expect(matched.some((item) => item.id === 'sodium-benzoate')).toBe(true)

    const caution = filterAdditives('苯甲酸', AdditiveRisk.CAUTION)
    expect(caution.every((item) => item.risk === AdditiveRisk.CAUTION)).toBe(true)
    expect(caution.length).toBeLessThan(matched.length)

    for (const risk of ADDITIVE_RISK_ORDER) {
      const filtered = filterAdditives('', risk)
      expect(filtered.length).toBeGreaterThan(0)
      expect(filtered.every((item) => item.risk === risk)).toBe(true)
      expect(ADDITIVE_RISK_LABEL[risk].length).toBeGreaterThan(0)
    }
  })

  test('风险筛选芯片重复点击取消，切换到其它等级直接替换', () => {
    expect(toggleAdditiveRisk(null, AdditiveRisk.LOW)).toBe(AdditiveRisk.LOW)
    expect(toggleAdditiveRisk(AdditiveRisk.LOW, AdditiveRisk.LOW)).toBeNull()
    expect(toggleAdditiveRisk(AdditiveRisk.LOW, AdditiveRisk.CAUTION)).toBe(AdditiveRisk.CAUTION)
    expect(toggleAdditiveRisk(null, AdditiveRisk.NOTE)).toBe(AdditiveRisk.NOTE)
  })

  test('风险等级语义色固定映射到状态色', () => {
    expect(additiveRiskTone(AdditiveRisk.LOW)).toBe('SUCCESS')
    expect(additiveRiskTone(AdditiveRisk.NOTE)).toBe('WARNING')
    expect(additiveRiskTone(AdditiveRisk.CAUTION)).toBe('DANGER')
  })

  test('来源带入的名称/别名定位初始展开项', () => {
    const first = AdditiveLibrary.all[0]
    if (!first) throw new Error('测试前提：添加剂库非空')
    expect(initialAdditiveId(null)).toBeNull()
    expect(initialAdditiveId('   ')).toBeNull()

    expect(initialAdditiveId('苯甲酸钠')).toBe('sodium-benzoate')
    expect(initialAdditiveId('苯甲酸')).toBe('sodium-benzoate')
    expect(initialAdditiveId(first.name)).toBe(first.id)
    if (first.aliases[0]) {
      expect(initialAdditiveId(first.aliases[0])).toBe(first.id)
    }
    expect(initialAdditiveId('不存在的添加剂xyz')).toBeNull()
  })
})

describe('食品标准百科纯函数', () => {
  const standard = FoodStandardLibrary.all[0]
  if (!standard) throw new Error('测试前提：标准库非空')

  test('标准号预填：命中用规范化标准号，未知保留原文并等待补充后展开', () => {
    expect(initialStandardQuery(null)).toBe('')
    expect(initialStandardQuery('   ')).toBe('')
    expect(initialStandardQuery(standard.code)).toBe(standard.code)
    expect(initialStandardQuery(`  ${standard.code}  `)).toBe(standard.code)
    expect(initialStandardQuery('GB/T 999999')).toBe('GB/T 999999')

    expect(initialStandardExpanded(standard.code)).toBe(standard.code)
    expect(initialStandardExpanded('GB/T 999999')).toBeNull()
    expect(initialStandardExpanded(null)).toBeNull()
  })

  test('标准说明：空值用通用说明，企业标准给专属说明', () => {
    expect(standardNote(null)).toBe(STANDARD_NOTE_DEFAULT)
    expect(standardNote('')).toBe(STANDARD_NOTE_DEFAULT)
    expect(standardNote(standard.code)).toBe(STANDARD_NOTE_DEFAULT)
    expect(standardNote('Q/ABC 0001S')).toContain('企业标准')
  })

  test('标准徽标文案与语义色', () => {
    expect(standardKindLabel('强制性国家标准')).toBe('强制性')
    expect(standardKindLabel('推荐性国家标准')).toBe('推荐性')
    expect(standardKindLabel('行业标准')).toBe('行业标准')
    expect(standardKindLabel('  ')).toBe('')

    expect(standardKindTone('强制性国家标准')).toBe('INFO')
    expect(standardKindTone('推荐性国家标准')).toBe('SUCCESS')
    expect(standardKindTone('行业标准')).toBe('NEUTRAL')
  })

  test('搜索态与浏览态切换：有检索词或补查中隐藏品类筛选', () => {
    expect(isStandardSearching('', false)).toBe(false)
    expect(isStandardSearching('   ', false)).toBe(false)
    expect(isStandardSearching('米', false)).toBe(true)
    expect(isStandardSearching('', true)).toBe(true)
    expect(isStandardSearching('   ', true)).toBe(true)
  })

  test('标准搜索：空查询不铺整库，标准号精确命中排第一，受品类约束', () => {
    expect(searchStandards('', '全部')).toEqual([])
    expect(searchStandards('   ', '全部')).toEqual([])

    const byCode = searchStandards(standard.code, '全部')
    expect(byCode[0]?.code).toBe(standard.code)

    const category = FoodStandardLibrary.browseCategory(standard)
    const inCategory = searchStandards(standard.title, category)
    expect(inCategory.some((item) => item.code === standard.code)).toBe(true)
    expect(inCategory.every((item) => FoodStandardLibrary.browseCategory(item) === category)).toBe(true)

    expect(searchStandards(standard.code, '不存在的品类')).toEqual([])
    expect(searchStandards('不存在的标准xyz', '全部')).toEqual([])
  })

  test('浏览分组：跳过「全部」、按品类过滤、合计与整库一致', () => {
    const allSections = browseStandardSections('全部')
    expect(allSections.every((section) => section.category !== '全部')).toBe(true)
    expect(allSections.every((section) => section.items.length > 0)).toBe(true)
    expect(allSections.reduce((sum, section) => sum + section.items.length, 0)).toBe(
      FoodStandardLibrary.all.length,
    )

    const category = FoodStandardLibrary.browseCategory(standard)
    const one = browseStandardSections(category)
    expect(one).toHaveLength(1)
    expect(one[0]?.category).toBe(category)
    expect(one[0]?.items.some((item) => item.code === standard.code)).toBe(true)
    expect(browseStandardSections('不存在的品类')).toEqual([])
  })

  test('相关标准：本地有条目才标记可跳转', () => {
    const withRelated = FoodStandardLibrary.all.find((item) => item.related.length > 0)
    if (!withRelated) throw new Error('测试前提：至少一条标准带相关标准')
    const related = relatedStandards(withRelated)
    expect(related.map((item) => item.code)).toEqual(withRelated.related)
    for (const item of related) {
      expect(item.exists).toBe(FoodStandardLibrary.byCode(item.code) !== null)
    }
    expect(related.some((item) => item.exists)).toBe(true)
  })
})

describe('食物升糖指数纯函数', () => {
  const all = GlycemicIndex.search('')

  test('分级顺序与语义色', () => {
    expect(GI_GRADE_ORDER).toEqual([GlycemicGrade.LOW, GlycemicGrade.MEDIUM, GlycemicGrade.HIGH])
    expect(glycemicGradeTone(GlycemicGrade.LOW)).toBe('SUCCESS')
    expect(glycemicGradeTone(GlycemicGrade.MEDIUM)).toBe('WARNING')
    expect(glycemicGradeTone(GlycemicGrade.HIGH)).toBe('DANGER')
  })

  test('无筛选返回全部，按分级过滤后只保留对应等级', () => {
    expect(all.length).toBeGreaterThan(0)
    expect(filterGlycemic('', null).map((food) => food.id)).toEqual(all.map((food) => food.id))

    for (const grade of GI_GRADE_ORDER) {
      const graded = filterGlycemic('', grade)
      expect(graded.length).toBeGreaterThan(0)
      expect(graded.every((food) => food.grade.key === grade.key)).toBe(true)
      expect(graded.length).toBeLessThan(all.length)
    }
  })

  test('搜索与分级可叠加，搜索前导空格不改变结果', () => {
    const food = all[0]
    if (!food) throw new Error('测试前提：GI 库非空')
    const searched = filterGlycemic(`  ${food.name}  `, null)
    expect(searched.some((item) => item.id === food.id)).toBe(true)
    const highOnly = filterGlycemic(food.name, GlycemicGrade.HIGH)
    expect(highOnly.every((item) => item.grade.key === GlycemicGrade.HIGH.key)).toBe(true)
    expect(filterGlycemic('不存在的食物xyz', null)).toEqual([])
  })

  test('空搜索且无分级时按品类分组，搜索或筛选后拉平', () => {
    expect(isGlycemicGrouped('', null)).toBe(true)
    expect(isGlycemicGrouped('   ', null)).toBe(true)
    expect(isGlycemicGrouped('米', null)).toBe(false)
    expect(isGlycemicGrouped('', GlycemicGrade.LOW)).toBe(false)
    expect(isGlycemicGrouped('米', GlycemicGrade.LOW)).toBe(false)
  })

  test('分级芯片再次点击取消，点「全部」传 null 清空', () => {
    expect(nextGlycemicGrade(null, GlycemicGrade.LOW)).toBe(GlycemicGrade.LOW)
    expect(nextGlycemicGrade(GlycemicGrade.LOW, GlycemicGrade.LOW)).toBeNull()
    expect(nextGlycemicGrade(GlycemicGrade.LOW, GlycemicGrade.HIGH)).toBe(GlycemicGrade.HIGH)
    expect(nextGlycemicGrade(GlycemicGrade.LOW, null)).toBeNull()
  })

  test('品类分组保持内置品类顺序，组内条目归属同一品类且合计为全库', () => {
    const sections = browseGlycemicSections()
    expect(sections.length).toBeGreaterThan(0)
    const categories = sections.map((section) => section.category)
    const configured = GlycemicIndex.categories.filter((category) => categories.includes(category))
    expect(categories).toEqual(configured)
    for (const section of sections) {
      expect(section.items.length).toBeGreaterThan(0)
      expect(section.items.every((food) => food.category === section.category)).toBe(true)
    }
    expect(sections.reduce((sum, section) => sum + section.items.length, 0)).toBe(all.length)
  })

  test('匹配计数文案区分空结果与有结果', () => {
    expect(glycemicMatchLabel(0)).toBe('没有匹配的食物')
    expect(glycemicMatchLabel(1)).toBe('匹配 1 条 · 点开看怎么换')
    expect(glycemicMatchLabel(12)).toBe('匹配 12 条 · 点开看怎么换')
  })
})

describe('身体指标纯函数', () => {
  test('输入过滤只保留数字与第一个小数点', () => {
    expect(sanitizeDecimalInput('12.5.6abc')).toBe('12.56')
    expect(sanitizeDecimalInput('-3')).toBe('3')
    expect(sanitizeDecimalInput(' 65,5 ')).toBe('655')
    expect(sanitizeDecimalInput('.5')).toBe('.5')
    expect(sanitizeDecimalInput('abc')).toBe('')
    expect(sanitizeDecimalInput('')).toBe('')
  })

  test('小数解析拒绝空值、零、负数与非数字，接受末尾小数点作为输入中间态', () => {
    expect(parseDecimal('65.5')).toBe(65.5)
    expect(parseDecimal(' 12 ')).toBe(12)
    expect(parseDecimal('12.')).toBe(12)
    expect(parseDecimal('0')).toBeNull()
    expect(parseDecimal('0.0')).toBeNull()
    expect(parseDecimal('')).toBeNull()
    expect(parseDecimal('   ')).toBeNull()
    expect(parseDecimal('.')).toBeNull()
    expect(parseDecimal('.5')).toBeNull()
    expect(parseDecimal('-3')).toBeNull()
    expect(parseDecimal('abc')).toBeNull()
    expect(parseDecimal('1e3')).toBeNull()
  })

  test('保存解析：主数值必填，仅血压读取选填舒张压且填写后必须有效', () => {
    expect(parseMetricInput(BodyMetricKind.WEIGHT, '65.5', '80')).toEqual({
      kind: BodyMetricKind.WEIGHT,
      value: 65.5,
      second: null,
    })
    expect(parseMetricInput(BodyMetricKind.WEIGHT, '', '80')).toBeNull()
    expect(parseMetricInput(BodyMetricKind.WEIGHT, 'abc', '80')).toBeNull()

    expect(parseMetricInput(BodyMetricKind.BLOOD_PRESSURE, '120', '')).toEqual({
      kind: BodyMetricKind.BLOOD_PRESSURE,
      value: 120,
      second: null,
    })
    expect(parseMetricInput(BodyMetricKind.BLOOD_PRESSURE, '120', '80')).toEqual({
      kind: BodyMetricKind.BLOOD_PRESSURE,
      value: 120,
      second: 80,
    })
    expect(parseMetricInput(BodyMetricKind.BLOOD_PRESSURE, '120', 'abc')).toBeNull()
    expect(parseMetricInput(BodyMetricKind.BLOOD_PRESSURE, '120', '0')).toBeNull()
    expect(parseMetricInput(BodyMetricKind.BLOOD_PRESSURE, 'abc', '80')).toBeNull()
  })

  test('就地校验只在已输入但无效时报错，并指出具体字段', () => {
    expect(metricInputError(BodyMetricKind.WEIGHT, '', '')).toBeNull()
    expect(metricInputError(BodyMetricKind.WEIGHT, '12.', '')).toBeNull()
    expect(metricInputError(BodyMetricKind.WEIGHT, '0', '')).toBe('请输入大于 0 的数值')
    expect(metricInputError(BodyMetricKind.WEIGHT, 'abc', 'abc')).toBe('请输入大于 0 的数值')

    expect(metricInputError(BodyMetricKind.BLOOD_PRESSURE, '', '')).toBeNull()
    expect(metricInputError(BodyMetricKind.BLOOD_PRESSURE, '120', '')).toBeNull()
    expect(metricInputError(BodyMetricKind.BLOOD_PRESSURE, '120', '80')).toBeNull()
    expect(metricInputError(BodyMetricKind.BLOOD_PRESSURE, '120', '0')).toBe('舒张压请输入大于 0 的数值')
    expect(metricInputError(BodyMetricKind.BLOOD_PRESSURE, 'abc', 'abc')).toBe('请输入大于 0 的数值')
  })

  test('类型标签与单位随指标变化，血压主字段写「收缩压」', () => {
    expect(BODY_METRIC_KINDS).toEqual([
      BodyMetricKind.WEIGHT,
      BodyMetricKind.WAIST,
      BodyMetricKind.BLOOD_PRESSURE,
      BodyMetricKind.GLUCOSE,
      BodyMetricKind.URIC,
    ])
    expect(metricLabel(BodyMetricKind.WEIGHT)).toBe('体重')
    expect(metricLabel(BodyMetricKind.BLOOD_PRESSURE)).toBe('血压')
    expect(metricValueFieldLabel(BodyMetricKind.WEIGHT)).toBe(`体重（${metricUnit(BodyMetricKind.WEIGHT)}）`)
    expect(metricValueFieldLabel(BodyMetricKind.BLOOD_PRESSURE)).toBe(
      `收缩压（${metricUnit(BodyMetricKind.BLOOD_PRESSURE)}）`,
    )
    expect(metricSecondFieldLabel(BodyMetricKind.BLOOD_PRESSURE)).toBe(
      `舒张压（${metricUnit(BodyMetricKind.BLOOD_PRESSURE)}）`,
    )
    expect(metricHint(BodyMetricKind.WEIGHT).length).toBeGreaterThan(0)
  })

  test('备注最长 60 字，超出截断', () => {
    expect(METRIC_NOTE_MAX).toBe(60)
    expect(clampMetricNote('晨起空腹')).toBe('晨起空腹')
    const long = '一'.repeat(80)
    expect(clampMetricNote(long)).toHaveLength(60)
    expect(clampMetricNote(long)).toBe(long.slice(0, 60))
  })

  test('读数格式：整数不带小数、非整数保留一位，血压写成 收缩压/舒张压', () => {
    expect(formatMetricReading(BodyMetricKind.WEIGHT, 65, null)).toBe('65 kg')
    expect(formatMetricReading(BodyMetricKind.WEIGHT, 65.5, null)).toBe('65.5 kg')
    expect(formatMetricReading(BodyMetricKind.WAIST, 80, null)).toBe('80 cm')
    expect(formatMetricReading(BodyMetricKind.BLOOD_PRESSURE, 120, null)).toBe('120 mmHg')
    expect(formatMetricReading(BodyMetricKind.BLOOD_PRESSURE, 120, 80)).toBe('120/80')
    expect(formatMetricReading(BodyMetricKind.GLUCOSE, 5.6, null)).toBe(
      `5.6 ${metricUnit(BodyMetricKind.GLUCOSE)}`,
    )
  })

  test('测量时间显示为本地 月日 时:分', () => {
    expect(formatMetricAt(new Date(2026, 11, 20, 9, 5).getTime())).toBe('12月20日 09:05')
    expect(formatMetricAt(new Date(2026, 0, 3, 23, 59).getTime())).toBe('1月3日 23:59')
  })

  test('历史按固定类型顺序分组，组内时间倒序且不修改入参', () => {
    const newest = metricRow(BodyMetricKind.WEIGHT, 70, null, 300)
    const older = metricRow(BodyMetricKind.WEIGHT, 71, null, 200)
    const olderSameTime = metricRow(BodyMetricKind.WEIGHT, 72, null, 200)
    const waist = metricRow(BodyMetricKind.WAIST, 82, null, 100)
    const unknown = metricRow('steps', 8000, null, 500)
    const rows = [older, waist, unknown, newest, olderSameTime]
    const before = rows.map((row) => row.id)

    const groups = groupBodyMetrics(rows)
    expect(groups.map((group) => group.kind)).toEqual([BodyMetricKind.WEIGHT, BodyMetricKind.WAIST])
    expect(groups[0]?.items.map((row) => row.id)).toEqual([newest.id, olderSameTime.id, older.id])
    expect(groups[1]?.items.map((row) => row.id)).toEqual([waist.id])
    expect(rows.map((row) => row.id)).toEqual(before)
    expect(groupBodyMetrics([])).toEqual([])
  })

  test('变化说明直接取引擎结果：单条为空、血压双值、不同类型不比较', () => {
    const previous = metricRow(BodyMetricKind.WEIGHT, 64, null, 1000)
    const latest = metricRow(BodyMetricKind.WEIGHT, 65, null, 2000)
    expect(metricChange(BodyMetricKind.WEIGHT, latest, previous)).toBe('较上次 +1 kg')
    expect(metricChange(BodyMetricKind.WEIGHT, latest, null)).toBeNull()
    expect(metricChange(BodyMetricKind.WEIGHT, latest, metricRow(BodyMetricKind.WAIST, 64, null, 1000))).toBeNull()
    expect(
      metricChange(BodyMetricKind.WEIGHT, metricRow(BodyMetricKind.WAIST, 65, null, 2000), previous),
    ).toBeNull()

    const bpPrev = metricRow(BodyMetricKind.BLOOD_PRESSURE, 130, 90, 1000)
    const bpLatest = metricRow(BodyMetricKind.BLOOD_PRESSURE, 120, 80, 2000)
    expect(metricChange(BodyMetricKind.BLOOD_PRESSURE, bpLatest, bpPrev)).toBe('较上次 -10/-10 mmHg')
    expect(metricChange(BodyMetricKind.BLOOD_PRESSURE, bpLatest, bpLatest)).toBe('与上次持平')
  })

  test('参考区间解读读取最新读数与舒张压，异常文案引导复测或咨询医生', () => {
    expect(metricInterpretation(BodyMetricKind.WEIGHT, metricRow(BodyMetricKind.WEIGHT, 70, null, 1000))).toContain(
      '一周趋势',
    )
    expect(
      metricInterpretation(
        BodyMetricKind.BLOOD_PRESSURE,
        metricRow(BodyMetricKind.BLOOD_PRESSURE, 120, null, 1000),
      ),
    ).toContain('舒张压')
    expect(
      metricInterpretation(
        BodyMetricKind.BLOOD_PRESSURE,
        metricRow(BodyMetricKind.BLOOD_PRESSURE, 120, 80, 1000),
      ),
    ).toBe('在常用家庭参考范围内。')
    expect(
      metricInterpretation(
        BodyMetricKind.BLOOD_PRESSURE,
        metricRow(BodyMetricKind.BLOOD_PRESSURE, 150, 95, 1000),
      ),
    ).toContain('咨询医生')
    expect(
      metricInterpretation(BodyMetricKind.WAIST, metricRow(BodyMetricKind.WAIST, 95, null, 1000)),
    ).toContain('建议结合体重与运动')
  })
})

describe('手动输入纯函数', () => {
  test('配料表模式用配料文案，其余模式用营养成分文案', () => {
    const ingredients = manualCopy(ScanMode.INGREDIENTS)
    const nutrition = manualCopy(ScanMode.NUTRITION)
    const barcode = manualCopy(ScanMode.BARCODE)

    expect(ingredients.isIngredient).toBe(true)
    expect(ingredients.title).toBe('手动输入配料表')
    expect(ingredients.sample).toBe(MANUAL_SAMPLE_INGREDIENTS)
    expect(ingredients.sample).toContain('配料：')
    expect(ingredients.placeholder).toContain('配料表')
    expect(ingredients.description.length).toBeGreaterThan(0)

    expect(nutrition.isIngredient).toBe(false)
    expect(nutrition.title).toBe('手动输入营养成分')
    expect(nutrition.sample).toBe(MANUAL_SAMPLE_NUTRITION)
    expect(nutrition.sample).toContain('能量 1950kJ 23%')
    expect(nutrition.placeholder).toContain('营养成分表')
    expect(nutrition.description.length).toBeGreaterThan(0)

    expect(barcode).toEqual(nutrition)
  })

  test('提交分派：空白不提交，配料表走配料解析，其余走营养文本解析', () => {
    expect(manualSubmitKind(ScanMode.NUTRITION, '')).toBeNull()
    expect(manualSubmitKind(ScanMode.INGREDIENTS, '   \n  ')).toBeNull()
    expect(manualSubmitKind(ScanMode.INGREDIENTS, '水、白砂糖')).toBe('ingredients')
    expect(manualSubmitKind(ScanMode.NUTRITION, '能量 1950kJ')).toBe('nutrition')
    expect(manualSubmitKind(ScanMode.BARCODE, '能量 1950kJ')).toBe('nutrition')
  })
})
