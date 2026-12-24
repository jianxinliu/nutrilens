/* [INPUT]: 依赖 ../engine/AiLabelText（Row/nutritionText/ingredientText）与 ./MiniJson（parse） */
/* [OUTPUT]: 导出 VisionLabel 接口与同名工厂、visionLabelNutritionText/visionLabelIngredientText/visionLabelRemark、LabelVision（SYSTEM_PROMPT、parse、cleanProductName 等） */
/* [POS]: core/ai 的看图识别提示词与输出解析，对应 Android app/ai/LabelVision.kt；识别只做转录，解读交给本地规则与顾问 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AiLabelText } from '../engine/AiLabelText'
import { AiLabelText as AiLabelTextValue } from '../engine/AiLabelText'
import { MiniJson } from './MiniJson'

/** AI 看图识别的结果（模型 JSON 的结构化版本）。 */
export interface VisionLabel {
  hasNutrition: boolean
  basis: string
  rows: AiLabelText.Row[]
  hasIngredients: boolean
  ingredientsRaw: string
  suspects: [string, string][]
  notes: string
  /** 包装上的产品名（含品牌），看不到时为空。 */
  productName: string
  /** 生产厂家 / 委托方 / 经销商，看不到时为空。 */
  manufacturer: string
  /** 执行标准号，如 GB/T 20980、GB 7100，看不到时为空。 */
  standardCode: string
  /** 净含量，如 100g、250ml。 */
  netContent: string
  /** 保质期，如 12 个月。 */
  shelfLife: string
  /** 贮存条件，如 常温阴凉干燥处。 */
  storage: string
}

export interface VisionLabelInit {
  hasNutrition: boolean
  basis: string
  rows: AiLabelText.Row[]
  hasIngredients: boolean
  ingredientsRaw: string
  suspects: [string, string][]
  notes: string
  productName?: string
  manufacturer?: string
  standardCode?: string
  netContent?: string
  shelfLife?: string
  storage?: string
}

export function VisionLabel(init: VisionLabelInit): VisionLabel {
  return {
    hasNutrition: init.hasNutrition,
    basis: init.basis,
    rows: init.rows,
    hasIngredients: init.hasIngredients,
    ingredientsRaw: init.ingredientsRaw,
    suspects: init.suspects,
    notes: init.notes,
    productName: init.productName ?? '',
    manufacturer: init.manufacturer ?? '',
    standardCode: init.standardCode ?? '',
    netContent: init.netContent ?? '',
    shelfLife: init.shelfLife ?? '',
    storage: init.storage ?? ''
  }
}

export function visionLabelNutritionText(label: VisionLabel): string {
  return AiLabelTextValue.nutritionText(label.basis, label.rows)
}

export function visionLabelIngredientText(label: VisionLabel): string {
  return AiLabelTextValue.ingredientText(label.ingredientsRaw)
}

/** 给用户看的识别备注：疑似错印 + 模型说明。 */
export function visionLabelRemark(label: VisionLabel): string {
  const parts: string[] = []
  for (const [t, g] of label.suspects) {
    parts.push(g.trim() !== '' && g !== t ? `包装印的是「${t}」，可能是「${g}」` : `「${t}」看不太清`)
  }
  if (label.notes.trim() !== '') parts.push(label.notes)
  return parts.join('；')
}

/** 看图识别的提示词与输出解析。识别只做转录，解读交给本地规则和 AI 顾问。 */
const USER_TEXT = '识别这张图片中的食品标签，按约定 JSON 输出。'

/** 单图首次响应/分片等待超时；多图会在 RecognizePolicy 中按张数放宽。 */
const TIMEOUT_MS = 30_000

/** 复核（带少量思考）超时。 */
const RECHECK_TIMEOUT_MS = 35_000

const SYSTEM_PROMPT = `你是食品包装标签的转录器。只转录图片里真实印刷的文字，不解读、不评价。

## 输出
只输出一个 JSON 对象，不要 Markdown，不要外层包装，结构固定如下：
{
  "product_name": "桃山皮凤梨味月饼",
  "manufacturer": "某某食品有限公司",
  "standard_code": "GB/T 20980",
  "net_content": "60g",
  "shelf_life": "90天",
  "storage": "常温阴凉干燥处",
  "has_nutrition": true,
  "basis": "每100克",
  "nutrition": [
    {"key": "energy", "name": "能量", "value": "2411", "unit": "kJ", "nrv": "29"}
  ],
  "has_ingredients": true,
  "ingredients_raw": "白砂糖，开心果仁，……",
  "ingredients": ["白砂糖", "开心果仁", "植物油（棕榈油，棕榈仁油）"],
  "suspect": [{"text": "可液块", "guess": "可可液块"}],
  "notes": ""
}

## 产品名称规则
- product_name：照抄包装上印的产品名称，可带品牌，如「桃山皮凤梨味月饼」「GODIVA 歌帝梵 黑巧克力」。
- 优先取「产品名称」「品名」「食品名称」后面的文字；没有这类字段时，取包装上明显的商品名。
- 不要带净含量、规格、口味编号之外的宣传语；「营养成分表」「配料」「配料表」不是产品名。
- 图片里只拍到表格、看不到产品名时填 ""，不要猜。

可能一次收到多张照片，是同一包装的不同角度或不同面，请合并成一份标签信息；营养素与配料不要重复合并成两行。

## 产品与厂家信息
- manufacturer：生产厂家/生产者/委托方/受托方/经销商名称，照抄；有多家取「生产者」或「生产商」那家。没有就填 ""。
- standard_code：执行标准/产品标准代号，如「GB/T 20980」「GB 7100」「Q/XXX 0001S」，照抄字母数字；没有就填 ""。
- net_content：净含量/规格，如「100g」「250mL」；没有就填 ""。
- shelf_life：保质期，如「12个月」「90天」；没有就填 ""。
- storage：贮存条件，如「常温阴凉干燥处」「冷藏 0-4℃」；没有就填 ""。
- 这些字段常在包装背面底部或侧面，字小也要尽力看清；看不清就填 ""，不要猜。

## 营养成分表规则
- basis：照抄表头的计量基准，如「每100克」「每100毫升」「每份(30克)」。如果表里同时有「每100克」和「每份」两列，只取每100克/每100毫升那一列。
- 按表格从上到下的顺序逐行输出，一行一个对象，不要漏行，也不要合并行。
- key 用下面的标准键；表里有但不在列表中的项目，key 填 "other"：
  energy 能量, protein 蛋白质, fat 脂肪, saturatedFat 饱和脂肪(酸), transFat 反式脂肪(酸), monoUnsatFat 单不饱和脂肪(酸), polyUnsatFat 多不饱和脂肪(酸), cholesterol 胆固醇, carb 碳水化合物, sugar 糖, fiber 膳食纤维, sodium 钠, potassium 钾, calcium 钙, iron 铁, zinc 锌, magnesium 镁, phosphorus 磷, iodine 碘, selenium 硒, copper 铜, manganese 锰, vitaminA 维生素A, vitaminD 维生素D, vitaminE 维生素E, vitaminK 维生素K, vitaminB1 维生素B1, vitaminB2 维生素B2, vitaminB6 维生素B6, vitaminB12 维生素B12, vitaminC 维生素C, niacin 烟酸, folate 叶酸, pantothenic 泛酸, biotin 生物素, choline 胆碱
- name：只写中文名称，去掉英文翻译和前面的「-」。
- value：只写数字，照抄小数位（例如 "12.0" 不要写成 "12"）。写「0」就是 "0"；印的是「—」或空白就填 ""。
- unit：统一写成 kJ、kcal、g、mg、μg 之一（千焦→kJ，克→g，毫克→mg，微克→μg）。维生素E 的「毫克α-生育酚当量」写 mg，维生素A 的「微克视黄醇当量」写 μg。
- nrv：只写数字，不带 %；没有就填 ""。
- 营养表常和配料表等其他文字左右并排。每个数值必须和它同一行的项目名对应，不要跨栏或错行取数。

## 配料表规则
- 只取「配料」「配料表」「原料」「成分」标题后面的内容，到下一个栏目（如 致敏物质、营养成分表、产品类型、执行标准、净含量、生产商、贮存条件）为止。
- 配料文字常分成多行、和别的栏目并排排版。按阅读顺序把这一栏的文字接起来，不要混入旁边栏目的文字。
- ingredients_raw：逐字照抄，包括括号、百分比、标点，以及「(实际以包装信息为准)」这类说明。
- ingredients：按顶层逗号、顿号拆分。括号里的子配料保留在所属配料的括号里，不要拆成单独一项。「其中…添加量≥…%」这类说明附在最近的配料上，不单独成项。
- 字迹印得不规范时（如少字、错字），ingredients_raw 和 ingredients 都照印刷原样抄，再在 suspect 里给出你认为的正确写法。不要直接改原文。

## 通用规则
- 只输出图片里能看清的内容，不推测、不补全、不换算。看不清的字放进 suspect，guess 填你的最佳判断。
- 图片里没有营养表时，has_nutrition 为 false、nutrition 为 []；没有配料表时，has_ingredients 为 false、ingredients_raw 为 ""、ingredients 为 []。
- notes 只用来说明影响识别的情况，例如「反光遮挡部分数值」「图片只拍到半张表」，没有就填 ""。`

/**
 * 本地校验发现明显矛盾时的复核请求。系统提示词和图片与第一次完全相同，
 * 只有这段文字不同，所以前缀（系统提示词 + 图片）可以命中缓存。
 */
function recheckText(issues: string[]): string {
  let out = USER_TEXT + '\n'
  out += '上一次转录经过数值校验发现以下矛盾，说明有数值或行读错了：\n'
  for (const issue of issues.slice(0, 5)) out += `- ${issue}\n`
  out +=
    '请重新逐行对照图片核对每个项目名和它同一行的数值、单位、小数点，确有看不清的放进 suspect。仍按约定 JSON 输出完整结果。'
  return out
}

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

/** org.json optString：缺失返回 ""，null 返回 "null"，数字/布尔转文本。 */
function optString(o: JsonObject, key: string): string {
  if (!(key in o)) return ''
  const v = o[key]
  if (v === null || v === undefined) return 'null'
  if (typeof v === 'string') return v
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

/** org.json optString + 「null」当缺失。 */
function optStringOrEmpty(o: JsonObject, key: string): string {
  const v = o[key]
  if (v === null || v === undefined) return ''
  if (typeof v === 'string') return v.trim() === 'null' ? '' : v
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

/** org.json optBoolean(key, fallback)。 */
function optBoolean(o: JsonObject, key: string, fallback: boolean): boolean {
  if (!(key in o)) return fallback
  const v = o[key]
  if (typeof v === 'boolean') return v
  if (typeof v === 'string') {
    const lower = v.toLowerCase()
    if (lower === 'true') return true
    if (lower === 'false') return false
  }
  return fallback
}

/** org.json `opt(key)?.toString().orEmpty()`，null 视作空串。 */
function scalarText(v: unknown): string {
  if (v === null || v === undefined) return ''
  if (typeof v === 'string') return v
  if (typeof v === 'object') return JSON.stringify(v)
  return String(v)
}

function extractJson(text: string): JsonObject | null {
  const start = text.indexOf('{')
  const end = text.lastIndexOf('}')
  if (start < 0 || end <= start) return null
  try {
    return asObject(MiniJson.parse(text.slice(start, end + 1)))
  } catch {
    return null
  }
}

/** 解析模型输出；兼容 ```json 包裹和 {"type":"json_object","content":{…}} 外层包装。 */
function parse(text: string): VisionLabel | null {
  let obj = extractJson(text)
  if (obj === null) return null
  if (!('nutrition' in obj) && !('ingredients_raw' in obj)) {
    const inner = obj['content']
    if (typeof inner === 'string') {
      obj = extractJson(inner)
      if (obj === null) return null
    } else {
      obj = asObject(inner)
      if (obj === null) return null
    }
  }
  const rows: AiLabelText.Row[] = []
  const nutrition = 'nutrition' in obj ? obj['nutrition'] : undefined
  if (Array.isArray(nutrition)) {
    for (const item of nutrition) {
      const r = asObject(item)
      if (r === null) continue
      rows.push({
        key: optString(r, 'key'),
        name: optString(r, 'name'),
        value: scalarText(r['value']) === 'null' ? '' : scalarText(r['value']),
        unit: optString(r, 'unit'),
        nrv: scalarText(r['nrv']) === 'null' ? '' : scalarText(r['nrv'])
      })
    }
  }
  const suspects: [string, string][] = []
  const rawSuspect = 'suspect' in obj ? obj['suspect'] : undefined
  if (Array.isArray(rawSuspect)) {
    for (const item of rawSuspect) {
      const s = asObject(item)
      if (s === null) continue
      const t = optString(s, 'text').trim()
      if (t !== '') suspects.push([t, optString(s, 'guess').trim()])
    }
  }
  const raw = optString(obj, 'ingredients_raw').trim()
  return VisionLabel({
    hasNutrition: optBoolean(obj, 'has_nutrition', rows.length > 0) && rows.length > 0,
    basis: optString(obj, 'basis'),
    rows,
    hasIngredients: optBoolean(obj, 'has_ingredients', raw !== '') && raw !== '',
    ingredientsRaw: raw,
    suspects,
    notes: optString(obj, 'notes').trim(),
    productName: cleanProductName(optString(obj, 'product_name')),
    manufacturer: optStringOrEmpty(obj, 'manufacturer').trim(),
    standardCode: optStringOrEmpty(obj, 'standard_code').trim(),
    netContent: optStringOrEmpty(obj, 'net_content').trim(),
    shelfLife: optStringOrEmpty(obj, 'shelf_life').trim(),
    storage: optStringOrEmpty(obj, 'storage').trim()
  })
}

const NOT_PRODUCT = new Set(['营养成分表', '营养成分', '配料', '配料表', '原料', '成分', '食品标签'])

function trimChars(s: string, chars: string): string {
  let start = 0
  let end = s.length
  while (start < end && chars.includes(s[start])) start++
  while (end > start && chars.includes(s[end - 1])) end--
  return s.slice(start, end)
}

/** 清洗模型给的产品名：去掉字段名前缀、净含量/规格，过长截断；不是产品名的返回空。 */
function cleanProductName(raw: string | null | undefined): string {
  let s = (raw ?? '').trim()
  if (s === '' || s === 'null') return ''
  s = s.replace(/^(产品名称|品名|食品名称|名称)\s*[:：]\s*/, '')
  s = s.replace(/\s*(净含量|规格|净重)\s*[:：]?.*$/, '')
  s = trimChars(s.replace(/\s+/g, ' ').trim(), '，,。·- ')
  if (s === '' || NOT_PRODUCT.has(s)) return ''
  return s.length > 30 ? s.slice(0, 30) : s
}

export const LabelVision = {
  USER_TEXT,
  TIMEOUT_MS,
  RECHECK_TIMEOUT_MS,
  SYSTEM_PROMPT,
  recheckText,
  parse,
  cleanProductName
}
