package com.nutrilens.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * 间距 / 圆角 / 尺寸 token。全 App 统一引用，避免各屏各自定义 12/14/16/18 混用。
 * 间距采用 4 的倍数栅格。
 */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** 页面左右安全内边距 */
    val screenH = 20.dp
    /** 页面上下内边距 */
    val screenV = 16.dp

    /** 卡片之间 */
    val cardGap = 12.dp
    /** 列表行之间 */
    val rowGap = 10.dp
}

object Radius {
    val sm = 10.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 28.dp
    val pill = 100.dp

    val smShape = RoundedCornerShape(sm)
    val mdShape = RoundedCornerShape(md)
    val lgShape = RoundedCornerShape(lg)
    val xlShape = RoundedCornerShape(xl)
    val xxlShape = RoundedCornerShape(xxl)
    val pillShape = RoundedCornerShape(pill)
}

object Sizes {
    /** 底部导航栏高度 */
    val tabBar = 64.dp
    /** 图标触控最小区域：48dp 是 Material 的可点最小尺寸 */
    val touch = 48.dp
    /** 列表行最小高度 */
    val rowMin = 56.dp
    /** 主按钮高度 */
    val button = 52.dp
    /** 主色图标磁贴 */
    val iconTile = 38.dp
}
