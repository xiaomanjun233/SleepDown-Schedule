package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentActionScope
import com.xiaomanjun.sleepdownschedule.model.agent.AgentPeriodSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import kotlinx.serialization.Serializable

@Serializable
data class AgentCourseDraft(
    val name: String,
    val teacher: String? = null,
    val location: String? = null,
    val weekday: Int,
    val periods: List<Int>,
    val weeks: List<Int>,
    val weekParity: String = "ALL",
    val note: String? = null,
    /** Optional exact wall-clock range for courses that do not align to period boundaries. */
    val customStartTime: String? = null,
    val customEndTime: String? = null
)

data class ParsedAgentCourseDraft(
    val displayText: String,
    val course: CourseEntity?
)

@Serializable
enum class AgentActionType {
    ADD_COURSE,
    UPDATE_COURSE,
    REPLACE_COURSE,
    DELETE_COURSE,
    OPEN_SETTINGS,
    OPEN_IMPORT,
    SET_SETTING,
    SET_PERIOD_SETTINGS,
    SET_ADJUSTMENTS,
    CREATE_SCHEDULE,
    ACTIVATE_SCHEDULE,
    DELETE_SCHEDULE
}

@Serializable
data class AgentCoursePatch(
    val name: String? = null,
    val teacher: String? = null,
    val location: String? = null,
    val weekday: Int? = null,
    val periods: List<Int>? = null,
    val weeks: List<Int>? = null,
    val weekParity: String? = null,
    val note: String? = null,
    /** Set both fields to define an exact range; omit both to preserve an existing range. */
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    /**
     * Explicit `#AARRGGBB` / `#RRGGBB` course colour. Absent or null preserves the stored colour;
     * a value that cannot be parsed rejects the whole action instead of silently keeping the old one.
     */
    val customColorArgb: String? = null,
    /**
     * Patch-only escape hatch for fields whose "absent" value already means "preserve". Only the
     * whitelisted names in [AgentClearableCourseField] are honoured; unknown names reject the plan.
     */
    val clearFields: List<String>? = null
)

/** Field names accepted in [AgentCoursePatch.clearFields]. */
enum class AgentClearableCourseField(val wireName: String) {
    TEACHER("teacher"),
    LOCATION("location"),
    NOTE("note"),
    CUSTOM_TIME("customTime")
}

@Serializable
data class AgentActionDraft(
    val type: AgentActionType,
    val courseId: Long? = null,
    val scope: AgentActionScope = AgentActionScope.CURRENT_WEEK,
    val sourceWeeks: List<Int>? = null,
    val sourcePeriods: List<Int>? = null,
    val course: AgentCoursePatch? = null,
    val settingsPage: String? = null,
    val settingKey: String? = null,
    val settingValue: String? = null,
    val periodSettings: AgentPeriodSettingsPatch? = null,
    /** Whole-table replacement payload for [AgentActionType.SET_ADJUSTMENTS]. */
    val adjustments: List<AgentAdjustmentDraft>? = null,
    /** Target schedule for activate/delete. */
    val scheduleId: Int? = null,
    /** New schedule name for [AgentActionType.CREATE_SCHEDULE]. */
    val name: String? = null,
    val importText: String? = null,
    val clearFields: List<String>? = null,
    val summary: String = ""
)

/** One 调休/补课 entry. Mirrors the persisted `ScheduleAdjustment` shape. */
@Serializable
data class AgentAdjustmentDraft(
    val date: String,
    val sourceDate: String? = null,
    val label: String = ""
)

data class ParsedAgentActions(
    val displayText: String,
    val actions: List<AgentValidatedAction>,
    val validationErrors: List<AgentValidationError> = emptyList()
)

data class AgentValidationError(val actionIndex: Int?, val field: String, val message: String)
