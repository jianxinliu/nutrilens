import { describe, expect, test } from 'vitest'
import { BodyMetricKind, type BodyMetricReading } from './BodyMetrics'
import { DietFood, FoodTag } from './DietQuality'
import { DietWeek } from './DietWeek'
import { FoodFrequencyGuard } from './FoodFrequencyGuard'
import { HealthProfile } from './HealthProfile'
import { ActivityLevel, ProfileSex } from './MealLog'

describe('HealthProfile', () => {
  test('结构化档案 + 身体指标最新体重自动驱动每日营养目标', () => {
    const profile = {
      ...HealthProfile.empty(),
      sex: ProfileSex.MALE,
      ageYears: 34,
      heightCm: 175,
      weightKg: 80,
      activityLevel: ActivityLevel.MODERATE,
      primaryGoal: 'lose_fat' as const,
      familyNote: '爸血压偏高要控盐',
    }
    const readings: BodyMetricReading[] = [
      { id: 1, kind: BodyMetricKind.WEIGHT, value: 78, second: null, at: 1000, note: '' },
      { id: 2, kind: BodyMetricKind.WEIGHT, value: 76.5, second: null, at: 2000, note: '' },
      { id: 3, kind: BodyMetricKind.BLOOD_PRESSURE, value: 124, second: 80, at: 2000, note: '' },
    ]

    expect(HealthProfile.effectiveWeightKg(profile, readings)).toBe(76.5)
    const target = HealthProfile.computeDailyTarget(profile, readings)
    expect(target).not.toBeNull()
    expect(target!.kcal).toBeGreaterThan(1500)
    expect(target!.proteinGrams).toBeGreaterThan(80)

    const digest = HealthProfile.digest(profile, readings, target)
    expect(digest).toContain('76.5 kg')
    expect(digest).toContain('减脂不掉肌')
    expect(digest).toContain('爸血压偏高要控盐')
    expect(digest).toContain('124/80 mmHg')
  })

  test('档案 JSON 编解码容错并过滤越界值', () => {
    const raw = HealthProfile.encode({
      ...HealthProfile.empty(),
      sex: ProfileSex.FEMALE,
      ageYears: 30,
      heightCm: 164,
      weightKg: 54,
      activityLevel: ActivityLevel.LIGHT,
      primaryGoal: 'blood_sugar',
      tastePreference: '江浙清淡',
      familyNote: '娃不吃辣',
    })
    const decoded = HealthProfile.decode(raw)
    expect(decoded.sex).toBe(ProfileSex.FEMALE)
    expect(decoded.primaryGoal).toBe('blood_sugar')
    expect(decoded.tastePreference).toBe('江浙清淡')
    expect(decoded.familyNote).toBe('娃不吃辣')
    expect(HealthProfile.decode('not-json').primaryGoal).toBe('balanced')
  })

  test('每周微实验优先响应高频习惯告警与餐后犯困规律', () => {
    const weekReport = DietWeek.analyze([])
    const freqReport = FoodFrequencyGuard.analyze(
      [
        { dateKey: '2026-12-23', foods: [DietFood('奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
        { dateKey: '2026-12-24', foods: [DietFood('奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
      ],
      { todayDateKey: '2026-12-24', month: 12 },
    )
    const exp = HealthProfile.suggestWeeklyMicroExperiment({
      weekReport,
      frequencyReport: freqReport,
      patterns: [],
      profile: HealthProfile.empty(),
      nowMillis: Date.UTC(2026, 11, 24),
    })
    expect(exp.title).toContain('奶茶')
    expect(exp.targetDays).toBe(5)
  })

  test('recentExperimentDays 只保留近 7 天打卡，自动清理跨周旧日期', () => {
    const kept = HealthProfile.recentExperimentDays(
      ['2026-12-10', '2026-12-17', '2026-12-18', '2026-12-24', '2026-12-24'],
      '2026-12-24',
    )
    expect(kept).toEqual(['2026-12-18', '2026-12-24'])
  })
})
