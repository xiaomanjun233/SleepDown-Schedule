package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportPage
import com.xiaomanjun.sleepdownschedule.app.ui.openHomeSettingsDetail
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LandscapePageTransition
import com.xiaomanjun.sleepdownschedule.feature.course.management.LandscapeCourseManagementPane
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.home.LocalHomePaneVisible
import com.xiaomanjun.sleepdownschedule.feature.settings.SettingsScreen
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.ui.settings.DetailActivityFloatingOverlayHost
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalDetailActivityFloatingOverlayHost

@Composable
internal fun HomeSecondaryPane(
    navigation: HomePaneNavigation,
    state: AppState,
    viewModel: ScheduleViewModel,
    rootPageStateHolder: SaveableStateHolder,
    backgroundBackdrop: Backdrop,
    importFloatingOverlayHost: DetailActivityFloatingOverlayHost,
    onImported: (Int) -> Unit
) {
    val context = LocalContext.current
    LandscapePageTransition(
        navigation.destination,
        modifier = Modifier.fillMaxSize(),
        onMovingChange = { navigation.moving = it }
    ) { destination ->
        when (destination) {
            HomeSidebarDestination.Courses -> LandscapeCourseManagementPane(
                visible = LocalHomePaneVisible.current.value,
                state = state, onSave = viewModel::saveManagedCourseGroup,
                onDelete = { viewModel.deleteManagedCourses(state.config.id, it) },
                onExitHandlerChange = { navigation.courseExitHandler = it }
            )
            HomeSidebarDestination.EduImport -> CompositionLocalProvider(
                LocalDetailActivityFloatingOverlayHost provides importFloatingOverlayHost
            ) {
                rootPageStateHolder.SaveableStateProvider("unified-import") {
                    UnifiedImportPage(
                        state = state,
                        viewModel = viewModel,
                        form = navigation.importForm,
                        embedded = true,
                        active = navigation.activeDestination == destination,
                        onBack = { navigation.requestExit(navigation::showHome) },
                        onImported = onImported
                    )
                }
            }
            else -> rootPageStateHolder.SaveableStateProvider("settings") {
                SettingsScreen(
                    active = navigation.activeDestination == destination,
                    onExitStateChange = { navigation.settingsExit = it },
                    state = state,
                    backdrop = backgroundBackdrop,
                    onPageChange = { context.openHomeSettingsDetail(it, state.config.id) },
                    onSave = { _, _ -> viewModel.refreshNotificationsAfterSave() },
                    onSaveAdjustments = viewModel::commitScheduleAdjustments,
                    onUpdateConfig = viewModel::saveNotificationSettings,
                    onUpdateGeneralConfig = viewModel::saveGeneralSettings,
                    onUpdateHomeChromeBlurScale = viewModel::saveHomeChromeBlurScale,
                    onPreviewLiveUpdate = viewModel::previewLiveUpdate
                )
            }
        }
    }
}
