package com.nutrilens.app.ui

import com.nutrilens.app.vm.Screen
import com.nutrilens.app.vm.ScreenBackStack

/** 全局导航外框的显示规则：底栏、返回箭头、全屏页。从 AppRoot 抽出以便单测。 */
internal object AppNavChrome {

    /**
     * 底栏只在底部标签的根页面显示（与返回栈的根页面同一组），咨询也在其中。
     * 键盘弹出时收起：否则可视区被底栏和键盘挤掉一大块，输入区几乎没地方。
     */
    fun showBottomBar(screen: Screen, imeVisible: Boolean): Boolean =
        !imeVisible && screen in ScreenBackStack.TAB_ROOTS

    /** 根页面有底栏可切换，不显示返回箭头。 */
    fun showBackArrow(screen: Screen): Boolean = screen !in ScreenBackStack.TAB_ROOTS

    /** 相机页画面铺满整个窗口，包括状态栏和手势条区域；控件自己按系统栏留白。 */
    fun isFullBleed(screen: Screen): Boolean = screen == Screen.SCAN || screen == Screen.MEAL_SCAN

    /** 底栏某个标签是否处于选中态：拍餐和餐食编辑属于「饮食」标签下的流程。 */
    fun isTabSelected(tab: Screen, current: Screen): Boolean =
        current == tab || (tab == Screen.MEAL && (current == Screen.MEAL_SCAN || current == Screen.MEAL_CONFIRM))
}
