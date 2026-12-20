/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./Components、./GradientCta、./TrustBadge、./ConfirmDialog */
/* [OUTPUT]: 以 renderToStaticMarkup 冒烟验证卡片、按钮、状态、导航、搜索、CTA、来源标注与确认框 */
/* [POS]: ui/components 的基础组件测试；只验证可静态输出的语义与无障碍属性 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { TrustOrigin } from '../../core/logic/TrustOrigin'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EditorialNoteCard,
  EditorialSearchBar,
  EmptyState,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
  SegmentedControl,
  SettingRow,
  StatusBadge,
  StatusTone,
  severityTone,
} from './Components'
import { DestructiveConfirmDialog } from './ConfirmDialog'
import { CtaStyle, GradientCta } from './GradientCta'
import { TrustBadge, TrustNote } from './TrustBadge'

const noop = () => {}

describe('通用组件静态渲染', () => {
  test('AppCard 可交互时暴露按钮语义并保留内容', () => {
    const html = renderToStaticMarkup(
      <AppCard onClick={noop} ariaLabel="查看详情" contentPadding="12px" className="custom-card">
        卡片内容
      </AppCard>,
    )
    expect(html).toContain('nl-card')
    expect(html).toContain('nl-card--interactive')
    expect(html).toContain('role="button"')
    expect(html).toContain('aria-label="查看详情"')
    expect(html).toContain('卡片内容')
    expect(html).toContain('--nl-card-pad:12px')
    expect(html).toContain('custom-card')
  })

  test('EditorialNoteCard 使用批注卡样式且不默认抬升', () => {
    const html = renderToStaticMarkup(<EditorialNoteCard>温和提示</EditorialNoteCard>)
    expect(html).toContain('nl-note-card')
    expect(html).toContain('温和提示')
    expect(html).not.toContain('nl-card--elevated')
  })

  test('PrimaryButton/SecondaryButton 渲染文本并在禁用时标记 disabled', () => {
    const primary = renderToStaticMarkup(
      <PrimaryButton text="保存" onClick={noop} icon={<span aria-hidden="true">＋</span>} />,
    )
    expect(primary).toContain('nl-button--primary')
    expect(primary).toContain('保存')
    expect(primary).toContain('＋')
    expect(primary).not.toContain('disabled=""')

    const disabled = renderToStaticMarkup(<PrimaryButton text="继续" onClick={noop} enabled={false} />)
    expect(disabled).toContain('disabled=""')
    expect(disabled).toContain('is-disabled')

    const secondary = renderToStaticMarkup(<SecondaryButton text="稍后" onClick={noop} />)
    expect(secondary).toContain('nl-button--secondary')
    expect(secondary).toContain('稍后')
  })

  test('StatusBadge 输出 tone 类，severity 映射保持既有口径', () => {
    const html = renderToStaticMarkup(
      <StatusBadge text="需注意" tone={StatusTone.WARNING} className="extra" />,
    )
    expect(html).toContain('nl-status-badge--warning')
    expect(html).toContain('需注意')
    expect(html).toContain('extra')
    expect(html).toContain('aria-hidden="true"')

    expect(severityTone('good')).toBe(StatusTone.SUCCESS)
    expect(severityTone('warn')).toBe(StatusTone.WARNING)
    expect(severityTone('bad')).toBe(StatusTone.DANGER)
    expect(severityTone('unknown')).toBe(StatusTone.NEUTRAL)
  })

  test('SegmentedControl 标记当前项并保留 tab 语义', () => {
    const html = renderToStaticMarkup(
      <SegmentedControl
        options={['今天', '本周']}
        selectedIndex={1}
        onSelect={noop}
        ariaLabel="时间范围"
      />,
    )
    expect(html).toContain('role="tablist"')
    expect(html).toContain('aria-label="时间范围"')
    expect(html.match(/role="tab"/g)?.length).toBe(2)
    expect(html).toContain('aria-selected="true"')
    expect(html).toContain('is-selected')
  })

  test('AppTopBar 在提供 onBack 时显示带名称的返回按钮', () => {
    const html = renderToStaticMarkup(
      <AppTopBar title="今天吃什么" subtitle="一张卡就能看懂" onBack={noop} actions={<span>操作</span>} />,
    )
    expect(html).toContain('aria-label="返回"')
    expect(html).toContain('今天吃什么')
    expect(html).toContain('一张卡就能看懂')
    expect(html).toContain('操作')
  })

  test('EditorialSearchBar 只在有值时显示清除按钮', () => {
    const empty = renderToStaticMarkup(
      <EditorialSearchBar value="" onValueChange={noop} placeholder="搜索食物" />,
    )
    expect(empty).toContain('type="search"')
    expect(empty).toContain('aria-label="搜索食物"')
    expect(empty).not.toContain('aria-label="清除"')

    const filled = renderToStaticMarkup(
      <EditorialSearchBar value="燕麦" onValueChange={noop} placeholder="搜索食物" />,
    )
    expect(filled).toContain('aria-label="清除"')
    expect(filled).toContain('value="燕麦"')
  })

  test('空状态、设置行、分区标题与分隔线均可静态输出', () => {
    const html = renderToStaticMarkup(
      <div>
        <SectionHeader title="近 7 天" subtitle="看趋势，不算总账" trailing={<span>更多</span>} />
        <SettingRow title="饮食偏好" subtitle="可在设置里修改" onClick={noop} />
        <EmptyState
          icon={<span>图标</span>}
          title="还没有记录"
          subtitle="先记下第一餐"
          action={<PrimaryButton text="去记录" onClick={noop} />}
        />
        <AppDivider className="divider-extra" />
      </div>,
    )
    expect(html).toContain('近 7 天')
    expect(html).toContain('更多')
    expect(html).toContain('饮食偏好')
    expect(html).toContain('可在设置里修改')
    expect(html).toContain('还没有记录')
    expect(html).toContain('去记录')
    expect(html).toContain('nl-divider divider-extra')
  })

  test('GradientCta 支持两种渐变与 compact 样式', () => {
    const botanical = renderToStaticMarkup(
      <GradientCta title="拍包装" subtitle="读懂配料表" icon={<span>◉</span>} onClick={noop} />,
    )
    expect(botanical).toContain('nl-cta--botanical')
    expect(botanical).toContain('拍包装')
    expect(botanical).toContain('读懂配料表')
    expect(botanical).not.toContain('nl-cta--compact')

    const warm = renderToStaticMarkup(
      <GradientCta
        title="记一餐"
        subtitle="今天吃了什么"
        icon={<span>＋</span>}
        onClick={noop}
        compact
        style={CtaStyle.WARM}
      />,
    )
    expect(warm).toContain('nl-cta--warm')
    expect(warm).toContain('nl-cta--compact')
    expect(warm).toContain('记一餐')
  })

  test('TrustBadge/TrustNote 对已知来源带免责声明，对未知来源不声明', () => {
    const badge = renderToStaticMarkup(<TrustBadge origin={TrustOrigin.AI_VISION} />)
    expect(badge).toContain('由 AI 看图识别 · 仅供参考')
    expect(badge).toContain('nl-status-badge--info')
    expect(renderToStaticMarkup(<TrustBadge origin={null} />)).toBe('')

    const note = renderToStaticMarkup(
      <TrustNote origin={TrustOrigin.AI_TEXT} note=" 依据：文字描述 " />,
    )
    expect(note).toContain('由 AI 文字识别 · 依据：文字描述 · 仅供参考')

    const noNote = renderToStaticMarkup(<TrustNote origin={TrustOrigin.MANUAL} />)
    expect(noNote).toContain('手动记录 · 仅供参考')
    expect(renderToStaticMarkup(<TrustNote origin={null} />)).toBe('')
  })

  test('DestructiveConfirmDialog 暴露 modal 语义与确认文案', () => {
    const html = renderToStaticMarkup(
      <DestructiveConfirmDialog
        title="删除这条记录？"
        text="删除后无法恢复。"
        confirmText="删除"
        onConfirm={noop}
        onDismiss={noop}
      />,
    )
    expect(html).toContain('role="dialog"')
    expect(html).toContain('aria-modal="true"')
    expect(html).toContain('删除这条记录？')
    expect(html).toContain('删除后无法恢复。')
    expect(html).toContain('取消')
    expect(html).toContain('删除')
  })
})
