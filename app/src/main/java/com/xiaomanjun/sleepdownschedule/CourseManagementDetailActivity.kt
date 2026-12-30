package com.xiaomanjun.sleepdownschedule

import android.os.Bundle
import android.view.WindowManager
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomanjun.sleepdownschedule.app.state.*
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.core.performance.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.domain.course.*
import com.xiaomanjun.sleepdownschedule.feature.course.management.*
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.CrossActivityTransitionHost
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownSettingsTheme
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme

open class CourseManagementDetailActivity : LocalizedActivity() {
    private var stateHandoffToken: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val courseId = intent.getLongExtra(CourseManagementCourseIdExtra, Long.MIN_VALUE)
        stateHandoffToken = intent.courseManagementInitialStateTokenOrNull()
        val initialState = CourseManagementStateHandoffStore.get(stateHandoffToken)
        setContent {
            val dataOwner = application.scheduleData
            val viewModel: ScheduleViewModel = viewModel(
                factory = ScheduleViewModelFactory(application, dataOwner.repository)
            )
            val liveState by viewModel.state.collectAsStateWithLifecycle()
            val state = stableCourseManagementState(liveState, initialState)
            val group = remember(state.courses, courseId) {
                managedCourseGroupForCourseId(state.courses, courseId)
            }
            CourseScheduleTheme(config = state.config) {
                CourseManagementColorProvider(state) {
                    SleepDownSettingsTheme(settingsVisualConfig(state.config)) {
                        Box(Modifier.fillMaxSize()) {
                            CrossActivityTransitionHost(
                                activity = this@CourseManagementDetailActivity,
                                sourceContent = {
                                    group?.let {
                                        ManagedCourseListCardContent(
                                            group = it,
                                            config = state.config,
                                            periods = state.periods,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            ) { requestClose ->
                                if (group == null) {
                                    DetailActivityScaffold(
                                        title = getString(R.string.course_management_detail),
                                        config = state.config,
                                        onBack = requestClose
                                    ) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(
                                                if (state.loaded) {
                                                    getString(R.string.course_management_changed)
                                                } else {
                                                    getString(R.string.course_management_loading)
                                                },
                                                color = appPanelForegroundColor(state.config).copy(alpha = 0.62f)
                                            )
                                        }
                                    }
                                } else {
                                    CourseManagementDetailPage(
                                        group = group,
                                        state = state,
                                        onBack = requestClose,
                                        onSave = { originals, replacements, done ->
                                            viewModel.saveManagedCourseGroup(originals, replacements, done)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            CourseManagementStateHandoffStore.remove(stateHandoffToken)
        }
        super.onDestroy()
    }
}
