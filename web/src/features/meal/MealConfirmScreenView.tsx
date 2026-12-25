/**
 * [INPUT]: 依赖 useApp<MealApp>/useAppState、共享组件、MealCategories、AllergyAdvisor、Navigation 的 MealDraft/手账常量、MealDayStats
 * [OUTPUT]: 导出零参数页面 MealConfirmScreenView（Screen.MEAL_CONFIRM）：核对/编辑一餐并保存
 * [POS]: 饮食确认页：AI 评价 → 餐次时间 → 每个食物的改名/分类/克数 → 添加食物与常吃 → 手账 → 保存
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useId, useMemo, useRef, useState } from 'react'
import './meal.css'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EmptyState,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
  SegmentedControl,
  StatusBadge,
  StatusTone,
} from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { MealCategories } from '../../core/ai/MealVision'
import { NutritionSource } from '../../core/engine/MealNutritionEstimator'
import type { MealFoodEntry } from '../../core/app/Navigation'
import {
  MEAL_JOURNAL_CONTEXTS,
  MEAL_JOURNAL_FEELING_OPTIONS,
  MEAL_JOURNAL_SATIETY_OPTIONS,
  journalIsEmpty,
  journalShortSummary,
  type MealDraft,
  type MealJournalMeta,
} from '../../core/app/Navigation'
import { AllergyAdvisor } from '../../core/logic/AllergyAdvisor'
import { DrugFoodRules } from '../../core/engine/DrugFoodRules'
import { FoodHerbSafety } from '../../core/engine/FoodHerbSafety'
import { MealDayStats } from '../../core/logic/MealDayStats'
import { MealPhoto } from './MealCards'
import { MealModal } from './MealModal'
import type { MealApp } from './MealApp'
import {
  MEAL_TYPE_OPTIONS,
  adjustGrams,
  canSaveDraft,
  clampGrams,
  daysAgoFromDateInput,
  formatClock,
  formatDateTitle,
  localDaysAgo,
  parseGramsInput,
  toDateInputValue,
  toTimeInputValue,
  applyTimeInput,
  type GramsAction,
} from './mealModel'

/* —— 小工具 —— */

function tolerantCall(fn: () => unknown): Promise<void> {
  try {
    return Promise.resolve(fn()).then(() => undefined)
  } catch {
    return Promise.resolve()
  }
}

function estimateBadge(foods: readonly MealFoodEntry[]): { text: string; tone: StatusTone } {
  const sources = new Set(foods.map((food) => food.nutritionSource))
  if (sources.has(NutritionSource.PACKAGED_EXACT)) {
    return { text: '包装精确标示', tone: StatusTone.SUCCESS }
  }
  if (sources.has(NutritionSource.LOCAL_TABLE_CALIBRATED)) {
    return { text: '本地食物表校准', tone: StatusTone.NEUTRAL }
  }
  if (sources.has(NutritionSource.AI_ESTIMATED)) {
    return { text: 'AI 视觉估算', tone: StatusTone.NEUTRAL }
  }
  return { text: '参考估算', tone: StatusTone.NEUTRAL }
}

interface MealTotals {
  kcal: number
  protein: number
  fat: number
  carbs: number
  kcalMin: number
  kcalMax: number
  hasRange: boolean
}

function sumNutrition(foods: readonly MealFoodEntry[]): MealTotals {
  const totals: MealTotals = { kcal: 0, protein: 0, fat: 0, carbs: 0, kcalMin: 0, kcalMax: 0, hasRange: false }
  let minSum = 0
  let maxSum = 0
  let paired = 0
  for (const food of foods) {
    if (food.nutrition !== null && food.nutrition.kcal > 0) {
      totals.kcal += food.nutrition.kcal
      totals.protein += food.nutrition.protein
      totals.fat += food.nutrition.fat
      totals.carbs += food.nutrition.carbs
    }
    if (food.kcalMin !== null && food.kcalMax !== null) {
      minSum += food.kcalMin
      maxSum += food.kcalMax
      paired += 1
    }
  }
  totals.kcalMin = minSum
  totals.kcalMax = maxSum
  totals.hasRange = paired > 0 && maxSum > minSum
  return totals
}

/* —— 本餐热量汇总 —— */

function MealEstimateSummary({ foods }: { foods: readonly MealFoodEntry[] }) {
  const totals = useMemo(() => sumNutrition(foods), [foods])
  const badge = estimateBadge(foods)
  const hasAny = foods.some((food) => food.nutrition !== null && food.nutrition.kcal > 0)
  return (
    <AppCard className="meal-estimate meal-tone-paper" elevated={false}>
      <div className="meal-estimate__head">
        <div className="meal-estimate__main">
          <p className="meal-estimate__label">本餐热量参考</p>
          {hasAny ? (
            <p className="meal-estimate__value">
              <strong>{Math.round(totals.kcal)}</strong>
              <span>kcal</span>
            </p>
          ) : (
            <p className="meal-estimate__value meal-estimate__value--empty">还没有估算值</p>
          )}
          {hasAny && totals.hasRange && (
            <p className="meal-estimate__range">
              区间 {Math.round(totals.kcalMin)}–{Math.round(totals.kcalMax)} kcal
            </p>
          )}
        </div>
        <StatusBadge text={badge.text} tone={badge.tone} />
      </div>
      {hasAny && (
        <div className="meal-estimate__macros">
          <div className="meal-macro meal-macro--protein">
            <strong>{Math.round(totals.protein)}g</strong>
            <span>蛋白</span>
          </div>
          <div className="meal-macro meal-macro--carbs">
            <strong>{Math.round(totals.carbs)}g</strong>
            <span>碳水</span>
          </div>
          <div className="meal-macro meal-macro--fat">
            <strong>{Math.round(totals.fat)}g</strong>
            <span>脂肪</span>
          </div>
        </div>
      )}
    </AppCard>
  )
}

/* —— 分类选择 —— */

function CategoryChips({
  selected,
  disabled,
  onSelect,
  ariaLabel,
}: {
  selected: string
  disabled?: boolean
  onSelect: (category: string) => void
  ariaLabel: string
}) {
  return (
    <div className="meal-chips" role="group" aria-label={ariaLabel}>
      {MealCategories.ALL.map((category) => {
        const active = category === selected
        return (
          <button
            key={category}
            type="button"
            className={`meal-chip meal-tap${active ? ' is-selected' : ''}`}
            aria-pressed={active}
            disabled={disabled}
            onClick={() => onSelect(category)}
          >
            {category}
          </button>
        )
      })}
    </div>
  )
}

/* —— 单个食物卡 —— */

interface FoodCardProps {
  entry: MealFoodEntry
  index: number
  avoidMemos: readonly string[]
  disabled: boolean
  onRename: (name: string) => void
  onCategory: (category: string) => void
  onGrams: (grams: number) => void
  onRemove: () => void
}

function FoodCard({ entry, index, avoidMemos, disabled, onRename, onCategory, onGrams, onRemove }: FoodCardProps) {
  const nameId = useId()
  const gramsId = useId()
  const [nameDraft, setNameDraft] = useState(entry.name)
  const [gramsDraft, setGramsDraft] = useState(entry.grams === null ? '' : String(Math.round(entry.grams)))
  const [editingMeta, setEditingMeta] = useState(false)

  // 外部改名（例如常吃组合替换）或份量重算后，让本地输入跟上草稿；平时输入不会触发这里。
  useEffect(() => {
    setNameDraft(entry.name)
  }, [entry.name])
  useEffect(() => {
    setGramsDraft(entry.grams === null ? '' : String(Math.round(entry.grams)))
  }, [entry.grams])

  const grams = entry.grams ?? 100
  const hit = useMemo(() => AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos), [entry.name, entry.category, avoidMemos])
  const nutrition = entry.nutrition
  const hasKcal = nutrition !== null && nutrition.kcal > 0

  const commitName = (): void => {
    const next = nameDraft.trim()
    if (next !== '' && next !== entry.name) onRename(next)
    else if (next === '') setNameDraft(entry.name)
  }

  const commitGrams = (): void => {
    const parsed = parseGramsInput(gramsDraft)
    if (parsed === null) {
      setGramsDraft(entry.grams === null ? '' : String(Math.round(entry.grams)))
      return
    }
    if (parsed !== Math.round(grams)) onGrams(parsed)
  }

  const adjust = (action: GramsAction): void => {
    const next = adjustGrams(entry.grams, action)
    if (next !== null) onGrams(clampGrams(next))
  }

  return (
    <AppCard className="meal-food-card">
      <div className="meal-food-card__head">
        <div className="meal-food-card__title">
          <span className="meal-food-card__name">{entry.name.trim() === '' ? `未命名食物 ${index + 1}` : entry.name}</span>
          <span className="meal-food-card__cat">{entry.category || MealCategories.OTHER}</span>
          {entry.nutritionSource !== null && (
            <span className="meal-food-card__source">{NutritionSourceLabel(entry.nutritionSource)}</span>
          )}
        </div>
        <div className="meal-food-card__head-actions">
          <button
            type="button"
            className="meal-text-button meal-tap"
            aria-expanded={editingMeta}
            disabled={disabled}
            onClick={() => {
              if (editingMeta) commitName()
              setEditingMeta((open) => !open)
            }}
          >
            {editingMeta ? '收起' : '编辑'}
          </button>
          <button
            type="button"
            className="meal-icon-button meal-icon-button--danger meal-tap"
            aria-label={`删除${entry.name || '这个食物'}`}
            disabled={disabled}
            onClick={onRemove}
          >
            <AppIcon name="trash" size={18} />
          </button>
        </div>
      </div>

      <p className="meal-food-card__detail">
        约 {Math.round(grams)} g
        {hasKcal && nutrition !== null && (
          <>
            {' · '}
            {Math.round(nutrition.kcal)} kcal（蛋 {Math.round(nutrition.protein)}g · 碳 {Math.round(nutrition.carbs)}g · 脂{' '}
            {Math.round(nutrition.fat)}g）
          </>
        )}
      </p>

      <div className="meal-portion" role="group" aria-label={`${entry.name || '食物'}的份量`}>
        <button
          type="button"
          className="meal-portion__step meal-tap"
          aria-label="减少 25 克"
          disabled={disabled}
          onClick={() => adjust('minus')}
        >
          <AppIcon name="minus" size={16} />
        </button>
        <label className="meal-portion__field" htmlFor={gramsId}>
          <span className="meal-visually-hidden">克数</span>
          <input
            id={gramsId}
            className="meal-input meal-portion__input"
            type="number"
            inputMode="decimal"
            min={1}
            max={2000}
            step={5}
            value={gramsDraft}
            disabled={disabled}
            onChange={(event) => setGramsDraft(event.target.value)}
            onBlur={commitGrams}
            onKeyDown={(event) => {
              if (event.key === 'Enter') {
                commitGrams()
                event.currentTarget.blur()
              }
            }}
          />
          <span className="meal-portion__unit">g</span>
        </label>
        <button
          type="button"
          className="meal-portion__step meal-tap"
          aria-label="增加 25 克"
          disabled={disabled}
          onClick={() => adjust('plus')}
        >
          <AppIcon name="plus" size={16} />
        </button>
      </div>

      {entry.nutritionNote.trim() !== '' && <p className="meal-food-card__note">{entry.nutritionNote}</p>}
      {hit !== null && (
        <p className="meal-allergy-note" role="note">
          <AppIcon name="warning" size={14} />
          <span>注意：命中你的忌口记录（{hit}）</span>
        </p>
      )}

      {editingMeta && (
        <div className="meal-food-card__meta">
          <AppDivider />
          <div className="meal-portion__quick-row" role="group" aria-label="快捷份量倍数">
            <span className="meal-field__label">快捷调量</span>
            <div className="meal-portion__quick-btns">
              <button
                type="button"
                className="meal-chip meal-tap meal-portion__quick"
                disabled={disabled}
                onClick={() => adjust('half')}
              >
                ×0.5
              </button>
              <button
                type="button"
                className="meal-chip meal-tap meal-portion__quick"
                disabled={disabled}
                onClick={() => adjust('double')}
              >
                ×1.5
              </button>
            </div>
          </div>
          <label className="meal-field" htmlFor={nameId}>
            <span className="meal-field__label">食物名称</span>
            <input
              id={nameId}
              className="meal-input"
              type="text"
              value={nameDraft}
              maxLength={40}
              disabled={disabled}
              onChange={(event) => setNameDraft(event.target.value)}
              onBlur={commitName}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  commitName()
                  event.currentTarget.blur()
                }
              }}
            />
          </label>
          <CategoryChips
            selected={entry.category}
            disabled={disabled}
            ariaLabel="食物分类"
            onSelect={(category) => {
              commitName()
              if (category !== entry.category) onCategory(category)
            }}
          />
        </div>
      )}
    </AppCard>
  )
}

function NutritionSourceLabel(source: NutritionSource): string {
  switch (source) {
    case NutritionSource.PACKAGED_EXACT:
      return '包装精确'
    case NutritionSource.LOCAL_TABLE_CALIBRATED:
      return '本地表校准'
    case NutritionSource.AI_ESTIMATED:
      return 'AI 估算'
    case NutritionSource.LOCAL_DEFAULT:
      return '常份参考'
    default:
      return ''
  }
}

/* —— 添加食物 —— */

function AddFoodCard({
  disabled,
  onAdd,
}: {
  disabled: boolean
  onAdd: (name: string, category: string) => void
}) {
  const nameId = useId()
  const [name, setName] = useState('')
  const [category, setCategory] = useState<string>(MealCategories.OTHER)
  const canAdd = name.trim() !== '' && !disabled

  const submit = (): void => {
    const next = name.trim()
    if (next === '' || disabled) return
    onAdd(next, category)
    setName('')
  }

  return (
    <AppCard className="meal-add-food meal-tone-primary">
      <div className="meal-add-food__head">
        <AppIcon name="plus" size={18} />
        <h2 className="meal-card-title">补充食物</h2>
      </div>
      <label className="meal-field" htmlFor={nameId}>
        <span className="meal-field__label">食物名称</span>
        <input
          id={nameId}
          className="meal-input"
          type="text"
          value={name}
          placeholder="比如：水煮蛋、清炒生菜"
          maxLength={40}
          disabled={disabled}
          onChange={(event) => setName(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter') submit()
          }}
        />
      </label>
      <CategoryChips selected={category} disabled={disabled} ariaLabel="新食物的分类" onSelect={setCategory} />
      <PrimaryButton text="添加到本餐" onClick={submit} enabled={canAdd} className="meal-btn--full" />
    </AppCard>
  )
}

/* —— 餐后手账（选填） —— */

function JournalCard({
  journal,
  disabled,
  onContext,
  onSatiety,
  onFeeling,
  onNote,
}: {
  journal: MealJournalMeta
  disabled: boolean
  onContext: (value: string) => void
  onSatiety: (value: string) => void
  onFeeling: (value: string) => void
  onNote: (value: string) => void
}) {
  const noteId = useId()
  const [open, setOpen] = useState<boolean>(() => !journalIsEmpty(journal))
  const summary = journalShortSummary(journal)
  return (
    <AppCard className="meal-journal-card">
      <button
        type="button"
        className="meal-journal-card__toggle meal-tap"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <span className="meal-journal-card__heading">
          <span className="meal-card-title">用餐情境与体感（选填）</span>
          {summary !== '' && <span className="meal-card-sub">{summary}</span>}
        </span>
        <AppIcon name="chevron-down" size={18} className={open ? 'meal-chevron is-open' : 'meal-chevron'} />
      </button>
      {open && (
        <div className="meal-journal-card__body">
          <p className="meal-journal-card__label">怎么吃的</p>
          <div className="meal-chips" role="group" aria-label="用餐情境">
            {MEAL_JOURNAL_CONTEXTS.map((option) => {
              const active = journal.context === option
              return (
                <button
                  key={option}
                  type="button"
                  className={`meal-chip meal-tap${active ? ' is-selected' : ''}`}
                  aria-pressed={active}
                  disabled={disabled}
                  onClick={() => onContext(active ? '' : option)}
                >
                  {option}
                </button>
              )
            })}
          </div>
          <p className="meal-journal-card__label">饱腹程度</p>
          <div className="meal-chips" role="group" aria-label="饱腹程度">
            {MEAL_JOURNAL_SATIETY_OPTIONS.map((option) => {
              const active = journal.satiety === option
              return (
                <button
                  key={option}
                  type="button"
                  className={`meal-chip meal-tap${active ? ' is-selected' : ''}`}
                  aria-pressed={active}
                  disabled={disabled}
                  onClick={() => onSatiety(active ? '' : option)}
                >
                  {option}
                </button>
              )
            })}
          </div>
          <p className="meal-journal-card__label">餐后体感（可多选，饭后也可补记）</p>
          <div className="meal-chips" role="group" aria-label="餐后体感">
            {MEAL_JOURNAL_FEELING_OPTIONS.map((option) => {
              const active = journal.feelings.has(option)
              return (
                <button
                  key={option}
                  type="button"
                  className={`meal-chip meal-tap${active ? ' is-selected' : ''}`}
                  aria-pressed={active}
                  disabled={disabled}
                  onClick={() => onFeeling(option)}
                >
                  {option}
                </button>
              )
            })}
          </div>
          <label className="meal-field" htmlFor={noteId}>
            <span className="meal-field__label">一句话备注（选填）</span>
            <input
              id={noteId}
              className="meal-input"
              type="text"
              value={journal.note}
              placeholder="比如：聚餐多吃了两块甜品"
              maxLength={80}
              disabled={disabled}
              onChange={(event) => onNote(event.target.value)}
            />
          </label>
        </div>
      )}
    </AppCard>
  )
}

/* —— 餐次与时间 —— */

function MealTimeRow({
  draft,
  disabled,
}: {
  draft: MealDraft
  disabled: boolean
}) {
  const app = useApp<MealApp>()
  const timeId = useId()
  const dateId = useId()
  const now = Date.now()
  const daysAgo = localDaysAgo(draft.mealTime, now)
  const dayChips: { label: string; days: number }[] = [
    { label: '今天', days: 0 },
    { label: '昨天', days: 1 },
    { label: '前天', days: 2 },
  ]
  const timeValue = toTimeInputValue(draft.mealTime)
  const dateValue = toDateInputValue(draft.mealTime)

  return (
    <div className="meal-datetime">
      <div className="meal-daychips" role="group" aria-label="快捷日期">
        {dayChips.map((chip) => {
          const active = daysAgo === chip.days
          return (
            <button
              key={chip.label}
              type="button"
              className={`meal-daychip meal-tap${active ? ' is-selected' : ''}`}
              aria-pressed={active}
              disabled={disabled}
              onClick={() => app.setMealDateDaysAgo(chip.days)}
            >
              {chip.label}
            </button>
          )
        })}
      </div>
      <div className="meal-datetime__pickers">
        <label className={`meal-picker${disabled ? ' is-disabled' : ''}`} htmlFor={dateId}>
          <span className="meal-picker__label">日期</span>
          <span className="meal-picker__value">{formatDateTitle(draft.mealTime, now)}</span>
          <svg className="meal-picker__chevron" viewBox="0 0 12 8" aria-hidden="true">
            <path d="M1.5 1.75 6 6.25l4.5-4.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          <input
            id={dateId}
            className="meal-picker__native"
            type="date"
            value={dateValue}
            max={toDateInputValue(now)}
            disabled={disabled}
            aria-label="用餐日期"
            onChange={(event) => {
              const picked = daysAgoFromDateInput(event.target.value, now)
              if (picked !== null && picked >= 0) app.setMealDateDaysAgo(picked)
            }}
          />
        </label>
        <label className={`meal-picker${disabled ? ' is-disabled' : ''}`} htmlFor={timeId}>
          <span className="meal-picker__label">时间</span>
          <span className="meal-picker__value">{formatClock(draft.mealTime)}</span>
          <svg className="meal-picker__chevron" viewBox="0 0 12 8" aria-hidden="true">
            <path d="M1.5 1.75 6 6.25l4.5-4.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          <input
            id={timeId}
            className="meal-picker__native"
            type="time"
            value={timeValue}
            disabled={disabled}
            aria-label="用餐时间"
            onChange={(event) => {
              const next = applyTimeInput(draft.mealTime, event.target.value)
              if (next !== null) app.setMealTimeMillis(next)
            }}
          />
        </label>
      </div>
    </div>
  )
}

/* —— 页面 —— */

export function MealConfirmScreenView() {
  const app = useApp<MealApp>()
  useAppState(app)
  const draft = app.mealDraft ?? null
  const foods = useMemo(() => draft?.foods ?? [], [draft])
  const avoidMemos = app.avoidMemos ?? []
  const [saving, setSaving] = useState(false)
  const savingRef = useRef(false)
  const draftAtSaveRef = useRef<MealDraft | null>(null)
  const [localError, setLocalError] = useState<string | null>(null)
  const [timeEditOpen, setTimeEditOpen] = useState(false)
  const [addSheetOpen, setAddSheetOpen] = useState(false)
  const [addTab, setAddTab] = useState<'manual' | 'frequent' | 'combos'>('manual')

  // 保存兜底：AppModel 成功会切页/换草稿；若草稿被替换或页面落到别的屏，收掉 loading。
  useEffect(() => {
    if (!saving) return
    if (app.ui.screen !== 'MEAL_CONFIRM' || (draftAtSaveRef.current !== null && app.mealDraft !== draftAtSaveRef.current)) {
      savingRef.current = false
      setSaving(false)
    }
  }, [saving, app.ui.screen, app.mealDraft])

  const goBack = (): void => {
    if (savingRef.current) return
    app.back()
  }

  if (draft === null) {
    return (
      <div className="meal-page meal-page--sub meal-confirm">
        <AppTopBar title="核对这一餐" onBack={goBack} />
        <div className="meal-confirm__scroll">
          <AppCard className="meal-confirm__empty">
            <EmptyState
              icon={<AppIcon name="utensils" size={28} />}
              title="没有待确认的餐食"
              action={<SecondaryButton text="返回上一页" onClick={goBack} />}
            />
          </AppCard>
        </div>
      </div>
    )
  }

  const isEditing = draft.editingMealId !== null
  const hasNamedFood = draft.foods.some((food) => food.name.trim() !== '')
  const canSave = canSaveDraft(draft.foods, saving)
  const now = Date.now()
  const frequentFoods = app.frequentFoods ?? []
  const mealCombos = app.mealCombos ?? []

  const save = (): void => {
    if (savingRef.current || !canSave) return
    savingRef.current = true
    setLocalError(null)
    setSaving(true)
    draftAtSaveRef.current = app.mealDraft ?? null
    void tolerantCall(() => app.saveMeal()).then(() => {
      // 成功时页面通常已切走；失败（仍停在本页）要恢复可点，让用户改完再存。
      if (savingRef.current) {
        savingRef.current = false
        setSaving(false)
        setLocalError('这一餐还没有保存成功。检查网络或稍后重试，已填的内容都还在。')
      }
    })
  }

  const mealTypeOptions: string[] = [...MEAL_TYPE_OPTIONS]
  const mealTypeIndex = Math.max(0, mealTypeOptions.indexOf(draft.mealType))

  const addFood = (name: string, category: string): void => {
    void app.addMealFood(name, category)
  }

  return (
    <div className="meal-page meal-page--sub meal-confirm">
      <AppTopBar title={isEditing ? '编辑这一餐' : '核对这一餐'} onBack={goBack} />

      <div className="meal-confirm__scroll">
        {draft.imagePath !== null && draft.imagePath.trim() !== '' && (
          <AppCard className="meal-confirm__photo-card" contentPadding="0">
            <MealPhoto path={draft.imagePath} className="meal-confirm__photo" alt="这一餐的照片" />
          </AppCard>
        )}

        <MealEstimateSummary foods={foods} />

        {draft.review.trim() !== '' && (
          <AppCard className="meal-confirm__review meal-tone-paper" elevated={false}>
            <p className="meal-eyebrow">AI 整餐评价</p>
            <p className="meal-confirm__review-text">{draft.review.trim()}</p>
          </AppCard>
        )}

        {(() => {
          const foodNames = foods.map((f) => f.name).filter((n) => n.trim() !== '')
          const safetyNotices = FoodHerbSafety.checkMealSafety(foodNames)
          const memoryText = (app.memories ?? []).map((m) => m.content).join('；')
          const joined = foodNames.join('、')
          const drugHits = joined && memoryText ? DrugFoodRules.alerts(memoryText, joined) : []
          if (safetyNotices.length === 0 && drugHits.length === 0) return null
          return (
            <AppCard className="meal-confirm__safety" elevated={false}>
              <p className="meal-eyebrow">食安与用药提醒</p>
              {drugHits.map((hit) => (
                <p key={`drug-${hit.ruleId}`} className="meal-confirm__safety-item meal-confirm__safety-item--warn">
                  <strong>{hit.title}：</strong>
                  {hit.detail}
                </p>
              ))}
              {safetyNotices.map((n) => (
                <p key={n.id} className="meal-confirm__safety-item">
                  <strong>{n.title}：</strong>
                  {n.tip}
                </p>
              ))}
            </AppCard>
          )
        })()}

        <AppCard className="meal-confirm__when">
          <SegmentedControl
            options={mealTypeOptions}
            selectedIndex={mealTypeIndex}
            ariaLabel="餐次"
            onSelect={(index) => {
              const next = mealTypeOptions[index]
              if (next && next !== draft.mealType) app.setMealType(next)
            }}
          />
          <button
            type="button"
            className="meal-time-summary nl-pressable"
            aria-expanded={timeEditOpen}
            disabled={saving}
            onClick={() => setTimeEditOpen((v) => !v)}
          >
            <span className="meal-time-summary__left">
              <AppIcon name="clock" size={15} />
              <span>
                {formatDateTitle(draft.mealTime, now)} · {formatClock(draft.mealTime)}
              </span>
            </span>
            <span className="meal-time-summary__right">
              {timeEditOpen ? '收起' : '改时间'}
              <AppIcon name={timeEditOpen ? 'chevron-down' : 'chevron-right'} size={14} />
            </span>
          </button>
          {timeEditOpen && <MealTimeRow draft={draft} disabled={saving} />}
        </AppCard>

        <SectionHeader title={`食物清单 · ${draft.foods.length} 项`} />
        {draft.foods.length === 0 ? (
          <AppCard className="meal-confirm__no-foods meal-tone-paper" elevated={false}>
            <p>还没有列出具体食物，点下方按钮补充。</p>
          </AppCard>
        ) : (
          <div className="meal-food-list">
            {draft.foods.map((entry, index) => (
              <FoodCard
                key={index}
                index={index}
                entry={entry}
                avoidMemos={avoidMemos}
                disabled={saving}
                onRename={(name) => app.setMealFoodName(index, name)}
                onCategory={(category) => app.setMealFoodCategory(index, category)}
                onGrams={(grams) => app.setMealFoodGrams(index, grams)}
                onRemove={() => app.removeMealFood(index)}
              />
            ))}
          </div>
        )}

        <button
          type="button"
          className="meal-add-trigger nl-pressable"
          disabled={saving}
          onClick={() => {
            setAddTab('manual')
            setAddSheetOpen(true)
          }}
        >
          <AppIcon name="plus" size={16} />
          <span>
            添加食物
            {frequentFoods.length > 0 || mealCombos.length > 0 ? ' · 常吃 / 组合' : ''}
          </span>
        </button>

        <JournalCard
          journal={draft.journal}
          disabled={saving}
          onContext={(value) => app.setMealJournalContext(value)}
          onSatiety={(value) => app.setMealJournalSatiety(value)}
          onFeeling={(value) => app.toggleMealJournalFeeling(value)}
          onNote={(value) => app.setMealJournalNote(value)}
        />

        {!hasNamedFood && (
          <p className="meal-confirm__save-hint">至少写一个食物名，才能保存这一餐。</p>
        )}
        {localError !== null && (
          <p className="meal-confirm__error" role="alert">
            <AppIcon name="warning" size={14} />
            <span>{localError}</span>
          </p>
        )}
      </div>

      <div className="meal-confirm__savebar">
        <span className="meal-confirm__savebar-note">
          {foods.length} 项 · {Math.round(sumNutrition(foods).kcal)} kcal
        </span>
        <PrimaryButton
          className="meal-confirm__submit"
          text={saving ? '正在保存…' : isEditing ? '保存修改' : '保存这一餐'}
          onClick={save}
          enabled={canSave}
        />
      </div>

      {addSheetOpen && (
        <MealModal title="补充食物到本餐" variant="sheet" onClose={() => setAddSheetOpen(false)}>
          <div className="meal-add-sheet">
            {(frequentFoods.length > 0 || mealCombos.length > 0) && (
              <div className="meal-hub-tabs" role="tablist" aria-label="添加方式">
                <button
                  type="button"
                  role="tab"
                  aria-selected={addTab === 'manual'}
                  className={`meal-hub-tab${addTab === 'manual' ? ' is-active' : ''}`}
                  onClick={() => setAddTab('manual')}
                >
                  手动添加
                </button>
                {frequentFoods.length > 0 && (
                  <button
                    type="button"
                    role="tab"
                    aria-selected={addTab === 'frequent'}
                    className={`meal-hub-tab${addTab === 'frequent' ? ' is-active' : ''}`}
                    onClick={() => setAddTab('frequent')}
                  >
                    常吃食物
                  </button>
                )}
                {mealCombos.length > 0 && (
                  <button
                    type="button"
                    role="tab"
                    aria-selected={addTab === 'combos'}
                    className={`meal-hub-tab${addTab === 'combos' ? ' is-active' : ''}`}
                    onClick={() => setAddTab('combos')}
                  >
                    常吃组合
                  </button>
                )}
              </div>
            )}

            {addTab === 'manual' && (
              <AddFoodCard
                disabled={saving}
                onAdd={(name, category) => {
                  addFood(name, category)
                  setAddSheetOpen(false)
                }}
              />
            )}

            {addTab === 'frequent' && frequentFoods.length > 0 && (
              <div className="meal-add-sheet__section">
                <p className="meal-card-sub">点一下直接加入本餐</p>
                <div className="meal-chips">
                  {frequentFoods.slice(0, 16).map((food) => (
                    <button
                      key={`${food.name}#${food.category}`}
                      type="button"
                      className="meal-chip meal-tap"
                      disabled={saving}
                      onClick={() => {
                        addFood(food.name, food.category)
                        setAddSheetOpen(false)
                      }}
                    >
                      {food.name}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {addTab === 'combos' && mealCombos.length > 0 && (
              <div className="meal-add-sheet__section">
                <p className="meal-card-sub">整组加入本餐，仍可逐项改份量</p>
                <div className="meal-confirm__combo-list">
                  {mealCombos.slice(0, 8).map((combo) => (
                    <button
                      key={`${combo.mealType}#${combo.label}`}
                      type="button"
                      className="meal-combo-chip meal-tap"
                      disabled={saving}
                      onClick={() => {
                        app.applyMealCombo(combo)
                        setAddSheetOpen(false)
                      }}
                    >
                      <span className="meal-combo-chip__label">{combo.label}</span>
                      <span className="meal-combo-chip__meta">
                        {combo.mealType} · 吃过 {combo.count} 次
                      </span>
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        </MealModal>
      )}
    </div>
  )
}
