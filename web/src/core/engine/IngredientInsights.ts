import { AdditiveRisk, SOURCE_GB } from './Additives'
import type { Additive } from './Additives'
import type { IngredientItem } from './IngredientParser'

/**
 * 配料表的本地规则判断（不依赖 AI）。
 *
 * 依据：
 * - GB 7718-2011 4.1.3.1：配料按加入量递减顺序排列（加入量 ≤2% 的可不按顺序）→ 越靠前占比越大；
 * - GB 7718-2011 4.4.3：建议标示的 8 类致敏物质；
 * - 《中国居民膳食指南（2022）》：添加糖每天不超过 50g、最好 25g 以下；反式脂肪酸每天不超过 2g；成人食盐每天不超过 5g。
 *
 * 只根据“有没有、排第几”做提示，不推断具体含量，也不下“有害/不能吃”的结论。
 */
export interface IngredientFlag {
  /** good / info / warn / bad */
  level: string
  title: string
  detail: string
  source: string
}

export interface IngredientInsights {
  level: string
  title: string
  summary: string
  flags: IngredientFlag[]
  /** 致敏物质类别 → 命中的配料 */
  allergens: Record<string, string[]>
  sugarSources: string[]
  fatSources: string[]
  transFatRisk: string[]
  saltSources: string[]
  sweeteners: string[]
  mainIngredients: string[]
}

const EMPTY: IngredientInsights = {
  level: 'unknown',
  title: '无法评估',
  summary: '未识别到配料。',
  flags: [],
  allergens: {},
  sugarSources: [],
  fatSources: [],
  transFatRisk: [],
  saltSources: [],
  sweeteners: [],
  mainIngredients: []
}

export const IngredientInsights = { EMPTY }

export const SOURCE_GB7718 = 'GB 7718-2011《食品安全国家标准 预包装食品标签通则》'
export const SOURCE_DG2022 = '《中国居民膳食指南（2022）》，中国营养学会'

/** 添加糖（游离糖）：GB 28050 与膳食指南所指「添加糖」，不含牛奶中天然存在的乳糖。 */
const SUGAR = [
  '白砂糖', '砂糖', '绵白糖', '蔗糖', '冰糖', '红糖', '黑糖', '赤砂糖', '方糖', '糖粉',
  '果葡糖浆', '高果糖浆', '葡萄糖浆', '麦芽糖浆', '玉米糖浆', '淀粉糖浆', '糖浆', '转化糖',
  '麦芽糖', '葡萄糖', '果糖', '蜂蜜', '枫糖', '炼乳', '浓缩果汁', '果汁浓缩', '低聚果糖浆'
]
/** 含“糖”但不是添加糖的词（避免误判）。 */
const SUGAR_EXCLUDE = [
  '糖醇', '木糖醇', '赤藓糖醇', '山梨糖醇', '麦芽糖醇', '乳糖酶', '低聚', '无糖', '代糖', '糖苷',
  '三氯蔗糖', '蔗糖脂肪酸酯', '聚葡萄糖', '葡萄糖酸'
]

const TRANS_RISK = [
  '氢化植物油', '部分氢化', '氢化油', '代可可脂', '植脂末', '奶精', '植物奶油', '人造奶油',
  '人造黄油', '起酥油', '麦淇淋', '植物黄油'
]
/** 额外添加的油脂（精炼植物油、动物油等）。 */
const FAT = [
  '植物油', '食用植物油', '棕榈油', '棕榈仁油', '椰子油', '大豆油', '菜籽油', '花生油', '玉米油',
  '葵花籽油', '调和油', '猪油', '牛油', '黄油', '奶油', '稀奶油', '起酥油', '人造奶油'
]
/** 坚果、籽类、可可里的脂肪是天然存在的，不按「加了很多油」处理。 */
const WHOLE_FAT = [
  '花生', '核桃', '杏仁', '腰果', '榛子', '开心果', '碧根果', '夏威夷果', '松子',
  '巴旦木', '芝麻', '亚麻籽', '奇亚籽', '葵花籽', '南瓜籽', '可可脂', '可可液块', '可可块', '可可粉',
  '牛油果', '全脂乳粉', '乳粉'
]
const SALT = ['食用盐', '食盐', '海盐', '精制盐', '盐', '酱油', '生抽', '老抽', '鸡精', '鸡粉', '腌']
const SALT_EXCLUDE = ['盐酸', '盐水', '无盐', '低钠盐']

/** GB 7718-2011 4.4.3.1 推荐标示的致敏物质。 */
const ALLERGENS: [string, string[]][] = [
  ['含麸质谷物', ['小麦', '面粉', '麦芽', '大麦', '黑麦', '燕麦', '麸质', '面筋']],
  ['甲壳类', ['虾', '蟹', '龙虾', '甲壳']],
  ['鱼类', ['鱼']],
  ['蛋类', ['蛋', '鸡蛋', '蛋黄', '蛋白粉', '全蛋']],
  ['花生', ['花生']],
  ['大豆', ['大豆', '黄豆', '豆粉', '豆浆', '酱油', '大豆卵磷脂', '豆腐']],
  ['乳及乳制品', ['乳', '奶', '牛奶', '奶粉', '乳粉', '乳清', '奶酪', '干酪', '黄油', '酪蛋白', '炼乳']],
  ['坚果', ['杏仁', '核桃', '腰果', '榛子', '开心果', '碧根果', '夏威夷果', '松子', '巴旦木', '栗']]
]
/** 名字里带“乳/奶/鱼/蛋”但不是对应过敏原的词。 */
const ALLERGEN_EXCLUDE = [
  '乳酸', '乳化剂', '乳化', '乳糖醇', '乳酸钙', '乳酸链球菌素', '椰奶', '椰乳', '燕麦奶', '杏仁奶',
  '鱼腥草', '鱿鱼', '蛋白糖', '蛋白质', '乳酸菌', '可可', '可可脂', '代可可脂', '花生四烯酸',
  '单双甘油脂肪酸酯'
]

type IndexedName = [number, string]

/** 配料条目与添加剂 → 配料本身的判断。 */
function judge(items: IngredientItem[], additives: Additive[]): IngredientInsights {
  if (items.length === 0) return EMPTY
  const names = items.map((it) => it.text)
  const nonAdditive = items.filter((it) => it.additives.length === 0).map((it) => it.text)

  const findIn = (list: string[], exclude: string[] = []): IndexedName[] =>
    names.flatMap((n, i): IndexedName[] => {
      let clean = n
      for (const e of exclude) clean = clean.replaceAll(e, '□')
      return list.some((it) => clean.includes(it)) ? [[i, n]] : []
    })

  const sugar = findIn(SUGAR, SUGAR_EXCLUDE)
  const trans = findIn(TRANS_RISK)
  const fat = findIn(FAT, ['代可可脂', ...TRANS_RISK]).filter((p) => trans.every((t) => t[0] !== p[0]))
  const salt = findIn(SALT, SALT_EXCLUDE)
  const wholeFat = findIn(WHOLE_FAT).filter((p) => fat.every((f) => f[0] !== p[0]))
  const sweeteners = additives.filter((it) => it.category.startsWith('甜味剂')).map((it) => it.name)

  const allergens: Record<string, string[]> = {}
  for (const [cat, words] of ALLERGENS) {
    const hit = names.filter((n) => {
      let clean = n
      for (const e of ALLERGEN_EXCLUDE) clean = clean.replaceAll(e, '□')
      return words.some((it) => clean.includes(it))
    })
    if (hit.length > 0) allergens[cat] = hit
  }

  const flags: IngredientFlag[] = []
  const main = names.slice(0, 3)

  // 添加糖：位置越靠前越值得注意，但不因「有糖」就直接否定一种食物
  if (sugar.length > 0) {
    const first = sugar[0][0]
    const list = sugar.map((it) => it[1]).join('、')
    const naturalSugarHint = names.some((n) =>
      ['牛奶', '生牛乳', '乳粉', '奶粉', '水果', '果干', '葡萄干'].some((it) => n.includes(it))
    )
      ? '另外，牛奶、水果里的糖是天然存在的，不属于需要限制的添加糖。'
      : ''
    if (first === 0) {
      flags.push({
        level: 'warn',
        title: '糖是第一位配料',
        detail: `配料按加入量从多到少排列，${sugar[0][1]} 排第一，说明糖是主要成分之一。含糖多的食品偶尔吃没问题，平时注意总量：添加糖每天最好不超过 25g。${naturalSugarHint}`,
        source: `${SOURCE_GB7718}；${SOURCE_DG2022}（添加糖每天不超过 50g，最好 25g 以下）`
      })
    } else if (first <= 2 || sugar.length >= 2) {
      flags.push({
        level: 'warn',
        title: sugar.length >= 2 ? `含 ${sugar.length} 种添加糖` : '糖排在前 3 位',
        detail: `识别到：${list}。多种糖分开写会让每一种看起来都靠后，合起来的量可能并不少；具体甜不甜还要看营养成分表的「糖」。${naturalSugarHint}`,
        source: `${SOURCE_DG2022}（添加糖每天不超过 50g，最好 25g 以下）`
      })
    } else {
      flags.push({
        level: 'info',
        title: '含添加糖',
        detail: `识别到：${list}，排位靠后，通常添加量较少，不必担心。${naturalSugarHint}`,
        source: SOURCE_DG2022
      })
    }
  }

  // 反式脂肪风险：真正需要警惕的是「部分氢化油」；其他名称只是提示去看反式脂肪标示
  if (trans.length > 0) {
    const list = trans.map((it) => it[1]).join('、')
    const partial = trans.some((it) => it[1].includes('部分氢化'))
    flags.push({
      level: partial ? 'bad' : 'info',
      title: partial ? '含部分氢化油（反式脂肪主要来源）' : '含可能含反式脂肪的油脂',
      detail:
        `识别到：${list}。` +
        (partial
          ? '部分氢化油是反式脂肪酸的主要来源，建议尽量少吃；可看营养成分表「反式脂肪（酸）」是否标示。'
          : '现在的工艺下，这类油脂的反式脂肪含量通常很低，不等于有害；看营养成分表「反式脂肪（酸）」即可，每 100g 不超过 0.3g 可标示为 0。'),
      source: `${SOURCE_DG2022}（反式脂肪酸每天不超过 2g）；GB 28050-2011《食品安全国家标准 预包装食品营养标签通则》`
    })
  }

  // 油脂：只提示额外添加的油排得靠前；坚果、可可等天然脂肪不算问题
  const refinedFat = fat.filter((p) => WHOLE_FAT.every((w) => !p[1].includes(w)))
  if (refinedFat.length > 0 && refinedFat[0][0] <= 1) {
    flags.push({
      level: 'warn',
      title: '油脂排在前 2 位',
      detail: `${refinedFat[0][1]} 排第 ${refinedFat[0][0] + 1}，说明加油较多，能量可能偏高；${
        refinedFat.some((it) => it[1].includes('棕榈')) ? '棕榈油饱和脂肪比例较高。' : ''
      }控制体重的话注意份量。`,
      source: `${SOURCE_GB7718}；${SOURCE_DG2022}（烹调油每天 25–30g）`
    })
  } else if ((fat.length > 0 || wholeFat.length > 0) && refinedFat.length === 0) {
    flags.push({
      level: 'info',
      title: '脂肪来自天然食材',
      detail: `识别到：${[...fat, ...wholeFat].map((it) => it[1]).join('、')}。坚果、籽类、可可中的脂肪是天然存在的，适量吃不用回避。`,
      source: `${SOURCE_DG2022}（适量坚果有益）`
    })
  }

  // 盐：排位靠前时提醒，但咸味调味品本身如此，重点是用量
  if (salt.length > 0) {
    const first = salt[0]
    if (first[0] <= 2) {
      flags.push({
        level: 'warn',
        title: '盐/酱类排在前 3 位',
        detail: `${first[1]} 排第 ${first[0] + 1}，钠含量可能较高，请结合营养成分表的「钠」看；做菜时少放一点就好。`,
        source: `${SOURCE_DG2022}（成人每天食盐不超过 5g）`
      })
    } else {
      flags.push({
        level: 'info',
        title: '含盐/酱类',
        detail: `${first[1]} 排在较后位置，通常用量不大。`,
        source: SOURCE_DG2022
      })
    }
  }

  // 甜味剂
  if (sweeteners.length > 0) {
    flags.push({
      level: 'info',
      title: '含甜味剂',
      detail: `识别到：${sweeteners.join('、')}。按 GB 2760 合规使用一般安全，不必担心；只是会让人更习惯甜味，WHO 2023 年指南不建议靠非糖甜味剂减肥。`,
      source: `${SOURCE_GB}；WHO. Use of non-sugar sweeteners: WHO guideline. 2023`
    })
  }

  // 添加剂：合规使用不等于有害，只有个别需要真正留意
  const caution = additives.filter((it) => it.risk === AdditiveRisk.CAUTION)
  const nitrite = caution.filter((it) => it.name.includes('亚硝酸'))
  if (nitrite.length > 0) {
    flags.push({
      level: 'warn',
      title: '含亚硝酸盐类护色剂',
      detail: `${nitrite.map((it) => it.name).join('、')}：合规限量内使用是安全的，但这类食品（腌腊肉制品等）本身建议少吃。`,
      source: SOURCE_GB
    })
  }
  const otherCaution = caution.filter((it) => !it.name.includes('亚硝酸'))
  if (otherCaution.length > 0) {
    flags.push({
      level: 'info',
      title: '个别添加剂需按标准使用',
      detail: `${otherCaution.map((it) => it.name).join('、')}：在 GB 2760 允许范围内使用是安全的，正常吃不用紧张。`,
      source: SOURCE_GB
    })
  }
  if (additives.length >= 6) {
    flags.push({
      level: 'info',
      title: `添加剂种类较多（${additives.length} 种）`,
      detail:
        '种类多不等于不安全，多数是增稠、乳化、调味等常见用途；通常说明加工程度较高，可以作为「是不是常吃」的参考。',
      source: SOURCE_GB
    })
  }

  // 致敏物质
  if (Object.keys(allergens).length > 0) {
    flags.push({
      level: 'info',
      title: `含致敏物质：${Object.keys(allergens).join('、')}`,
      detail: '对这些食物过敏的人请避免；不过敏的人不需要因此回避。包装上的「过敏原信息/可能含有」提示也要一并看。',
      source: SOURCE_GB7718
    })
  }

  // 配料简单
  const simple =
    items.length <= 6 &&
    sugar.length === 0 &&
    trans.length === 0 &&
    additives.length <= 1 &&
    (salt.length === 0 || salt[0][0] > 2)
  if (simple) {
    flags.unshift({
      level: 'good',
      title: '配料简单',
      detail: `共 ${items.length} 种配料，未见添加糖、可疑油脂${additives.length === 0 ? '和食品添加剂' : '，添加剂很少'}。`,
      source: SOURCE_GB7718
    })
  }

  // 百分比标示（如「姜黄（添加量46%）」）
  const pct = /(\d+(?:\.\d+)?)\s*[%％]/
  const withPct = names.filter((n) => pct.test(n))
  if (withPct.length > 0) {
    flags.push({
      level: 'info',
      title: '标示了含量',
      detail: `包装标示：${withPct.join('、')}。`,
      source: SOURCE_GB7718 + '（强调某配料时须标示其添加量或含量）'
    })
  }

  const bad = flags.filter((it) => it.level === 'bad').length
  const warn = flags.filter((it) => it.level === 'warn').length
  let level: string
  let title: string
  let summary: string
  if (bad > 0) {
    level = 'bad'
    title = '有一项需要真正注意'
    summary =
      flags.filter((it) => it.level === 'bad').map((it) => it.title).join('；') +
      '。这类成分有明确的健康风险，建议少吃；偶尔吃一次也不必焦虑，整体饮食结构更重要。'
  } else if (warn > 0) {
    level = 'warn'
    title = '适量就好'
    summary =
      flags.filter((it) => it.level === 'warn').map((it) => it.title).join('；') +
      '。不是不能吃，注意频率和份量即可；配料排序只能粗略反映比例，实际含量看营养成分表。'
  } else if (simple) {
    level = 'good'
    title = '配料干净'
    summary = `配料简单，主要是：${main.join('、')}。具体营养还要看营养成分表。`
  } else {
    level = 'good'
    title = '配料无突出问题'
    summary = `主要配料：${main.join('、')}，未发现排位靠前的糖、盐或可疑油脂。配料表只是参考，吃多少、整体怎么搭配更关键。`
  }

  return {
    level,
    title,
    summary,
    flags,
    allergens,
    sugarSources: sugar.map((it) => it[1]),
    fatSources: fat.map((it) => it[1]),
    transFatRisk: trans.map((it) => it[1]),
    saltSources: salt.map((it) => it[1]),
    sweeteners,
    mainIngredients: (nonAdditive.length > 0 ? nonAdditive : names).slice(0, 3)
  }
}

export const IngredientJudge = { judge }
