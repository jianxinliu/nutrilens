import { describe, expect, test } from 'vitest'
import { guardedWrite, isCancellationError } from './WriteGuard'

function abortError(message: string): Error {
  const error = new Error(message)
  error.name = 'AbortError'
  return error
}

describe('WriteGuard', () => {
  test('写入成功时保持安静', async () => {
    const failures: unknown[] = []
    let written = false

    const ok = await guardedWrite(
      (error) => failures.push(error),
      () => {
        written = true
      },
    )

    expect(ok).toBe(true)
    expect(written).toBe(true)
    expect(failures).toHaveLength(0)
  })

  test('写入失败时回调一次并带上原因', async () => {
    const failures: unknown[] = []
    const cause = new Error('disk full')

    const ok = await guardedWrite(
      (error) => failures.push(error),
      () => {
        throw cause
      },
    )

    expect(ok).toBe(false)
    expect(failures).toHaveLength(1)
    expect(failures[0]).toBe(cause)
  })

  test('取消不当作写入失败', async () => {
    const failures: unknown[] = []
    const cancel = abortError('cancel')
    expect(isCancellationError(cancel)).toBe(true)

    await expect(
      guardedWrite(
        (error) => failures.push(error),
        () => {
          throw cancel
        },
      ),
    ).rejects.toBe(cancel)
    expect(failures).toHaveLength(0)
  })
})
