import { IngredientParser } from './IngredientParser'

/**
 * 加工程度（NOVA 分类）的本地近似判断。
 *
 * 依据 NOVA 把食物分为四组：未加工/最低加工、加工烹饪原料、加工食品、超加工食品。
 * 真正的分类要看完整配方与工艺，这里只能用配料表和添加剂名做近似，所以结果标注为参考，
 * 并给出命中的标志物，让用户自己判断，而不是给一个「健康/不健康」的结论。
 */
export interface NovaGroupInfo {
  key: string
  label: string
  hint: string
}

export const NovaGroup = {
  ONE: { key: '1', label: '未加工或最低加工', hint: '完整食材，只经过清洗、切割、冷藏、干燥等' },
  TWO: { key: '2', label: '加工烹饪原料', hint: '油、糖、盐、面粉等，用来在家做饭' },
  THREE: { key: '3', label: '加工食品', hint: '以 1、2 类为原料，经腌制、发酵或烹调而成' },
  FOUR: { key: '4', label: '超加工食品', hint: '含工业配方成分，如乳化剂、香精、色素、甜味剂等' }
} as const

export type NovaGroup = (typeof NovaGroup)[keyof typeof NovaGroup]

export namespace ProcessingLevel {
  export interface Finding {
    group: NovaGroup
    markers: string[]
    detail: string
    /** 配料文本读不出可数的条目：[group] 此时只是中性占位，不代表判断结果。 */
    insufficient: boolean
  }
}

/** 标志物分组：同一组内命中多个只算一次，避免「三种胶」被当成三种加工证据。 */
const MARKERS: [string, string[]][] = [
  ['防腐剂', ['山梨酸', '苯甲酸', '丙酸', '脱氢乙酸', '亚硝酸', '乳酸链球菌素', '纳他霉素']],
  [
    '乳化剂',
    ['单硬脂酸甘油酯', '单双甘油脂肪酸酯', '聚山梨酯', '大豆磷脂', '卵磷脂', '蔗糖脂肪酸酯', '酪蛋白酸钠']
  ],
  [
    '增稠/稳定剂',
    ['卡拉胶', '黄原胶', '瓜尔胶', '羧甲基纤维素', '结冷胶', '果胶', '海藻酸钠', '微晶纤维素', '磷酸盐']
  ],
  ['香精香料', ['香精', '香料', '食用香精', '乙基麦芽酚']],
  ['着色剂', ['着色剂', '胭脂红', '柠檬黄', '日落黄', '亮蓝', '焦糖色', '红曲红', '诱惑红', '亮黑']],
  ['甜味剂', ['阿斯巴甜', '三氯蔗糖', '安赛蜜', '甜蜜素', '糖精', '纽甜', '甜菊糖苷', '罗汉果甜苷']],
  ['改性淀粉', ['变性淀粉', '改性淀粉', '羟丙基', '磷酸酯淀粉', '辛烯基琥珀酸']],
  ['蛋白分离物', ['分离蛋白', '蛋白粉', '大豆蛋白', '乳清蛋白', '胶原蛋白肽']],
  ['氢化/精炼油脂', ['氢化', '植脂末', '代可可脂', '起酥油', '人造奶油', '人造黄油', '麦淇淋']],
  ['增味剂', ['谷氨酸钠', '味精', '呈味核苷酸', '酵母提取物', '水解植物蛋白']],
  ['膨松/抗结', ['膨松剂', '抗结剂', '二氧化硅', '碳酸氢铵']]
]

/** 本身就是烹饪原料（油、糖、盐、淀粉、面粉、醋）的名称结尾；只用于单一配料。 */
const CULINARY_SUFFIXES = [
  '油', '盐', '砂糖', '白糖', '红糖', '黄糖', '冰糖', '黑糖', '蔗糖', '绵糖', '葡萄糖', '麦芽糖', '糖浆',
  '蜂蜜', '淀粉', '面粉', '小麦粉', '醋'
]

/** 单个字也能确定是什么的配料；其余单字多半是识别残缺。 */
const SINGLE_CHAR_FOODS = new Set(['盐', '糖', '油', '水', '米', '蛋', '奶', '茶', '醋'])

/** 超过这个长度还拆不开，通常是分隔符没识别出来，而不是一个配料名。 */
const MAX_SINGLE_NAME_CHARS = 12

const NOT_FOOD_NAME = /^[\d\p{P}\p{S}\s]*$/u
const INNER_SEPARATOR = /[、，,；;]/
const ANNOTATION = /[（(][^（）()]*[）)]|\d+(\.\d+)?\s*[%％]/g

const INSUFFICIENT_DETAIL = '配料信息不足，无法判断加工程度。'

function assess(ingredientText: string, additiveNames: string[] = []): ProcessingLevel.Finding {
  const haystack = `${ingredientText.toLowerCase()} ${additiveNames.join(' ').toLowerCase()}`
  const markers = MARKERS.filter(([, words]) =>
    words.some((it) => haystack.includes(it.toLowerCase()))
  ).map(([label]) => label)
  const items = IngredientParser.parse(ingredientText).items.map((it) => it.text)
  const ingredientCount = items.length
  // 只有一个条目时才需要它的名字；读不出可靠名字时为 null。
  let single: string | null = null
  if (items.length === 1 && !INNER_SEPARATOR.test(items[0])) {
    single = items[0].replace(ANNOTATION, '').trim()
  }
  const compound = items.length === 1 && INNER_SEPARATOR.test(items[0])
  const readable = items.length >= 2 || compound || (single !== null && isReadableName(single))

  // 没有标志物又数不清配料时，任何分组都缺依据。
  if (markers.length === 0 && !readable) {
    return { group: NovaGroup.THREE, markers: [], detail: INSUFFICIENT_DETAIL, insufficient: true }
  }
  let group: NovaGroup
  if (markers.length >= 3) group = NovaGroup.FOUR
  else if (markers.length >= 2 && ingredientCount >= 8) group = NovaGroup.FOUR
  else if (markers.length > 0) group = NovaGroup.THREE
  else if (single === null || additiveNames.length > 0) group = NovaGroup.THREE
  else if (isCulinaryIngredient(single)) group = NovaGroup.TWO
  else group = NovaGroup.ONE
  let detail: string
  if (markers.length > 0) {
    detail = `命中 ${markers.join('、')}，按 NOVA 更接近${group.label}。分类只是参考，不等于有害。`
  } else if (group === NovaGroup.THREE) {
    detail = `由多种配料或添加剂组成，按${group.label}看；没发现典型工业配方成分。`
  } else {
    detail = `只有一种配料，更接近${group.label}。`
  }
  return { group, markers, detail, insufficient: false }
}

function isReadableName(name: string): boolean {
  if (NOT_FOOD_NAME.test(name)) return false
  if (name.length === 1) return SINGLE_CHAR_FOODS.has(name)
  // 空格分开的中文多半是几个配料连在一起
  let hasWhitespace = false
  let hasNonAscii = false
  for (let i = 0; i < name.length; i++) {
    if (/\s/.test(name[i])) hasWhitespace = true
    if (name.charCodeAt(i) > 0x2e7f) hasNonAscii = true
  }
  if (hasWhitespace && hasNonAscii) return false
  return name.length <= MAX_SINGLE_NAME_CHARS
}

function isCulinaryIngredient(name: string): boolean {
  return !name.endsWith('酱油') && !name.endsWith('蚝油') && CULINARY_SUFFIXES.some((it) => name.endsWith(it))
}

export const ProcessingLevel = { assess }
