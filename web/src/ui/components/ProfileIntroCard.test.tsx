/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./ProfileIntroCard */
/* [OUTPUT]: 覆盖默认展开时的五个分组、问题/选项文案、按钮与未选择态 aria-pressed */
/* [POS]: ui/components 的首次认识卡冒烟测试；不点击，保存映射由保存回调语义保证 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { ProfileIntroCard } from './ProfileIntroCard'

const noop = () => {}

describe('ProfileIntroCard 静态渲染', () => {
  test('默认展开并列出五个问题、说明与操作', () => {
    const html = renderToStaticMarkup(
      <ProfileIntroCard onSave={noop} onDismiss={noop} className="profile-extra" />,
    )
    expect(html).toContain('profile-extra')
    expect(html).toContain('先认识一下你？')
    expect(html).toContain('怎么称呼你？')
    expect(html).toContain('多用户云备份空间名')
    expect(html).toContain('收起')
    expect(html).not.toContain('展开填写（5 个问题）')
    expect(html.match(/role="group"/g)?.length).toBe(5)
    expect(html).toContain('年龄段')
    expect(html).toContain('性别')
    expect(html).toContain('现在最想达成的')
    expect(html).toContain('饮食上的习惯')
    expect(html).toContain('需要避开的食物')
    expect(html).toContain('无忌口')
    expect(html).toContain('花生坚果')
    expect(html.match(/aria-pressed="false"/g)?.length).toBe(23)
    expect(html).toContain('记下来')
    expect(html).toContain('以后再说')
  })

  test('支持回显已有用户称呼', () => {
    const html = renderToStaticMarkup(
      <ProfileIntroCard initialNickname="小明" onSave={noop} onDismiss={noop} />,
    )
    expect(html).toContain('value="小明"')
  })
})
