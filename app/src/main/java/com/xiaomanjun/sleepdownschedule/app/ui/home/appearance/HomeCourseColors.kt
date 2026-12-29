package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.glass.ui.buildCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardColorKey
import com.xiaomanjun.sleepdownschedule.glass.ui.resolvedCourseCardPalette
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

internal class HomeCourseColors(
    val signature: List<String>,
    val palette: List<Long>,
    val assignments: Map<String, Long>
)

@Composable
internal fun rememberHomeCourseColors(
    config: ScheduleConfigEntity,
    courses: List<CourseEntity>,
    representativeColors: List<Long>
): HomeCourseColors {
    val homeCourseColorSignature = remember(config.id, courses) {
        courses
            .map(::courseCardColorKey)
            .distinct()
            .sorted()
    }
    val homeCoursePalette = remember(
        config.courseCardColorMode,
        config.cardColorArgb,
        config.courseCardPalette,
        representativeColors
    ) {
        resolvedCourseCardPalette(config, representativeColors)
    }
    val homeCourseColorAssignments = remember(
        config.id,
        config.courseCardColorMode,
        config.cardColorArgb,
        config.courseCardPalette,
        homeCourseColorSignature,
        homeCoursePalette
    ) {
        // Card movement and resizing must not recolor the whole grid.
        // The semantic color-key set changes only when the actual course identities do.
        buildCourseCardColorAssignments(
            courses,
            homeCoursePalette,
            tonalFamily = config.courseCardColorMode == CourseCardColorMode.GRADIENT
        )
    }
    return remember(homeCourseColorSignature, homeCoursePalette, homeCourseColorAssignments) {
        HomeCourseColors(homeCourseColorSignature, homeCoursePalette, homeCourseColorAssignments)
    }
}
