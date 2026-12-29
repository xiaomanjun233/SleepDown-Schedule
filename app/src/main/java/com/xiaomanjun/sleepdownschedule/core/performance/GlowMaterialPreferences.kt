package com.xiaomanjun.sleepdownschedule.core.performance

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** 凝光视效的独立开关，与液态玻璃视效档位相互隔离。 */
object GlowMaterialPreferences {
    private const val Prefs = "glow_material_preferences"
    private const val VisualBlurKey = "visual_blur_enabled"
    private const val ContourGlowKey = "contour_glow_enabled"
    // Persisted IDs are retained for upgrades from the retired native material implementation.
    private const val CourseMaterialPrefs = "coloros_course_material"
    private const val CourseTintStrengthKey = "tint_strength"
    private const val CourseBlurScaleKey = "blur_radius_scale"

    var visualBlurEnabled by mutableStateOf(true)
        private set
    var contourGlowEnabled by mutableStateOf(true)
        private set
    val courseTintStrengthState = mutableFloatStateOf(0.5f)
    val courseBlurScaleState = mutableFloatStateOf(1f)

    fun load(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        visualBlurEnabled = prefs.getBoolean(VisualBlurKey, true)
        contourGlowEnabled = prefs.getBoolean(ContourGlowKey, true)
        reloadCourseCardMaterial(app)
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

    fun reloadCourseCardMaterial(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(CourseMaterialPrefs, Context.MODE_PRIVATE)
        courseTintStrengthState.floatValue = prefs.getFloat(CourseTintStrengthKey, 0.5f).coerceIn(0f, 1f)
        courseBlurScaleState.floatValue = prefs.getFloat(CourseBlurScaleKey, 1f).coerceIn(0f, 2f)
    }

    fun updateCourseTintStrength(context: Context, value: Float, commit: Boolean) {
        val clamped = value.coerceIn(0f, 1f)
        courseTintStrengthState.floatValue = clamped
        if (commit) {
            context.applicationContext.getSharedPreferences(CourseMaterialPrefs, Context.MODE_PRIVATE)
                .edit { putFloat(CourseTintStrengthKey, clamped) }
        }
    }

    fun updateCourseBlurScale(context: Context, value: Float, commit: Boolean) {
        val clamped = value.coerceIn(0f, 2f)
        courseBlurScaleState.floatValue = clamped
        if (commit) {
            context.applicationContext.getSharedPreferences(CourseMaterialPrefs, Context.MODE_PRIVATE)
                .edit { putFloat(CourseBlurScaleKey, clamped) }
        }
    }

    fun observeCourseCardMaterial(context: Context): () -> Unit {
        val prefs = context.applicationContext.getSharedPreferences(CourseMaterialPrefs, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == CourseTintStrengthKey) {
                courseTintStrengthState.floatValue = p.getFloat(key, 0.5f).coerceIn(0f, 1f)
            }
            if (key == CourseBlurScaleKey) {
                courseBlurScaleState.floatValue = p.getFloat(key, 1f).coerceIn(0f, 2f)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}
