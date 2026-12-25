package com.xiaomanjun.sleepdownschedule.app.ui.home.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.app.ui.UnifiedImportFormState
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.feature.settings.TabletSettingsExitState

@Composable
internal fun rememberHomePaneNavigation(): HomePaneNavigation {
    val destination = rememberSaveable { mutableStateOf(HomeSidebarDestination.Settings) }
    val form: UnifiedImportFormState = viewModel(key = "home-unified-import")
    return remember(destination, form) { HomePaneNavigation(destination, form) }
}

/** Retained panes keep their destination, but only the foreground pane can intercept navigation. */
internal class HomePaneNavigation(
    selected: MutableState<HomeSidebarDestination>,
    val importForm: UnifiedImportFormState
) {
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var destination by selected
        private set
    var moving by mutableStateOf(false)
    var settingsExit by mutableStateOf<TabletSettingsExitState?>(null)
    var courseExitHandler: ((() -> Unit) -> Unit)? = null

    val activeDestination get() = destination.takeIf { screen is Screen.Config }
    val interceptsBack by derivedStateOf {
        when (activeDestination) {
            HomeSidebarDestination.EduImport -> true
            HomeSidebarDestination.Settings -> settingsExit?.interceptsBack == true
            else -> false
        }
    }
    val busy get() = moving || settingsExit?.awaitingDecision == true || importForm.submitting

    fun showHome() {
        settingsExit?.cancel()
        screen = Screen.Home
    }

    fun showPane(page: HomeSidebarDestination) {
        if (page != destination) settingsExit?.cancel()
        destination = page
        screen = Screen.Config
    }

    fun requestExit(action: () -> Unit) {
        when (activeDestination) {
            HomeSidebarDestination.EduImport -> if (!importForm.submitting) action()
            HomeSidebarDestination.Courses -> courseExitHandler?.invoke(action) ?: action()
            HomeSidebarDestination.Settings -> settingsExit?.request(onApproved = action) ?: action()
            else -> action()
        }
    }

    fun onBack(finishActivity: () -> Unit) {
        when (activeDestination) {
            HomeSidebarDestination.EduImport -> requestExit(::showHome)
            HomeSidebarDestination.Settings -> requestExit(finishActivity)
            else -> Unit
        }
    }
}
