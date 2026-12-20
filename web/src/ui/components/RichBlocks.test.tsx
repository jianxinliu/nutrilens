/* [INPUT]: 依赖 Vitest、react-dom/server 与 ./RichBlocks 的表格、来源解析器和三种富文本渲染器 */
/* [OUTPUT]: 覆盖列/行裁剪与补空、来源 URL 过滤与标题回退、表格/折叠来源/徽章静态渲染 */
/* [POS]: ui/components 的富文本块冒烟测试；不依赖浏览器点击，折叠交互由 React state 处理 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, test } from 'vitest'
import {
  InlineBadge,
  SourcesBlock,
  SourcesParser,
  TableBlock,
  TableSpecParser,
} from './RichBlocks'

describe('TableSpecParser', () => {
  test('裁剪四列、补空/截断单元格并跳过非数组行', () => {
    const spec = TableSpecParser.parse(
      JSON.stringify({
        title: ' 营养成分 ',
        columns: ['项目', ' ', 2, 'A', 'B'],
        rows: [['钠', null, true], '不是数组', ['糖'], []],
      }),
    )
    expect(spec).toEqual({
      title: '营养成分',
      columns: ['项目', '2', 'A', 'B'],
      rows: [
        ['钠', '', 'true', ''],
        ['糖', '', '', ''],
        ['', '', '', ''],
      ],
    })
  })

  test('最多保留八行，缺列/坏 JSON/空列返回 null', () => {
    const rows = Array.from({ length: 10 }, (_, index) => [`行${index}`, index])
    const spec = TableSpecParser.parse(JSON.stringify({ columns: ['名称', '数量'], rows }))
    expect(spec?.rows).toHaveLength(8)
    expect(spec?.rows[7]).toEqual(['行7', '7'])
    expect(TableSpecParser.parse('{')).toBeNull()
    expect(TableSpecParser.parse(JSON.stringify({ columns: [' ', ''], rows: [['x']] }))).toBeNull()
    expect(TableSpecParser.parse(JSON.stringify({ columns: ['A'], rows: [] }))).toBeNull()
  })
})

describe('SourcesParser', () => {
  test('支持对象与竖线字符串，缺失标题用域名并过滤非 http(s)', () => {
    const items = SourcesParser.parse(
      JSON.stringify([
        { url: ' https://www.example.com/a?b=1 ', title: ' 来源一 ' },
        '来源二|https://two.test/path',
        'https://www.three.test/x',
        { url: 'javascript:alert(1)', title: '坏链接' },
        { url: 'http://four.test', title: '' },
      ]),
    )
    expect(items).toEqual([
      { title: '来源一', url: 'https://www.example.com/a?b=1' },
      { title: '来源二', url: 'https://two.test/path' },
      { title: 'three.test', url: 'https://www.three.test/x' },
      { title: 'four.test', url: 'http://four.test' },
    ])
  })

  test('最多保留四条，坏 JSON 与非数组返回空数组', () => {
    const items = SourcesParser.parse(
      JSON.stringify(Array.from({ length: 6 }, (_, i) => `来源${i}|https://s${i}.test`)),
    )
    expect(items).toHaveLength(4)
    expect(items[3].title).toBe('来源3')
    expect(SourcesParser.parse('not-json')).toEqual([])
    expect(SourcesParser.parse(JSON.stringify({ url: 'https://a.test' }))).toEqual([])
  })
})

describe('RichBlocks 静态渲染', () => {
  test('TableBlock 输出表格语义、标题、表头与行数据', () => {
    const html = renderToStaticMarkup(
      <TableBlock
        spec={{
          title: '营养成分',
          columns: ['项目', '每 100g'],
          rows: [
            ['钠', '120mg'],
            ['糖', '3g'],
          ],
        }}
        className="table-extra"
      />,
    )
    expect(html).toContain('nl-table')
    expect(html).toContain('table-extra')
    expect(html).toContain('营养成分')
    expect(html).toContain('<table')
    expect(html).toContain('scope="col"')
    expect(html).toContain('每 100g')
    expect(html).toContain('120mg')
    expect(html).not.toContain('href=')
  })

  test('SourcesBlock 默认收起、转义标题并再次过滤坏链接', () => {
    const html = renderToStaticMarkup(
      <SourcesBlock
        items={[
          { title: '中国居民膳食指南', url: 'https://example.com/guide' },
          { title: '坏链接', url: 'ftp://example.com/file' },
          { title: '维生素 C <参考>', url: 'https://two.test/c' },
        ]}
      />,
    )
    expect(html).toContain('参考来源（2）')
    expect(html).toContain('aria-expanded="false"')
    expect(html).not.toContain('href=')
    expect(renderToStaticMarkup(<SourcesBlock items={[]} />)).toBe('')
  })

  test('InlineBadge 将不同 tone 别名归到统一语义色', () => {
    const toneClass = (tone: string) => {
      const html = renderToStaticMarkup(<InlineBadge text="标签" tone={tone} />)
      return /nl-status-badge--(\w+)/.exec(html)?.[1]
    }
    expect(toneClass('good')).toBe('success')
    expect(toneClass('warn')).toBe('warning')
    expect(toneClass('DANGER')).toBe('danger')
    expect(toneClass('info')).toBe('info')
    expect(toneClass('whatever')).toBe('neutral')
  })
})
