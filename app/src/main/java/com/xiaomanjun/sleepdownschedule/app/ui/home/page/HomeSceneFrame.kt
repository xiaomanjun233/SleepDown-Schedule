package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePageMotion
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomePickerFrames
import com.xiaomanjun.sleepdownschedule.app.ui.home.scene.HomeWindowGeometry
import com.xiaomanjun.sleepdownschedule.core.wallpaper.HomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.wallpaper.WallpaperPixels
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.ScheduleOverlapController
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import java.time.LocalDate

/** Named inputs that invalidate the captured Home frame. Overlay motion itself is deliberately absent. */
internal data class HomeFrameKeyInputs(
    val frozen: Boolean,
    val homeWindow: HomeWindowGeometry,
    val contentWidth: Dp,
    val parallelPhoneNavigation: Boolean,
    val pickerFrames: HomePickerFrames,
    val visualState: AppState,
    val wallpaperImages: HomeWallpaperImages,
    val homeWallpaperRecordKey: State<WallpaperPixels?>,
    val homeCourseColorSignature: List<String>,
    val homeMode: HomeMode,
    val calendar: HomeCalendar,
    val editingCourseId: Long?,
    val editingCourseIds: Set<Long>,
    val activeHomeAnchoredOverlay: HomeAnchoredOverlayKind?,
    val addButtonHidden: Boolean,
    val motion: HomePageMotion,
    val courseOverlapPreview: ScheduleOverlapController,
    val dayCardHidden: Boolean = false,
)

internal fun buildHomeFrameKeySignature(
    sessionIdentity: Int,
    windowSize: IntSize,
    density: Float,
    fontScale: Float,
    contentWidth: Dp,
    parallelPhoneNavigation: Boolean,
    captureRenderToken: Int,
    configHash: Int,
    coursesHash: Int,
    periodsHash: Int,
    wallpaperRenderKey: Any?,
    hasWallpaperSource: Boolean,
    wallpaperRecordKeyHash: Int?,
    courseColorSignatureHash: Int,
    homeMode: HomeMode,
    displayWeek: Int,
    displayDate: LocalDate,
    editingCourseId: Long?,
    editingCourseIds: Set<Long>,
    activeHomeAnchoredOverlay: HomeAnchoredOverlayKind?,
    addButtonHidden: Boolean,
    overlapAnchorKey: Any?,
    rootMoving: Boolean,
    modeMoving: Boolean,
    dayCardHidden: Boolean,
): String = buildString {
    append(sessionIdentity).append('|')
    append(windowSize).append('|').append(density).append('|')
        .append(fontScale).append('|')
    append(contentWidth).append('|')
    append(parallelPhoneNavigation).append('|')
    append(captureRenderToken).append('|')
    append(configHash).append('|')
    append(coursesHash).append('|')
    append(periodsHash).append('|')
    append(wallpaperRenderKey).append('|')
    append(hasWallpaperSource).append('|')
    // The drawable becomes recordable after its source bitmap is first presented.
    // Re-capture the home scene then; the bitmap selection may be unchanged.
    append(wallpaperRecordKeyHash).append('|')
    append(courseColorSignatureHash).append('|')
    append(homeMode).append('|').append(displayWeek).append('|').append(displayDate)
        .append('|').append(editingCourseId)
        .append('|').append(editingCourseIds.sorted())
        .append('|').append(activeHomeAnchoredOverlay)
        .append('|').append(addButtonHidden)
        .append('|').append(overlapAnchorKey)
        .append('|').append(rootMoving).append('|').append(modeMoving)
    // Menus are sibling consumers outside this recorder. Hiding the source menu during
    // handoff changes no Home pixels and must not recapture the scene during Opening.
    if (dayCardHidden) append("|day-card-hidden")
}

/** Changes that invalidate the captured page. An overlay's own animation is deliberately absent. */
@Composable
internal fun rememberHomeFrameKey(inputs: HomeFrameKeyInputs): String {
    val homeDisplayWeek = inputs.calendar.week
    val homeDisplayDate = inputs.calendar.date
    val density = LocalDensity.current
    val homeBackgroundSession = remember(inputs.frozen) { Any() }
    return remember(
        homeBackgroundSession,
        inputs.homeWindow.size,
        density.density,
        density.fontScale,
        inputs.pickerFrames.captureRenderToken,
        inputs.visualState.config,
        inputs.visualState.courses,
        inputs.visualState.periods,
        inputs.wallpaperImages.renderKey,
        inputs.wallpaperImages.source,
        inputs.homeWallpaperRecordKey.value,
        inputs.homeCourseColorSignature,
        inputs.homeMode,
        homeDisplayWeek,
        homeDisplayDate,
        inputs.editingCourseId,
        inputs.editingCourseIds,
        inputs.activeHomeAnchoredOverlay,
        inputs.addButtonHidden,
        inputs.motion.root.moving,
        inputs.motion.mode.moving,
        inputs.courseOverlapPreview.session,
        inputs.contentWidth,
        inputs.parallelPhoneNavigation,
        inputs.dayCardHidden,
    ) {
        buildHomeFrameKeySignature(
            sessionIdentity = System.identityHashCode(homeBackgroundSession),
            windowSize = inputs.homeWindow.size,
            density = density.density,
            fontScale = density.fontScale,
            contentWidth = inputs.contentWidth,
            parallelPhoneNavigation = inputs.parallelPhoneNavigation,
            captureRenderToken = inputs.pickerFrames.captureRenderToken,
            configHash = inputs.visualState.config.hashCode(),
            coursesHash = inputs.visualState.courses.hashCode(),
            periodsHash = inputs.visualState.periods.hashCode(),
            wallpaperRenderKey = inputs.wallpaperImages.renderKey,
            hasWallpaperSource = inputs.wallpaperImages.source != null,
            wallpaperRecordKeyHash = inputs.homeWallpaperRecordKey.value?.hashCode(),
            courseColorSignatureHash = inputs.homeCourseColorSignature.hashCode(),
            homeMode = inputs.homeMode,
            displayWeek = homeDisplayWeek,
            displayDate = homeDisplayDate,
            editingCourseId = inputs.editingCourseId,
            editingCourseIds = inputs.editingCourseIds,
            activeHomeAnchoredOverlay = inputs.activeHomeAnchoredOverlay,
            addButtonHidden = inputs.addButtonHidden,
            overlapAnchorKey = inputs.courseOverlapPreview.session?.anchorKey,
            rootMoving = inputs.motion.root.moving,
            modeMoving = inputs.motion.mode.moving,
            dayCardHidden = inputs.dayCardHidden,
        )
    }
}
