package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.CourseManagementActivity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.ui.home.navigation.HomePaneNavigation
import com.xiaomanjun.sleepdownschedule.app.ui.unifiedImportIntent
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.layout.HomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.feature.course.management.putCourseManagementInitialState
import com.xiaomanjun.sleepdownschedule.feature.experimental.colorosui.ColorOsCourseManagementActivity
import com.xiaomanjun.sleepdownschedule.feature.home.HomeSidebarDestination
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId

internal class HomeMenuActions(
    val overflow: List<AddMenuAction>,
    val openCourses: () -> Unit
)

/** Menu lists outlive recompositions. Launch with the latest context, schedule and pane state. */
@Composable
internal fun rememberHomeMenuActions(
    currentSchedule: State<AppState>,
    homeAdaptiveMetrics: HomeAdaptiveMetrics,
    panes: HomePaneNavigation,
    requests: HomeMenuRequests,
    latestOpenHomeActivityDestination: State<(TransitionRouteId, Intent) -> Unit>,
    parallelPhoneNavigation: Boolean,
    glowSystemMenus: Boolean,
    colorOsOverflowActions: MutableState<List<AddMenuAction>>,
    openUnifiedImportPage: () -> Unit
): HomeMenuActions {
    val context = LocalContext.current
    val state by currentSchedule
    val latestOpenCourseManagement = rememberUpdatedState<() -> Unit> {
        if (homeAdaptiveMetrics.isTabletLandscape) {
            panes.requestExit { panes.showPane(HomeSidebarDestination.Courses) }
        } else {
            latestOpenHomeActivityDestination.value(
                TransitionRouteId.HomeToCourseManagement,
                Intent(context, CourseManagementActivity::class.java)
                    .putCourseManagementInitialState(state)
            )
        }
    }
    val latestOpenImport = rememberUpdatedState<() -> Unit> {
        if (homeAdaptiveMetrics.isLargeScreen) {
            openUnifiedImportPage()
        } else {
            latestOpenHomeActivityDestination.value(TransitionRouteId.HomeToEduImport, unifiedImportIntent(context))
        }
    }
    val homeAddActions = remember(requests) {
        listOf(
            AddMenuAction(R.drawable.ic_ai_import, "导入课表") {
                latestOpenImport.value()
            },
            AddMenuAction(R.drawable.ic_courses, "课程管理") {
                latestOpenCourseManagement.value()
            },
            AddMenuAction(R.drawable.ic_material_event, "跳转周数") {
                requests.jumpWeek()
            },
            AddMenuAction(R.drawable.ic_settings, "课表设置") {
                requests.quickSettings()
            },
            AddMenuAction(R.drawable.ic_schedule_layers, "多课表管理") {
                requests.scheduleManager()
            }
        )
    }

    val latestNativeCourseManagement = rememberUpdatedState<() -> Unit> {
        val activity = context.findActivity()
        if (activity != null && !activity.isFinishing) {
            // NativeOverflowMenu invokes this only after COUI has finished retracting its window.
            ActivityTransitionCoordinator.openImmediate(activity, TransitionRouteId.HomeMenuToCourseManagement,
                Intent(context, ColorOsCourseManagementActivity::class.java)
                    .putCourseManagementInitialState(state))
        }
    }
    val nativeOverflowActions = remember(homeAddActions) {
        listOf(AddMenuAction(R.drawable.ic_courses, "课程管理") { latestNativeCourseManagement.value() }) +
            homeAddActions.takeLast(3)
    }
    val legacyOverflowActions = remember(homeAddActions, parallelPhoneNavigation) {
        if (parallelPhoneNavigation) homeAddActions.drop(1) else homeAddActions
    }
    SideEffect {
        colorOsOverflowActions.value = if (glowSystemMenus && !parallelPhoneNavigation) homeAddActions else nativeOverflowActions
    }
    return remember(legacyOverflowActions) {
        HomeMenuActions(legacyOverflowActions) { latestOpenCourseManagement.value() }
    }
}
