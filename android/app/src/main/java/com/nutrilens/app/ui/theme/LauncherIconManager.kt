package com.nutrilens.app.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 桌面图标切换器：通过 AndroidManifest 中的三个 activity-alias 让桌面图标跟随界面风格变化。
 *
 * 切换顺序固定为「先启用目标 alias，再禁用其余 alias」，并使用 [PackageManager.DONT_KILL_APP]，
 * 避免切换瞬间出现无 LAUNCHER 入口导致桌面快捷方式消失，也避免应用立刻被系统强杀。
 */
object LauncherIconManager {

    internal const val ALIAS_BENTO = "com.nutrilens.app.LauncherBento"
    internal const val ALIAS_AURORA = "com.nutrilens.app.LauncherAurora"
    internal const val ALIAS_NEO = "com.nutrilens.app.LauncherNeo"

    private data class AliasSpec(val className: String, val defaultEnabled: Boolean)

    private val allAliases = listOf(
        AliasSpec(ALIAS_BENTO, defaultEnabled = true),
        AliasSpec(ALIAS_AURORA, defaultEnabled = false),
        AliasSpec(ALIAS_NEO, defaultEnabled = false)
    )

    /** 计算在给定视觉风格与跟随开关下应当启用的 alias 全限定名。 */
    fun aliasNameFor(style: VisualStyle, syncEnabled: Boolean): String {
        if (!syncEnabled) return ALIAS_BENTO
        return when (style) {
            VisualStyle.BENTO -> ALIAS_BENTO
            VisualStyle.AURORA -> ALIAS_AURORA
            VisualStyle.NEO -> ALIAS_NEO
        }
    }

    /**
     * 按当前风格同步桌面图标；若目标 alias 已处于启用且其余均已禁用，直接返回不做无谓写入。
     * @return 本次是否实际触发了组件状态变更。
     */
    fun apply(context: Context, style: VisualStyle, syncEnabled: Boolean): Boolean {
        val target = aliasNameFor(style, syncEnabled)
        val pm = context.packageManager
        val pkg = context.packageName
        return runCatching {
            val states = allAliases.associateWith { spec ->
                val cn = ComponentName(pkg, spec.className)
                isEffectivelyEnabled(pm, cn, spec.defaultEnabled)
            }
            val alreadySynced = allAliases.all { spec ->
                val wantEnabled = spec.className == target
                states[spec] == wantEnabled
            }
            if (alreadySynced) return@runCatching false

            // 先启用目标入口，确保任意时刻至少存在一个有效 LAUNCHER 入口
            val targetSpec = allAliases.first { it.className == target }
            if (states[targetSpec] != true) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, targetSpec.className),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            // 再禁用其余入口
            allAliases.forEach { spec ->
                if (spec.className != target && states[spec] == true) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, spec.className),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun isEffectivelyEnabled(
        pm: PackageManager,
        cn: ComponentName,
        defaultEnabled: Boolean
    ): Boolean = when (pm.getComponentEnabledSetting(cn)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
        else -> defaultEnabled
    }
}
