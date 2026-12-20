/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 guardedWrite 与 isCancellationError */
/* [POS]: core/logic 的本地写入守卫，对应 Android app/vm/WriteGuard.kt；供 AppModel 写入失败提示用户 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 执行一次本地写入；失败时交给 onFailure 提示用户，避免「以为存上了」。
 * 成功不做任何事。取消照常向上抛，它不代表写入失败。
 *
 * 与 Kotlin 的差异：Web 端没有协程 CancellationException，用 DOMException/Error 的
 * name === 'AbortError' 作为取消信号。
 *
 * @returns 是否写入成功，供调用方决定要不要继续改界面状态。
 */
export function isCancellationError(error: unknown): boolean {
  if (typeof error !== 'object' || error === null) return false
  return (error as { name?: unknown }).name === 'AbortError'
}

export async function guardedWrite(
  onFailure: (error: unknown) => void,
  write: () => void | Promise<void>,
): Promise<boolean> {
  try {
    await write()
    return true
  } catch (error) {
    if (isCancellationError(error)) throw error
    onFailure(error)
    return false
  }
}
