package com.nutrilens.app.vm

import kotlin.coroutines.cancellation.CancellationException

/**
 * 执行一次本地写入；失败时交给 [onFailure] 提示用户，避免「以为存上了」。
 * 成功不做任何事。协程取消照常向上抛，它不代表写入失败。
 *
 * @return 是否写入成功，供调用方决定要不要继续改界面状态。
 */
internal suspend fun guardedWrite(
    onFailure: (Throwable) -> Unit,
    write: suspend () -> Unit
): Boolean = try {
    write()
    true
} catch (c: CancellationException) {
    throw c
} catch (t: Throwable) {
    onFailure(t)
    false
}
