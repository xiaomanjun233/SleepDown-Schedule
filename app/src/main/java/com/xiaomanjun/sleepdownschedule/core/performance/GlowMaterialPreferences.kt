package com.xiaomanjun.sleepdownschedule.core.performance

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** ColorOS 凝光视效的独立开关，与液态玻璃视效档位相互隔离。 */
object GlowMaterialPreferences {
    private const val Prefs = "glow_material_preferences"
    private const val VisualBlurKey = "visual_blur_enabled"
    private const val ContourGlowKey = "contour_glow_enabled"

    var visualBlurEnabled by mutableStateOf(true)
        private set
    var contourGlowEnabled by mutableStateOf(true)
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        visualBlurEnabled = prefs.getBoolean(VisualBlurKey, true)
        contourGlowEnabled = prefs.getBoolean(ContourGlowKey, true)
    }

    fun setVisualBlurEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit {
            putBoolean(VisualBlurKey, enabled)
        }
        visualBlurEnabled = enabled
    }

    fun setContourGlowEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit {
            putBoolean(ContourGlowKey, enabled)
        }
        contourGlowEnabled = enabled
    }
}
