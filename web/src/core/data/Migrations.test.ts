import { describe, expect, it } from 'vitest'
import { ImagePaths } from './ImagePaths'
import { MealBackupCodec, quoteJsonString, type MealCodecFields } from './MealBackupCodec'
import { backfillMealUpdatedAt, backfillSnapshotTables } from './MealMigrations'

const baseMeal: MealCodecFields = {
  eatenAt: 1_700_000_000_000,
  mealType: '午餐',
  itemsJson: '{"items":[{"name":"米饭","grams":150}]}',
  kcalMid: 520.5,
  proteinG: 12,
  fatG: null,
  carbG: 60,
  fiberG: 5,
  sodiumMg: 800,
  source: 'photo',
  createdAt: 1_700_000_000_100,
  updatedAt: 1_700_000_000_050
}

describe('ImagePaths', () => {
  it('parse 忽略空行与首尾空白，兼容 CRLF', () => {
    expect(ImagePaths.parse(null)).toEqual([])
    expect(ImagePaths.parse(undefined)).toEqual([])
    expect(ImagePaths.parse('')).toEqual([])
    expect(ImagePaths.parse('a.jpg\n\n  b.jpg \r\nc.jpg')).toEqual(['a.jpg', 'b.jpg', 'c.jpg'])
  })

  it('join 过滤空白，空列表返回 null', () => {
    expect(ImagePaths.join([])).toBeNull()
    expect(ImagePaths.join(['', '  '])).toBeNull()
    expect(ImagePaths.join([' a.jpg ', '', 'b.jpg'])).toBe('a.jpg\nb.jpg')
  })

  it('primary 返回第一张或 null', () => {
    expect(ImagePaths.primary(null)).toBeNull()
    expect(ImagePaths.primary('a.jpg\nb.jpg')).toBe('a.jpg')
  })
})

describe('MealBackupCodec.encode / decode', () => {
  it('encode 输出与 Android 一致的字段顺序，保留 itemsJson 文本并转义', () => {
    const tricky = '{"items":[{"name":"他说\\"好吃\\"\\n"}]}'
    const encoded = MealBackupCodec.encode({ ...baseMeal, itemsJson: tricky }, [' meals/a.jpg ', 'meals/b.jpg'])
    const keys = Object.keys(JSON.parse(encoded) as Record<string, unknown>)
    expect(keys).toEqual([
      'eatenAt',
      'mealType',
      'itemsJson',
      'kcalMid',
      'proteinG',
      'carbG',
      'fiberG',
      'sodiumMg',
      'source',
      'createdAt',
      'updatedAt',
      'image',
      'images'
    ])
    const parsed = JSON.parse(encoded) as Record<string, unknown>
    expect(parsed.itemsJson).toBe(tricky)
    expect(parsed.image).toBe('meals/a.jpg')
    expect(parsed.images).toEqual(['meals/a.jpg', 'meals/b.jpg'])
    // fatG=null 不写进 JSON；有值的 proteinG 照常写入
    expect(parsed.proteinG).toBe(12)
    expect('fatG' in parsed).toBe(false)
    expect(parsed.kcalMid).toBe(520.5)
    // updatedAt 不早于 createdAt
    expect(parsed.updatedAt).toBe(baseMeal.createdAt)
  })

  it('encode 单图只写 image，无图不写 image/images', () => {
    const single = JSON.parse(MealBackupCodec.encode(baseMeal, 'a.jpg')) as Record<string, unknown>
    expect(single.image).toBe('a.jpg')
    expect('images' in single).toBe(false)
    const none = JSON.parse(MealBackupCodec.encode(baseMeal, null)) as Record<string, unknown>
    expect('image' in none).toBe(false)
    expect('images' in none).toBe(false)
  })

  it('decode 往返：保留数值、imagePath 与时间，updatedAt 至少为 createdAt', () => {
    const json = MealBackupCodec.encode({ ...baseMeal, updatedAt: baseMeal.createdAt - 10 }, null)
    const meal = MealBackupCodec.decode(json, 'meals/a.jpg\nmeals/b.jpg', 999)
    expect(meal.id).toBe(0)
    expect(meal.eatenAt).toBe(baseMeal.eatenAt)
    expect(meal.mealType).toBe('午餐')
    expect(meal.itemsJson).toBe(baseMeal.itemsJson)
    expect(meal.kcalMid).toBe(520.5)
    expect(meal.fatG).toBeNull()
    expect(meal.source).toBe('photo')
    expect(meal.createdAt).toBe(baseMeal.createdAt)
    expect(meal.updatedAt).toBe(baseMeal.createdAt)
    expect(meal.imagePath).toBe('meals/a.jpg\nmeals/b.jpg')
  })

  it('decode 对缺失字段给默认值：createdAt 用 now、eatenAt 跟随 createdAt、mealType 非法回落加餐、itemsJson 空对象', () => {
    const meal = MealBackupCodec.decode('{}', null, 5000)
    expect(meal.createdAt).toBe(5000)
    expect(meal.eatenAt).toBe(5000)
    expect(meal.updatedAt).toBe(5000)
    expect(meal.mealType).toBe('加餐')
    expect(meal.source).toBe('backup')
    expect(meal.itemsJson).toBe('{"items":[]}')
    expect(meal.imagePath).toBeNull()
    expect(meal.kcalMid).toBeNull()

    const badType = MealBackupCodec.decode('{"mealType":"夜宵","createdAt":10,"eatenAt":"x","kcalMid":"12"}', null, 99)
    expect(badType.mealType).toBe('加餐')
    expect(badType.eatenAt).toBe(10)
    expect(badType.kcalMid).toBeNull()
  })

  it('decode 在非法 JSON / 非对象时报错', () => {
    expect(() => MealBackupCodec.decode('not json', null)).toThrow(/不是合法 JSON/)
    expect(() => MealBackupCodec.decode('[]', null)).toThrow(/不是 JSON 对象/)
    expect(() => MealBackupCodec.decode('null', null)).toThrow(/不是 JSON 对象/)
  })

  it('quoteJsonString 转义引号/反斜杠/换行/制表与控制字符', () => {
    expect(quoteJsonString('a"b\\c')).toBe('"a\\"b\\\\c"')
    expect(quoteJsonString('a\nb\rc\td')).toBe('"a\\nb\\rc\\td"')
    expect(quoteJsonString('\u0001')).toBe('"\\u0001"')
    expect(quoteJsonString('中文')).toBe('"中文"')
  })
})

describe('MealMigrations', () => {
  it('backfillMealUpdatedAt 只回填缺失/0/非有限值的 updatedAt，返回改写条数', () => {
    const meals: Array<Record<string, unknown>> = [
      { createdAt: 100 } as Record<string, unknown>,
      { createdAt: 200, updatedAt: 0 },
      { createdAt: 300, updatedAt: 50 },
      { createdAt: 400, updatedAt: 450 },
      { createdAt: 500, updatedAt: 'bad' }
    ]
    expect(backfillMealUpdatedAt(meals)).toBe(3)
    expect(meals.map((m) => m.updatedAt)).toEqual([100, 200, 50, 450, 500])
    expect(backfillMealUpdatedAt(meals)).toBe(0)

    const noCreated: Array<Record<string, unknown>> = [{}]
    expect(backfillMealUpdatedAt(noCreated)).toBe(1)
    expect(noCreated[0].updatedAt).toBe(0)
  })

  it('backfillSnapshotTables 补齐 history.isSample/source 与 consult_session.pinned', () => {
    const tables: Record<string, Array<Record<string, unknown>>> = {
      history: [
        { createdAt: 1 },
        { createdAt: 2, isSample: 1, source: 'photo' },
        { createdAt: 3, isSample: 0, source: 'manual' },
        { createdAt: 4, isSample: true, source: '' }
      ],
      meal: [{ createdAt: 10 }, { createdAt: 20, updatedAt: 30 }],
      consult_session: [{ id: 1 }, { id: 2, pinned: true }]
    }
    const changed = backfillSnapshotTables(tables)
    // history: 第一条补 isSample + source (2)，第二、三条的数字 isSample 归一 (2)
    // meal: 第一条补 updatedAt (1)
    // consult: 第一条补 pinned (1)
    expect(changed).toBe(6)
    expect(tables.history[0]).toMatchObject({ isSample: false, source: '' })
    expect(tables.history[1]).toMatchObject({ isSample: true, source: 'photo' })
    expect(tables.history[2]).toMatchObject({ isSample: false, source: 'manual' })
    expect(tables.meal[0].updatedAt).toBe(10)
    expect(tables.meal[1].updatedAt).toBe(30)
    expect(tables.consult_session[0].pinned).toBe(false)
    expect(tables.consult_session[1].pinned).toBe(true)
    // 幂等：再跑一次无改动
    expect(backfillSnapshotTables(tables)).toBe(0)
  })

  it('backfillSnapshotTables 容忍缺表空快照', () => {
    expect(backfillSnapshotTables({})).toBe(0)
  })
})
