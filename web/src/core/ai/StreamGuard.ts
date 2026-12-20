/* [INPUT]: 仅 JavaScript 语言本身 */
/* [OUTPUT]: 导出 StreamGuard.isTruncated(finishReason, sawDone) */
/* [POS]: core/ai 的流式回答完整性判断，对应 Android app/ai/StreamGuard.kt；被 AiClient 使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 流式回答完整性判断。抽成纯函数是为了能直接单测，
 * 不依赖 AiClient（后者初始化时用到 Android API）。
 */
export const StreamGuard = {
  /** 流结束是否代表回答不完整：命中 max_tokens，或服务端没有发结束标记。 */
  isTruncated(finishReason: string, sawDone: boolean): boolean {
    return finishReason === 'length' || !sawDone
  }
}
