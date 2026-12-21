/**
 * [INPUT]: 依赖两条 HistoryEntity、ProductCompare 引擎、Modal 与按钮组件
 * [OUTPUT]: 导出 ProductCompareSheet：超市同屏 PK 对比弹层（横向逐项高亮优胜 + 一句话推荐 + 问 AI 选哪款）
 * [POS]: features/home 的商品 PK 对比视图，由 HistoryScreenView 触发
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useMemo } from 'react'
import type { HistoryEntity } from '../../core/data/Entities'
import { ProductCompare } from '../../core/engine/ProductCompare'
import { AppIcon } from '../../ui/components/BrandIcons'
import { PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import { Modal } from './HomeSheets'

export function ProductCompareSheet({
  itemA,
  itemB,
  onAskAi,
  onClose,
}: {
  itemA: HistoryEntity
  itemB: HistoryEntity
  onAskAi?: (prompt: string) => void
  onClose: () => void
}) {
  const result = useMemo(() => ProductCompare.compare(itemA, itemB), [itemA, itemB])

  return (
    <Modal title="商品 PK 对比" variant="sheet" onClose={onClose} className="compare-modal">
      <div className="compare-sheet">
        <div className="compare-verdict">
          <p className="compare-verdict__title">{result.headline}</p>
          <p className="compare-verdict__summary">{result.summary}</p>
        </div>

        <div className="compare-table" role="table" aria-label="商品核心指标对比">
          <div className="compare-table__head" role="row">
            <span className="compare-table__dim" role="columnheader">项目</span>
            <span
              className={`compare-table__col${result.winner === 'a' ? ' is-winner' : ''}`}
              role="columnheader"
            >
              {result.aName}
            </span>
            <span
              className={`compare-table__col${result.winner === 'b' ? ' is-winner' : ''}`}
              role="columnheader"
            >
              {result.bName}
            </span>
          </div>
          {result.rows.map((row) => (
            <div key={row.id} className="compare-table__row" role="row">
              <span className="compare-table__dim" role="rowheader">{row.label}</span>
              <span className={`compare-table__cell${row.winner === 'a' ? ' is-win' : ''}`} role="cell">
                {row.aText}
              </span>
              <span className={`compare-table__cell${row.winner === 'b' ? ' is-win' : ''}`} role="cell">
                {row.bText}
              </span>
            </div>
          ))}
        </div>

        <div className="compare-sheet__actions">
          <SecondaryButton text="关闭" onClick={onClose} />
          {onAskAi && (
            <PrimaryButton
              text="问 AI 选哪款"
              icon={<AppIcon name="chat" size={16} />}
              onClick={() => {
                onClose()
                onAskAi(result.askPrompt)
              }}
            />
          )}
        </div>
      </div>
    </Modal>
  )
}
