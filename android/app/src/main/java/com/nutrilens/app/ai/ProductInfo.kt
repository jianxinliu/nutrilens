package com.nutrilens.app.ai

/** 包装上除营养成分与配料之外的产品信息，用于展示与综合解读。 */
data class ProductInfo(
    val name: String = "",
    val manufacturer: String = "",
    val standardCode: String = "",
    val netContent: String = "",
    val shelfLife: String = "",
    val storage: String = ""
) {
    fun isEmpty(): Boolean = name.isBlank() && manufacturer.isBlank() && standardCode.isBlank() &&
        netContent.isBlank() && shelfLife.isBlank() && storage.isBlank()
}
