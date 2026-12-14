package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleScreenViewModel
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator

/** Commits only adjustments; the calling detailed-settings page retains its other drafts. */
class ScheduleAdjustmentsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        enableEdgeToEdge()
        val scheduleId = intent.getIntExtra(ScheduleIdExtra, -1)
        if (scheduleId <= 0) { finish(); return }
        setContent {
            val app = application
            val viewModel: ScheduleScreenViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = ScheduleScreenViewModel.Factory(app, app.scheduleData.repository, (app as ApplicationScopeOwner).applicationScope)
            )
            val state by viewModel.allSchedulesState.collectAsStateWithLifecycle()
            val commit by viewModel.adjustmentCommit.collectAsStateWithLifecycle()
            val storedConfig = state.allConfigs.firstOrNull { it.id == scheduleId }
            CourseScheduleTheme(config = state.config) {
                if (storedConfig == null || !state.loaded) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val initialStored = remember(scheduleId) { storedConfig.scheduleAdjustmentsJson }
                    val original = intent.getStringExtra(ArrangementsExtra) ?: initialStored
                    val saved = commit.savedJson ?: initialStored
                    val entries = remember(saved) { decodeScheduleAdjustments(saved) }
                    val draftState = remember(state, storedConfig, saved) {
                        state.copy(
                            config = storedConfig.copy(
                                totalWeeks = intent.getIntExtra(TotalWeeksExtra, storedConfig.totalWeeks),
                                currentWeek = intent.getIntExtra(CurrentWeekExtra, storedConfig.currentWeek),
                                autoCurrentWeek = intent.getBooleanExtra(AutoWeekExtra, storedConfig.autoCurrentWeek),
                                termStartDate = if (intent.hasExtra(TermStartExtra))
                                    intent.getStringExtra(TermStartExtra)?.ifBlank { null }
                                else storedConfig.termStartDate,
                                scheduleAdjustmentsJson = saved,
                            ),
                            courses = state.allCourses.filter { it.scheduleId == scheduleId },
                            periods = state.allPeriods.filter { it.scheduleId == scheduleId }
                        )
                    }
                    SideEffect {
                        if (commit.savedJson != null) {
                            setResult(Activity.RESULT_OK, Intent()
                                .putExtra(ScheduleIdExtra, scheduleId)
                                .putExtra(OriginalArrangementsExtra, original)
                                .putExtra(SavedExtra, true)
                                .putExtra(ArrangementsExtra, saved))
                        }
                    }
                    ScheduleAdjustmentsScreen(draftState, entries, saving = commit.saving, onDismiss = ::finish,
                        onSave = { expected, updated ->
                            viewModel.commitAdjustments(scheduleId, encodeScheduleAdjustments(expected),
                                encodeScheduleAdjustments(updated))
                        })
                }
            }
        }
    }

    companion object {
        internal const val ArrangementsExtra = "schedule_adjustments_draft"
        internal const val ScheduleIdExtra = "schedule_id"
        internal const val OriginalArrangementsExtra = "original_schedule_adjustments"
        internal const val SavedExtra = "schedule_adjustments_saved"
        private const val TotalWeeksExtra = "total_weeks"
        private const val CurrentWeekExtra = "current_week"
        private const val AutoWeekExtra = "auto_current_week"
        private const val TermStartExtra = "term_start_date"

        internal fun intent(context: Context, config: ScheduleConfigEntity, draft: String): Intent =
            Intent(context, ScheduleAdjustmentsActivity::class.java)
                .putExtra(ScheduleIdExtra, config.id)
                .putExtra(TotalWeeksExtra, config.totalWeeks)
                .putExtra(CurrentWeekExtra, config.currentWeek)
                .putExtra(AutoWeekExtra, config.autoCurrentWeek)
                .putExtra(TermStartExtra, config.termStartDate.orEmpty())
                .putExtra(ArrangementsExtra, draft)
    }
}
