import { describe, expect, test } from 'vitest'
import { BaseUrlPolicy } from './BaseUrlPolicy'

describe('BaseUrlPolicy', () => {
  test('httpsIsAlwaysAllowed', () => {
    expect(BaseUrlPolicy.validate('https://api.deepseek.com/v1')).toBeNull()
  })

  test('bareHostIsTreatedAsHttps', () => {
    expect(BaseUrlPolicy.validate('api.deepseek.com/v1')).toBeNull()
  })

  test('httpOnLoopbackAndLanIsAllowed', () => {
    expect(BaseUrlPolicy.validate('http://127.0.0.1:11434')).toBeNull()
    expect(BaseUrlPolicy.validate('http://localhost:1234/v1')).toBeNull()
    expect(BaseUrlPolicy.validate('http://192.168.1.5:11434/v1')).toBeNull()
    expect(BaseUrlPolicy.validate('http://10.0.2.2:8080')).toBeNull()
  })

  test('httpOnPublicHostIsRejected', () => {
    expect(BaseUrlPolicy.validate('http://api.example.com/v1')).not.toBeNull()
    expect(BaseUrlPolicy.validate('http://8.8.8.8/v1')).not.toBeNull()
  })

  test('invalidAddressIsRejected', () => {
    expect(BaseUrlPolicy.validate('')).not.toBeNull()
    expect(BaseUrlPolicy.validate('ftp://example.com/v1')).not.toBeNull()
    expect(BaseUrlPolicy.validate('https://')).not.toBeNull()
  })
})
