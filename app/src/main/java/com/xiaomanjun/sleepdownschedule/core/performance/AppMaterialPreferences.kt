package com.xiaomanjun.sleepdownschedule.core.performance

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode

enum class AppMaterialLevel { QUALITY, PERFORMANCE, SUPER_PERFORMANCE }

/** Full-screen scene blur is intentionally independent of dense control materials. */
enum class MaterialUsage { CONTROL, SCENE_BLUR }

/** A restore can import appearance values, but cannot lift the device's active material guard. */
internal fun restoredMaterialLevel(current: AppMaterialLevel, archived: AppMaterialLevel): AppMaterialLevel =
    if (current == AppMaterialLevel.SUPER_PERFORMANCE) current else archived

@androidx.compose.runtime.Composable
internal fun effectiveAppMaterialPolicy(): EffectiveMaterialPolicy = AppMaterialPreferences.effectivePolicy

data class EffectiveMaterialPolicy(val level: AppMaterialLevel) {
    val denseMaterials: Boolean get() = level != AppMaterialLevel.SUPER_PERFORMANCE
    val simplifiedProgressiveBlur: Boolean get() = level != AppMaterialLevel.QUALITY
    /** SleepDown 3-tier Liquid Glass model: LiquidGlass (refraction), ClearFrosted (Gaussian blur >= 10dp, no refraction), Performance (solid, no rim). */
    val glassRefractionEnabled: Boolean get() = level == AppMaterialLevel.QUALITY
    val usesFrostedBackdrop: Boolean get() = level == AppMaterialLevel.PERFORMANCE
    val solidSurfacesOnly: Boolean get() = level == AppMaterialLevel.SUPER_PERFORMANCE
    val glassRimEnabled: Boolean get() = level != AppMaterialLevel.SUPER_PERFORMANCE
    val minimumFrostedBlurDp: Float get() = if (usesFrostedBackdrop) 10f else 0f
    fun resolveFrostedBlurDp(blurDp: Float): Float =
        if (usesFrostedBackdrop && blurDp > 0f && blurDp < minimumFrostedBlurDp) minimumFrostedBlurDp else blurDp
    fun samples(usage: MaterialUsage): Boolean = denseMaterials || usage == MaterialUsage.SCENE_BLUR
    fun courseSamples(glass: Boolean, gaussian: Boolean, hasWallpaper: Boolean): Boolean =
        denseMaterials && hasWallpaper && (glass || gaussian)
    fun opacity(blur: Float, maximum: Float): Float =
        0.15f + 0.85f * (if (blur.isFinite()) blur / maximum.coerceAtLeast(1f) else 1f).coerceIn(0f, 1f)
}

/** Liquid Glass rendering tier; Glow mode runs independently via [GlowMaterialPreferences]. */
object AppMaterialPreferences {
    private const val Prefs = "app_material_preferences"
    var level by mutableStateOf(AppMaterialLevel.QUALITY)
        private set
    var activeVisualEffectMode by mutableStateOf(VisualEffectMode.LiquidGlass)
        internal set

    val isPerformance: Boolean get() = level == AppMaterialLevel.PERFORMANCE
    val isSuperPerformance: Boolean get() = level == AppMaterialLevel.SUPER_PERFORMANCE
    val policy: EffectiveMaterialPolicy get() = EffectiveMaterialPolicy(level)

    val glowModeActive: Boolean
        get() = activeVisualEffectMode.effectiveOn(Build.VERSION.SDK_INT) == VisualEffectMode.Glow

    val effectivePerformance: Boolean get() = !glowModeActive && isPerformance
    val effectiveSuperPerformance: Boolean get() = !glowModeActive && isSuperPerformance
    val effectivePolicy: EffectiveMaterialPolicy
        get() = if (glowModeActive) EffectiveMaterialPolicy(AppMaterialLevel.QUALITY) else policy

    fun syncVisualEffectMode(mode: VisualEffectMode) {
        activeVisualEffectMode = mode.effectiveOn(Build.VERSION.SDK_INT)
    }

    fun load(context: Context) {
        val saved = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).getString("level", null)
        level = AppMaterialLevel.entries.firstOrNull { it.name == saved } ?: AppMaterialLevel.QUALITY
    }

    fun setLevel(context: Context, value: AppMaterialLevel) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit { putString("level", value.name) }
        level = value
    }
}
