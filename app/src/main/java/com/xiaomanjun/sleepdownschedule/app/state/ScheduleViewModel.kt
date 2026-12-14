package com.xiaomanjun.sleepdownschedule.app.state

import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentSettingPlanExecutor
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportHistoryStore
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.feature.schedule.*
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val themeConfig: StateFlow<ScheduleConfigEntity> = state
        .map { it.config }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), defaultConfig())
    private val mutableSnackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = mutableSnackbar.asStateFlow()
    // Each schedule keeps one complete pending personalization snapshot. The signal is conflated,
    // while the map preserves the latest snapshot for every schedule, so rapid edits never replay
    // obsolete states or drop another field changed between two database writes.
    private val personalizationSaveSignal = Channel<Unit>(Channel.CONFLATED)
    private val personalizationSaveLock = Any()
    private val pendingPersonalizationSnapshots = linkedMapOf<Int, ScheduleConfigEntity>()
    private val refreshCoordinator = ScheduleRefreshCoordinator(
        scope = viewModelScope,
        refresh = { refreshScheduleSurfaces(app, repository) },
        onFailure = { error ->
            Log.w("ScheduleViewModel", "Schedule surface refresh failed", error)
            mutableSnackbar.value = error.message ?: "系统课表界面刷新失败，请稍后重试"
        }
    )

    private val scheduleActions = ScheduleActions(
        app, repository, viewModelScope, refreshCoordinator::request,
        onMessage = { mutableSnackbar.value = it }
    )

    private val agentSettingPlans = AgentSettingPlanExecutor(
        app = app,
        repository = repository,
        scope = viewModelScope,
        requestRefresh = refreshCoordinator::request
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaults()
            refreshCoordinator.refreshNow()
        }
        viewModelScope.launch {
            for (ignored in personalizationSaveSignal) {
                while (true) {
                    val batch = synchronized(personalizationSaveLock) {
                        if (pendingPersonalizationSnapshots.isEmpty()) {
                            emptyList()
                        } else {
                            pendingPersonalizationSnapshots.values.toList().also {
                                pendingPersonalizationSnapshots.clear()
                            }
                        }
                    }
                    if (batch.isEmpty()) break
                    batch.forEach { snapshot ->
                        try {
                            if (repository.savePersonalizationSnapshot(snapshot)) {
                                cleanupScheduleWallpaperFiles()
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Throwable) {
                            Log.w("ScheduleViewModel", "Personalization save failed", error)
                            mutableSnackbar.value = error.message ?: "个性化设置保存失败，请重试"
                        }
                    }
                }
            }
        }
    }

    fun addCourse(course: CourseEntity) = launchCourseMutation {
        repository.addCourse(course)
    }

    fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int, onResult: (Boolean) -> Unit) = launchCourseMutation(
        onSuccess = { onResult(true) }, onFailure = { onResult(false) }
    ) {
        repository.addCourses(courses, expectedScheduleId)
    }

    fun copyCourses(courses: List<CourseEntity>, onResult: (Boolean) -> Unit) =
        launchCourseMutation(onSuccess = { onResult(true) }, onFailure = { onResult(false) }) {
            repository.copyCourses(courses)
        }

    fun applyCourseEdit(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int?,
        destinationWeek: Int?,
        onFinished: (Boolean) -> Unit
    ) = launchCourseMutation(
        successMessage = if (sourceWeek == null) "课程已更新" else null,
        onSuccess = { onFinished(true) }, onFailure = { onFinished(false) }
    ) {
        when {
            sourceWeek != null -> repository.updateCourseGroupSingleWeek(
                originals, edited, sourceWeek, requireNotNull(destinationWeek)
            )
            originals.size == 1 && edited.size == 1 -> repository.updateCourse(originals.single(), edited.single())
            else -> repository.replaceCourseGroup(originals, edited)
        }
    }

    fun replaceCourseGroupAndThen(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onSuccess: () -> Unit
    ) = launchCourseMutation("课程已更新", onSuccess) {
        repository.replaceCourseGroup(originals, replacements)
    }

    fun saveManagedCourseGroup(
        originals: List<CourseEntity>,
        replacements: List<CourseEntity>,
        onFinished: (Boolean) -> Unit
    ) = launchCourseMutation(
        successMessage = if (replacements.isEmpty()) "课程已删除" else "课程已更新",
        onSuccess = { onFinished(true) }, onFailure = { onFinished(false) }
    ) {
        val originalById = originals.associateBy(CourseEntity::id)
        val deletionOnly = replacements.size < originals.size &&
            replacements.all { originalById[it.id]?.originalArrangement() == it }
        if (deletionOnly) {
            repository.deleteManagedCourses(
                originals.first().scheduleId, originals, replacements.mapTo(hashSetOf(), CourseEntity::id),
            )
        } else if (replacements.isEmpty()) repository.deleteCourses(originals)
        else repository.replaceCourseGroup(originals, replacements)
    }

    fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        launchCourseMutation {
        repository.updateCourseSingleWeek(original, edited, targetWeek)
    }

    fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) =
        launchCourseMutation("课程已更新") {
        repository.updateRelatedCourses(original, edited)
    }

    fun deleteCourse(course: CourseEntity) = launchCourseMutation("课程已删除") {
        repository.deleteCourse(course)
    }

    fun deleteCourses(courses: List<CourseEntity>, onFailure: (() -> Unit)? = null) =
        launchCourseMutation("课程已删除", onFailure = onFailure) {
        repository.deleteCourses(courses)
    }

    fun deleteCoursesAndThen(courses: List<CourseEntity>, onSuccess: () -> Unit) =
        launchCourseMutation("课程已删除", onSuccess) {
            repository.deleteCourses(courses)
        }

    suspend fun deleteManagedCourses(scheduleId: Int, courses: List<CourseEntity>) {
        repository.deleteManagedCourses(scheduleId, courses)
        refreshCoordinator.request()
    }

    fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int, onFailure: (() -> Unit)? = null) =
        launchCourseMutation("课程已删除", onFailure = onFailure) {
            repository.deleteCoursesSingleWeek(courses, targetWeek)
        }

    fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        launchCourseMutation("课程已删除") {
        repository.deleteCourseSingleWeek(course, targetWeek)
    }

    private fun launchCourseMutation(
        successMessage: String? = null,
        onSuccess: (() -> Unit)? = null,
        onFailure: (() -> Unit)? = null,
        mutation: suspend () -> Unit
    ) = viewModelScope.launch {
        try {
            mutation()
            refreshCoordinator.request()
            successMessage?.let { mutableSnackbar.value = it }
            onSuccess?.invoke()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.w("ScheduleViewModel", "Course mutation rejected", error)
            mutableSnackbar.value = error.message ?: "课程操作失败，请重试"
            onFailure?.invoke()
        }
    }

    fun executeAgentPlan(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {}
    ) = viewModelScope.launch {
        val result = repository.executeAgentPlan(AgentPlan(actions))
        if (result.success) refreshCoordinator.request()
        mutableSnackbar.value = result.message
        onResult(result)
    }

    fun executeAgentSettingPlan(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {}
    ) = agentSettingPlans.execute(actions, onResult)

    fun importDraft(
        draft: ImportDraft,
        createNewSchedule: Boolean = false,
        expectedScheduleId: Int,
        historySource: String = "常规导入",
        onFailure: ((Throwable) -> Unit)? = null,
        onDone: (Int) -> Unit
    ) = viewModelScope.launch {
        try {
            val scheduleId = repository.importDraft(draft, createNewSchedule, expectedScheduleId)
            val historySaved = draft.source != ImportDraftSource.STANDARD || withContext(Dispatchers.IO) {
                runCatching {
                    AiImportHistoryStore.record(app, draft, progress = null, sourceSummary = historySource)
                }.onFailure { error ->
                    Log.w("ScheduleViewModel", "Import history save failed: ${error.javaClass.simpleName}")
                }.isSuccess
            }
            refreshCoordinator.request()
            mutableSnackbar.value = when {
                !historySaved -> "课表已导入，历史记录保存失败"
                createNewSchedule -> "已导入到新课表"
                else -> "课程表已导入"
            }
            onDone(scheduleId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutableSnackbar.value = error.message ?: "保存课表失败，请重试"
            onFailure?.invoke(error)
        }
    }

    fun saveConfig(config: ScheduleConfigEntity, periods: List<PeriodEntity>) = viewModelScope.launch {
        repository.saveConfig(config, periods)
        refreshCoordinator.request()
    }

    fun saveConfigForSchedule(
        scheduleId: Int,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        finish: (() -> Unit)? = null
    ) = viewModelScope.launch {
        repository.saveConfigForSchedule(scheduleId, config, periods)
        refreshCoordinator.request()
        finish?.invoke()
    }

    fun savePersonalization(config: ScheduleConfigEntity) {
        synchronized(personalizationSaveLock) {
            pendingPersonalizationSnapshots[config.id] = config
        }
        personalizationSaveSignal.trySend(Unit)
    }

    fun savePersonalizationAndFinish(config: ScheduleConfigEntity, finish: () -> Unit) =
        viewModelScope.launch {
            try {
                if (repository.savePersonalizationSnapshot(config)) {
                    cleanupScheduleWallpaperFiles()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w("ScheduleViewModel", "Personalization exit save failed", error)
                mutableSnackbar.value = error.message ?: "个性化设置保存失败，请重试"
            }
            finish()
        }

    fun saveGeneralSettings(config: ScheduleConfigEntity) {
        (app as CourseScheduleApp).enqueueGeneralSettingsSave(config)
    }

    fun saveHomeChromeBlurScale(value: Float) {
        (app as CourseScheduleApp).enqueueHomeChromeBlurScaleSave(value)
    }

    fun saveNotificationSettings(config: ScheduleConfigEntity) {
        (app as CourseScheduleApp).enqueueNotificationSettingsSave(config)
    }

    fun saveGlobalSettingsAndFinish(
        config: ScheduleConfigEntity,
        onFinished: (Boolean) -> Unit
    ) =
        viewModelScope.launch {
            try {
                repository.saveGlobalSettings(config)
                refreshCoordinator.request()
                onFinished(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.w("ScheduleViewModel", "Global settings exit save failed", error)
                mutableSnackbar.value = error.message ?: "设置保存失败，请重试"
                onFinished(false)
            }
        }

    fun createSchedule(
        name: String = "新课表",
        activate: Boolean = true,
        onCreated: ((Int) -> Unit)? = null
    ) = scheduleActions.createSchedule(name, activate, onCreated)

    fun activateSchedule(scheduleId: Int, finish: (() -> Unit)? = null) =
        scheduleActions.activateSchedule(scheduleId, finish)

    fun renameSchedule(scheduleId: Int, name: String) = scheduleActions.renameSchedule(scheduleId, name)

    fun deleteSchedule(scheduleId: Int) = scheduleActions.deleteSchedule(scheduleId)

    /**
     * Agent-facing schedule actions. These run outside the course transaction because they change
     * the global active context, so the result reports the action itself rather than a course diff.
     * Creating a schedule deliberately does not switch to it; an unrequested context switch would
     * make every later fact read belong to a different schedule than the user was looking at.
     */
    fun openAgentPage(onResult: (AgentPlanExecutionResult) -> Unit, open: (AppState) -> Unit) = viewModelScope.launch {
        val error = runCatching { open(repository.snapshot()) }.exceptionOrNull()
        onResult(AgentPlanExecutionResult(error == null, null, error == null,
            if (error == null) "页面已打开" else "打开页面失败：${error.message ?: "请重试"}"))
    }

    fun createScheduleFromAgent(name: String, onResult: (AgentPlanExecutionResult) -> Unit) =
        viewModelScope.launch {
            val error = runCatching {
                val createdId = repository.createSchedule(name)
                check(repository.snapshot().schedules.any { it.id == createdId && it.name == name.trim().take(30) }) {
                    "创建后的课表未通过回读校验"
                }
                refreshCoordinator.request()
            }.exceptionOrNull()
            onResult(
                AgentPlanExecutionResult(
                    success = error == null,
                    preview = null,
                    verified = error == null,
                    message = if (error == null) {
                        "已创建课表「$name」，当前仍在使用原课表；需要切换请再确认"
                    } else {
                        "创建课表失败：${error.message ?: "未知错误"}"
                    }
                )
            )
        }

    fun activateScheduleFromAgent(scheduleId: Int, onResult: (AgentPlanExecutionResult) -> Unit) =
        viewModelScope.launch {
            val error = runCatching {
                repository.activateSchedule(scheduleId)
                check(repository.snapshot().config.id == scheduleId) { "切换后的课表未通过回读校验" }
                refreshCoordinator.request()
            }.exceptionOrNull()
            onResult(
                AgentPlanExecutionResult(
                    success = error == null,
                    preview = null,
                    verified = error == null,
                    message = if (error == null) "已切换到目标课表" else "切换课表失败：${error.message ?: "目标课表不存在"}"
                )
            )
        }

    fun deleteScheduleFromAgent(scheduleId: Int, onResult: (AgentPlanExecutionResult) -> Unit) =
        viewModelScope.launch {
            if (repository.snapshot().schedules.size <= 1) {
                onResult(
                    AgentPlanExecutionResult(
                        success = false,
                        preview = null,
                        verified = false,
                        message = "当前仅剩一个课表，无法删除；已为你保留使用中的课表"
                    )
                )
                return@launch
            }
            val error = runCatching {
                repository.deleteSchedule(scheduleId)
                check(repository.snapshot().schedules.none { it.id == scheduleId }) { "删除后的课表未通过回读校验" }
                cleanupScheduleWallpaperFiles()
                refreshCoordinator.request()
            }.exceptionOrNull()
            onResult(
                AgentPlanExecutionResult(
                    success = error == null,
                    preview = null,
                    verified = error == null,
                    message = if (error == null) "已删除课表" else "删除课表失败：${error.message ?: "未知错误"}"
                )
            )
        }

    fun saveScheduleAdjustments(scheduleId: Int, original: String, updated: String,
        onSuccess: (() -> Unit)? = null, onFailure: (() -> Unit)? = null) =
        scheduleActions.saveScheduleAdjustments(scheduleId, original, updated, onSuccess, onFailure)

    internal suspend fun commitScheduleAdjustments(scheduleId: Int, original: String, updated: String) {
        viewModelScope.async {
            scheduleActions.commitScheduleAdjustments(scheduleId, original, updated)
        }.await()
    }

    fun clearSnackbar() {
        mutableSnackbar.value = null
    }

    /** Previews the draft settings so the result proves the current switches, not the saved ones. */
    fun previewLiveUpdate(config: ScheduleConfigEntity) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            NotificationScheduler.showLiveUpdatePreview(app, config)
        }
        val minutes = config.notificationLeadMinutes.coerceIn(1, 30)
        mutableSnackbar.value = when (result) {
            NotificationScheduler.LiveUpdatePreviewResult.POSTED ->
                "已启动测试实时活动（${minutes}分钟倒计时）"
            NotificationScheduler.LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE ->
                "测试通知未发送，请检查应用通知权限和通知渠道"
            NotificationScheduler.LiveUpdatePreviewResult.VENDOR_HANDLES_PREVIEW ->
                "当前通知由厂商课程组件处理，请使用流体云测试入口"
            NotificationScheduler.LiveUpdatePreviewResult.DELIVERY_FAILED ->
                "测试通知发送失败，请稍后重试"
            NotificationScheduler.LiveUpdatePreviewResult.ISLAND_PRIVILEGE_REQUIRED ->
                "请先为超级岛授权 Shizuku 或 Root"
            NotificationScheduler.LiveUpdatePreviewResult.ISLAND_FOCUS_REQUIRED ->
                "请在系统通知设置中允许本应用的焦点通知／超级岛"
        }
    }

    fun refreshNotifications() {
        refreshCoordinator.request()
    }

    fun refreshNotificationsAfterSave() {
        // A settings Activity may finish as soon as its save callback returns. Keep the
        // refresh alive long enough to observe the transaction that just completed.
        (app as CourseScheduleApp).applicationScope.launch {
            refreshCoordinator.refreshNow()
        }
    }

    private suspend fun cleanupScheduleWallpaperFiles() = withContext(Dispatchers.IO) {
        cleanupUnreferencedScheduleWallpapers(app, repository.referencedWallpaperUris())
    }
}

class ScheduleViewModelFactory(
    private val app: Application,
    private val repository: ScheduleRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
        ScheduleViewModel(app, repository) as T
}
