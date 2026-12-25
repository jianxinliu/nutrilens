import { describe, expect, test } from 'vitest'
import { AdvisorTopicKind } from './AdvisorKnowledge'
import type { AdvisorKnowledgeEntry } from './AdvisorKnowledge'
import { DietFood, DietMeal, DietStatus } from './DietQuality'
import { DietSchoolFit } from './DietSchoolFit'

const BASE = 1704081600000

function meal(type: string, foods: [string, string][] = [], at: number = BASE): DietMeal {
  return DietMeal(type, at, foods.map(([name, category]) => DietFood(name, category)))
}

describe('DietSchoolFitTest', () => {
  test('default school is mediterranean', () => {
    expect(DietSchoolFit.resolveId(null)).toBe('mediterranean')
    expect(DietSchoolFit.resolveId('')).toBe('mediterranean')
    expect(DietSchoolFit.resolveId('no_such')).toBe('mediterranean')
    expect(DietSchoolFit.resolveId('dash')).toBe('dash')
  })

  test('schools list only contains selectable daily patterns (Chinese + Western)', () => {
    expect(DietSchoolFit.schools().length).toBe(12)
    const ids = DietSchoolFit.schools().map((it) => it.id)
    expect(ids).toContain('eastern_balanced')
    expect(ids).toContain('mediterranean')
    expect(DietSchoolFit.resolveId('eastern_balanced')).toBe('eastern_balanced')
    expect(DietSchoolFit.schools().every((it) => it.kind === AdvisorTopicKind.DIET_SCHOOL)).toBe(
      true,
    )
  })

  test('schools list excludes one-off guidance entries', () => {
    const ids = new Set(DietSchoolFit.schools().map((it) => it.id))
    expect(ids.size > 0).toBe(true)
    expect(ids.has('pregnancy_diet')).toBe(false)
    expect(ids.has('glp1_diet_notes')).toBe(false)
    expect(ids.has('flexitarian_detail')).toBe(false)
    // 这些说明条目仍可按 id 解析出来用于展示
    expect(DietSchoolFit.schoolOrDefault('pregnancy_diet').id).toBe('pregnancy_diet')
    // 但持久化值会被归一为默认模式
    expect(DietSchoolFit.resolveId('pregnancy_diet')).toBe('mediterranean')
    expect(DietSchoolFit.resolveId('flexitarian_detail')).toBe('mediterranean')
  })

  test('every selectable school has dedicated rules', () => {
    const meals = [
      meal('午餐', [
        ['米饭', '主食'],
        ['香肠', '蛋白质'],
        ['酸菜', '蔬菜'],
      ]),
    ]
    for (const school of DietSchoolFit.schools()) {
      const r = DietSchoolFit.analyzeDay(school.id, meals)
      expect(
        r.gaps.some((it) => it.id === 'generic_scope'),
        `流派 ${school.id} 落到了通用兜底规则`,
      ).toBe(false)
      expect(
        r.notes.some((it) => it.includes('暂无专属对照规则')),
        `流派 ${school.id} 缺少专属规则说明`,
      ).toBe(false)
    }
  })

  test('unknown school id falls back to neutral generic rules', () => {
    // 未知 id 归一为默认模式
    expect(
      DietSchoolFit.analyzeDay('no_such_school', [meal('午餐', [['米饭', '主食']])]).schoolId,
    ).toBe('mediterranean')

    // 知识库新增了条目但还没写专属规则时：中性兜底，不借用其他流派的标准
    const experimental: AdvisorKnowledgeEntry = {
      id: 'experimental_pattern',
      kind: AdvisorTopicKind.DIET_SCHOOL,
      title: '实验性模式',
      aliases: [],
      summary: '仅用于测试兜底路径',
      principles: [],
      whoFits: [],
      risks: [],
      howToPractice: [],
      evidence: '',
      sources: [],
      related: [],
    }
    const r = DietSchoolFit.analyzeDayFor(experimental, [meal('午餐', [['米饭', '主食']])])
    expect(r.schoolId).toBe('experimental_pattern')
    expect(r.gaps.some((it) => it.id === 'generic_scope' && it.status === DietStatus.INFO)).toBe(
      true,
    )
    expect(r.gaps.some((it) => it.id === 'plant_fat_or_fish')).toBe(false)
    expect(r.notes.some((it) => it.includes('暂无专属对照规则'))).toBe(true)
  })

  test('empty day only info gap', () => {
    const r = DietSchoolFit.analyzeDay('mediterranean', [])
    expect(r.schoolId).toBe('mediterranean')
    expect(r.gaps.every((it) => it.status === DietStatus.INFO)).toBe(true)
    expect(r.notes.some((it) => it.includes('菜籽油') || it.includes('本土化'))).toBe(true)
  })

  test('mediterranean warns without veg and soft-hints fish or nuts', () => {
    const poor = DietSchoolFit.analyzeDay('mediterranean', [
      meal('午餐', [
        ['米饭', '主食'],
        ['香肠', '蛋白质'],
      ]),
    ])
    expect(poor.gaps.some((it) => it.id === 'veg' && it.status === DietStatus.WARN)).toBe(true)
    expect(poor.gaps.some((it) => it.id === 'processed_meat' && it.status === DietStatus.WARN)).toBe(
      true,
    )

    const better = DietSchoolFit.analyzeDay('mediterranean', [
      meal('午餐', [
        ['糙米饭', '主食'],
        ['清炒菠菜', '蔬菜'],
        ['清蒸鲈鱼', '蛋白质'],
      ]),
    ])
    expect(better.gaps.some((it) => it.id === 'veg' && it.status === DietStatus.WARN)).toBe(false)
    expect(
      better.gaps.some((it) => it.id === 'plant_fat_or_fish' && it.status !== DietStatus.GOOD),
    ).toBe(false)
  })

  test('dash warns on pickled foods', () => {
    const r = DietSchoolFit.analyzeDay('dash', [
      meal('午餐', [
        ['米饭', '主食'],
        ['酸菜', '蔬菜'],
      ]),
    ])
    expect(r.gaps.some((it) => it.id === 'salt' && it.status === DietStatus.WARN)).toBe(true)
  })

  test('intermittent fasting looks at eating window', () => {
    const longWindow = DietSchoolFit.analyzeDay('intermittent_fasting', [
      meal('早餐', [['鸡蛋', '蛋白质']], BASE),
      meal('夜宵', [['饼干', '零食甜点']], BASE + 14 * 3_600_000),
    ])
    expect(longWindow.gaps.some((it) => it.id === 'window' && it.status === DietStatus.WARN)).toBe(
      true,
    )
  })

  test('localization note mentions domestic oil substitutes for mediterranean', () => {
    const note = DietSchoolFit.localizationNote('mediterranean')
    expect(note.includes('菜籽油') || note.includes('茶油')).toBe(true)
  })

  test('all selectable diet schools and balanced fallback have meal plate images', () => {
    const schoolAssets = new Set(Object.keys(import.meta.glob('/public/schools/*.jpg')))
    for (const s of DietSchoolFit.schools()) {
      const url = DietSchoolFit.imageUrl(s.id)
      expect(url).toBe(`/schools/${s.id}.jpg`)
      expect(schoolAssets.has(`/public${url}`), `缺少饮食流派图：/public${url}`).toBe(true)
    }
    const fallbackUrl = DietSchoolFit.imageUrl('unknown_school')
    expect(fallbackUrl).toBe('/schools/balanced.jpg')
    expect(schoolAssets.has(`/public${fallbackUrl}`)).toBe(true)
  })
})
