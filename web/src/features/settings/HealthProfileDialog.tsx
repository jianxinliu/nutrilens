/**
 * [INPUT]: 依赖 React、HealthProfile 引擎、MealLog 枚举、BodyMetricReading 与 SettingsSupport 弹层组件
 * [OUTPUT]: 导出 HealthProfileDialog（结构化个人与家庭健康档案编辑弹层，实时计算每日目标并联动身体指标）
 * [POS]: features/settings 的个人与家庭档案编辑界面，彻底解决「缺身高体重导致每日目标无法计算」的断层
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useMemo, useState } from 'react'
import {
  ACTIVITY_OPTIONS,
  HEALTH_GOAL_OPTIONS,
  HealthProfile,
  type BodyMetricLike,
  type HealthGoalId,
  type UserHealthProfile,
} from '../../core/engine/HealthProfile'
import { ActivityLevel, ProfileSex } from '../../core/engine/MealLog'
import { DialogActionButton, SettingsDialog } from './SettingsSupport'

export interface HealthProfileDialogProps {
  initialProfile: UserHealthProfile
  initialNickname?: string
  bodyMetrics: readonly BodyMetricLike[]
  onSave: (profile: UserHealthProfile) => void
  onSaveNickname?: (nickname: string) => void
  onClose: () => void
}

function parseOptionalNumber(raw: string): number | null {
  const n = Number(raw.trim())
  return raw.trim() !== '' && Number.isFinite(n) ? n : null
}

export function HealthProfileDialog({
  initialProfile,
  initialNickname,
  bodyMetrics,
  onSave,
  onSaveNickname,
  onClose,
}: HealthProfileDialogProps) {
  const [nicknameText, setNicknameText] = useState(initialNickname ?? '')
  const [sex, setSex] = useState<ProfileSex | null>(initialProfile.sex)
  const [ageText, setAgeText] = useState(initialProfile.ageYears !== null ? String(initialProfile.ageYears) : '')
  const [heightText, setHeightText] = useState(initialProfile.heightCm !== null ? String(initialProfile.heightCm) : '')
  const [weightText, setWeightText] = useState(initialProfile.weightKg !== null ? String(initialProfile.weightKg) : '')
  const [activity, setActivity] = useState<ActivityLevel | null>(initialProfile.activityLevel)
  const [goal, setGoal] = useState<HealthGoalId>(initialProfile.primaryGoal)
  const [taste, setTaste] = useState(initialProfile.tastePreference)
  const [familyNote, setFamilyNote] = useState(initialProfile.familyNote)

  const draft: UserHealthProfile = useMemo(
    () => ({
      sex,
      ageYears: parseOptionalNumber(ageText),
      heightCm: parseOptionalNumber(heightText),
      weightKg: parseOptionalNumber(weightText),
      activityLevel: activity,
      primaryGoal: goal,
      tastePreference: taste.trim(),
      familyNote: familyNote.trim(),
    }),
    [sex, ageText, heightText, weightText, activity, goal, taste, familyNote],
  )

  const validationError = useMemo(() => {
    if (draft.ageYears !== null && (draft.ageYears < 1 || draft.ageYears > 120)) {
      return '年龄请填写 1–120 岁之间的数值'
    }
    if (draft.heightCm !== null && (draft.heightCm < 100 || draft.heightCm > 250)) {
      return '身高请填写 100–250 cm 之间的数值'
    }
    if (draft.weightKg !== null && (draft.weightKg < 25 || draft.weightKg > 350)) {
      return '体重请填写 25–350 kg 之间的数值'
    }
    return null
  }, [draft.ageYears, draft.heightCm, draft.weightKg])

  const latestMetricWeight = useMemo(
    () => HealthProfile.effectiveWeightKg({ ...draft, weightKg: null }, bodyMetrics),
    [draft, bodyMetrics],
  )
  const previewTarget = useMemo(
    () => (validationError === null ? HealthProfile.computeDailyTarget(draft, bodyMetrics) : null),
    [draft, bodyMetrics, validationError],
  )

  return (
    <SettingsDialog
      title="个人与家庭健康档案"
      onDismiss={onClose}
      footer={
        <>
          <DialogActionButton
            variant="primary"
            text="保存档案"
            disabled={validationError !== null}
            onClick={() => {
              if (validationError !== null) return
              onSaveNickname?.(nicknameText.trim())
              onSave(draft)
              onClose()
            }}
          />
          <DialogActionButton variant="quiet" text="取消" onClick={onClose} />
        </>
      }
    >
      <div className="st-profile-form">
        <p className="st-dialog__hint">
          全部选填、仅存本机。填齐基础四项后，会自动算出每日热量与蛋白参考，并同步给周报与 AI 顾问。
        </p>

        {onSaveNickname && (
          <label className="st-profile-field">
            <span className="st-profile-label">称呼与云空间标识（选填）</span>
            <input
              type="text"
              className="st-input"
              maxLength={24}
              placeholder="如：小明、妈妈（留空使用默认空间）"
              value={nicknameText}
              onChange={(e) => setNicknameText(e.target.value)}
            />
            <span className="st-field__hint">
              用于首页问候、AI 顾问称呼，以及按称呼隔离的私有云备份空间。
            </span>
          </label>
        )}

        <div className="st-profile-field">
          <span className="st-profile-label">性别</span>
          <div className="st-profile-chips">
            {[
              { id: ProfileSex.FEMALE, label: '女' },
              { id: ProfileSex.MALE, label: '男' },
            ].map((item) => (
              <button
                key={item.id}
                type="button"
                className={`st-profile-chip${sex === item.id ? ' is-selected' : ''}`}
                onClick={() => setSex(sex === item.id ? null : item.id)}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>

        <div className="st-profile-grid">
          <label className="st-profile-field">
            <span className="st-profile-label">年龄（岁）</span>
            <input
              type="number"
              inputMode="numeric"
              min={1}
              max={120}
              className="st-input"
              placeholder="如 34"
              value={ageText}
              onChange={(e) => setAgeText(e.target.value)}
            />
          </label>
          <label className="st-profile-field">
            <span className="st-profile-label">身高（cm）</span>
            <input
              type="number"
              inputMode="decimal"
              min={100}
              max={250}
              className="st-input"
              placeholder="如 172"
              value={heightText}
              onChange={(e) => setHeightText(e.target.value)}
            />
          </label>
          <label className="st-profile-field">
            <span className="st-profile-label">体重（kg）</span>
            <input
              type="number"
              inputMode="decimal"
              min={25}
              max={350}
              className="st-input"
              placeholder={latestMetricWeight !== null ? `已同步 ${latestMetricWeight}` : '如 68'}
              value={weightText}
              onChange={(e) => setWeightText(e.target.value)}
            />
          </label>
        </div>

        {latestMetricWeight !== null && (
          <p className="st-profile-sync-note">
            已自动联动「身体指标」最新体重 {latestMetricWeight} kg，今后在身体指标更新体重时目标会自动同步。
          </p>
        )}

        <div className="st-profile-field">
          <span className="st-profile-label">日常活动量</span>
          <div className="st-profile-chips">
            {ACTIVITY_OPTIONS.map((opt) => (
              <button
                key={opt.id}
                type="button"
                className={`st-profile-chip${activity === opt.id ? ' is-selected' : ''}`}
                onClick={() => setActivity(activity === opt.id ? null : opt.id)}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="st-profile-field">
          <span className="st-profile-label">核心饮食目标</span>
          <div className="st-profile-chips">
            {HEALTH_GOAL_OPTIONS.map((opt) => (
              <button
                key={opt.id}
                type="button"
                className={`st-profile-chip${goal === opt.id ? ' is-selected' : ''}`}
                onClick={() => setGoal(opt.id)}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <label className="st-profile-field">
          <span className="st-profile-label">口味偏好（选填）</span>
          <input
            type="text"
            className="st-input"
            maxLength={60}
            placeholder="如：江浙清淡、喜欢热菜热汤、爱吃微辣"
            value={taste}
            onChange={(e) => setTaste(e.target.value)}
          />
        </label>

        <label className="st-profile-field">
          <span className="st-profile-label">家人同桌约束（选填）</span>
          <input
            type="text"
            className="st-input"
            maxLength={100}
            placeholder="如：爸血压偏高控盐、妈控糖、孩子不吃辣"
            value={familyNote}
            onChange={(e) => setFamilyNote(e.target.value)}
          />
        </label>

        {validationError !== null && (
          <p className="st-dialog__hint" role="alert" style={{ color: 'var(--danger)' }}>
            {validationError}
          </p>
        )}

        {previewTarget !== null && (
          <div className="st-profile-preview" role="status">
            每日参考预算：约 <strong>{Math.round(previewTarget.kcal)} kcal</strong> · 蛋白质约{' '}
            <strong>{Math.round(previewTarget.proteinGrams)} g</strong>
          </div>
        )}
      </div>
    </SettingsDialog>
  )
}
