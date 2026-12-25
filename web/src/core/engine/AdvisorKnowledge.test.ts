import { describe, expect, test } from 'vitest'
import { AdvisorKnowledgeLibrary, AdvisorTopicKind } from './AdvisorKnowledge'

describe('AdvisorKnowledge', () => {
  test('catalog covers schools lifestyle guidelines and faqs', () => {
    const all = AdvisorKnowledgeLibrary.all
    expect(all.filter((e) => e.kind === AdvisorTopicKind.DIET_SCHOOL).length).toBe(15)
    expect(all.filter((e) => e.kind === AdvisorTopicKind.LIFESTYLE).length).toBe(12)
    expect(all.filter((e) => e.kind === AdvisorTopicKind.GUIDELINE).length).toBe(7)
    expect(all.filter((e) => e.kind === AdvisorTopicKind.FAQ).length).toBe(10)
    expect(all.length).toBe(44)
    all.forEach((e) => {
      expect(e.id.trim().length, e.id).toBeGreaterThan(0)
      expect(e.title.trim().length, e.id).toBeGreaterThan(0)
      expect(e.summary.trim().length, e.id).toBeGreaterThan(0)
      expect(e.principles.length, e.id).toBeGreaterThan(0)
      expect(e.sources.length, `sources required: ${e.id}`).toBeGreaterThan(0)
      expect(e.evidence.trim().length, `evidence required: ${e.id}`).toBeGreaterThan(0)
    })
    const ids = all.map((e) => e.id)
    expect(new Set(ids).size, 'duplicate ids').toBe(ids.length)
  })

  test('search resolves common aliases', () => {
    expect(AdvisorKnowledgeLibrary.search('东方健康膳食')[0].id).toBe('eastern_balanced')
    expect(AdvisorKnowledgeLibrary.search('减盐不减味')[0].id).toBe('chinese_flavor_compensation')
    expect(AdvisorKnowledgeLibrary.search('上火')[0].id).toBe('traditional_body_signals')
    expect(AdvisorKnowledgeLibrary.search('食用油')[0].id).toBe('cooking_oil_rotation')
    expect(AdvisorKnowledgeLibrary.search('地中海饮食')[0].id).toBe('mediterranean')
    expect(AdvisorKnowledgeLibrary.search('DASH 控压')[0].id).toBe('dash')
    expect(AdvisorKnowledgeLibrary.search('生酮')[0].id).toBe('keto')
    expect(AdvisorKnowledgeLibrary.search('16:8 轻断食')[0].id).toBe('intermittent_fasting')
    expect(AdvisorKnowledgeLibrary.search('中国居民膳食指南')[0].id).toBe('cns_dietary_guidelines_2022')
    expect(AdvisorKnowledgeLibrary.search('喝水')[0].id).toBe('hydration')
    expect(AdvisorKnowledgeLibrary.search('熬夜 睡眠')[0].id).toBe('sleep')
    expect(AdvisorKnowledgeLibrary.search('MIND 脑健康')[0].id).toBe('mind')
    expect(AdvisorKnowledgeLibrary.search('FODMAP')[0].id).toBe('low_fodmap')
    expect(AdvisorKnowledgeLibrary.search('外卖少油')[0].id).toBe('faq_takeout')
    expect(AdvisorKnowledgeLibrary.search('奶茶')[0].id).toBe('faq_milk_tea')
    expect(AdvisorKnowledgeLibrary.search('高血压少盐')[0].id).toBe('faq_salt_blood_pressure')
    expect(AdvisorKnowledgeLibrary.search('久坐')[0].id).toBe('sedentary_breaks')
    expect(AdvisorKnowledgeLibrary.search('升糖指数')[0].id).toBe('glycemic_index_basics')
    expect(AdvisorKnowledgeLibrary.search('血糖负荷')[0].id).toBe('glycemic_load')
    expect(AdvisorKnowledgeLibrary.search('控糖饮食')[0].id).toBe('blood_sugar_diet')
  })

  test('format and catalog digest are usable for tools', () => {
    const keto = AdvisorKnowledgeLibrary.byId('keto')!
    const text = AdvisorKnowledgeLibrary.format(keto)
    expect(text).toContain('生酮')
    expect(text).toContain('依据：')
    expect(text).toContain('风险')

    const digest = AdvisorKnowledgeLibrary.catalogDigest()
    expect(digest).toContain('地中海')
    expect(digest).toContain('常见问答')
    expect(digest).toContain('lookup_advisor_knowledge')
    expect(digest).not.toContain('\n\n\n')
  })

  test('empty query returns a short prefix of catalog', () => {
    const hits = AdvisorKnowledgeLibrary.search('', 3)
    expect(hits.length).toBe(3)
  })

  test('related ids point to existing entries', () => {
    const ids = new Set(AdvisorKnowledgeLibrary.all.map((e) => e.id))
    AdvisorKnowledgeLibrary.all.forEach((e) => {
      e.related.forEach((rel) => {
        expect(ids.has(rel), `${e.id} related missing: ${rel}`).toBe(true)
      })
    })
  })
})
