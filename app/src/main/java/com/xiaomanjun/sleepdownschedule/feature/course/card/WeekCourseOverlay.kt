package com.xiaomanjun.sleepdownschedule.feature.course.card

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

@Composable
internal fun WeekCourseOverlayCardContent(
    course: CourseEntity, config: ScheduleConfigEntity, muted: Boolean = false, badgeInset: Dp = 0.dp
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = badgeInset)) {
        WeekCourseCardTextContent(course, config, maxWidth, maxHeight, maxWidth, muted,
            adaptiveContrast = false)
    }
}

internal data class WeekEditLandingImpactTransform(
    val translationFactor: Float,
    val scaleX: Float,
    val scaleY: Float
)

internal fun weekEditLandingImpactTransform(progress: Float): WeekEditLandingImpactTransform {
    val safeProgress = progress.coerceIn(0f, 1f)
    fun smooth(value: Float): Float {
        val clamped = value.coerceIn(0f, 1f)
        return clamped * clamped * (3f - 2f * clamped)
    }
    val zScale = when {
        safeProgress <= 0.18f -> 1f - 0.095f * smooth(safeProgress / 0.18f)
        safeProgress <= 0.46f -> 0.905f + 0.155f * smooth((safeProgress - 0.18f) / 0.28f)
        safeProgress <= 0.72f -> 1.060f - 0.080f * smooth((safeProgress - 0.46f) / 0.26f)
        else -> 0.980f + 0.020f * smooth((safeProgress - 0.72f) / 0.28f)
    }
    return WeekEditLandingImpactTransform(
        translationFactor = 0f,
        scaleX = zScale,
        scaleY = zScale
    )
}
