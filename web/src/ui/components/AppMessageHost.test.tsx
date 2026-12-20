/* [INPUT]: 依赖 Vitest、react-dom/server、core 的 AppMessage 工厂与 ./AppMessageHost */
/* [OUTPUT]: 覆盖空消息、tone 类/图标、aria-live、操作按钮显示条件与文本渲染 */
/* [POS]: ui/components 的全局轻提示静态冒烟测试；自动消失定时器依赖真实浏览器，SSR 只验证初始结构 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { AppMessageTone, appMessage } from '../../core/logic/AppMessage'
import { AppMessageHost } from './AppMessageHost'

const noop = () => {}

describe('AppMessageHost 静态渲染', () => {
  test('没有消息时返回空', () => {
    expect(renderToStaticMarkup(<AppMessageHost message={null} onDismiss={noop} />)).toBe('')
  })

  test('INFO 消息使用 polite 提示且没有操作时只显示文本', () => {
    const html = renderToStaticMarkup(
      <AppMessageHost message={appMessage(1, '已保存今天的记录')} onDismiss={noop} />,
    )
    expect(html).toContain('nl-message--info')
    expect(html).toContain('已保存今天的记录')
    expect(html).toContain('aria-live="polite"')
    expect(html).not.toContain('nl-message__action')
  })

  test('SUCCESS/WARNING 消息带操作按钮，空白 actionLabel 不显示按钮', () => {
    const success = renderToStaticMarkup(
      <AppMessageHost
        message={appMessage(2, '已删除', {
          tone: AppMessageTone.SUCCESS,
          actionLabel: ' 撤销 ',
          onAction: noop,
        })}
        onDismiss={noop}
      />,
    )
    expect(success).toContain('nl-message--success')
    expect(success).toContain('nl-message__action')
    expect(success).toContain('撤销')
    expect(success).toContain('aria-live="polite"')

    const warning = renderToStaticMarkup(
      <AppMessageHost
        message={appMessage(3, '还有未保存内容', {
          tone: AppMessageTone.WARNING,
          actionLabel: '   ',
          onAction: noop,
        })}
        onDismiss={noop}
      />,
    )
    expect(warning).toContain('nl-message--warning')
    expect(warning).not.toContain('nl-message__action')
  })

  test('ERROR 使用 assertive 并用错误图标', () => {
    const html = renderToStaticMarkup(
      <AppMessageHost
        message={appMessage(4, '保存失败，请重试', { tone: AppMessageTone.ERROR })}
        onDismiss={noop}
      />,
    )
    expect(html).toContain('nl-message--error')
    expect(html).toContain('aria-live="assertive"')
    expect(html).toContain('保存失败，请重试')
    expect(html).toContain('nl-message__icon')
  })
})
