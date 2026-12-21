import { describe, expect, it } from 'vitest'
import { takeSelectedFiles } from './imageUtils'

function file(name: string): File {
  return new File(['x'], name, { type: 'image/jpeg' })
}

describe('takeSelectedFiles', () => {
  it('copies selected files before clearing the input value', () => {
    const a = file('a.jpg')
    const b = file('b.jpg')
    const input = { files: [a, b], value: 'C:\\fakepath\\a.jpg' }
    const picked = takeSelectedFiles(input as unknown as Pick<HTMLInputElement, 'files' | 'value'>)
    expect(picked).toEqual([a, b])
    expect(input.value).toBe('')
  })

  it('returns an empty array when nothing is selected and still clears the value', () => {
    const input = { files: null, value: 'stale' }
    expect(takeSelectedFiles(input as unknown as Pick<HTMLInputElement, 'files' | 'value'>)).toEqual([])
    expect(input.value).toBe('')
  })
})
