import { describe, expect, it } from 'vitest'
import {
  decodeEntities,
  plainSourceText,
  stripHtml,
  tokenizeRich,
  truncateUnclosedRich,
} from './richText'

describe('decodeEntities', () => {
  it('替换命名实体与撇号，大小写不敏感', () => {
    expect(decodeEntities('A&nbsp;B')).toBe('A B')
    expect(decodeEntities('&amp;&lt;&gt;&quot;&#39;')).toBe('&<>"\'')
    expect(decodeEntities('&NBSP;x&AMP;')).toBe(' x&')
  })

  it('未知或残缺的实体原样保留', () => {
    expect(decodeEntities('&unknown; &amp &')).toBe('&unknown; &amp &')
    expect(decodeEntities('')).toBe('')
  })
})

describe('stripHtml', () => {
  it('去掉行内标签、保留文字', () => {
    expect(stripHtml('<b>钠</b> 780mg')).toBe('钠 780mg')
    expect(stripHtml('<span class="hl">估算值</span>，仅供参考。')).toBe('估算值，仅供参考。')
  })

  it('块级结尾与 br 变行，连续空行压到两行内', () => {
    expect(stripHtml('<p>第一段</p><p>第二段</p>')).toBe('第一段\n第二段')
    expect(stripHtml('第一行<br>第二行<br/>第三行')).toBe('第一行\n第二行\n第三行')
    expect(stripHtml('a<br><br><br><br>b')).toBe('a\n\nb')
    expect(stripHtml('<div>甲</div><li>乙</li>')).toBe('甲\n乙')
  })

  it('表格单元用「·」分隔，避免文字粘连', () => {
    expect(stripHtml('<td>钠</td>')).toBe('· 钠 ·')
    expect(stripHtml('<th>营养素</th>')).toBe('· 营养素 ·')
    expect(stripHtml('<table><tr><td>钠</td><td>780mg</td></tr></table>')).toBe('· 钠 ·  · 780mg ·')
  })

  it('去掉标签后再解码实体并去掉首尾空白', () => {
    expect(stripHtml('<td>A&nbsp;&amp;&nbsp;B</td>')).toBe('· A & B ·')
    expect(stripHtml('&lt;b&gt;不是标签&lt;/b&gt;')).toBe('<b>不是标签</b>')
    expect(stripHtml('   ')).toBe('')
    expect(stripHtml('')).toBe('')
  })

  it('带换行的标签属性也能清掉', () => {
    expect(stripHtml('<div\nclass="note">文字</div>')).toBe('文字')
  })
})

describe('plainSourceText', () => {
  it('去掉高亮标签、解码、压缩空白', () => {
    expect(plainSourceText('<em>膳食</em>&nbsp;指南  <b>2022</b>')).toBe('膳食 指南 2022')
    expect(plainSourceText('a\n\tb')).toBe('a b')
  })

  it('空串与纯空白返回空串', () => {
    expect(plainSourceText('')).toBe('')
    expect(plainSourceText('  \n ')).toBe('')
  })

  it('先清标签再解码，转义后的尖括号按文字保留', () => {
    expect(plainSourceText('&lt;b&gt;粗体&lt;/b&gt;')).toBe('<b>粗体</b>')
  })
})

describe('truncateUnclosedRich', () => {
  it('已闭合的富块原样保留', () => {
    const text = '说明<meta>文字</meta>'.replaceAll('meta', 'chart')
    expect(truncateUnclosedRich(text)).toBe(text)
    expect(truncateUnclosedRich('纯文本')).toBe('纯文本')
    expect(truncateUnclosedRich('')).toBe('')
  })

  it('丢弃末尾第一个未闭合富块之后的半截内容', () => {
    expect(truncateUnclosedRich('前言\n<chart>{"kind":')).toBe('前言\n')
    expect(truncateUnclosedRich('<chart>ok</chart>尾<badge tone="warning">注意')).toBe('<chart>ok</chart>尾')
  })

  it('嵌套的未闭合富块从最外层开标签处截断', () => {
    expect(truncateUnclosedRich('前<chart><badge>注意</badge>')).toBe('前')
    expect(truncateUnclosedRich('<table>{}<!--x-->')).toBe('')
  })

  it('已经闭合的富块之后再出现未闭合富块，只截掉后半段', () => {
    expect(truncateUnclosedRich('<table>{}</table>中间<table>{}')).toBe('<table>{}</table>中间')
  })

  it('没有开标签的闭标签不触发截断', () => {
    expect(truncateUnclosedRich('abc</chart>def')).toBe('abc</chart>def')
  })

  it('带属性的开标签也参与配对', () => {
    expect(truncateUnclosedRich('文字<chart data-x="1">…')).toBe('文字')
  })
})

describe('tokenizeRich', () => {
  it('纯文本整段作为一个 text token', () => {
    expect(tokenizeRich('')).toEqual([])
    expect(tokenizeRich('你好\n世界')).toEqual([{ type: 'text', text: '你好\n世界' }])
  })

  it('按原文顺序切出 text / table / chart / sources / badge', () => {
    const text = [
      '先看表：\n',
      '<table>{"title":"x","columns":["a"],"rows":[["1"]]}</table>',
      '\n中间的说明',
      '<chart>{"kind":"bars","title":"钠","points":[]}</chart>',
      '结尾',
      '<sources>{"items":[{"title":"指南","url":"https://example.com"}]}</sources>',
      '<badge tone="success">达标</badge>',
    ].join('')
    expect(tokenizeRich(text)).toEqual([
      { type: 'text', text: '先看表：\n' },
      { type: 'table', json: '{"title":"x","columns":["a"],"rows":[["1"]]}' },
      { type: 'text', text: '\n中间的说明' },
      { type: 'chart', json: '{"kind":"bars","title":"钠","points":[]}' },
      { type: 'text', text: '结尾' },
      { type: 'sources', json: '{"items":[{"title":"指南","url":"https://example.com"}]}' },
      { type: 'badge', tone: 'success', text: '达标' },
    ])
  })

  it('富块紧挨或独占整段时不会多出空 text token', () => {
    expect(tokenizeRich('<table>{}</table>')).toEqual([{ type: 'table', json: '{}' }])
    expect(tokenizeRich('<chart> {"a": 1} </chart><sources>[]</sources>')).toEqual([
      { type: 'chart', json: '{"a": 1}' },
      { type: 'sources', json: '[]' },
    ])
  })

  it('badge 的 tone 可缺省，文字与 JSON 都去首尾空白', () => {
    expect(tokenizeRich('<badge> 提示 </badge>')).toEqual([{ type: 'badge', tone: '', text: '提示' }])
    expect(tokenizeRich('<badge tone="warning">  注意  </badge>')).toEqual([
      { type: 'badge', tone: 'warning', text: '注意' },
    ])
    expect(tokenizeRich('前<badge tone="info">说明</badge>后')).toEqual([
      { type: 'text', text: '前' },
      { type: 'badge', tone: 'info', text: '说明' },
      { type: 'text', text: '后' },
    ])
  })

  it('JSON 字符串里的尖括号不改写也不截断', () => {
    const json = '{"title":"钠<1000mg","points":[{"label":"上限","value":1000}]}'
    expect(tokenizeRich(`<chart>${json}</chart>`)).toEqual([{ type: 'chart', json }])
  })

  it('流式半截的 chart / badge / table 都是尾部文本，不产生富块 token', () => {
    expect(tokenizeRich('已经写好的回答\n<chart>{"kind":"ba')).toEqual([
      { type: 'text', text: '已经写好的回答\n' },
    ])
    expect(tokenizeRich('回答<badge tone="warning">注意')).toEqual([
      { type: 'text', text: '回答' },
    ])
    expect(tokenizeRich('前<table>{"columns":["a"]}</table>后<table>{"columns":')).toEqual([
      { type: 'text', text: '前' },
      { type: 'table', json: '{"columns":["a"]}' },
      { type: 'text', text: '后' },
    ])
  })

  it('空富块保留空 JSON（交由共享解析器兜底），残缺闭合前的内容不丢', () => {
    expect(tokenizeRich('<table></table>')).toEqual([{ type: 'table', json: '' }])
    expect(tokenizeRich('正文\n<chart>{}</chart>')).toEqual([
      { type: 'text', text: '正文\n' },
      { type: 'chart', json: '{}' },
    ])
  })

  it('单次调用不沿用上一次的正则位置（可重复调用且结果一致）', () => {
    const text = 'a<table>{}</table>b'
    expect(tokenizeRich(text)).toEqual(tokenizeRich(text))
    expect(tokenizeRich(text)).toHaveLength(3)
  })
})
