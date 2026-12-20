import { describe, expect, test } from 'vitest'
import {
  TRUST_ORIGINS,
  TrustOrigin,
  trustOriginBadgeText,
  trustOriginFromStoredSource,
  trustOriginLabel,
  trustOriginToStoredSource,
} from './TrustOrigin'

describe('TrustOrigin', () => {
  test('eachKnownSourceRoundTrips', () => {
    TRUST_ORIGINS.filter((o) => o !== TrustOrigin.HISTORY).forEach((origin) => {
      expect(trustOriginFromStoredSource(trustOriginToStoredSource(origin))).toBe(origin)
    })
  })

  test('legacyAndUnknownSourcesStayUnlabelled', () => {
    // 早期版本统一写 ai_review，分不清看图还是文字，不能猜成看图识别
    expect(trustOriginFromStoredSource('ai_review')).toBeNull()
    expect(trustOriginFromStoredSource('unknown')).toBeNull()
    expect(trustOriginFromStoredSource('')).toBeNull()
    expect(trustOriginFromStoredSource(null)).toBeNull()
  })

  test('historyReplayIsNotWrittenBackAsKnownSource', () => {
    expect(trustOriginToStoredSource(TrustOrigin.HISTORY)).toBe('unknown')
    expect(trustOriginToStoredSource(null)).toBe('unknown')
    expect(trustOriginFromStoredSource(trustOriginToStoredSource(TrustOrigin.HISTORY))).toBeNull()
  })

  test('badgeTextAlwaysCarriesTheDisclaimer', () => {
    TRUST_ORIGINS.forEach((origin) => {
      expect(trustOriginBadgeText(origin)).toBe(`${trustOriginLabel(origin)} · 仅供参考`)
    })
  })

  test('labelsAreDistinctSoUsersCanTellSourcesApart', () => {
    const labels = TRUST_ORIGINS.map((o) => trustOriginLabel(o))
    expect(new Set(labels).size).toBe(labels.length)
  })
})
