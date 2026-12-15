package com.xiaomanjun.sleepdownschedule.app.ui.home.appearance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.xiaomanjun.sleepdownschedule.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.glass.ui.buildCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardColorKey
import com.xiaomanjun.sleepdownschedule.glass.ui.resolvedCourseCardPalette
import com.xiaomanjun.sleepdownschedule.model.AppState

internal class HomeCourseColors(
    val signature: List<String>,
    val palette: List<Long>,
    val assignments: Map<String, Long>
)

@Composable
internal fun rememberHomeCourseColors(
    visualState: AppState,
    wallpaperImages: HomeWallpaperImages
): HomeCourseColors {
    val homeCourseColorSignature = remember(visualState.config.id, visualState.courses) {
        visualState.courses
            .map(::courseCardColorKey)
            .distinct()
            .sorted()
    }
    val homeCoursePalette = remember(
        visualState.config.courseCardColorMode,
        visualState.config.cardColorArgb,
        visualState.config.courseCardPalette,
        wallpaperImages.representativeColors
    ) {
        resolvedCourseCardPalette(visualState.config, wallpaperImages.representativeColors)
    }
    val homeCourseColorAssignments = remember(
        visualState.config.id,
        visualState.config.courseCardColorMode,
        visualState.config.cardColorArgb,
        visualState.config.courseCardPalette,
        homeCourseColorSignature,
        homeCoursePalette
    ) {
        // Card movement and resizing must not recolor the whole grid.
        // The semantic color-key set changes only when the actual course identities do.
        buildCourseCardColorAssignments(
            visualState.courses,
            homeCoursePalette,
            tonalFamily = visualState.config.courseCardColorMode == CourseCardColorMode.GRADIENT
        )
    }
    return remember(homeCourseColorSignature, homeCoursePalette, homeCourseColorAssignments) {
        HomeCourseColors(homeCourseColorSignature, homeCoursePalette, homeCourseColorAssignments)
    }
}
