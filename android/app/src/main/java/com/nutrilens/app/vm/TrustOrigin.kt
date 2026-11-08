package com.nutrilens.app.vm

/**
 * 结论的来源方式。结果页、餐食卡片与历史详情据此标注「这份结论是谁给的」，
 * 避免把文字描述、常吃组合或历史回看说成看图识别。
 *
 * 来源判断不出来时用 null 表示，界面上不给标注，也不作任何来源声明。
 */
enum class TrustOrigin(val label: String) {
    /** AI 看照片或相册图片得出。 */
    AI_VISION("由 AI 看图识别"),

    /** 用户用文字描述，由 AI 解析。 */
    AI_TEXT("由 AI 文字识别"),

    /** 直接套用用户自己的常吃组合，没有经过识别。 */
    COMBO("来自常吃组合"),

    /** 用户自己填写，没有经过 AI。 */
    MANUAL("手动记录"),

    /** 从商品库按条码取到的数值，不是识别得出的。 */
    BARCODE("来自条码库"),

    /** 从历史记录回看，原始识别方式未随记录保存。 */
    HISTORY("来自历史记录");

    /** 结论旁的标准标注，统一带上「仅供参考」。 */
    val badgeText: String get() = "$label · 仅供参考"

    companion object {
        /**
         * 从历史记录或餐食记录里保存的来源代码还原来源。
         * 早期版本一律写入 `ai_review`，无法区分看图还是文字，按未知处理（返回 null）。
         */
        fun fromStoredSource(source: String?): TrustOrigin? = when (source) {
            "photo" -> AI_VISION
            "text" -> AI_TEXT
            "combo" -> COMBO
            "manual" -> MANUAL
            "barcode" -> BARCODE
            else -> null
        }

        /** 写进餐食/历史记录的来源代码。 */
        fun toStoredSource(origin: TrustOrigin?): String = when (origin) {
            AI_VISION -> "photo"
            AI_TEXT -> "text"
            COMBO -> "combo"
            MANUAL -> "manual"
            BARCODE -> "barcode"
            HISTORY, null -> "unknown"
        }
    }
}
