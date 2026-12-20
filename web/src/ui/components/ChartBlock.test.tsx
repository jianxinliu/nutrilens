/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./ChartBlock 的解析器、五种图形和提示文案 */
/* [OUTPUT]: 覆盖图表 JSON 容错解析、类型/颜色归一、无效输入提示与五种图形的静态渲染 */
/* [POS]: ui/components 的图表冒烟测试；不验证真实浏览器尺寸与点击，仅验证纯数据映射和结构 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import { ChartBlock, ChartSpecParser } from './ChartBlock'

describe('ChartSpecParser', () => {
  test('归一类型和点数据，跳过无效点', () => {
    const spec = ChartSpecParser.parse(
      JSON.stringify({
        kind: 'COLUMN',
        title: ' 碳水 ',
        unit: ' g ',
        data: [
          { label: ' 米饭 ', value: '12.5', target: '25', color: ' Secondary ' },
          { label: ' ', value: 10 },
          { label: '坏值', value: 'NaN' },
          { label: '溢出', value: '1e999' },
          { label: '无标签' },
        ],
      }),
    )
    expect(spec).toEqual({
      kind: 'bars',
      title: '碳水',
      unit: 'g',
      points: [{ label: '米饭', value: 12.5, target: 25, colorKey: 'secondary' }],
    })
  })

  test('支持中文/别名类型，缺省标题归 null', () => {
    const spec = ChartSpecParser.parse(
      JSON.stringify({ kind: '饼图', title: '  ', unit: '   ', data: [{ label: '蛋白质', value: 30 }] }),
    )
    expect(spec).toMatchObject({ kind: 'donut', title: null, unit: '' })
    expect(spec?.points[0]).toEqual({ label: '蛋白质', value: 30, target: null, colorKey: '' })

    const stacked = ChartSpecParser.parse(
      JSON.stringify({ kind: 'stackedbar', data: [{ label: '蔬菜', value: 2, color: 'PRIMARY' }] }),
    )
    expect(stacked?.kind).toBe('stacked')
    expect(stacked?.points[0].colorKey).toBe('primary')
  })

  test('坏 JSON、未知类型、坏数据和空点集返回 null', () => {
    expect(ChartSpecParser.parse('{')).toBeNull()
    expect(ChartSpecParser.parse('[]')).toBeNull()
    expect(ChartSpecParser.parse(JSON.stringify({ kind: 'radar', data: [{ label: 'A', value: 1 }] }))).toBeNull()
    expect(ChartSpecParser.parse(JSON.stringify({ kind: 'bars', data: 'oops' }))).toBeNull()
    expect(
      ChartSpecParser.parse(JSON.stringify({ kind: 'bars', data: [{ label: 'A', value: 'bad' }] })),
    ).toBeNull()
  })
})

describe('ChartBlock 静态渲染', () => {
  const renderChart = (spec: Record<string, unknown>) =>
    renderToStaticMarkup(<ChartBlock json={JSON.stringify(spec)} />)

  test('无效 JSON 显示固定提示而不破坏回答', () => {
    const html = renderToStaticMarkup(<ChartBlock json="not-json" className="chart-extra" />)
    expect(html).toContain('（图表暂时无法显示）')
    expect(html).toContain('chart-extra')
  })

  test('bars 显示标题、单位、数值和可读摘要', () => {
    const html = renderChart({
      kind: 'bars',
      title: '碳水',
      unit: 'g',
      data: [
        { label: '米饭', value: 12.5 },
        { label: '燕麦', value: 25 },
      ],
    })
    expect(html).toContain('nl-chart__bars')
    expect(html).toContain('nl-chart__title')
    expect(html).toContain('碳水')
    expect(html).toContain('米饭')
    expect(html).toContain('12.5')
    expect(html).toContain('单位：')
    expect(html).toContain('aria-label="碳水：米饭 12.5g，燕麦 25g"')
  })

  test('progress 显示目标比值和进度条 aria 值', () => {
    const html = renderChart({
      kind: 'progress',
      unit: 'kcal',
      data: [
        { label: '早餐', value: 50, target: 100 },
        { label: '午餐', value: 250, target: 200 },
      ],
    })
    expect(html).toContain('50/100kcal')
    expect(html).toContain('250/200kcal')
    expect(html).toContain('role="progressbar"')
    expect(html).toContain('aria-valuenow="50"')
    expect(html).toContain('aria-valuenow="100"')
  })

  test('donut 显示环图与占比图例', () => {
    const html = renderChart({
      kind: 'donut',
      unit: 'g',
      data: [
        { label: '蛋白质', value: 1 },
        { label: '脂肪', value: 3 },
      ],
    })
    expect(html).toContain('nl-chart__donut')
    expect(html.match(/nl-chart__donut-seg/g)?.length).toBe(2)
    expect(html).toContain('25%')
    expect(html).toContain('75%')
  })

  test('line 显示折线、数据点与横轴标签', () => {
    const html = renderChart({
      kind: 'line',
      title: '近 7 天',
      unit: '步',
      data: [
        { label: '周一', value: 4000 },
        { label: '周二', value: 6000 },
        { label: '周三', value: 5000 },
      ],
    })
    expect(html).toContain('nl-chart__line-svg')
    expect(html.match(/nl-chart__line-dot/g)?.length).toBe(3)
    expect(html).toContain('周一')
    expect(html).toContain('周三')
    expect(html).toContain('aria-label="近 7 天：周一 4000步，周二 6000步，周三 5000步"')
  })

  test('stacked 显示堆叠条并按总值给图例百分比', () => {
    const html = renderChart({
      kind: 'stacked',
      data: [
        { label: '蔬菜', value: 2 },
        { label: '肉类', value: 2 },
      ],
    })
    expect(html).toContain('nl-chart__stacked-bar')
    expect(html.match(/nl-chart__stacked-seg/g)?.length).toBe(2)
    expect(html).toContain('50%')
  })

  test('donut/stacked 总值为 0 时不输出图形，仍不抛错', () => {
    const donut = renderChart({ kind: 'donut', data: [{ label: '空', value: 0 }] })
    expect(donut).not.toContain('nl-chart__donut')
    const stacked = renderChart({ kind: 'stacked', data: [{ label: '空', value: 0 }] })
    expect(stacked).not.toContain('nl-chart__stacked-bar')
  })
})
