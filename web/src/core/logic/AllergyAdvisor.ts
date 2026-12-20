/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 allergyHitReason 与 AllergyAdvisor 对象 */
/* [POS]: core/logic 的过敏/忌口本地规则，对应 Android app/vm/AllergyAdvisor.kt；确认页与餐食详情调用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 根据用户记忆里的「过敏 / 忌口」内容，判断某个食物是否需要提醒。
 *
 * 纯本地规则、不调用模型。记忆文本是自然语言（如「对花生过敏」「避开：牛奶、鸡蛋」
 * 「不吃肉」），这里做轻量关键词抽取后与食物名做包含匹配。宁可少报，避免误报：
 * 关键词长度 < 2 或与食物名互相包含但不构成子串关系时不提示。
 */

/** 语气/介词等噪声词，抽关键词前先剔除。 */
const NOISE = [
  '对', '过敏', '不耐受', '不能吃', '不可以吃', '不吃', '忌口', '忌', '少吃', '避免',
  '讨厌', '不喜欢', '饮食：', '饮食:', '避开：', '避开:', '乳糖',
]

const VEGETARIAN_HINTS = ['素食', '吃素', '不吃肉', '避免肉', '不吃荤', '全素']
const MEAT_CATEGORY = '肉蛋水产'

function keywordsOf(memo: string): string[] {
  let text = memo
  for (const word of NOISE) text = text.split(word).join('')
  return text
    .split(/[,，、/;；和及 \n]/)
    .map((it) => it.trim())
    .filter((it) => it.length >= 2)
}

/** 返回命中原因，未命中返回 null。 */
export function allergyHitReason(
  foodName: string,
  category: string,
  memos: readonly string[],
): string | null {
  const name = foodName.trim()
  if (name.length === 0) return null
  if (memos.length === 0) return null

  if (category === MEAT_CATEGORY && memos.some((memo) => VEGETARIAN_HINTS.some((it) => memo.includes(it)))) {
    return '你记录过素食/不吃肉'
  }

  for (const memo of memos) {
    for (const keyword of keywordsOf(memo)) {
      if (keyword.length >= 2 && (name.includes(keyword) || keyword.includes(name))) {
        return `忌口/过敏：${keyword}`
      }
    }
  }
  return null
}

export const AllergyAdvisor = {
  hitReason: allergyHitReason,
}
