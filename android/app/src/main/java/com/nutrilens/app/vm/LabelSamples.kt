package com.nutrilens.app.vm

/**
 * 扫描页预置示例：给新用户「打个样」。
 * 图片放在 `app/src/main/assets/samples/`，文本与图片内容一致、
 * 采用与 AI 转录结果相同的格式，未配置模型时也能在本地解析出一份示例结果。
 */
data class LabelSample(
    val id: String,
    val title: String,
    /** true = 配料表示例；false = 营养成分表示例。 */
    val ingredient: Boolean,
    /** assets/samples/ 下的文件名。 */
    val asset: String,
    /** 与图片内容一致的标签文本。 */
    val text: String
)

object LabelSamples {

    val all: List<LabelSample> = listOf(
        LabelSample(
            id = "nuts",
            title = "每日坚果混合装",
            ingredient = false,
            asset = "label_nuts.jpg",
            text = """
                营养成分表
                项目 每100g NRV%
                能量 2140kJ 26%
                蛋白质 18.0g 30%
                脂肪 42.0g 70%
                饱和脂肪 6.0g 30%
                碳水化合物 30.0g 10%
                钠 320mg 16%
            """.trimIndent()
        ),
        LabelSample(
            id = "milk",
            title = "全脂纯牛奶",
            ingredient = false,
            asset = "label_milk.jpg",
            text = """
                营养成分表
                项目 每100mL NRV%
                能量 272kJ 3%
                蛋白质 3.2g 5%
                脂肪 3.6g 6%
                碳水化合物 4.8g 2%
                钠 55mg 3%
                钙 110mg 14%
            """.trimIndent()
        ),
        LabelSample(
            id = "chips",
            title = "香辣味薯片（配料表）",
            ingredient = true,
            asset = "ingredient_chips.jpg",
            text = "配料：马铃薯、棕榈油、白砂糖、食用盐、辣椒粉、味精、5'-呈味核苷酸二钠、柠檬酸、二氧化硅、维生素E。"
        )
    )

    fun byId(id: String): LabelSample? = all.firstOrNull { it.id == id }
}
