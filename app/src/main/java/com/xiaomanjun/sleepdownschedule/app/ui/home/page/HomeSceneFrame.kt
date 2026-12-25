package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.core.performance.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode

/** Changes that invalidate the captured page. An overlay's own animation is deliberately absent. */
@Composable
internal fun rememberHomeFrameKey(
    frozen: Boolean,
    homeWindow: HomeWindowGeometry,
    contentWidth: Dp,
    parallelPhoneNavigation: Boolean,
    pickerFrames: HomePickerFrames,
    visualState: AppState,
    wallpaperImages: HomeWallpaperImages,
    homeWallpaperRecordKey: State<WallpaperPixels?>,
    homeCourseColorSignature: List<String>,
    homeMode: HomeMode,
    calendar: HomeCalendar,
    editingCourseId: Long?,
    editingCourseIds: Set<Long>,
    activeHomeAnchoredOverlay: HomeAnchoredOverlayKind?,
    addButtonHidden: Boolean,
    motion: HomePageMotion,
    courseOverlapPreview: ScheduleOverlapController
): String {
    val homeDisplayWeek = calendar.week
    val homeDisplayDate = calendar.date
    val density = LocalDensity.current
    val homeBackgroundSession = remember(frozen) { Any() }
    return remember(
        homeBackgroundSession,
        homeWindow.size,
        density.density,
        density.fontScale,
        pickerFrames.captureRenderToken,
        visualState.config,
        visualState.courses,
        visualState.periods,
        wallpaperImages.renderKey,
        wallpaperImages.source,
        homeWallpaperRecordKey.value,
        homeCourseColorSignature,
        homeMode,
        homeDisplayWeek,
        homeDisplayDate,
        editingCourseId,
        editingCourseIds,
        activeHomeAnchoredOverlay,
        addButtonHidden,
        motion.root.moving,
        motion.mode.moving,
        courseOverlapPreview.session,
        contentWidth,
        parallelPhoneNavigation
    ) {
        buildString {
            append(System.identityHashCode(homeBackgroundSession)).append('|')
            append(homeWindow.size).append('|').append(density.density).append('|')
                .append(density.fontScale).append('|')
            append(contentWidth).append('|')
            append(parallelPhoneNavigation).append('|')
            append(pickerFrames.captureRenderToken).append('|')
            append(visualState.config.hashCode()).append('|')
            append(visualState.courses.hashCode()).append('|')
            append(visualState.periods.hashCode()).append('|')
            append(wallpaperImages.renderKey).append('|')
            append(wallpaperImages.source != null).append('|')
            // The drawable becomes recordable after its source bitmap is first presented.
            // Re-capture the home scene then; the bitmap selection may be unchanged.
            append(homeWallpaperRecordKey.value?.hashCode()).append('|')
            append(homeCourseColorSignature.hashCode()).append('|')
            append(homeMode).append('|').append(homeDisplayWeek).append('|').append(homeDisplayDate)
                .append('|').append(editingCourseId)
                .append('|').append(editingCourseIds.sorted())
                .append('|').append(activeHomeAnchoredOverlay)
                .append('|').append(addButtonHidden)
                .append('|').append(courseOverlapPreview.session?.anchorKey)
                .append('|').append(motion.root.moving).append('|').append(motion.mode.moving)
            // Menus are sibling consumers outside this recorder. Hiding the source menu during
            // handoff changes no Home pixels and must not recapture the scene during Opening.
        }
    }
}
