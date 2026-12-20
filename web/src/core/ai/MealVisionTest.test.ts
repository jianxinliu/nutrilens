import { describe, expect, test } from 'vitest'
import { MealFoodTags, MealVision } from './MealVision'

describe('MealVision', () => {
  test('parsesValidJsonWithItemsReviewAndNotes', () => {
    const parsed = MealVision.parse(
      `前缀 \`\`\`json
                {"items":[{"name":"番茄炒蛋","category":"蛋白质","confidence":0.9,"evidence":"可见鸡蛋","volume_ml":null}],"review":"结构均衡","notes":"图片清晰"}
                \`\`\` 后缀`
    )!

    expect(parsed.items.length).toBe(1)
    const item = parsed.items[0]
    expect(item.name).toBe('番茄炒蛋')
    expect(item.category).toBe('蛋白质')
    expect(item.confidence).toBeCloseTo(0.9, 4)
    expect(item.evidence).toBe('可见鸡蛋')
    expect(item.volumeMl).toBeNull()
    expect(parsed.review).toBe('结构均衡')
    expect(parsed.notes).toBe('图片清晰')
  })

  test('normalizesCategoryOnParse', () => {
    const parsed = MealVision.parse(
      `{"items":[
                {"name":"苹果","category":"水果类","confidence":0.9},
                {"name":"神秘食物","category":"zzz","confidence":0.8},
                {"name":"清炒青菜","category":"菜","confidence":0.7}
            ],"review":"","notes":""}`
    )!

    expect(parsed.items[0].category).toBe('水果')
    expect(parsed.items[1].category).toBe('其他')
    expect(parsed.items[2].category).toBe('蔬菜')
  })

  test('extraRootFieldRejectsWholeDocument', () => {
    expect(MealVision.parse(`{"items":[],"review":"","notes":"","kcal":500}`)).toBeNull()
  })

  test('extraItemFieldDropsOnlyThatItem', () => {
    const parsed = MealVision.parse(
      `{"items":[
                {"name":"鸡胸肉","category":"蛋白质","confidence":0.8,"unknown_field":250},
                {"name":"米饭","category":"主食","confidence":0.9}
            ],"review":"","notes":""}`
    )!

    expect(parsed.items.length).toBe(1)
    expect(parsed.items[0].name).toBe('米饭')
  })

  test('parsesNutritionAndCookingFields', () => {
    const parsed = MealVision.parse(
      `{"items":[
                {"name":"清炒西兰花","category":"蔬菜","confidence":0.9,"grams":150,"cooking":"stir_fry","kcal":95,"protein_g":4.2,"fat_g":5.5,"carb_g":7.5,"fiber_g":3.5,"sodium_mg":320}
            ],"review":"清爽均衡","notes":""}`
    )!
    const item = parsed.items[0]
    expect(item.grams!).toBeCloseTo(150.0, 2)
    expect(item.cooking).toBe('stir_fry')
    expect(item.aiNutrition!.kcal).toBeCloseTo(95.0, 2)
    expect(item.aiNutrition!.protein).toBeCloseTo(4.2, 2)
    expect(item.aiNutrition!.sodium).toBeCloseTo(320.0, 2)
  })

  test('blankNonJsonAndMissingItemsReturnNull', () => {
    expect(MealVision.parse('  ')).toBeNull()
    expect(MealVision.parse('not json')).toBeNull()
    expect(MealVision.parse('今天午饭吃了米饭和青菜')).toBeNull()
    expect(MealVision.parse('{}')).toBeNull()
    expect(MealVision.parse(`{"review":"缺少 items"}`)).toBeNull()
  })

  test('emptyItemsArrayIsValidEmptyResult', () => {
    const parsed = MealVision.parse(`{"items":[],"review":"","notes":"没有识别到可辨认的食物"}`)!

    expect(parsed.items.length).toBe(0)
    expect(parsed.notes).toBe('没有识别到可辨认的食物')
  })

  test('volumeOutOfRangeBecomesNull', () => {
    const tooBig = MealVision.parse(
      `{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":99999}],"review":"","notes":""}`
    )!
    expect(tooBig.items[0].volumeMl).toBeNull()

    const tooSmall = MealVision.parse(
      `{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":10}],"review":"","notes":""}`
    )!
    expect(tooSmall.items[0].volumeMl).toBeNull()

    const ok = MealVision.parse(
      `{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":500}],"review":"","notes":""}`
    )!
    expect(ok.items[0].volumeMl).toBe(500)
  })

  test('confidenceOutOfRangeOrNonNumericDropsItem', () => {
    const outOfRange = MealVision.parse(
      `{"items":[{"name":"菜","category":"蔬菜","confidence":1.1}],"review":"","notes":""}`
    )!
    expect(outOfRange.items.length).toBe(0)

    const nonNumeric = MealVision.parse(
      `{"items":[{"name":"菜","category":"蔬菜","confidence":"high"}],"review":"","notes":""}`
    )!
    expect(nonNumeric.items.length).toBe(0)
  })

  test('missingNameDropsItem', () => {
    const parsed = MealVision.parse(
      `{"items":[
                {"category":"主食","confidence":0.8},
                {"name":"米饭","category":"主食","confidence":0.9}
            ],"review":"","notes":""}`
    )!

    expect(parsed.items.length).toBe(1)
    expect(parsed.items[0].name).toBe('米饭')
  })

  test('promptsDescribeStrictSchemaAndNutritionCalibration', () => {
    expect(MealVision.SYSTEM_PROMPT).toContain('items')
    expect(MealVision.SYSTEM_PROMPT).toContain('grams')
    expect(MealVision.SYSTEM_PROMPT).toContain('cooking')
    expect(MealVision.TEXT_SYSTEM_PROMPT.trim().length).toBeGreaterThan(0)
  })

  test('parsesTagsAndDropsUnknownKeys', () => {
    const json = `{"items":[{"name":"炸鸡","category":"蛋白质","confidence":0.9,"tags":["fried","bogus","poultry"]}],"review":"","notes":""}`
    const result = MealVision.parse(json)!

    expect(result.items[0].tags).toEqual(['fried', 'poultry'])
  })

  test('numericStringsAndCarbsAliasAreAccepted', () => {
    const json = `{"items":[{"name":"米饭","category":"主食","confidence":"0.8","grams":"180","carbs_g":"40"}],"review":"","notes":""}`
    const item = MealVision.parse(json)!.items[0]
    expect(item.grams!).toBeCloseTo(180.0, 2)
    expect(item.aiNutrition!.carbs).toBeCloseTo(40.0, 2)
  })

  test('parsesHydratingTagForClearDrinks', () => {
    const json = `{"items":[{"name":"蜂蜜水","category":"其他","confidence":0.9,"tags":["hydrating","sugary_drink"],"volume_ml":250}],"review":"","notes":""}`
    const item = MealVision.parse(json)!.items[0]

    expect(item.tags).toEqual(['hydrating', 'sugary_drink'])
    expect(item.volumeMl).toBe(250)
  })

  test('promptsDescribeHydratingDrinkRules', () => {
    expect(MealVision.SYSTEM_PROMPT).toContain('hydrating')
    expect(MealVision.SYSTEM_PROMPT).toContain('蜂蜜水')
    expect(MealVision.TEXT_SYSTEM_PROMPT).toContain('hydrating')
  })

  test('readsLabelValuesWhenThePhotoShowsANutritionTable', () => {
    const json = `{"items":[{"name":"三明治","category":"主食","confidence":0.9,"grams":120,"kcal":286,"protein_g":11,"fat_g":12,"carb_g":32,"nutrition_basis":"label"}],"review":"","notes":""}`
    const item = MealVision.parse(json)!.items[0]

    expect(item.nutritionBasis).toBe('label')
    expect(item.aiNutrition!.kcal).toBeCloseTo(286.0, 2)
    expect(MealVision.SYSTEM_PROMPT).toContain('nutrition_basis')
  })

  test('tagHighlightsOnlyShowMeaningfulPrepTags', () => {
    expect(MealFoodTags.highlights(['fried', 'egg'])).toEqual(['油炸/煎炸'])
    expect(MealFoodTags.highlights(['egg', 'veg']).length).toBe(0)
    // hydrating 只用于计水分，不在确认页高亮堆叠
    expect(MealFoodTags.highlights(['hydrating']).length).toBe(0)
  })
})
