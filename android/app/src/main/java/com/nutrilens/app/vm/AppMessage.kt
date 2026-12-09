package com.nutrilens.app.vm

/** 全局轻提示的严重程度，对应不同的呈现样式。 */
enum class AppMessageTone { INFO, SUCCESS, WARNING, ERROR }

/**
 * 一条全局轻提示。放在 ViewModel 里，由 AppRoot 的 AppMessageHost 统一渲染，
 * 不占用任何页面布局，因此出现/消失都不会推动内容。
 */
data class AppMessage(
    val id: Long,
    val text: String,
    val tone: AppMessageTone = AppMessageTone.INFO,
    val durationMs: Long = 3500L,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)
