/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./BrandIcons 的 AppIcon、BrandLeafLensIcon */
/* [OUTPUT]: 验证品牌双态图标的选中态/尺寸令牌与通用图标的装饰、有名称两种无障碍路径 */
/* [POS]: ui/components 的图标冒烟测试；对照 Android BrandIcons 的双态语义 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { AppIcon, BrandLeafLensIcon } from './BrandIcons'

describe('BrandIcons', () => {
  test('BrandLeafLensIcon 选中态加粗并保留装饰性 aria-hidden', () => {
    const selected = renderToStaticMarkup(
      <BrandLeafLensIcon selected size={32} tint="var(--brand)" className="brand-extra" />,
    )
    expect(selected).toContain('nl-brand-leaf--selected')
    expect(selected).toContain('brand-extra')
    expect(selected).toContain('--nl-brand-tint:var(--brand)')
    expect(selected).toContain('width:32px;height:32px')
    expect(selected).toContain('aria-hidden="true"')
    expect(selected).toContain('stroke-width="2"')

    const unselected = renderToStaticMarkup(<BrandLeafLensIcon selected={false} />)
    expect(unselected).not.toContain('nl-brand-leaf--selected')
    expect(unselected).toContain('stroke-width="1.7"')
  })

  test('AppIcon 默认装饰性，提供 title 时暴露 img 语义', () => {
    const decorative = renderToStaticMarkup(<AppIcon name="search" size={20} className="icon-extra" />)
    expect(decorative).toContain('nl-icon icon-extra')
    expect(decorative).toContain('width="20"')
    expect(decorative).toContain('aria-hidden="true"')
    expect(decorative).not.toContain('role="img"')

    const named = renderToStaticMarkup(<AppIcon name="check" title="已完成" strokeWidth={2} />)
    expect(named).toContain('role="img"')
    expect(named).toContain('aria-label="已完成"')
    expect(named).not.toContain('aria-hidden="true"')
    expect(named).toContain('stroke-width="2"')
  })
})
