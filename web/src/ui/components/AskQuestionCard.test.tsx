/* [INPUT]: 依赖 Vitest、react-dom/server、core 的 AskQuestion/AskRequest 工厂与 ./AskQuestionCard */
/* [OUTPUT]: 覆盖空请求、单选/多选/滑块/自由输入的静态结构、默认步骤与无障碍名称 */
/* [POS]: ui/components 的问答卡冒烟测试；交互与提交不在 SSR 中触发，状态逻辑留待浏览器集成测试 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { AskQuestion, AskRequest } from '../../core/ai/AskQuestion'
import { AskQuestionCard } from './AskQuestionCard'

const noop = () => {}
const replay: AskRequest['replay'] = []

function request(...questions: ReturnType<typeof AskQuestion>[]): AskRequest {
  return AskRequest({ toolCallId: 'call-1', questions, replay })
}

function renderAsk(ask: AskRequest): string {
  return renderToStaticMarkup(<AskQuestionCard ask={ask} onSubmit={noop} onSkip={noop} />)
}

describe('AskQuestionCard 静态渲染', () => {
  test('没有问题时返回空，不渲染半张卡', () => {
    expect(renderAsk(request())).toBe('')
  })

  test('单选：标题、提示、选项、自填框与下一步/跳过', () => {
    const html = renderAsk(
      request(
        AskQuestion({
          id: 'meal',
          title: '今天想吃点什么？',
          type: 'single',
          options: ['沙拉', '面条'],
          hint: '选一个接近的',
        }),
      ),
    )
    expect(html).toContain('想先确认一件事')
    expect(html).not.toContain('想先确认几件事')
    expect(html).toContain('点选即可，我按这个给建议')
    expect(html).toContain('今天想吃点什么？')
    expect(html).toContain('选一个接近的')
    expect(html).toContain('role="radiogroup"')
    expect(html.match(/role="radio"/g)?.length).toBe(2)
    expect(html).toContain('aria-checked="false"')
    expect(html).toContain('沙拉')
    expect(html).toContain('面条')
    expect(html).toContain('都不合适？自己写')
    expect(html).toContain('提交')
    expect(html).not.toContain('下一个')
    expect(html).toContain('跳过')
    expect(html).not.toContain('>上一个<')
  })

  test('多题：显示标题、步数、进度条和计数', () => {
    const html = renderAsk(
      request(
        AskQuestion({ id: 'goal', title: '目标是？', type: 'single', options: ['减脂', '增肌'] }),
        AskQuestion({ id: 'allergy', title: '需要避开？', type: 'multi', options: ['牛奶', '坚果'] }),
      ),
    )
    expect(html).toContain('想先确认几件事')
    expect(html).toContain('nl-ask__count')
    expect(html).toContain('nl-ask__progress')
    expect(html.match(/<span class="is-active"><\/span>/g)?.length).toBe(1)
  })

  test('多选：输出可切换的 chip 组与 aria-pressed', () => {
    const html = renderAsk(
      request(
        AskQuestion({
          id: 'diet',
          title: '平时的饮食方式？',
          type: 'multi',
          options: ['素食', '不吃辣'],
          hint: '可多选',
        }),
      ),
    )
    expect(html).toContain('role="group"')
    expect(html).toContain('aria-label="平时的饮食方式？"')
    expect(html.match(/aria-pressed="false"/g)?.length).toBe(2)
    expect(html).toContain('nl-ask__chip')
    expect(html).toContain('素食')
    expect(html).toContain('不吃辣')
  })

  test('滑块：默认取区间中点并给出范围、单位和进度变量', () => {
    const html = renderAsk(
      request(
        AskQuestion({
          id: 'spicy',
          title: '能吃多辣？',
          type: 'scale',
          min: 1,
          max: 5,
          step: 1,
          unit: '分',
          hint: '1 分是不吃辣',
        }),
      ),
    )
    expect(html).toContain('能吃多辣？')
    expect(html).toContain('1 分是不吃辣')
    expect(html).toContain('type="range"')
    expect(html).toContain('min="1"')
    expect(html).toContain('max="5"')
    expect(html).toContain('step="1"')
    expect(html).toContain('aria-valuetext="3 分"')
    expect(html).toContain('--nl-range-progress:50%')
    expect(html).toContain('1–5')
  })

  test('自由输入：使用 hint 作为占位，没有 hint 时用默认提示', () => {
    const withHint = renderAsk(
      request(
        AskQuestion({
          id: 'note',
          title: '常吃什么？',
          type: 'text',
          hint: '比如：最近常点外卖',
        }),
      ),
    )
    expect(withHint).toContain('placeholder="比如：最近常点外卖"')
    expect(withHint).toContain('aria-label="常吃什么？"')

    const noHint = renderAsk(
      request(AskQuestion({ id: 'note2', title: '口味偏好？', type: 'text' })),
    )
    expect(noHint).toContain('placeholder="写在这里，例如常吃什么、口味偏好"')
  })
})
