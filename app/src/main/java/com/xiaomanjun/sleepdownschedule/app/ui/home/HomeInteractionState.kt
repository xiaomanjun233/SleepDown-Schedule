package com.xiaomanjun.sleepdownschedule.app.ui.home

import com.xiaomanjun.sleepdownschedule.app.ui.home.course.HomeCourseEditing
import com.xiaomanjun.sleepdownschedule.app.ui.home.menu.HomeMenuState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.shouldUseFrozenHomeMorphBlur
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.CustomizeUiState
import com.xiaomanjun.sleepdownschedule.model.HomeMode

/** A popup can already own input before it has drawn its first frame, and retain its frame during exit. */
internal data class HomeOverlayPresence(
    val menu: HomeAnchoredOverlayKind?,
    val menuActive: Boolean,
    val editorVisible: Boolean,
    val popupRequested: Boolean,
    val popupBackground: Boolean,
    val campusVisible: Boolean,
) {
    private val nonMenuFrame = editorVisible || popupBackground || campusVisible
    val retained = menuActive || nonMenuFrame
    val blocksInput = retained || popupRequested

    fun preserveMotion(landscapeMenu: Boolean) =
        !landscapeMenu || menu == HomeAnchoredOverlayKind.Personalize || nonMenuFrame

    companion object {
        fun read(menu: HomeMenuState, editing: HomeCourseEditing, campusVisible: Boolean) = HomeOverlayPresence(
            menu = menu.request?.kind ?: menu.motion.renderedKind,
            menuActive = menu.request != null || menu.motion.phase != HomeAnchoredOverlayPhase.Idle,
            editorVisible = editing.registry.sessions.any { it.visible },
            popupRequested = editing.shortcuts.request != null || editing.overlap.visible,
            popupBackground = editing.shortcuts.backgroundActive || editing.overlap.backgroundActive,
            campusVisible = campusVisible,
        )
    }
}

/** Only discrete ownership changes enter this snapshot. Drag positions and live hit tests stay in the gesture. */
internal class HomeInteractionState(
    home: Boolean,
    loaded: Boolean,
    mode: HomeMode,
    switching: Boolean,
    paneBusy: Boolean,
    picker: CustomizeUiState,
    overlays: HomeOverlayPresence,
    modal: Boolean,
    copying: Boolean,
    landscapeMenu: Boolean,
    preview: Boolean,
) {
    val preserveOverlayMotion = overlays.preserveMotion(landscapeMenu)
    val freezeBackground = preserveOverlayMotion && !switching &&
        shouldUseFrozenHomeMorphBlur(home, preview, overlays.retained)

    // Keep pointerInput mounted while Campus owns a gesture. Eligibility is checked on the next DOWN.
    val campusGestureMounted = home && loaded
    val weekEditInteractionEnabled = picker is CustomizeUiState.Home
    private val free = !switching && !paneBusy && !overlays.blocksInput && !modal && !copying
    val idle = loaded && free && weekEditInteractionEnabled
    val canUseHomeNavigation = home && idle
    val canSelectWeekAddSlot = canUseHomeNavigation && mode == HomeMode.Week

    // A settled picker can be dismissed by switching panes. Capturing, applying and exit own their frames.
    val canUseSidebar = free && (weekEditInteractionEnabled ||
        picker is CustomizeUiState.ShowingEntryButton || picker is CustomizeUiState.Picker)
}
