package com.xiaomanjun.sleepdownschedule.model

import com.xiaomanjun.sleepdownschedule.R

enum class VisualEffectMode(val id: String, @androidx.annotation.StringRes val labelRes: Int) {
    LiquidGlass("liquid_glass", R.string.option_glass),
    // Keep the installed preference ID across brand-independent renderer changes.
    Glow("coloros_glow", R.string.option_glow);

    fun effectiveOn(apiLevel: Int): VisualEffectMode = if (supportsGlow(apiLevel)) this else LiquidGlass

    companion object {
        const val MinGlowApi = 34
        fun supportsGlow(apiLevel: Int): Boolean = apiLevel >= MinGlowApi

        /** 凝光跨品牌可用；未保存偏好时默认启用，已保存的旧值仍按 id 保留。 */
        fun fromId(id: String?): VisualEffectMode = entries.firstOrNull { it.id == id } ?: Glow
    }
}
