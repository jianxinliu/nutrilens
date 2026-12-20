/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./VisualEffects 的视觉层、滚动进度、入场、徽章、液面与底栏 */
/* [OUTPUT]: 冒烟验证纯 CSS 视觉组件的静态结构、数值夹取、延迟上限与选中项无障碍语义 */
/* [POS]: ui/components 的视觉特效测试；不覆盖浏览器动画和滚动监听，由 CSS 降级处理 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import {
  AuroraThinkingOrb,
  ClayBadge,
  LiquidGlassDock,
  LiquidWaveFill,
  ScrollProgressBar,
  StaggeredEntrance,
  StyleCanvasBackground,
} from './VisualEffects'

const noop = () => {}

describe('VisualEffects', () => {
  test('背景层只有装饰性类名', () => {
    const html = renderToStaticMarkup(<StyleCanvasBackground className="bg-extra" />)
    expect(html).toContain('nl-style-bg bg-extra')
    expect(html).toContain('aria-hidden="true"')
  })

  test('ScrollProgressBar 隐藏近零进度并夹取百分比', () => {
    expect(renderToStaticMarkup(<ScrollProgressBar progress={0} />)).toBe('')
    expect(renderToStaticMarkup(<ScrollProgressBar progress={0.005} />)).toBe('')

    const half = renderToStaticMarkup(<ScrollProgressBar progress={0.5} />)
    expect(half).toContain('width:50%')
    expect(half).toContain('aria-hidden="true"')

    const fromScroll = renderToStaticMarkup(
      <ScrollProgressBar scrollState={{ value: 1, maxValue: 4 }} />,
    )
    expect(fromScroll).toContain('width:25%')

    const over = renderToStaticMarkup(<ScrollProgressBar progress={5} />)
    expect(over).toContain('width:100%')
    expect(renderToStaticMarkup(<ScrollProgressBar scrollState={{ value: 1, maxValue: 0 }} />)).toBe('')
  })

  test('StaggeredEntrance 延迟随索引增长且封顶 240ms', () => {
    expect(renderToStaticMarkup(<StaggeredEntrance index={2}>内容</StaggeredEntrance>)).toContain(
      '--nl-stagger-delay:84ms',
    )
    expect(renderToStaticMarkup(<StaggeredEntrance index={10}>内容</StaggeredEntrance>)).toContain(
      '--nl-stagger-delay:240ms',
    )
    expect(renderToStaticMarkup(<StaggeredEntrance index={-3}>内容</StaggeredEntrance>)).toContain(
      '--nl-stagger-delay:0ms',
    )
    expect(renderToStaticMarkup(<StaggeredEntrance index={0}>入场内容</StaggeredEntrance>)).toContain(
      '入场内容',
    )
  })

  test('ClayBadge 透传尺寸、圆角、底色变量与子节点', () => {
    const html = renderToStaticMarkup(
      <ClayBadge size={48} cornerRadius={12} containerColor="var(--accent)">
        新
      </ClayBadge>,
    )
    expect(html).toContain('nl-clay-badge')
    expect(html).toContain('--nl-clay-size:48px')
    expect(html).toContain('--nl-clay-radius:12px')
    expect(html).toContain('--nl-clay-bg:var(--accent)')
    expect(html).toContain('新')
  })

  test('AuroraThinkingOrb 使用尺寸变量并包含三层光斑', () => {
    const html = renderToStaticMarkup(<AuroraThinkingOrb size={30} />)
    expect(html).toContain('--nl-orb-size:30px')
    expect(html.match(/nl-orb__blob--/g)?.length).toBe(3)
    expect(html).toContain('aria-hidden="true"')
  })

  test('LiquidWaveFill 包含双路径并在两端夹取液位', () => {
    const normal = renderToStaticMarkup(<LiquidWaveFill fraction={0.5} color="var(--info)" />)
    expect(normal).toContain('--nl-wave-color:var(--info)')
    expect(normal.match(/<path/g)?.length).toBe(2)
    expect(normal).toContain('viewBox="0 0 240 100"')

    const high = renderToStaticMarkup(<LiquidWaveFill fraction={2} color="var(--info)" />)
    const atMax = renderToStaticMarkup(<LiquidWaveFill fraction={0.96} color="var(--info)" />)
    expect(high).toBe(atMax)
    const low = renderToStaticMarkup(<LiquidWaveFill fraction={-2} color="var(--info)" />)
    const atMin = renderToStaticMarkup(<LiquidWaveFill fraction={0.08} color="var(--info)" />)
    expect(low).toBe(atMin)
  })

  test('LiquidGlassDock 夹取选中索引并只标记一个当前页', () => {
    const html = renderToStaticMarkup(
      <LiquidGlassDock
        tabs={[
          { id: 'home', label: '首页', icon: <span>H</span> },
          { id: 'meal', label: '饮食', icon: <span>M</span>, unselectedIcon: <span>m</span> },
        ]}
        selectedIndex={9}
        onSelect={noop}
        ariaLabel="底部导航"
      />,
    )
    expect(html).toContain('aria-label="底部导航"')
    expect(html.match(/aria-current="page"/g)?.length).toBe(1)
    expect(html).toContain('nl-dock__item nl-pressable is-selected')
    expect(html).toContain('--nl-dock-count:2')
    expect(html).toContain('--nl-dock-index:1')
  })
})
