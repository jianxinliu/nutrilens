import { describe, expect, test } from 'vitest'
import { BuyGuideLibrary } from './BuyGuide'

describe('BuyGuideLibrary', () => {
  test('catalog covers daily packaged categories with four dimensions', () => {
    expect(BuyGuideLibrary.all.length, 'expected refreshed daily catalog').toBeGreaterThanOrEqual(
      35
    )
    for (const g of BuyGuideLibrary.all) {
      expect(g.title.trim().length, g.id).toBeGreaterThan(0)
      expect(g.keywords.length, g.id).toBeGreaterThan(0)
      expect(g.purpose.trim().length, g.id).toBeGreaterThan(0)
      expect(g.health.trim().length, g.id).toBeGreaterThan(0)
      expect(g.effect.trim().length, g.id).toBeGreaterThan(0)
      expect(g.economy.trim().length, g.id).toBeGreaterThan(0)
      expect(
        g.effect.includes('宣称') || g.effect.includes('宣传') || g.effect.includes('标'),
        `effect should talk about claim vs evidence: ${g.id}`
      ).toBe(true)
    }
  })

  test('matches starter and expanded categories by longer keyword', () => {
    expect(BuyGuideLibrary.match('歌帝梵黑巧克力')?.id).toBe('chocolate')
    expect(BuyGuideLibrary.match('五常稻花香大米')?.id).toBe('rice')
    expect(BuyGuideLibrary.match('全脂纯牛奶')?.id).toBe('liquid_milk')
    expect(BuyGuideLibrary.match('希腊酸奶')?.id).toBe('yogurt')
    expect(BuyGuideLibrary.match('特级生抽酱油')?.id).toBe('soy_sauce')
    expect(BuyGuideLibrary.match('物理压榨花生油')?.id).toBe('cooking_oil')
    expect(BuyGuideLibrary.match('夹心饼干')?.id).toBe('biscuit')
    expect(BuyGuideLibrary.match('果味汽水饮料')?.id).toBe('beverage')

    expect(BuyGuideLibrary.match('东方甄选坛腌酸菜')?.id).toBe('pickled_veg')
    expect(BuyGuideLibrary.match('儿童奶酪棒')?.id).toBe('cheese')
    expect(BuyGuideLibrary.match('草莓味含乳饮料')?.id).toBe('milk_drink')
    expect(BuyGuideLibrary.match('山西老陈醋')?.id).toBe('vinegar')
    expect(BuyGuideLibrary.match('加碘食用盐')?.id).toBe('salt')
    expect(BuyGuideLibrary.match('每日坚果混合装')?.id).toBe('nuts')
    expect(BuyGuideLibrary.match('原味薯片')?.id).toBe('chips')
    expect(BuyGuideLibrary.match('红烧牛肉方便面')?.id).toBe('instant_noodles')
    expect(BuyGuideLibrary.match('火腿肠')?.id).toBe('sausage')
    expect(BuyGuideLibrary.match('速冻水饺')?.id).toBe('frozen_food')
    expect(BuyGuideLibrary.match('即食燕麦片')?.id).toBe('oatmeal')
    expect(BuyGuideLibrary.match('冷萃咖啡液')?.id).toBe('coffee')
    expect(BuyGuideLibrary.match('番茄罐头')?.id).toBe('canned_food')
    expect(BuyGuideLibrary.match('纯蜂蜜')?.id).toBe('honey_jam')
    expect(BuyGuideLibrary.match('新鲜鸡蛋')?.id).toBe('egg')
    expect(BuyGuideLibrary.match('香干豆腐干')?.id).toBe('soy_products')
    expect(BuyGuideLibrary.match('自热火锅')?.id).toBe('self_heating')
    expect(BuyGuideLibrary.match('高筋小麦粉')?.id).toBe('flour_noodles')
    expect(BuyGuideLibrary.match('郫县豆瓣酱')?.id).toBe('sauce_condiment')
    expect(BuyGuideLibrary.match('葱姜料酒')?.id).toBe('cooking_wine')
    expect(BuyGuideLibrary.match('果汁软糖')?.id).toBe('candy')

    expect(BuyGuideLibrary.match('全麦切片面包')?.id).toBe('bread')
    expect(BuyGuideLibrary.match('无添加糖芒果干')?.id).toBe('dried_fruit')
    expect(BuyGuideLibrary.match('靖江猪肉脯')?.id).toBe('jerky')
    expect(BuyGuideLibrary.match('桂圆莲子八宝粥')?.id).toBe('porridge_can')
    expect(BuyGuideLibrary.match('东北黑木耳')?.id).toBe('dried_goods')
    expect(BuyGuideLibrary.match('黑芝麻糊')?.id).toBe('instant_mix')
    expect(BuyGuideLibrary.match('明前龙井茶叶')?.id).toBe('tea')
  })

  test('standard code can resolve category when name is vague', () => {
    expect(BuyGuideLibrary.match('乳制品', 'GB 25190-2010')?.id).toBe('liquid_milk')
    expect(BuyGuideLibrary.match('粮食', 'GB/T 1354')?.id).toBe('rice')
    expect(BuyGuideLibrary.match('调味品', 'GB/T 18186-2000')?.id).toBe('soy_sauce')
    expect(BuyGuideLibrary.match('调味小菜', 'GB 2714')?.id).toBe('pickled_veg')
    expect(BuyGuideLibrary.match('乳制品', 'GB 19302')?.id).toBe('yogurt')
    expect(BuyGuideLibrary.match('冷冻食品', 'GB 19295')?.id).toBe('frozen_food')
  })

  test('unknown product returns null', () => {
    expect(BuyGuideLibrary.match('')).toBeNull()
    expect(BuyGuideLibrary.match('未知小众特产XYZ')).toBeNull()
    expect(BuyGuideLibrary.match('黑巧克力')).not.toBeNull()
  })

  test('longer food keyword beats shorter overlapping token', () => {
    // 花生油 should not fall into 坚果炒货 just because of 花生
    expect(BuyGuideLibrary.match('古法花生油')?.id).toBe('cooking_oil')
    // 乳酸菌饮料 is beverage-like milk drink naming; prefer longer beverage/milk_drink phrases
    expect(BuyGuideLibrary.match('原味乳酸菌饮料')?.id).toBe('beverage')
    // 茶饮料 / 方便粉丝 should not fall into 茶叶 / 干货粉丝
    expect(BuyGuideLibrary.match('康师傅冰红茶')?.id).toBe('beverage')
    expect(BuyGuideLibrary.match('酸辣方便粉丝')?.id).toBe('instant_noodles')
    // 面包应从饼干糕点拆出
    expect(BuyGuideLibrary.match('全麦吐司面包')?.id).toBe('bread')
    expect(BuyGuideLibrary.match('夹心饼干')?.id).toBe('biscuit')
  })
})
