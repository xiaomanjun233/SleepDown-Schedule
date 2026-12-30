package com.xiaomanjun.sleepdownschedule.feature.agent

import android.app.Application
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.agent.isCourseWrite
import com.xiaomanjun.sleepdownschedule.domain.agent.isSettingWrite
import com.xiaomanjun.sleepdownschedule.domain.schedule.SchedulePeriodSchemesDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasSamePeriodTopology
import com.xiaomanjun.sleepdownschedule.domain.schedule.periodTopologyResizeOperations
import com.xiaomanjun.sleepdownschedule.domain.schedule.resolveSchemeTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.totalPeriodCount
import com.xiaomanjun.sleepdownschedule.domain.schedule.validateResolvedPeriodTimes
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeMode
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentPeriodSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedActionType
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences

/**
 * Executes one confirmed settings plan, including its Room write, preferences, verification and undo.
 * The caller owns the scope; neither execution nor undo outlives the original ViewModel session.
 */
internal class AgentSettingPlanExecutor(
    private val app: Application,
    private val repository: ScheduleRepository,
    private val scope: CoroutineScope,
    private val onGlobalSettingsCommitted: (GlobalSettingsPatch) -> Unit = {},
    private val readSnapshot: suspend () -> AppState = repository::snapshot,
    private val applyPreference: (Application, String, String?) -> Boolean = AgentSettingRegistry::applyPreference,
    private val applyAppIcon: (Application, String, String?) -> Boolean = AgentSettingRegistry::applyAppIcon,
    private val requestRefresh: () -> Unit,
) {
    fun execute(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit = {}
    ) = scope.launch {
        var resultDelivered = false
        fun deliver(result: AgentPlanExecutionResult) {
            if (!resultDelivered) {
                resultDelivered = true
                onResult(result)
            }
        }
        try {
            executeInternal(actions, ::deliver)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            deliver(
                AgentPlanExecutionResult(
                    success = false,
                    preview = null,
                    verified = false,
                    message = "设置执行异常：${error.message ?: "未知错误"}",
                )
            )
        } finally {
            if (!resultDelivered) {
                deliver(
                    AgentPlanExecutionResult(
                        success = false,
                        preview = null,
                        verified = false,
                        message = "设置执行未完成，请检查当前状态",
                    )
                )
            }
        }
    }

    private suspend fun executeInternal(
        actions: List<AgentValidatedAction>,
        onResult: (AgentPlanExecutionResult) -> Unit,
    ) {
        val settingActions = actions.filter { it.type.isSettingWrite }
        val courseActions = actions.filter { it.type.isCourseWrite }
        if (settingActions.size + courseActions.size != actions.size || settingActions.isEmpty()) {
            onResult(
                AgentPlanExecutionResult(false, null, false, "这组操作不是完整的设置计划")
            )
            return
        }
        /*
         * Overlapping keys (for example NOTIFICATION_MODE and REALTIME_ACTIVITY) write the same
         * state. Accepting both made the stored result depend on the order of the JSON array, so a
         * plan that uses two keys of one group is rejected outright instead of silently picking one.
         */
        AgentSettingRegistry
            .conflictingGroup(settingActions.mapNotNull { it.settingKey })
            ?.let { group ->
                onResult(
                    AgentPlanExecutionResult(
                        false, null, false,
                        "同一组设置只能用一个键：${group.joinToString(" / ")}，请只保留一个后重试"
                    )
                )
                return
            }

        val before = readSnapshot()
        val scheduleId = before.config.id
        if (actions.any { it.sourceScheduleId != null && it.sourceScheduleId != scheduleId }) {
            onResult(AgentPlanExecutionResult(false, null, false, "当前课表已切换，请基于新课表重新生成后续修改"))
            return
        }
        val expectedAdjustmentsBefore = settingActions
            .firstOrNull { it.type == AgentValidatedActionType.SET_ADJUSTMENTS }
            ?.expectedAdjustmentsBefore
        if (expectedAdjustmentsBefore != null) {
            val liveAdjustments = decodeScheduleAdjustments(before.config.scheduleAdjustmentsJson).sortedBy { it.date }
            if (liveAdjustments != expectedAdjustmentsBefore.sortedBy { it.date }) {
                onResult(AgentPlanExecutionResult(false, null, false, "调休安排在预览后已发生变化，请重新生成预览后再确认"))
                return
            }
        }
        val beforeSchemes = repository.loadPeriodSchemes(scheduleId)
        val keys = settingActions.mapNotNull { it.settingKey }.toSet()
        val beforeName = if ("SCHEDULE_NAME" in keys) before.schedules.single { it.id == scheduleId }.name else null
        val preferenceKeys = keys.filter(AgentSettingRegistry::isPreferenceSetting)
        val iconKeys = keys.filter(AgentSettingRegistry::isAppIconSetting)
        fun readPreference(key: String): Boolean = when (key) {
            "DAY_AGENT_WEATHER" -> DayAgentPreferences.isWeatherEnabled(app)
            "DAY_AGENT_MEMORY_ENABLED" -> DayAgentPreferences.isMemoryEnabled(app)
            else -> error("未知助理设置")
        }
        fun preferences() = preferenceKeys.associateWith(::readPreference)
        fun icons() = iconKeys.associateWith { AgentSettingRegistry.currentAppIconValue(app, it) }
        val beforePreferences = preferences()
        val beforeIcons = icons()
        var targetConfig = before.config
        var targetPeriods = before.periods
        var targetName: String? = null

        val periodActions = settingActions.filter {
            AgentSettingRegistry.isPeriodTimeSetting(it.settingKey)
        }
        val structuredPeriodAction = settingActions
            .filter { it.type == AgentValidatedActionType.SET_PERIOD_SETTINGS }
            .singleOrNull()
        if (settingActions.count { it.type == AgentValidatedActionType.SET_PERIOD_SETTINGS } > 1) {
            onResult(AgentPlanExecutionResult(false, null, false, "一次只能提交一份完整节次设置"))
            return
        }
        if (settingActions.count { it.type == AgentValidatedActionType.SET_ADJUSTMENTS } > 1 ||
            structuredPeriodAction != null && periodActions.isNotEmpty()) {
            onResult(AgentPlanExecutionResult(false, null, false, "同一设置只能提交一份完整方案，不能混用两种节次写入方式"))
            return
        }
        if (periodActions.isNotEmpty()) {
            targetPeriods = AgentSettingRegistry.applyPeriodTimes(
                before.periods,
                periodActions.map { it.settingKey to it.settingValue }
            ) ?: run {
                onResult(
                    AgentPlanExecutionResult(
                        false, null, false,
                        "节次时间存在重叠、倒序或无效节次，未写入任何修改"
                    )
                )
                return
            }
        }

        settingActions
            .filter { it.type == AgentValidatedActionType.SET_SETTING }
            .filterNot { AgentSettingRegistry.isPeriodTimeSetting(it.settingKey) }
            .forEach { action ->
                when {
                    action.settingKey == "SCHEDULE_NAME" -> {
                        targetName = action.settingValue
                    }
                    AgentSettingRegistry.isPreferenceSetting(action.settingKey) -> Unit
                    AgentSettingRegistry.isAppIconSetting(action.settingKey) -> Unit
                    else -> {
                        targetConfig = AgentSettingRegistry.apply(
                            targetConfig,
                            action.settingKey,
                            action.settingValue
                        ) ?: run {
                            onResult(
                                AgentPlanExecutionResult(
                                    false, null, false,
                                    "无法应用“${action.summary}”，整组设置均未写入"
                                )
                            )
                            return
                        }
                    }
                }
            }

        settingActions
            .filter { it.type == AgentValidatedActionType.SET_ADJUSTMENTS }
            .forEach { action ->
                targetConfig = targetConfig.copy(
                    scheduleAdjustmentsJson = encodeScheduleAdjustments(
                        action.adjustments.orEmpty()
                    )
                )
            }

        var targetSchemes: SchedulePeriodSchemesDraft? = null
        structuredPeriodAction?.periodSettings?.let { patch ->
            val prepared = prepareAgentPeriodSettings(
                config = targetConfig,
                draft = beforeSchemes,
                patch = patch,
                scheduleId = scheduleId
            ) ?: run {
                onResult(
                    AgentPlanExecutionResult(
                        false, null, false,
                        "节次设置 JSON 与当前作息方案不一致，未写入任何修改"
                    )
                )
                return
            }
            targetConfig = prepared.first
            targetSchemes = prepared.second
            val active = prepared.second.schemes.firstOrNull {
                it.scheme.id == prepared.second.activeSchemeId
            }
            targetPeriods = active?.let { resolveSchemeTimes(prepared.first, it) }
                ?.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, scheduleId) }
                ?: targetPeriods
        }

        var committed: AppState? = null
        var courseResult: AgentPlanExecutionResult? = null
        val writtenPreferences = linkedMapOf<String, Boolean>()
        val writtenIcons = linkedMapOf<String, String?>()

        suspend fun compensateIndependently(): List<String> {
            val unrecovered = mutableListOf<String>()
            committed?.let { saved ->
                runCatching {
                    repository.restoreAgentSettingPlan(saved, before, beforeSchemes, beforeName)
                }.onFailure { err ->
                    unrecovered += "数据库未恢复（${err.message ?: "已有后续变更"}）"
                }
            }
            writtenPreferences.forEach { (key, written) ->
                runCatching {
                    val live = readPreference(key)
                    if (live != written) {
                        error("已有后续修改，未覆盖恢复")
                    }
                    val original = beforePreferences.getValue(key)
                    check(applyPreference(app, key, original.toString())) { "写入失败" }
                }.onFailure { err ->
                    unrecovered += "偏好 $key 未恢复（${err.message ?: "未知错误"}）"
                }
            }
            writtenIcons.forEach { (key, written) ->
                runCatching {
                    val live = AgentSettingRegistry.currentAppIconValue(app, key)
                    if (live != written) {
                        error("已有后续修改，未覆盖恢复")
                    }
                    val original = beforeIcons.getValue(key)
                    check(applyAppIcon(app, key, original)) { "写入失败" }
                }.onFailure { err ->
                    unrecovered += "图标 $key 未恢复（${err.message ?: "未知错误"}）"
                }
            }
            return unrecovered
        }

        val writeError = runCatching {
            val saved = repository.commitAgentSettingPlan(
                before = before,
                config = targetConfig,
                periods = targetPeriods,
                schemes = targetSchemes,
                name = targetName,
                courseActions = courseActions,
                expectedAdjustmentsBefore = expectedAdjustmentsBefore,
            )
            courseResult = saved.first
            committed = saved.second
            check(preferences() == beforePreferences && icons() == beforeIcons) {
                "设置在确认期间发生变化，请重新生成计划"
            }
            settingActions
                .filter { AgentSettingRegistry.isPreferenceSetting(it.settingKey) }
                .forEach { action ->
                    val key = requireNotNull(action.settingKey)
                    check(applyPreference(app, key, action.settingValue))
                    writtenPreferences[key] = readPreference(key)
                }
            settingActions
                .filter { AgentSettingRegistry.isAppIconSetting(it.settingKey) }
                .forEach { action ->
                    val key = requireNotNull(action.settingKey)
                    check(applyAppIcon(app, key, action.settingValue))
                    writtenIcons[key] = AgentSettingRegistry.currentAppIconValue(app, key)
                }
        }.exceptionOrNull()
        if (writeError != null) {
            if (writeError is CancellationException) throw writeError
            val unrecovered = compensateIndependently()
            requestRefresh()
            onResult(
                AgentPlanExecutionResult(
                    false, null, false,
                    if (unrecovered.isEmpty()) "设置保存失败，修改已回滚：${writeError.message ?: "未知错误"}"
                    else "设置保存失败（${writeError.message ?: "未知错误"}），部分内容未恢复：${unrecovered.joinToString("；")}"
                )
            )
            return
        }

        val actual = try {
            readSnapshot()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            requestRefresh()
            onResult(
                AgentPlanExecutionResult(
                    success = true,
                    preview = courseResult?.preview,
                    verified = false,
                    message = "设置已提交，但回读核验失败：${error.message ?: "未知错误"}，请检查当前设置",
                )
            )
            return
        }
        val verified = actual.config == committed?.config && actual.periods == committed?.periods &&
            actual.courses == committed?.courses && settingActions.all { action ->
            when {
                action.type == AgentValidatedActionType.SET_PERIOD_SETTINGS ->
                    actual.config.hasSamePeriodTopology(targetConfig) &&
                        actual.periods.sortedBy { it.periodIndex } ==
                        targetPeriods.sortedBy { it.periodIndex }
                action.type == AgentValidatedActionType.SET_ADJUSTMENTS ->
                    runCatching {
                        decodeScheduleAdjustments(actual.config.scheduleAdjustmentsJson)
                    }.getOrDefault(emptyList()) == action.adjustments.orEmpty().sortedBy { it.date }
                AgentSettingRegistry.isPeriodTimeSetting(action.settingKey) -> {
                    val expected = AgentSettingRegistry.applyPeriodTime(
                        actual.periods, action.settingKey, action.settingValue
                    )
                    expected == actual.periods.sortedBy { it.periodIndex }
                }
                action.settingKey == "SCHEDULE_NAME" ->
                    actual.schedules.firstOrNull { it.id == scheduleId }?.name == action.settingValue
                AgentSettingRegistry.isAppIconSetting(action.settingKey) ->
                    AgentSettingRegistry.currentAppIconValue(app, action.settingKey) == action.settingValue
                AgentSettingRegistry.isPreferenceSetting(action.settingKey) ->
                    AgentSettingRegistry.snapshot(
                        actual.config,
                        actual.schedules.firstOrNull { it.id == scheduleId }?.name,
                        app
                    )[action.settingKey] == action.settingValue?.lowercase()
                else -> AgentSettingRegistry.apply(
                    actual.config, action.settingKey, action.settingValue
                ) == actual.config
            }
        }
        if (!verified) {
            val unrecovered = compensateIndependently()
            requestRefresh()
            onResult(
                AgentPlanExecutionResult(
                    false, null, false,
                    if (unrecovered.isEmpty()) "数据库回读与目标不一致，已自动回滚全部修改"
                    else "回读不一致，部分内容未恢复：${unrecovered.joinToString("；")}"
                )
            )
            return
        }

        val appliedPreferences = preferences()
        val appliedIcons = icons()
        onGlobalSettingsCommitted(GlobalSettingsPatch.diffGlobal(before.config, actual.config))
        requestRefresh()
        onResult(
            AgentPlanExecutionResult(
                success = true,
                preview = courseResult?.preview,
                verified = true,
                message = "已应用并回读验证 ${actions.size} 项修改",
                undo = { undoResult ->
                    scope.launch {
                        val failures = mutableListOf<String>()
                        try {
                            val prefsMatch = preferences() == appliedPreferences
                            val iconsMatch = icons() == appliedIcons
                            if (!prefsMatch || !iconsMatch) {
                                failures += "助理偏好或图标已有后续修改，未覆盖撤销"
                            } else {
                                runCatching {
                                    repository.restoreAgentSettingPlan(requireNotNull(committed), before, beforeSchemes, beforeName)
                                }.onFailure { err ->
                                    failures += "数据库未恢复（${err.message ?: "已有后续变更"}）"
                                }
                                writtenPreferences.forEach { (key, _) ->
                                    runCatching {
                                        val original = beforePreferences.getValue(key)
                                        check(applyPreference(app, key, original.toString())) { "写入失败" }
                                    }.onFailure { err -> failures += "偏好 $key 未恢复（${err.message}）" }
                                }
                                writtenIcons.forEach { (key, _) ->
                                    runCatching {
                                        val original = beforeIcons.getValue(key)
                                        check(applyAppIcon(app, key, original)) { "写入失败" }
                                    }.onFailure { err -> failures += "图标 $key 未恢复（${err.message}）" }
                                }
                                if (failures.isEmpty()) {
                                    onGlobalSettingsCommitted(
                                        GlobalSettingsPatch.diffGlobal(requireNotNull(committed).config, before.config)
                                    )
                                }
                                requestRefresh()
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Throwable) {
                            failures += error.message ?: "撤销失败"
                        }
                        val restored = failures.isEmpty()
                        undoResult(
                            AgentPlanExecutionResult(
                                restored, null, restored,
                                if (restored) "已撤销本次设置修改" else failures.joinToString("；")
                            )
                        )
                    }
                }
            )
        )
    }

    private fun prepareAgentPeriodSettings(
        config: ScheduleConfigEntity,
        draft: SchedulePeriodSchemesDraft,
        patch: AgentPeriodSettingsPatch,
        scheduleId: Int
    ): Pair<ScheduleConfigEntity, SchedulePeriodSchemesDraft>? {
        val targetConfig = config.copy(
            morningPeriodCount = patch.morningPeriodCount ?: config.morningPeriodCount,
            noonPeriodCount = patch.noonPeriodCount ?: config.noonPeriodCount,
            afternoonPeriodCount = patch.afternoonPeriodCount ?: config.afternoonPeriodCount,
            eveningPeriodCount = patch.eveningPeriodCount ?: config.eveningPeriodCount,
            classDurationMinutes = patch.classDurationMinutes ?: config.classDurationMinutes,
            breakDurationMinutes = patch.breakDurationMinutes ?: config.breakDurationMinutes
        )
        val total = targetConfig.totalPeriodCount()
        if (total !in 1..30) return null
        val activeIndex = draft.schemes.indexOfFirst { it.scheme.id == draft.activeSchemeId }
        if (activeIndex < 0) return null
        val explicitTimes = patch.periods?.sortedBy { it.periodIndex }?.map {
            PeriodSchemeTimeEntity(
                schemeId = draft.activeSchemeId,
                periodIndex = it.periodIndex,
                startTime = it.startTime,
                endTime = it.endTime
            )
        }
        if (explicitTimes != null &&
            (explicitTimes.size != total || validateResolvedPeriodTimes(explicitTimes) != null)
        ) return null

        val updatedSchemes = draft.schemes.mapIndexed { index, item ->
            val isActive = index == activeIndex
            val requestedMode = patch.mode?.let {
                runCatching { PeriodSchemeMode.valueOf(it) }.getOrNull()
            }
            val mode = when {
                isActive && requestedMode != null -> requestedMode
                isActive && explicitTimes != null -> PeriodSchemeMode.MANUAL
                else -> item.scheme.mode
            }
            val entity = if (isActive) item.scheme.copy(
                scheduleId = scheduleId,
                name = patch.schemeName?.trim()?.takeIf(String::isNotBlank)
                    ?: item.scheme.name,
                mode = mode,
                classDurationMinutes = patch.classDurationMinutes
                    ?: item.scheme.classDurationMinutes,
                breakDurationMinutes = patch.breakDurationMinutes
                    ?: item.scheme.breakDurationMinutes,
                morningStartTime = patch.morningStartTime ?: item.scheme.morningStartTime,
                noonStartTime = patch.noonStartTime ?: item.scheme.noonStartTime,
                afternoonStartTime = patch.afternoonStartTime ?: item.scheme.afternoonStartTime,
                eveningStartTime = patch.eveningStartTime ?: item.scheme.eveningStartTime
            ) else item.scheme
            val times = when {
                isActive && explicitTimes != null ->
                    explicitTimes.map { it.copy(schemeId = entity.id) }
                entity.mode == PeriodSchemeMode.AUTO_MATCH ->
                    resolveSchemeTimes(
                        targetConfig,
                        item.copy(scheme = entity)
                    )
                else -> resizeManualPeriodTimes(
                    item.times,
                    total,
                    entity.id,
                    entity.classDurationMinutes,
                    entity.breakDurationMinutes
                )
            }
            val specialBreaks = if (isActive && patch.specialBreaks != null) {
                patch.specialBreaks.mapNotNull { (key, value) ->
                    key.toIntOrNull()?.let { it to value }
                }.toMap()
            } else item.specialBreaks
            val overrides = if (isActive && patch.overriddenPeriods != null) {
                patch.overriddenPeriods.toSet()
            } else item.overriddenPeriods
            item.copy(
                scheme = entity,
                times = times,
                specialBreaks = specialBreaks,
                overriddenPeriods = overrides
            )
        }
        val topologyOperations = periodTopologyResizeOperations(config, targetConfig,
            automaticSections = explicitTimes == null && updatedSchemes[activeIndex].scheme.mode == PeriodSchemeMode.AUTO_MATCH)
        val targetDraft = draft.copy(
            schemes = updatedSchemes,
            topologyOperations = draft.topologyOperations + topologyOperations
        )
        val active = targetDraft.schemes[activeIndex]
        if (validateResolvedPeriodTimes(resolveSchemeTimes(targetConfig, active)) != null) return null
        return targetConfig to targetDraft
    }

    private fun resizeManualPeriodTimes(
        source: List<PeriodSchemeTimeEntity>,
        count: Int,
        schemeId: Long,
        durationMinutes: Int,
        breakMinutes: Int
    ): List<PeriodSchemeTimeEntity> {
        val formatter = DateTimeFormatter.ofPattern("HH:mm")
        val result = source.sortedBy { it.periodIndex }
            .filter { it.periodIndex in 1..count }
            .toMutableList()
        while (result.size < count) {
            val index = result.size + 1
            val start = result.lastOrNull()?.endTime
                ?.let { runCatching { LocalTime.parse(it).plusMinutes(breakMinutes.toLong()) }.getOrNull() }
                ?: LocalTime.of(8, 0)
            val end = start.plusMinutes(durationMinutes.toLong())
            result += PeriodSchemeTimeEntity(
                schemeId = schemeId,
                periodIndex = index,
                startTime = start.format(formatter),
                endTime = end.format(formatter)
            )
        }
        return result.map { it.copy(schemeId = schemeId) }
    }
}
