import { describe, expect, test } from 'vitest'
import { NumericText } from './NumericText'

describe('NumericText', () => {
  test('comma followed by three digits is a thousands separator', () => {
    expect(NumericText.normalize('1,200')).toBe('1200')
    expect(NumericText.normalize('2,150')).toBe('2150')
    expect(NumericText.normalize('1,234.5')).toBe('1234.5')
    expect(NumericText.normalize('1,234,567')).toBe('1234567')
  })

  test('comma followed by one or two digits is a decimal comma', () => {
    expect(NumericText.normalize('0,5')).toBe('0.5')
    expect(NumericText.normalize('12,5')).toBe('12.5')
  })

  test('leading zero with three digits is a decimal comma', () => {
    expect(NumericText.normalize('0,500')).toBe('0.500')
  })

  test('plain numbers and signs pass through', () => {
    expect(NumericText.normalize('85')).toBe('85')
    expect(NumericText.normalize('7.6')).toBe('7.6')
    expect(NumericText.normalize('0.3')).toBe('0.3')
  })

  test('blank and non numeric input returns null', () => {
    expect(NumericText.normalize('')).toBeNull()
    expect(NumericText.normalize('  ')).toBeNull()
    expect(NumericText.normalize('abc')).toBeNull()
    expect(NumericText.normalize('.')).toBeNull()
  })
})
