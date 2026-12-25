import { describe, expect, it } from 'vitest'
import { FoodTag, DietStatus, type DietDayReport, type DietDimension } from '../../core/engine/DietQuality'
import type { HistoryEntity, MealEntity } from '../../core/data/Entities'
import {
  buildHomeDaySummary,
  dayListKey,
  decodeMealFoods,
  filterHistory,
  formatHistoryTime,
  greetingFor,
  historyCounts,
  initialCollapsedDayKeys,
  isSearching,
  mealHint,
  mealRecordPickableScans,
  quickSearch,
  shortDimensionLabel,
  sortDimensionsForDisplay,
  waterFillFraction,
} from './homeModel'

function at(hour: number, minute = 0): number {
  return new Date(2026, 0, 5, hour, minute).getTime()
}

function meal(partial: Partial<MealEntity> & Pick<MealEntity, 'id' | 'eatenAt'>): MealEntity {
  return {
    mealType: '午餐',
    imagePath: null,
    itemsJson: '{"items":[]}',
    kcalMid: null,
    proteinG: null,
    fatG: null,
    carbG: null,
    fiberG: null,
    sodiumMg: null,
    source: 'manual',
    createdAt: partial.eatenAt,
    updatedAt: partial.eatenAt,
    ...partial,
  }
}

function history(partial: Partial<HistoryEntity> & Pick<HistoryEntity, 'id' | 'createdAt'>): HistoryEntity {
  return {
    title: '测试食品',
    rawText: '',
    verdictLevel: 'good',
    verdictTitle: '比较均衡',
    verdictSummary: '',
    energyKJ: 0,
    sodiumMg: 0,
    sugarG: 0,
    imagePath: null,
    kind: 'nutrition',
    subtitle: '',
    isSample: false,
    source: 'photo',
    ...partial,
  }
}

describe('greetingFor', () => {
  it('覆盖一天 7 个时段', () => {
    expect(greetingFor(at(6)).title).toBe('早安，好好吃顿早餐')
    expect(greetingFor(at(10)).title).toBe('上午好，今天想吃点什么？')
    expect(greetingFor(at(12)).title).toBe('午间好，好好吃顿饭')
    expect(greetingFor(at(15)).title).toBe('下午好，记得补水加餐')
    expect(greetingFor(at(19)).title).toBe('傍晚好，看看今日搭配')
    expect(greetingFor(at(22)).title).toBe('晚上好，回看今天的饮食')
    expect(greetingFor(at(2)).title).toBe('夜深了，早点休息')
  })

  it('连续记录至少两天才在眉题里显示天数', () => {
    expect(greetingFor(at(8), 1).eyebrow).toBe('食鉴 · 饮食手账')
    expect(greetingFor(at(8), 3).eyebrow).toBe('食鉴 · 饮食手账 · 连续 3 天')
  })

  it('有用户称呼时在眉题中个性化展示', () => {
    expect(greetingFor(at(8), 0, null, '小明').eyebrow).toBe('食鉴 · 小明的饮食手账')
    expect(greetingFor(at(8), 4, null, '小明').eyebrow).toBe('食鉴 · 小明的饮食手账 · 连续 4 天')
  })
})

describe('decodeMealFoods', () => {
  it('解码名称、分类、已知标签与做法，忽略未知标签', () => {
    const foods = decodeMealFoods(
      '{"items":[{"name":" 米饭 ","category":"主食","tags":["refined_grain","not_a_tag"],"cooking":" 蒸 "},{"name":"  "}]}',
    )
    expect(foods).toHaveLength(1)
    expect(foods[0].name).toBe('米饭')
    expect(foods[0].category).toBe('主食')
    expect(foods[0].cooking).toBe('蒸')
    expect([...foods[0].tagHints]).toEqual([FoodTag.fromKey('refined_grain')])
  })

  it('空串、损坏 JSON 与缺少 items 都返回空数组', () => {
    expect(decodeMealFoods('')).toEqual([])
    expect(decodeMealFoods('{broken')).toEqual([])
    expect(decodeMealFoods('{"review":"ok"}')).toEqual([])
    expect(decodeMealFoods('[]')).toEqual([])
  })
})

describe('buildHomeDaySummary', () => {
  it('汇总餐次、去重食物名、饮水、正热量与首张照片', () => {
    const meals = [
      meal({
        id: 2,
        eatenAt: at(12),
        kcalMid: 520.4,
        imagePath: 'meal_b.jpg\nmeal_b2.jpg',
        itemsJson: '{"items":[{"name":"米饭","category":"主食","tags":["refined_grain"]},{"name":"番茄炒蛋","category":"菜"}]}',
      }),
      meal({
        id: 1,
        eatenAt: at(8),
        kcalMid: 0,
        imagePath: '\nmeal_a.jpg',
        itemsJson: '{"items":[{"name":"米饭","category":"主食"},{"name":"牛奶","category":"奶"}]}',
      }),
    ]
    const summary = buildHomeDaySummary(
      meals,
      [
        { id: 1, at: at(9), ml: 250 },
        { id: 2, at: at(11), ml: 300 },
      ],
      new Set(),
      at(13),
    )
    expect(summary.mealCount).toBe(2)
    expect(summary.waterMl).toBe(550)
    expect(summary.foodNames).toEqual(['米饭', '牛奶', '番茄炒蛋'])
    expect(summary.totalKcal).toBe(520.4)
    expect(summary.photoPaths).toEqual(['meal_a.jpg', 'meal_b.jpg'])
    expect(summary.report.dimensions).toHaveLength(10)
    expect(summary.hint.length).toBeGreaterThan(0)
  })

  it('没有正热量记录时 totalKcal 为 null，空餐返回空食物列表', () => {
    const summary = buildHomeDaySummary([meal({ id: 1, eatenAt: at(9), kcalMid: 0 })], [], new Set(), at(10))
    expect(summary.totalKcal).toBeNull()
    expect(summary.foodNames).toEqual([])
    expect(summary.photoPaths).toEqual([])
    expect(summary.waterMl).toBe(0)
  })
})

describe('mealHint', () => {
  const dim = (id: string, title: string, status: DietDimension['status']): DietDimension => ({
    id,
    title,
    status,
    detail: '',
    advice: '',
  })
  const fake = (dimensions: DietDimension[], tips: string[]): Pick<DietDayReport, 'tips' | 'dimensions'> => ({
    tips,
    dimensions,
  })

  it('优先展示引擎给的第一条小贴士', () => {
    expect(mealHint(fake([], ['  加点蔬菜  ', '再来点奶']))).toBe('下一餐小贴士：加点蔬菜')
  })

  it('无小贴士时按需补维度归纳', () => {
    expect(mealHint(fake([dim('a', '奶类', DietStatus.GOOD)], []))).toBe('今天膳食结构比较均衡，继续保持')
    expect(mealHint(fake([dim('a', '蔬菜', DietStatus.WARN), dim('b', '全谷', DietStatus.INFO)], []))).toBe(
      '可补齐：蔬菜',
    )
    expect(
      mealHint(
        fake(
          [
            dim('a', '蔬菜', DietStatus.WARN),
            dim('b', '全谷', DietStatus.WARN),
            dim('c', '饮水', DietStatus.WARN),
          ],
          [''],
        ),
      ),
    ).toBe('可补齐：蔬菜、全谷 等 3 项')
  })
})

describe('膳食结构展示辅助', () => {
  it('维度短标签覆盖 10 个已知 id，未知 id 取前两字', () => {
    const ids = [
      'diversity',
      'veg_fruit',
      'dairy_soy_nuts',
      'whole_grain',
      'protein',
      'oil_salt',
      'sugar',
      'glycemic',
      'regularity',
      'water',
    ]
    expect(ids.map(shortDimensionLabel)).toEqual(['多样', '蔬果', '奶豆', '全谷', '蛋白', '油盐', '控糖', '升糖', '规律', '饮水'])
    expect(shortDimensionLabel('custom')).toBe('cu')
  })

  it('胶囊按需注意、留意、良好排序且同级稳定', () => {
    const dims: DietDimension[] = [
      { id: '1', title: '一', status: DietStatus.GOOD, detail: '', advice: '' },
      { id: '2', title: '二', status: DietStatus.WARN, detail: '', advice: '' },
      { id: '3', title: '三', status: DietStatus.INFO, detail: '', advice: '' },
      { id: '4', title: '四', status: DietStatus.WARN, detail: '', advice: '' },
    ]
    expect(sortDimensionsForDisplay(dims).map((d) => d.id)).toEqual(['2', '4', '3', '1'])
  })

  it('饮水波浪比例在 0.18–1 之间，空记录给 0.14', () => {
    expect(waterFillFraction(0)).toBe(0.14)
    expect(waterFillFraction(100)).toBe(0.18)
    expect(waterFillFraction(850)).toBe(0.5)
    expect(waterFillFraction(5000)).toBe(1)
    expect(waterFillFraction(Number.NaN)).toBe(0.14)
  })
})

describe('quickSearch', () => {
  it('空白查询不返回命中也不提示未匹配', () => {
    expect(quickSearch('   ')).toEqual({ hits: [], empty: false })
  })

  it('分别命中添加剂、国标与升糖条目并给出跳转查询词', () => {
    const additive = quickSearch('苯甲酸钠').hits.find((hit) => hit.kind === 'additive')
    expect(additive?.query).toBe('苯甲酸钠')
    expect(additive?.title).toBe('添加剂 · 苯甲酸钠')

    const standard = quickSearch('GB 25190').hits.find((hit) => hit.kind === 'standard')
    expect(standard?.query).toBe('GB 25190')
    expect(standard?.title).toContain('国标 · GB 25190')

    const gi = quickSearch('大米饭').hits.find((hit) => hit.kind === 'gi')
    expect(gi?.title).toBe('升糖 · 大米饭（粳米，精米）')
    expect(gi?.subtitle).toContain('GI ')

    // 12 月搜菠菜标「当季菜」，搜西红柿标「反季菜」且附 GI 值
    const dec = new Date(2026, 11, 24, 12, 0).getTime()
    const inSeasonVeg = quickSearch('菠菜', dec).hits.find((hit) => hit.kind === 'vegetable')
    expect(inSeasonVeg?.title).toBe('当季菜 · 菠菜')
    expect(inSeasonVeg?.subtitle).toContain('GI 15')

    const offSeasonVeg = quickSearch('西红柿', dec).hits.find((hit) => hit.kind === 'vegetable')
    expect(offSeasonVeg?.title).toBe('反季菜 · 西红柿')
    expect(offSeasonVeg?.subtitle).toContain('12月反季')
  })

  it('每个库最多取 3 条，无命中时 empty 为 true', () => {
    const many = quickSearch('酸')
    for (const kind of ['additive', 'standard', 'vegetable', 'gi'] as const) {
      expect(many.hits.filter((hit) => hit.kind === kind).length).toBeLessThanOrEqual(3)
    }
    const none = quickSearch('zzzz-不存在的条目-zzzz')
    expect(none.hits).toEqual([])
    expect(none.empty).toBe(true)
  })
})

describe('记录页筛选与分组', () => {
  const now = at(18)
  const items = [
    history({ id: 1, createdAt: at(9), title: '每日坚果', verdictLevel: 'good' }),
    history({ id: 2, createdAt: at(8), title: '香辣味薯片', verdictLevel: 'warn' }),
    history({ id: 3, createdAt: at(7), title: '', kind: 'ingredients', verdictLevel: 'bad' }),
    history({ id: 4, createdAt: at(6), title: '纯牛奶', verdictLevel: 'good' }),
  ]

  it('统计分档数量', () => {
    expect(historyCounts(items)).toEqual({ all: 4, good: 2, attention: 2 })
  })

  it('按名称搜索走展示名（空标题配料表显示配料表），并可与结论筛选叠加', () => {
    expect(filterHistory(items, '配料表', 'ALL').map((i) => i.id)).toEqual([3])
    expect(filterHistory(items, '牛', 'ALL').map((i) => i.id)).toEqual([4])
    expect(filterHistory(items, '', 'GOOD').map((i) => i.id)).toEqual([1, 4])
    expect(filterHistory(items, '', 'ATTENTION').map((i) => i.id)).toEqual([2, 3])
    expect(filterHistory(items, '薯片', 'GOOD')).toEqual([])
    expect(filterHistory(items, '   ', 'ALL')).toEqual(items)
  })

  it('默认收起前两组之后的天，dayListKey 只随分组变化', () => {
    const days = [{ key: 1 }, { key: 2 }, { key: 3 }, { key: 4 }]
    expect([...initialCollapsedDayKeys(days)]).toEqual([3, 4])
    expect(initialCollapsedDayKeys([])).toEqual(new Set())
    expect(dayListKey(days)).toBe('1,2,3,4')
  })

  it('搜索或非全部筛选时视为 searching，用于强制展开全部分组', () => {
    expect(isSearching('', 'ALL')).toBe(false)
    expect(isSearching('   ', 'ALL')).toBe(false)
    expect(isSearching('牛', 'ALL')).toBe(true)
    expect(isSearching('', 'GOOD')).toBe(true)
  })

  it('从识别记录加入时跳过示例记录并最多取 8 条', () => {
    const sample = history({ id: 90, createdAt: at(1), title: '示例', isSample: true })
    const real = Array.from({ length: 10 }, (_, i) =>
      history({ id: 100 + i, createdAt: at(2, i), title: `食品${i}` }),
    )
    const picked = mealRecordPickableScans([sample, ...real])
    expect(picked.map((i) => i.id)).toEqual([100, 101, 102, 103, 104, 105, 106, 107])
    expect(mealRecordPickableScans([sample])).toEqual([])
    expect(mealRecordPickableScans([...real, sample], 3).map((i) => i.id)).toEqual([100, 101, 102])
  })

  it('24 小时内只显示时分，更早带日期', () => {
    expect(formatHistoryTime(at(9, 5), now)).toBe('09:05')
    expect(formatHistoryTime(at(6) - 86_400_000, now)).toBe('1月4日 06:00')
  })
})
