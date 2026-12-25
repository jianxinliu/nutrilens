import { describe, expect, test } from 'vitest'
import { GlycemicGrade, GlycemicIndex } from './GlycemicIndex'
import { SeasonalVegetables } from './SeasonalVegetables'

function onMonth(month: number): number {
  return new Date(2026, month - 1, 15, 12, 0, 0, 0).getTime()
}

describe('SeasonalVegetables', () => {
  test('每条蔬菜 ID 唯一、月份合法且 GI 关联有效且精准', () => {
    const ids = SeasonalVegetables.entries.map((v) => v.id)
    expect(new Set(ids).size).toBe(ids.length)
    expect(SeasonalVegetables.entries.length).toBe(48)

    for (const veg of SeasonalVegetables.entries) {
      expect(veg.months.length).toBeGreaterThan(0)
      expect(veg.peakMonths.length).toBeGreaterThan(0)
      for (const m of veg.months) {
        expect(m).toBeGreaterThanOrEqual(1)
        expect(m).toBeLessThanOrEqual(12)
      }
      for (const pm of veg.peakMonths) {
        expect(veg.months).toContain(pm)
      }
      expect(veg.nutritionSummary.trim().length).toBeGreaterThan(5)
      expect(veg.keyNutrients.length).toBeGreaterThanOrEqual(2)

      const resolved = SeasonalVegetables.resolveGlycemic(veg)
      expect(resolved.gi).toBeGreaterThan(0)
      expect(resolved.queryText.trim().length).toBeGreaterThan(0)
      if (veg.glycemicId !== null) {
        const entry = GlycemicIndex.byId(veg.glycemicId)
        expect(entry).not.toBeNull()
        expect(resolved.food?.id).toBe(entry!.id)
        // 用 queryText 跳 GI 百科时，应精确命中目标条目（例如鲜蚕豆 → 豌豆，不会误展成别的菜）
        const hits = GlycemicIndex.search(resolved.queryText)
        expect(hits.some((f) => f.id === entry!.id)).toBe(true)
        expect(hits.find((f) => f.name === resolved.queryText)?.id).toBe(entry!.id)
      } else {
        expect(resolved.food).toBeNull()
        expect(resolved.queryText).toBe('蔬菜')
      }
    }
  })

  test('1–12 月每月都有充足且多品类的当季蔬菜', () => {
    for (let month = 1; month <= 12; month += 1) {
      const inSeason = SeasonalVegetables.inSeasonForMonth(month)
      expect(inSeason.length).toBeGreaterThanOrEqual(10)
      const cats = new Set(inSeason.map((v) => v.category))
      expect(cats.size).toBeGreaterThanOrEqual(3)
    }
  })

  test('formatMonths 正确处理跨年月份与双季月份', () => {
    expect(SeasonalVegetables.formatMonths([11, 12, 1, 2, 3])).toBe('11月–次年3月')
    expect(SeasonalVegetables.formatMonths([6, 7, 8, 9])).toBe('6–9月')
    expect(SeasonalVegetables.formatMonths([3, 4, 5, 9, 10])).toBe('3–5月、9–10月')
    expect(SeasonalVegetables.formatMonths([4])).toBe('4月')
  })

  test('饮食页推荐避开今日已吃蔬菜、不被单字食物名误伤，低碳模式全程排除淀粉类蔬菜', () => {
    const dec = onMonth(12)
    const defaultRecs = SeasonalVegetables.recommendForMeal({ now: dec, limit: 5 })
    expect(defaultRecs).toHaveLength(5)
    expect(defaultRecs.every((v) => SeasonalVegetables.isInSeason(v, 12))).toBe(true)

    // 今日已吃菠菜、大白菜时，推荐应把它们降权挪开
    const afterEating = SeasonalVegetables.recommendForMeal({
      now: dec,
      eatenNames: ['清炒菠菜', '醋溜大白菜'],
      limit: 5,
    })
    expect(afterEating.some((v) => v.id === 'spinach')).toBe(false)
    expect(afterEating.some((v) => v.id === 'napa_cabbage')).toBe(false)

    // 单字「菜」不应触发任何降权
    const withSingleChar = SeasonalVegetables.recommendForMeal({
      now: dec,
      eatenNames: ['菜', '瓜'],
      limit: 5,
    })
    expect(withSingleChar.map((v) => v.id)).toEqual(defaultRecs.map((v) => v.id))

    // 秋季低碳模式下即使已吃过很多非淀粉菜，补齐阶段也绝不塞入高淀粉根茎
    const lowCarbAutumn = SeasonalVegetables.recommendForMeal({
      month: 10,
      eatenNames: ['清炒菠菜', '蒜蓉西兰花', '上汤娃娃菜', '清炒芹菜', '香菇油菜'],
      isLowCarb: true,
      limit: 5,
    })
    expect(lowCarbAutumn.every((v) => !v.isStarchy)).toBe(true)
  })

  test('搜索支持菜名、别名、营养素关键词及季节/反季/GI 筛选', () => {
    expect(SeasonalVegetables.search('番茄').some((v) => v.id === 'tomato')).toBe(true)
    expect(SeasonalVegetables.search('叶酸').some((v) => v.id === 'spinach')).toBe(true)

    const highGi = SeasonalVegetables.search('', { giGrade: GlycemicGrade.HIGH.key })
    expect(highGi.map((v) => v.id)).toContain('pumpkin')
    expect(highGi.map((v) => v.id)).toContain('sweet_potato')

    const winterNow = SeasonalVegetables.search('', { season: 'now', now: onMonth(12) })
    expect(winterNow.some((v) => v.id === 'white_radish')).toBe(true)
    expect(winterNow.some((v) => v.id === 'winter_bamboo_shoot')).toBe(true)
    expect(winterNow.some((v) => v.id === 'bitter_melon')).toBe(false)

    // 在「本月当季」筛选下搜具体反季菜（如 12 月搜西红柿）仍能查到并明确标出反季
    const searchedOffSeason = SeasonalVegetables.search('西红柿', { season: 'now', now: onMonth(12) })
    expect(searchedOffSeason.some((v) => v.id === 'tomato')).toBe(true)
    const tomato = searchedOffSeason.find((v) => v.id === 'tomato')!
    expect(SeasonalVegetables.seasonStatus(tomato, 12)).toBe('off_season')
    expect(SeasonalVegetables.offSeasonNotice(tomato, 12)).toContain('反季菜')
    expect(SeasonalVegetables.offSeasonNotice(tomato, 7)).toBeNull()

    // 搜「反季」与直接选 season='off_season' 都严格只返回反季蔬菜
    const offByKeyword = SeasonalVegetables.search('反季', { season: 'now', now: onMonth(12) })
    const offByFilter = SeasonalVegetables.search('', { season: 'off_season', now: onMonth(12) })
    expect(offByKeyword.length).toBe(offByFilter.length)
    expect(offByKeyword.every((v) => SeasonalVegetables.seasonStatus(v, 12) === 'off_season')).toBe(true)
  })

  test('detectOffSeasonInFoods 精准识别反季鲜菜、按餐食顺序去重，不误报当季长词和加工零食调味品', () => {
    // 12 月：西红柿、黄瓜反季（按输入顺序输出），菠菜、白萝卜当季
    const dec = onMonth(12)
    expect(
      SeasonalVegetables.detectOffSeasonInFoods(
        ['西红柿炒蛋', '清炒菠菜', '拍黄瓜', '白萝卜排骨汤'],
        dec,
      ).map((v) => v.id),
    ).toEqual(['tomato', 'cucumber'])

    // 跨条目最长匹配：避免短别名误伤当季长词菜名
    expect(SeasonalVegetables.detectOffSeasonInFoods(['清炒小白菜'], onMonth(6))).toEqual([])
    expect(SeasonalVegetables.detectOffSeasonInFoods(['手撕圆白菜'], onMonth(5))).toEqual([])
    expect(SeasonalVegetables.detectOffSeasonInFoods(['清炒嫩南瓜'], onMonth(5))).toEqual([])
    expect(SeasonalVegetables.detectOffSeasonInFoods(['油焖毛竹笋'], onMonth(4))).toEqual([])
    expect(SeasonalVegetables.detectOffSeasonInFoods(['白灼超生菜'], onMonth(1))).toEqual([])
    // 6 月吃胡萝卜只报胡萝卜，不连带误报白萝卜
    expect(
      SeasonalVegetables.detectOffSeasonInFoods(['清炒胡萝卜'], onMonth(6)).map((v) => v.id),
    ).toEqual(['carrot'])

    // 加工零食、调味酱、食用油、饮品、淀粉粉面不应被误判成反季鲜菜
    expect(
      SeasonalVegetables.detectOffSeasonInFoods(
        [
          '黄瓜味薯片',
          '番茄酱',
          '番茄沙司',
          '玉米油',
          '玉米面',
          '冬瓜茶',
          '土豆粉',
          '洋葱圈',
          '怪味蚕豆',
          '芸豆卷',
          { name: '鲜榨西红柿', category: '饮料' },
        ],
        dec,
      ),
    ).toEqual([])

    expect(
      SeasonalVegetables.detectOffSeasonInFoods(
        ['萝卜干', '萝卜糕', '香菇酱', '红薯粉', '山药脆片', '紫薯面包', '胡萝卜汁'],
        onMonth(6),
      ),
    ).toEqual([])
  })

  test('GlycemicIndex.find 保持纯正主食匹配，不被复合菜名中的非淀粉蔬菜抢占', () => {
    expect(GlycemicIndex.find('番茄炒蛋米饭')?.id).toBe('rice_japonica')
    expect(GlycemicIndex.find('西红柿鸡蛋面条')?.id).toBe('noodle_dried')
    expect(GlycemicIndex.find('西兰花鸡胸肉米饭')?.id).toBe('rice_japonica')
  })

  test('每种蔬菜都有对应的本地实拍缩略图文件', () => {
    const assetKeys = new Set(Object.keys(import.meta.glob('/public/vegetables/*.jpg')))
    expect(assetKeys.size).toBe(SeasonalVegetables.entries.length)
    for (const veg of SeasonalVegetables.entries) {
      const url = SeasonalVegetables.imageUrl(veg)
      expect(url).toBe(`/vegetables/${veg.id}.jpg`)
      expect(SeasonalVegetables.imageUrl(veg.id)).toBe(url)
      expect(assetKeys.has(`/public${url}`), `缺少蔬菜图片：/public${url}`).toBe(true)
    }
  })
})
