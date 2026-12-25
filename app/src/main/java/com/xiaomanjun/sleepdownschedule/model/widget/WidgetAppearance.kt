package com.xiaomanjun.sleepdownschedule.model.widget

import androidx.room.ColumnInfo
import androidx.room.Entity

enum class WidgetAppearanceVariant(val key: String, val displayName: String, val canonicalAspect: Float) {
    COURSES_LARGE("COURSES_LARGE", "今日课程 4×2", 2f),
    COURSES_SQUARE("COURSES_SQUARE", "今日课程 2×2", 1f),
    TODAY_TOMORROW("TODAY_TOMORROW", "今明课程 4×2", 2f),
    WEEK_SCHEDULE("WEEK_SCHEDULE", "周视图 4×3", 4f / 3f),
    TODAY_ASSISTANT("TODAY_ASSISTANT", "AI 助理 4×2", 2f);

    companion object {
        fun fromKey(value: String): WidgetAppearanceVariant =
            entries.firstOrNull { it.key == value } ?: COURSES_LARGE
    }
}

const val WidgetDefaultAppearanceId = 0
const val DefaultWidgetBlurDp = 0f
const val DefaultWidgetBrightness = 1f

@Entity(tableName = "widget_appearances", primaryKeys = ["variant", "appWidgetId"])
data class WidgetAppearanceEntity(
    val variant: String,
    val appWidgetId: Int,
    @ColumnInfo(defaultValue = "0") val enabled: Boolean = false,
    val wallpaperUri: String? = null,
    @ColumnInfo(defaultValue = "0.5") val centerX: Float = 0.5f,
    @ColumnInfo(defaultValue = "0.5") val centerY: Float = 0.5f,
    @ColumnInfo(defaultValue = "1") val scale: Float = 1f,
    val sourceWidth: Int? = null,
    val sourceHeight: Int? = null,
    @ColumnInfo(defaultValue = "0") val blurDp: Float = DefaultWidgetBlurDp,
    @ColumnInfo(defaultValue = "1") val brightness: Float = DefaultWidgetBrightness,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L
) {
    val type: WidgetAppearanceVariant get() = WidgetAppearanceVariant.fromKey(variant)

    fun normalized(): WidgetAppearanceEntity = copy(
        centerX = centerX.coerceIn(0f, 1f),
        centerY = centerY.coerceIn(0f, 1f),
        scale = scale.coerceIn(1f, 6f),
        blurDp = blurDp.coerceIn(0f, 10f),
        brightness = brightness.coerceIn(0.35f, 1f)
    )

    companion object {
        fun defaults(type: WidgetAppearanceVariant, appWidgetId: Int = WidgetDefaultAppearanceId) =
            WidgetAppearanceEntity(type.key, appWidgetId)
    }
}
