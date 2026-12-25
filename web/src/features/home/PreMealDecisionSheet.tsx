/**
 * [INPUT]: 依赖 React、HomeSheets 的 Modal、FlavorAndDecision 引擎、SeasonalVegetables 与共享按钮/图标组件
 * [OUTPUT]: 导出 PreMealDecisionSheet（餐前决策弹层：拍菜单/外卖点单、冰箱配菜、解馋救场攻略、一家人同桌怎么吃）
 * [POS]: 首页与饮食页共用的餐前决策工具，把产品价值从「事后打分」前置到「吃之前 30 秒怎么选、怎么做才好吃又稳」
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useRef, useState, type ChangeEvent } from 'react'
import { encodeImageToDataUrlForAi } from '../../core/app/AiImagePayload'
import { CRAVING_PRESETS, FlavorAndDecision } from '../../core/engine/FlavorAndDecision'
import { MealClock } from '../../core/engine/MealClock'
import { SeasonalVegetables } from '../../core/engine/SeasonalVegetables'
import { AppIcon } from '../../ui/components/BrandIcons'
import { PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import { Modal } from './HomeSheets'

type DecisionTab = 'craving' | 'fridge' | 'menu' | 'family'

export interface PreMealDecisionSheetProps {
  now?: number
  gapSummary?: string
  defaultFamilyNote?: string
  onAskAdvisor: (question: string, attachedImageDataUrl?: string | null) => void
  onClose: () => void
}

function currentMealLabel(now: number): string {
  const phase = MealClock.phaseOf(now)
  if (phase.key === 'breakfast') return '早餐'
  if (phase.key === 'morning' || phase.key === 'lunch') return '午餐'
  if (phase.key === 'afternoon' || phase.key === 'dinner') return '晚餐'
  return '下一顿'
}

export function PreMealDecisionSheet({
  now = Date.now(),
  gapSummary = '',
  defaultFamilyNote = '',
  onAskAdvisor,
  onClose,
}: PreMealDecisionSheetProps) {
  const [tab, setTab] = useState<DecisionTab>('craving')
  const [selectedCraving, setSelectedCraving] = useState<string>('hotpot')
  const [fridgeText, setFridgeText] = useState('')
  const [familyText, setFamilyText] = useState(defaultFamilyNote)
  const [menuNote, setMenuNote] = useState('')
  const [menuPreview, setMenuPreview] = useState<string | null>(null)
  const [imageError, setImageError] = useState<string | null>(null)
  const fileRef = useRef<HTMLInputElement>(null)

  const mealLabel = currentMealLabel(now)
  const seasonalVegs = SeasonalVegetables.inSeasonForMonth(SeasonalVegetables.currentMonth(now))
    .slice(0, 4)
    .map((v) => v.name)
  const activePreset = CRAVING_PRESETS.find((p) => p.id === selectedCraving) ?? CRAVING_PRESETS[0]!

  const handleMenuFile = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setImageError(null)
    if (!file.type.startsWith('image/') && !(file.type === '' && /\.(jpe?g|png|webp|gif|heic|heif|avif|bmp)$/i.test(file.name))) {
      setImageError('请选择图片文件')
      return
    }
    try {
      const dataUrl = await encodeImageToDataUrlForAi(file)
      if (dataUrl) setMenuPreview(dataUrl)
      else setImageError('图片读取失败，请换一张试试')
    } catch {
      setImageError('图片读取失败，请换一张试试')
    }
  }

  const submit = () => {
    if (tab === 'craving') {
      const prompt = FlavorAndDecision.buildPreMealPrompt({
        mode: 'craving',
        mealLabel,
        cravingId: selectedCraving,
        gapSummary,
      })
      onClose()
      onAskAdvisor(prompt, null)
      return
    }
    if (tab === 'fridge') {
      const prompt = FlavorAndDecision.buildPreMealPrompt({
        mode: 'fridge',
        mealLabel,
        ingredientsText: fridgeText,
        seasonalVegs,
        gapSummary,
        familyNote: familyText,
      })
      onClose()
      onAskAdvisor(prompt, null)
      return
    }
    if (tab === 'menu') {
      const base = FlavorAndDecision.buildPreMealPrompt({
        mode: 'menu_photo',
        mealLabel,
        gapSummary,
        familyNote: familyText,
      })
      const extra = menuNote.trim() !== '' ? `\n补充说明：${menuNote.trim()}` : ''
      onClose()
      onAskAdvisor(base + extra, menuPreview)
      return
    }
    const prompt = FlavorAndDecision.buildPreMealPrompt({
      mode: 'family',
      mealLabel,
      familyNote: familyText,
      seasonalVegs,
    })
    onClose()
    onAskAdvisor(prompt, null)
  }

  return (
    <Modal title="餐前帮我选" variant="sheet" onClose={onClose} className="home-premeal-sheet">
      <p className="home-premeal__lead">
        什么都可以偶尔吃，吃前花 15 秒选好搭配，既解馋又没负担。
      </p>

      <div className="home-premeal__tabs" role="tablist" aria-label="餐前决策场景">
        {[
          { id: 'craving' as const, label: '想解馋救场' },
          { id: 'fridge' as const, label: '冰箱配快手菜' },
          { id: 'menu' as const, label: '拍菜单/外卖' },
          { id: 'family' as const, label: '一家人同桌' },
        ].map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={tab === item.id}
            className={`home-premeal__tab${tab === item.id ? ' is-active' : ''}`}
            onClick={() => setTab(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>

      {tab === 'craving' && (
        <div className="home-premeal__body">
          <div className="home-premeal__chips" role="group" aria-label="解馋类型">
            {CRAVING_PRESETS.map((preset) => (
              <button
                key={preset.id}
                type="button"
                className={`home-premeal__chip${selectedCraving === preset.id ? ' is-selected' : ''}`}
                onClick={() => setSelectedCraving(preset.id)}
              >
                {preset.label}
              </button>
            ))}
          </div>
          <div className="home-premeal__tip-box">
            <p className="home-premeal__tip-title">怎么点/吃更稳（{activePreset.label}）</p>
            <p className="home-premeal__tip-text">{activePreset.howToOrder}</p>
            <p className="home-premeal__tip-sub">下一顿托底：{activePreset.balanceTip}</p>
          </div>
          <PrimaryButton text={`让顾问定制这顿${activePreset.label}`} onClick={submit} />
        </div>
      )}

      {tab === 'fridge' && (
        <div className="home-premeal__body">
          <label className="home-premeal__field">
            <span className="home-premeal__label">冰箱/厨房现在有什么食材？</span>
            <textarea
              className="home-premeal__textarea"
              rows={3}
              value={fridgeText}
              onChange={(e) => setFridgeText(e.target.value)}
              placeholder={`比如：番茄、嫩豆腐、鸡蛋、鸡腿肉（本月应季：${seasonalVegs.join('、')}）`}
            />
          </label>
          <PrimaryButton text="生成 15 分钟好吃家常搭法" onClick={submit} />
        </div>
      )}

      {tab === 'menu' && (
        <div className="home-premeal__body">
          <input
            ref={fileRef}
            type="file"
            accept="image/*"
            className="sr-only"
            onChange={handleMenuFile}
          />
          {menuPreview ? (
            <div className="home-premeal__preview">
              <img src={menuPreview} alt="待点单菜单预览" />
              <SecondaryButton text="重新选图" onClick={() => fileRef.current?.click()} />
            </div>
          ) : (
            <button
              type="button"
              className="home-premeal__upload nl-pressable"
              onClick={() => fileRef.current?.click()}
            >
              <AppIcon name="camera" size={20} />
              <span>上传菜单照片或外卖页面截图</span>
            </button>
          )}
          {imageError && (
            <p className="home-premeal__hint" role="alert" style={{ color: 'var(--danger)' }}>
              {imageError}
            </p>
          )}
          <label className="home-premeal__field">
            <span className="home-premeal__label">补充口味或人数（选填）</span>
            <input
              type="text"
              className="home-premeal__input"
              value={menuNote}
              onChange={(e) => setMenuNote(e.target.value)}
              placeholder="比如：2 个人吃、想吃点辣、预算 60 元内"
            />
          </label>
          <PrimaryButton
            text={menuPreview ? '带图问顾问怎么点' : '直接问顾问怎么点'}
            onClick={submit}
          />
        </div>
      )}

      {tab === 'family' && (
        <div className="home-premeal__body">
          <label className="home-premeal__field">
            <span className="home-premeal__label">同桌家人的饮食特点</span>
            <textarea
              className="home-premeal__textarea"
              rows={3}
              value={familyText}
              onChange={(e) => setFamilyText(e.target.value)}
              placeholder="比如：爸血压偏高要控盐、妈控糖、我想补蛋白、孩子不吃辣"
            />
          </label>
          <p className="home-premeal__hint">
            思路：一锅同源、微调分吃——先盛清淡基础菜给老人孩子，再加酱香/微辣蘸料，主食白米杂粮同锅蒸。
          </p>
          <PrimaryButton text="设计一桌全家都能吃的菜单" onClick={submit} />
        </div>
      )}
    </Modal>
  )
}
