/**
 * [INPUT]: 依赖 MealModal、共享按钮/确认框/图标、AllergyAdvisor、ImagePaths、MealItemsCodec 与 mealModel
 * [OUTPUT]: 导出 MealDetailSheet（单餐详情、忌口提示、照片、餐后手账编辑、编辑/删除入口）
 * [POS]: 饮食页时间线点开后的单餐详情底部弹层；服务单条已保存餐食，不改动草稿
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import {
  MEAL_JOURNAL_CONTEXTS,
  MEAL_JOURNAL_FEELING_OPTIONS,
  MEAL_JOURNAL_SATIETY_OPTIONS,
  journalShortSummary,
  type MealFoodEntry,
  type MealJournalMeta,
} from '../../core/app/Navigation'
import type { MealEntity } from '../../core/data/Entities'
import { ImagePaths } from '../../core/data/ImagePaths'
import { allergyHitReason } from '../../core/logic/AllergyAdvisor'
import { resolvedNutrition } from '../../core/logic/MealDayStats'
import { PrimaryButton, SecondaryButton, DestructiveConfirmDialog } from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { MealModal } from './MealModal'
import { MealPhoto } from './MealCards'
import {
  formatClock,
  localDaysAgo,
  mealFoods,
  mealJournal,
  mealKcalText,
  mealProteinText,
  mealReview,
  mealSourceText,
  nutritionSourceLabel,
  relativeDayLabel,
  glycemicTag,
} from './mealModel'

export interface MealDetailSheetProps {
  meal: MealEntity
  avoidMemos: readonly string[]
  onEdit: (meal: MealEntity) => void
  onDelete: (meal: MealEntity) => void | Promise<void>
  onUpdateJournal: (meal: MealEntity, journal: MealJournalMeta) => void | Promise<void>
  onClose: () => void
  /** 以「今天」为参照计算日期文案；不传取当前时间。 */
  now?: number
}

function round(value: number): number {
  return Math.round(value)
}

/** 单条食物的热量文案：优先区间，其次单点估算。 */
function foodKcalText(food: MealFoodEntry): string {
  if (food.kcalMin != null && food.kcalMax != null) {
    return `${round(food.kcalMin)}–${round(food.kcalMax)} kcal`
  }
  if (food.nutrition != null) return `约 ${round(food.nutrition.kcal)} kcal`
  return ''
}

export function MealDetailSheet({
  meal,
  avoidMemos,
  onEdit,
  onDelete,
  onUpdateJournal,
  onClose,
  now = Date.now(),
}: MealDetailSheetProps) {
  const foods = mealFoods(meal)
  const review = mealReview(meal)
  const journal = mealJournal(meal)
  const images = ImagePaths.parse(meal.imagePath)
  const nutrition = resolvedNutrition(meal)
  const kcalText = mealKcalText(meal)
  const proteinText = mealProteinText(meal)
  const sourceText = mealSourceText(foods)
  const glycemic = glycemicTag(meal)
  const dayLabel = relativeDayLabel(localDaysAgo(meal.eatenAt, now))

  const [journalOpen, setJournalOpen] = useState(false)
  const [note, setNote] = useState(journal.note)
  const [confirming, setConfirming] = useState(false)

  const updateJournal = (patch: Partial<MealJournalMeta>): void => {
    const current = mealJournal(meal)
    void onUpdateJournal(meal, {
      context: patch.context ?? current.context,
      satiety: patch.satiety ?? current.satiety,
      feelings: patch.feelings ?? current.feelings,
      note: patch.note ?? current.note,
    })
  }

  const toggleContext = (option: string): void => {
    const current = mealJournal(meal)
    updateJournal({ context: current.context === option ? '' : option })
  }

  const toggleSatiety = (option: string): void => {
    const current = mealJournal(meal)
    updateJournal({ satiety: current.satiety === option ? '' : option })
  }

  const toggleFeeling = (option: string): void => {
    const current = mealJournal(meal)
    const next = new Set(current.feelings)
    if (next.has(option)) next.delete(option)
    else next.add(option)
    updateJournal({ feelings: next })
  }

  const journalSummary = journalShortSummary(journal).trim()
  const noteDirty = note.trim() !== journal.note.trim()

  const commitNote = (): void => {
    const current = mealJournal(meal)
    const next = note.trim()
    if (next === current.note.trim()) return
    updateJournal({ note: next })
  }

  const avoidHits = foods
    .map((food) => ({ food, reason: allergyHitReason(food.name, food.category, avoidMemos) }))
    .filter((hit): hit is { food: MealFoodEntry; reason: string } => hit.reason != null)

  return (
    <MealModal
      title={`${meal.mealType} · ${formatClock(meal.eatenAt)}`}
      variant="sheet"
      onClose={onClose}
      className="meal-detail"
    >
      <div className="meal-detail__scroll">
        <p className="meal-detail__sub">
          {dayLabel} · {formatClock(meal.eatenAt)}
        </p>

        {images.length > 0 && (
          <div
            className="meal-detail__images"
            aria-label={`${images.length} 张餐食照片`}
            tabIndex={images.length > 1 ? 0 : undefined}
          >
            {images.map((path) => (
              <MealPhoto key={path} path={path} className="meal-detail__image" alt="餐食照片" />
            ))}
          </div>
        )}

        {(kcalText !== '' || proteinText !== '') && (
          <p className="meal-detail__macros">
            {kcalText}
            {proteinText !== '' && ` · ${proteinText}`}
            {glycemic != null && glycemic !== '' && <span className="meal-detail__glycemic">{glycemic}</span>}
          </p>
        )}
        {nutrition != null && nutrition.kcal > 0 && (
          <p className="meal-detail__macros-detail">
            碳水 {round(nutrition.carbs)} g · 脂肪 {round(nutrition.fat)} g
            {nutrition.fiber > 0 && ` · 纤维 ${round(nutrition.fiber)} g`}
          </p>
        )}

        {avoidHits.length > 0 && (
          <div className="meal-detail__avoid" role="note">
            <AppIcon name="warning" size={16} />
            <div>
              <p className="meal-detail__avoid-title">忌口/过敏提示</p>
              {avoidHits.map((hit, index) => (
                <p key={`${hit.food.name}-${index}`} className="meal-detail__avoid-line">
                  {hit.food.name}：{hit.reason}
                </p>
              ))}
            </div>
          </div>
        )}

        <h3 className="meal-detail__heading">这一餐吃了什么</h3>
        {foods.length === 0 ? (
          <p className="meal-detail__muted">这一餐没有记录食物。</p>
        ) : (
          <ul className="meal-detail__foods">
            {foods.map((food, index) => {
              const foodKcal = foodKcalText(food)
              const foodProtein = food.nutrition != null ? `蛋白 ${round(food.nutrition.protein)} g` : ''
              const source = nutritionSourceLabel(food.nutritionSource)
              const hit = allergyHitReason(food.name, food.category, avoidMemos)
              return (
                <li key={`${food.name}-${index}`} className="meal-detail__food">
                  <div className="meal-detail__food-head">
                    <span className="meal-detail__food-name">{food.name.trim() === '' ? '未命名食物' : food.name}</span>
                    <span className="meal-detail__food-cat">{food.category}</span>
                    {food.grams != null && (
                      <span className="meal-detail__food-grams">{round(food.grams)} g</span>
                    )}
                  </div>
                  {(foodKcal !== '' || foodProtein !== '') && (
                    <p className="meal-detail__food-meta">
                      {foodKcal}
                      {foodKcal !== '' && foodProtein !== '' && ' · '}
                      {foodProtein}
                    </p>
                  )}
                  {source !== '' && <p className="meal-detail__food-source">估算来源：{source}</p>}
                  {food.nutritionNote.trim() !== '' && (
                    <p className="meal-detail__food-note">{food.nutritionNote}</p>
                  )}
                  {hit != null && (
                    <p className="meal-detail__food-hit">
                      <AppIcon name="warning" size={13} />
                      {hit}
                    </p>
                  )}
                </li>
              )
            })}
          </ul>
        )}

        {sourceText !== '' && (
          <p className="meal-detail__source">
            估算来源：{sourceText} · 估算值，仅供参考
          </p>
        )}

        {review.trim() !== '' && (
          <section className="meal-detail__review">
            <h3 className="meal-detail__heading">AI 评价</h3>
            <p className="meal-detail__review-text">{review}</p>
          </section>
        )}

        <section className="meal-detail__journal">
          <button
            type="button"
            className={`meal-detail__journal-toggle nl-pressable${journalOpen ? ' is-open' : ''}`}
            aria-expanded={journalOpen}
            onClick={() => setJournalOpen((value) => !value)}
          >
            <span className="meal-detail__journal-toggle-text">
              <span className="meal-detail__journal-title">餐后手账</span>
              <span className="meal-detail__journal-summary">
                {journalSummary !== '' ? journalSummary : '选填体感与情境'}
              </span>
            </span>
            <AppIcon name={journalOpen ? 'chevron-down' : 'chevron-right'} size={18} />
          </button>

          {journalOpen && (
            <div className="meal-detail__journal-body">
              <fieldset className="meal-chip-field">
                <legend>用餐情境</legend>
                <div className="meal-chip-row">
                  {MEAL_JOURNAL_CONTEXTS.map((option) => (
                    <button
                      key={option}
                      type="button"
                      className={`meal-chip${journal.context === option ? ' is-selected' : ''}`}
                      aria-pressed={journal.context === option}
                      onClick={() => toggleContext(option)}
                    >
                      {option}
                    </button>
                  ))}
                </div>
              </fieldset>

              <fieldset className="meal-chip-field">
                <legend>饱腹感</legend>
                <div className="meal-chip-row">
                  {MEAL_JOURNAL_SATIETY_OPTIONS.map((option) => (
                    <button
                      key={option}
                      type="button"
                      className={`meal-chip${journal.satiety === option ? ' is-selected' : ''}`}
                      aria-pressed={journal.satiety === option}
                      onClick={() => toggleSatiety(option)}
                    >
                      {option}
                    </button>
                  ))}
                </div>
              </fieldset>

              <fieldset className="meal-chip-field">
                <legend>餐后体感（可多选）</legend>
                <div className="meal-chip-row">
                  {MEAL_JOURNAL_FEELING_OPTIONS.map((option) => (
                    <button
                      key={option}
                      type="button"
                      className={`meal-chip${journal.feelings.has(option) ? ' is-selected' : ''}`}
                      aria-pressed={journal.feelings.has(option)}
                      onClick={() => toggleFeeling(option)}
                    >
                      {option}
                    </button>
                  ))}
                </div>
              </fieldset>

              <label className="meal-field">
                <span className="meal-field__label">手账备注</span>
                <textarea
                  className="meal-textarea"
                  value={note}
                  rows={2}
                  maxLength={200}
                  placeholder="比如：外卖偏咸，下次少放酱"
                  onChange={(event) => setNote(event.target.value)}
                  onBlur={commitNote}
                />
              </label>
              {noteDirty && (
                <div className="meal-detail__note-save">
                  <SecondaryButton text="保存备注" onClick={commitNote} className="meal-detail__note-button" />
                </div>
              )}
            </div>
          )}
        </section>

        <div className="meal-detail__actions">
          <SecondaryButton
            text="删除"
            icon={<AppIcon name="trash" size={16} />}
            onClick={() => setConfirming(true)}
            className="meal-detail__delete"
          />
          <PrimaryButton
            text="编辑这一餐"
            icon={<AppIcon name="edit" size={16} />}
            onClick={() => onEdit(meal)}
            className="meal-detail__edit"
          />
        </div>
      </div>

      {confirming && (
        <DestructiveConfirmDialog
          title="删除这一餐？"
          text="删除后无法恢复，对应食物照片也会一并移除。"
          confirmText="删除"
          onConfirm={() => {
            setConfirming(false)
            void onDelete(meal)
          }}
          onDismiss={() => setConfirming(false)}
        />
      )}
    </MealModal>
  )
}
