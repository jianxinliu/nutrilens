import { describe, expect, test } from 'vitest'
import { UrlPolicy } from './UrlPolicy'

describe('UrlPolicy', () => {
  test('acceptsPublicHttpAndHttps', () => {
    expect(UrlPolicy.validate('https://www.who.int/news-room/fact-sheets/detail/salt-reduction')).toBeNull()
    expect(UrlPolicy.validate('http://example.com/a?b=1')).toBeNull()
  })

  test('rejectsNonHttpSchemes', () => {
    expect(UrlPolicy.validate('ftp://example.com/a')).not.toBeNull()
    expect(UrlPolicy.validate('javascript:alert(1)')).not.toBeNull()
    expect(UrlPolicy.validate('/etc/passwd')).not.toBeNull()
  })

  test('rejectsLoopbackAndPrivateHosts', () => {
    expect(UrlPolicy.validate('http://localhost:8080/v1')).not.toBeNull()
    expect(UrlPolicy.validate('http://127.0.0.1/v1')).not.toBeNull()
    expect(UrlPolicy.validate('http://192.168.1.10/admin')).not.toBeNull()
    expect(UrlPolicy.validate('http://10.0.0.5/')).not.toBeNull()
    expect(UrlPolicy.validate('http://172.20.1.1/')).not.toBeNull()
  })

  test('rejectsCredentialsInUrl', () => {
    expect(UrlPolicy.validate('https://user:' + 'secret' + '@example.com/a')).not.toBeNull()
  })

  test('rejectsEmptyAndMalformed', () => {
    expect(UrlPolicy.validate('')).not.toBeNull()
    expect(UrlPolicy.validate('http://')).not.toBeNull()
  })

  test('authorityDomainsThatStartWithFdaFccAreNotTreatedAsIpv6', () => {
    expect(UrlPolicy.validate('https://www.fda.gov/food/nutrition')).toBeNull()
    expect(UrlPolicy.validate('https://fcc.gov/x')).toBeNull()
    expect(UrlPolicy.validate('https://fdc.nal.usda.gov/x')).toBeNull()
  })

  test('ipv6PrivateAddressIsRejected', () => {
    expect(UrlPolicy.validate('http://[fd00::1]/')).not.toBeNull()
    expect(UrlPolicy.validate('http://[::1]/')).not.toBeNull()
  })
})
