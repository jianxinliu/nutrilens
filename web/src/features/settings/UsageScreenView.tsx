import { Fragment, useState } from 'react'
import { AiPurpose } from '../../core/ai/AiModels'
import { AiPricing } from '../../core/engine/AiPricing'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, AppDivider, SectionHeader, SegmentedControl } from '../../ui/components/Components'
import type { SettingsApp } from './app-types'
import {
  USAGE_PERIODS,
  dailySummaries,
  filterUsageByPeriod,
  formatTokens,
  formatYuan,
  usageByPurpose,
  usageHitRate,
  usagePriceDisclaimer,
  usageTokens,
  usageTotals,
  type UsagePeriod,
  type UsageTotals
} from './settingsLogic'
import { DialogActionButton, SettingsDialog, SettingsPage, goBack } from './SettingsSupport'

const DAYS_IN_CHART = 14

/** 柱状图下方的两个端点只显示 M/d，与 Android 保持一致；日汇总行带星期。 */
function chartEndpointLabel(date: string): string {
  return date.split(' (')[0]
}

function HeroMetric({ label, value }: { label: string; value: string }) {
  return (
    <div className="st-hero-metric">
      <span className="st-hero-metric__label">{label}</span>
      <span className="st-hero-metric__value">{value}</span>
    </div>
  )
}

function SummaryHero({ totals }: { totals: UsageTotals }) {
  return (
    <div className="st-usage-hero">
      <p className="st-usage-hero__label">估算费用</p>
      <p className="st-usage-hero__amount">{formatYuan(totals.cost)}</p>
      {totals.unpriced > 0 && (
        <p className="st-usage-hero__note">
          另有 {totals.unpriced} 次调用的服务商无内置价格，未计入
        </p>
      )}
      <div className="st-hero-grid">
        <HeroMetric
          label="调用"
          value={`${totals.calls} 次${totals.failed > 0 ? `（失败 ${totals.failed}）` : ''}`}
        />
        <HeroMetric label="Tokens" value={formatTokens(usageTokens(totals))} />
        <HeroMetric
          label="缓存命中"
          value={totals.prompt > 0 ? `${Math.round(usageHitRate(totals))}%` : '—'}
        />
        <HeroMetric label="输入" value={formatTokens(totals.prompt)} />
        <HeroMetric label="输出（含思考）" value={formatTokens(totals.completion)} />
        <HeroMetric label="联网检索" value={`${totals.search + totals.fetch} 次`} />
      </div>
    </div>
  )
}

export function UsageScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  const [period, setPeriod] = useState<UsagePeriod>('month')
  const [confirmClear, setConfirmClear] = useState(false)

  const now = Date.now()
  const inPeriod = filterUsageByPeriod(app.aiUsage, period, now)
  const totals = usageTotals(inPeriod)
  const byPurpose = usageByPurpose(inPeriod)
  // 与 Android 一致：柱状图与按天汇总始终看最近 14 天，不随上方周期切换。
  const daily = dailySummaries(app.aiUsage, now, DAYS_IN_CHART)
  const maxCost = daily.reduce((highest, day) => Math.max(highest, day.cost), 0)
  const lastDayCost = daily.length > 0 ? daily[daily.length - 1].cost : 0
  const periodIndex = USAGE_PERIODS.findIndex((item) => item.key === period)

  const actions =
    app.aiUsage.length > 0 ? (
      <button
        type="button"
        className="st-topbar-action st-topbar-action--danger"
        onClick={() => setConfirmClear(true)}
      >
        清空
      </button>
    ) : undefined

  return (
    <SettingsPage
      title="AI 费用与用量"
      onBack={() => goBack(app)}
      actions={actions}
    >
      <SegmentedControl
        options={USAGE_PERIODS.map((item) => item.label)}
        selectedIndex={periodIndex}
        onSelect={(index) => {
          const next = USAGE_PERIODS[index]
          if (next) setPeriod(next.key)
        }}
        ariaLabel="用量统计周期"
      />

      <SummaryHero totals={totals} />

      {app.aiUsage.length > 0 && (
        <section className="st-group">
          <SectionHeader title="近 14 天费用" />
          <AppCard className="st-chart-card">
            <div
              className="st-bars"
              role="img"
              aria-label={`近 14 天费用，最高 ${formatYuan(maxCost)}，最近一天 ${formatYuan(lastDayCost)}`}
            >
              {daily.map((day) => {
                const hasCost = day.cost > 0
                const percent = hasCost
                  ? Math.max(3, Math.min(100, (day.cost / (maxCost > 0 ? maxCost : 1)) * 100))
                  : 0
                return (
                  <div key={day.date} className="st-bars__slot">
                    <div
                      className={`st-bars__bar${hasCost ? '' : ' st-bars__bar--zero'}`}
                      style={hasCost ? { height: `${percent}%` } : undefined}
                    />
                  </div>
                )
              })}
            </div>
            <div className="st-bars__footer" aria-hidden="true">
              <span>{daily.length > 0 ? chartEndpointLabel(daily[0].date) : ''}</span>
              <span>最高 {formatYuan(maxCost)}</span>
              <span>
                {daily.length > 0 ? chartEndpointLabel(daily[daily.length - 1].date) : ''}
              </span>
            </div>
          </AppCard>
        </section>
      )}

      {byPurpose.length > 0 && (
        <section className="st-group">
          <SectionHeader title="按用途" />
          <AppCard>
            <div className="st-purpose-list">
              {byPurpose.map(({ purpose, totals: purposeTotals }) => {
                const searches = purposeTotals.search + purposeTotals.fetch
                return (
                  <div key={purpose} className="st-purpose-row">
                    <div className="st-purpose-row__text">
                      <p className="st-purpose-row__title">{AiPurpose.label(purpose)}</p>
                      <p className="st-purpose-row__meta">
                        {purposeTotals.calls} 次 · {formatTokens(usageTokens(purposeTotals))} tokens
                        {searches > 0 ? ` · 检索 ${searches} 次` : ''}
                      </p>
                    </div>
                    <span className="st-purpose-row__value">{formatYuan(purposeTotals.cost)}</span>
                  </div>
                )
              })}
            </div>
          </AppCard>
        </section>
      )}

      {inPeriod.length === 0 ? (
        <AppCard>
          <p className="st-empty-note">
            {app.aiUsage.length === 0
              ? '还没有 AI 调用记录。'
              : '这个时间段没有记录。'}
          </p>
        </AppCard>
      ) : (
        <section className="st-group">
          <SectionHeader title="按天汇总" subtitle={`${daily.length} 天`} />
          <AppCard contentPadding="0" className="st-list-card">
            {daily.map((day, idx) => (
              <Fragment key={day.date}>
                {idx > 0 && <AppDivider />}
                <div className="st-purpose-row st-daily-row">
                  <div className="st-purpose-row__text">
                    <p className="st-purpose-row__title">{day.date}</p>
                    <p className="st-purpose-row__meta">
                      {day.calls} 次 · {formatTokens(day.tokens)} tokens
                      {day.failed > 0 ? ` 失败 ${day.failed}` : ''}
                      {day.search > 0 ? ` · 检索 ${day.search} 次` : ''}
                      {day.unpriced > 0 ? ` · 无价格 ${day.unpriced} 次` : ''}
                    </p>
                  </div>
                  <span className="st-purpose-row__value">{formatYuan(day.cost)}</span>
                </div>
              </Fragment>
            ))}
          </AppCard>
        </section>
      )}

      <p className="st-disclaimer">{usagePriceDisclaimer(AiPricing.PRICE_SOURCE)}</p>

      {confirmClear && (
        <SettingsDialog
          title="清空用量记录？"
          onDismiss={() => setConfirmClear(false)}
          footer={
            <>
              <DialogActionButton
                variant="danger"
                text="清空"
                onClick={() => {
                  app.clearAiUsage()
                  setConfirmClear(false)
                }}
              />
              <DialogActionButton
                variant="quiet"
                text="取消"
                onClick={() => setConfirmClear(false)}
              />
            </>
          }
        >
          <p>只删除本机的统计记录，不影响服务商账单。</p>
        </SettingsDialog>
      )}
    </SettingsPage>
  )
}
