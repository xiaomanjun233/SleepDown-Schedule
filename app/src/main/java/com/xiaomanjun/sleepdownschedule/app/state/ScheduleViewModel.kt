package com.xiaomanjun.sleepdownschedule.app.state

import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentScheduleActions
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentScheduleProfileOps
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentSettingPlanExecutor
import com.xiaomanjun.sleepdownschedule.feature.importing.ScheduleImportActions
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdatePreviewActions
import com.xiaomanjun.sleepdownschedule.feature.schedule.CourseMutationActions
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveOwner
import com.xiaomanjun.sleepdownschedule.feature.schedule.PersonalizationSaveOwner
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleActions
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleRefreshOwner
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.AutoUpdateSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectsSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.toAutoUpdateSlice
import com.xiaomanjun.sleepdownschedule.model.toGeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import com.xiaomanjun.sleepdownschedule.model.toVisualEffectsSlice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * UI entry-point ViewModel that exposes reactive timetable state and delegates business commands
 * to dedicated feature-level action coordinators.
 */
class ScheduleViewModel(
    private val app: Application,
    private val repository: ScheduleRepository
) : AndroidViewModel(app) {
    val state: StateFlow<AppState> = repository.state.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppState()
    )
    val allSchedulesState: StateFlow<AppState> = repository.allSchedulesState.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppState()
    )
    val themeSlice: StateFlow<AppThemeSlice> = state
        .map { it.config.toThemeSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppThemeSlice())
    val generalSettingsSlice: StateFlow<GeneralSettingsSlice> = state
        .map { it.config.toGeneralSettingsSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GeneralSettingsSlice())
    val visualEffectsSlice: StateFlow<VisualEffectsSettingsSlice> = state
        .map { it.config.toVisualEffectsSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VisualEffectsSettingsSlice())
    val autoUpdateSlice: StateFlow<AutoUpdateSettingsSlice> = state
        .map { it.config.toAutoUpdateSlice() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoUpdateSettingsSlice())
    val scheduleProfiles: StateFlow<List<ScheduleProfileEntity>> = repository.scheduleProfiles
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val mutableSnackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = mutableSnackbar.asStateFlow()

    private val refreshCoordinator = (app as ScheduleRefreshOwner).scheduleRefresh
    private val globalSettingsSaver = (app as GlobalSettingsSaveOwner).globalSettingsSaver
    private val personalizationSaver = (app as PersonalizationSaveOwner).personalizationSaver

    private val courseActions = CourseMutationActions(
        repository = repository,
        scope = viewModelScope,
        requestRefresh = refreshCoordinator::request,
        onMessage = { mutableSnackbar.value = it },
        resources = app.resources,
    )
    private val scheduleActions = ScheduleActions(
        app, repository, viewModelScope, refreshCoordinator::request,
        onMessage = { mutableSnackbar.value = it },
    )
    private val agentScheduleActions = AgentScheduleActions(
        repository = repository,
        profileOps = object : AgentScheduleProfileOps {
            override suspend fun createScheduleProfile(
                name: String,
                activate: Boolean,
                verify: suspend (Int) -> Unit,
            ): Int = scheduleActions.createScheduleProfile(name, activate, verify)

            override suspend fun activateScheduleProfile(
                scheduleId: Int,
                verify: suspend () -> Unit,
            ) = scheduleActions.activateScheduleProfile(scheduleId, verify)

            override suspend fun deleteScheduleProfile(
                scheduleId: Int,
                verify: suspend () -> Unit,
            ) = scheduleActions.deleteScheduleProfile(scheduleId, verify)
        },
        scope = viewModelScope,
        requestRefresh = refreshCoordinator::request,
        onMessage = { mutableSnackbar.value = it },
    )
    private val agentSettingPlans = AgentSettingPlanExecutor(
        app = app,
        repository = repository,
        scope = viewModelScope,
        requestRefresh = refreshCoordinator::request,
        onGlobalSettingsCommitted = globalSettingsSaver::clearOverriddenFields,
    )
    private val importActions = ScheduleImportActions(
        context = app,
        repository = repository,
        scope = viewModelScope,
        requestRefresh = refreshCoordinator::request,
        onMessage = { mutableSnackbar.value = it },
    )
    private val liveUpdatePreview = LiveUpdatePreviewActions(
        context = app,
        scope = viewModelScope,
        onMessage = { mutableSnackbar.value = it },
    )

    init {
        viewModelScope.launch {
            refreshCoordinator.failures.collect { error ->
                mutableSnackbar.value = error.message ?: app.getString(R.string.home_refresh_failed_retry)
            }
        }
        viewModelScope.launch {
            globalSettingsSaver.failures.collect { error ->
                mutableSnackbar.value = error.message ?: app.getString(R.string.home_settings_save_failed_retry)
            }
        }
        viewModelScope.launch {
            personalizationSaver.failures.collect { error ->
                mutableSnackbar.value = error.message ?: app.getString(R.string.home_personalization_save_failed_retry)
            }
        }
        viewModelScope.launch {
            repository.ensureDefaults()
            refreshCoordinator.request()
        }
    }

    fun addCourse(course: CourseEntity) = courseActions.addCourse(course)

    fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int, onResult: (Boolean) -> Unit) =
        courseActions.addCourses(courses, expectedScheduleId, onResult)

    fun copyCourses(courses: List<CourseEntity>, onResult: (Boolean) -> Unit) =
        courseActions.copyCourses(courses, onResult)

    fun applyCourseEdit(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int?,
        destinationWeek: Int?,
        onFinished: (Boolean) -> Unit,
    ) = courseActions.applyCourseEdit(originals, edited, sourceWeek, destinationWeek, onFinished)

    fun replaceCourseGroupAndThen(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onSuccess: () -> Unit,
    ) = courseActions.replaceCourseGroupAndThen(originals, replacements, onSuccess)

    fun saveManagedCourseGroup(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onFinished: (Boolean) -> Unit,
    ) = courseActions.saveManagedCourseGroup(originals, replacements, onFinished)

    fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        courseActions.updateCourseSingleWeek(original, edited, targetWeek)

    fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) =
        courseActions.updateRelatedCourses(original, edited)

    fun deleteCourse(course: CourseEntity) = courseActions.deleteCourse(course)

    fun deleteCourses(courses: List<CourseEntity>, onFailure: (() -> Unit)? = null) =
        courseActions.deleteCourses(courses, onFailure)

    fun deleteCoursesAndThen(courses: List<CourseEntity>, onSuccess: () -> Unit) =
        courseActions.deleteCoursesAndThen(courses, onSuccess)

    suspend fun deleteManagedCourses(scheduleId: Int, courses: List<CourseEntity>) =
        courseActions.deleteManagedCourses(scheduleId, courses)

    fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int, onFailure: (() -> Unit)? = null) =
        courseActions.deleteCoursesSingleWeek(courses, targetWeek, onFailure)

    fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        courseActions.deleteCourseSingleWeek(course, targetWeek)

    fun executeAgentPlan(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {},
    ) = agentScheduleActions.executeAgentPlan(actions, onResult)

    fun executeAgentSettingPlan(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {},
    ) = agentSettingPlans.execute(actions, onResult)

    fun importDraft(
        draft: ImportDraft,
        createNewSchedule: Boolean = false,
        expectedScheduleId: Int,
        expectedTargetVersion: String? = null,
        replaceNonCourseItems: Boolean = false,
        historySource: String = getApplication<Application>().getString(R.string.import_history_default_source),
        onFailure: ((Throwable) -> Unit)? = null,
        onDone: (Int) -> Unit,
    ) = importActions.importDraft(
        draft = draft,
        createNewSchedule = createNewSchedule,
        expectedScheduleId = expectedScheduleId,
        expectedTargetVersion = expectedTargetVersion,
        replaceNonCourseItems = replaceNonCourseItems,
        historySource = historySource,
        onFailure = onFailure,
        onDone = onDone,
    )

    fun saveConfig(config: ScheduleConfigEntity, periods: List<PeriodEntity>) = viewModelScope.launch {
        repository.saveConfig(config, periods)
        refreshCoordinator.request()
    }

    internal fun saveQuickSettings(
        before: QuickScheduleDraft,
        edited: QuickScheduleDraft,
        finish: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val error = try {
                repository.saveQuickSettings(before, edited)
                refreshCoordinator.request()
                null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                failure.message ?: getApplication<Application>().getString(R.string.home_schedule_save_failed_retry)
            }
            finish(error)
        }
    }

    fun savePersonalization(config: ScheduleConfigEntity) {
        personalizationSaver.enqueue(config)
    }

    fun savePersonalizationAndFinish(config: ScheduleConfigEntity, finish: () -> Unit) =
        viewModelScope.launch {
            try {
                personalizationSaver.saveAndFlush(config)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w("ScheduleViewModel", "Personalization exit save failed", error)
                mutableSnackbar.value = error.message ?: getApplication<Application>().getString(R.string.home_personalization_save_failed_retry)
            }
            finish()
        }

    fun saveGeneralSettings(config: ScheduleConfigEntity) {
        globalSettingsSaver.enqueueGeneral(config, baseline = state.value.config)
    }

    fun saveGeneralSettings(slice: GeneralSettingsSlice) {
        val baseline = state.value.config
        globalSettingsSaver.enqueueGeneral(baseline.applying(slice), baseline = baseline)
    }

    fun saveAutoCheckUpdates(enabled: Boolean) {
        val baseline = state.value.config
        globalSettingsSaver.enqueueGeneral(baseline.copy(autoCheckUpdates = enabled), baseline = baseline)
    }

    fun saveHomeChromeBlurScale(value: Float) {
        globalSettingsSaver.enqueueHomeChromeBlurScale(value)
    }

    fun saveNotificationSettings(config: ScheduleConfigEntity) {
        globalSettingsSaver.enqueueNotification(config, baseline = state.value.config)
    }

    internal suspend fun createSchedule() = scheduleActions.createScheduleProfile(
        getApplication<Application>().getString(R.string.home_new_schedule_name),
        activate = false
    )

    internal suspend fun activateSchedule(scheduleId: Int) = scheduleActions.activateScheduleProfile(scheduleId)

    fun renameSchedule(scheduleId: Int, name: String) = scheduleActions.renameSchedule(scheduleId, name)

    internal suspend fun deleteSchedule(scheduleId: Int) = scheduleActions.deleteScheduleProfile(scheduleId)

    fun openAgentPage(onResult: (AgentPlanExecutionResult) -> Unit, open: (AppState) -> Unit) =
        agentScheduleActions.openAgentPage(onResult, open)

    fun createScheduleFromAgent(name: String, onResult: (AgentPlanExecutionResult) -> Unit) =
        agentScheduleActions.createScheduleFromAgent(name, onResult)

    fun activateScheduleFromAgent(scheduleId: Int, onResult: (AgentPlanExecutionResult) -> Unit) =
        agentScheduleActions.activateScheduleFromAgent(scheduleId, onResult)

    fun deleteScheduleFromAgent(scheduleId: Int, onResult: (AgentPlanExecutionResult) -> Unit) =
        agentScheduleActions.deleteScheduleFromAgent(scheduleId, onResult)

    fun saveScheduleAdjustments(
        scheduleId: Int,
        original: String,
        updated: String,
        onSuccess: (() -> Unit)? = null,
        onFailure: (() -> Unit)? = null,
    ) = scheduleActions.saveScheduleAdjustments(scheduleId, original, updated, onSuccess, onFailure)

    internal suspend fun commitScheduleAdjustments(scheduleId: Int, original: String, updated: String) {
        viewModelScope.async {
            scheduleActions.commitScheduleAdjustments(scheduleId, original, updated)
        }.await()
    }

    fun clearSnackbar() {
        mutableSnackbar.value = null
    }

    /** Previews the draft settings so the result proves the current switches, not the saved ones. */
    fun previewLiveUpdate(config: ScheduleConfigEntity) = liveUpdatePreview.preview(config)

    fun refreshNotifications() {
        refreshCoordinator.request()
    }

    fun refreshNotificationsAfterSave() = refreshCoordinator.request()
}

class ScheduleViewModelFactory(
    private val app: Application,
    private val repository: ScheduleRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
        ScheduleViewModel(app, repository) as T
}
