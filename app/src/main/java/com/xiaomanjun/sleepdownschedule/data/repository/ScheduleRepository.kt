package com.xiaomanjun.sleepdownschedule.data.repository

import com.xiaomanjun.sleepdownschedule.model.QuickScheduleDraft
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlan
import com.xiaomanjun.sleepdownschedule.domain.agent.AgentPlanExecutionResult
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseAlignmentImpact
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodTimelineSession
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshTerm
import com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.SchedulePeriodSchemesDraft
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleRoutines
import com.xiaomanjun.sleepdownschedule.domain.schedule.TimeSlotCourse
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.model.agent.AgentValidatedAction
import java.time.LocalDate

class ScheduleRepository(database: AppDatabase) {
    private val queries = ScheduleQueries(database)
    private val schemeEdits = PeriodSchemeTransactions(database, queries)
    private val courseEdits = CourseTransactions(database, queries::activeScheduleId)
    private val imports = ScheduleImportTransactions(database, queries, schemeEdits, courseEdits)
    private val profiles = ScheduleProfileTransactions(database, queries, schemeEdits)
    private val settings = ScheduleSettingsTransactions(database, queries, schemeEdits)
    private val agentPlans = AgentPlanTransactions(database, queries, schemeEdits, courseEdits, profiles, settings)

    internal val scheduleProfiles = queries.scheduleProfiles
    val allSchedulesState = queries.allSchedulesState
    val state = queries.state

    suspend fun snapshot(): AppState = queries.snapshot()
    suspend fun activeSnapshot(): AppState = queries.activeSnapshot()
    internal suspend fun activeScheduleId(): Int = queries.activeScheduleId()
    suspend fun scheduleSnapshot(scheduleId: Int): AppState = queries.scheduleSnapshot(scheduleId)

    suspend fun previewPeriodSchemeSwitch(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX): PeriodSchemeSwitchPreview =
        schemeEdits.previewPeriodSchemeSwitch(scheduleId, schemeId, mode)

    suspend fun switchPeriodScheme(scheduleId: Int, schemeId: Long,
        mode: PeriodAlignmentMode = PeriodAlignmentMode.INDEX,
        expected: PeriodSchemeSwitchPreview? = null) =
        schemeEdits.switchPeriodScheme(scheduleId, schemeId, mode, expected)

    suspend fun loadPeriodSchemes(scheduleId: Int): SchedulePeriodSchemesDraft =
        schemeEdits.loadPeriodSchemes(scheduleId)

    internal suspend fun loadScheduleRoutines(scheduleId: Int): ScheduleRoutines =
        schemeEdits.loadScheduleRoutines(scheduleId)

    internal suspend fun saveScheduleRoutine(
        original: ScheduleRoutines,
        edited: PeriodTimelineSession,
        rules: List<TimetableDateRuleEntity>,
        copyTarget: ScheduleRoutines? = null,
    ): ScheduleRoutines =
        schemeEdits.saveScheduleRoutine(original, edited, rules, copyTarget)

    internal suspend fun deleteScheduleRoutine(original: ScheduleRoutines, schemeId: Long): ScheduleRoutines =
        schemeEdits.deleteScheduleRoutine(original, schemeId)

    internal suspend fun restoreMajorityBaseline(original: ScheduleRoutines): ScheduleRoutines =
        schemeEdits.restoreMajorityBaseline(original)

    suspend fun publicPeriodSchemes(): List<SavedPeriodScheme> =
        schemeEdits.publicPeriodSchemes()

    suspend fun migrateLegacyPeriodSchemeLibrary(context: android.content.Context) =
        schemeEdits.migrateLegacyPeriodSchemeLibrary(context)

    internal suspend fun savePublicPeriodScheme(
        original: SavedPeriodScheme?,
        edited: PeriodTimelineSession,
        publicId: String
    ): SavedPeriodScheme =
        schemeEdits.savePublicPeriodScheme(original, edited, publicId)

    suspend fun duplicatePublicPeriodScheme(publicId: String): SavedPeriodScheme =
        schemeEdits.duplicatePublicPeriodScheme(publicId)

    suspend fun deletePublicPeriodScheme(publicId: String) =
        schemeEdits.deletePublicPeriodScheme(publicId)

    suspend fun saveScheduleDetail(
        config: ScheduleConfigEntity,
        draft: SchedulePeriodSchemesDraft,
        expectedCourses: List<CourseEntity>? = null,
        expectedPeriods: List<PeriodEntity>? = null
    ) =
        schemeEdits.saveScheduleDetail(config, draft, expectedCourses, expectedPeriods)

    suspend fun saveConfigForSchedule(scheduleId: Int, config: ScheduleConfigEntity, periods: List<PeriodEntity>) =
        schemeEdits.saveConfigForSchedule(scheduleId, config, periods)

    suspend fun saveDateTimetableRules(scheduleId: Int, expectedComboId: Long?,
        expectedRules: List<TimetableDateRuleEntity>,
        rules: List<TimetableDateRuleEntity>) =
        schemeEdits.saveDateTimetableRules(scheduleId, expectedComboId, expectedRules, rules)

    suspend fun ensureDefaults() =
        profiles.ensureDefaults()

    suspend fun addCourse(course: CourseEntity) =
        courseEdits.addCourse(course)

    suspend fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int? = null) =
        courseEdits.addCourses(courses, expectedScheduleId)

    internal suspend fun syncCampusExams(
        config: ScheduleConfigEntity,
        packId: String,
        bindingId: String,
        exams: List<CourseEntity>,
        replaceMissing: Boolean,
        syncVersion: Long = 0L,
        stillCurrent: () -> Boolean,
    ): Int = courseEdits.syncCampusExams(config, packId, bindingId, exams, replaceMissing, syncVersion, stillCurrent)

    suspend fun copyCourses(courses: List<CourseEntity>) =
        courseEdits.copyCourses(courses)

    suspend fun updateCourse(original: CourseEntity, course: CourseEntity) =
        courseEdits.updateCourse(original, course)

    suspend fun replaceCourseGroup(originals: List<CourseEntity>, replacements: List<CourseEntity>) =
        courseEdits.replaceCourseGroup(originals, replacements)

    suspend fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        courseEdits.updateCourseSingleWeek(original, edited, targetWeek)

    suspend fun updateCourseGroupSingleWeek(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int,
        destinationWeek: Int
    ) =
        courseEdits.updateCourseGroupSingleWeek(originals, edited, sourceWeek, destinationWeek)

    suspend fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        courseEdits.deleteCourseSingleWeek(course, targetWeek)

    suspend fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) =
        courseEdits.updateRelatedCourses(original, edited)

    suspend fun deleteCourse(course: CourseEntity) =
        courseEdits.deleteCourse(course)

    suspend fun deleteCourses(courses: List<CourseEntity>) =
        courseEdits.deleteCourses(courses)

    suspend fun deleteManagedCourses(
        scheduleId: Int,
        courses: List<CourseEntity>,
        retainedIds: Set<Long> = emptySet(),
    ) =
        courseEdits.deleteManagedCourses(scheduleId, courses, retainedIds)

    suspend fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int) =
        courseEdits.deleteCoursesSingleWeek(courses, targetWeek)

    suspend fun commitAgentSettingPlan(
        before: AppState,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        schemes: SchedulePeriodSchemesDraft?,
        name: String?,
        courseActions: List<AgentValidatedAction>,
        expectedAdjustmentsBefore: List<com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment>? = null,
    ): Pair<AgentPlanExecutionResult, AppState> =
        agentPlans.commitAgentSettingPlan(before, config, periods, schemes, name, courseActions, expectedAdjustmentsBefore)

    suspend fun restoreAgentSettingPlan(
        expected: AppState, before: AppState, schemes: SchedulePeriodSchemesDraft, name: String?
    ) =
        agentPlans.restoreAgentSettingPlan(expected, before, schemes, name)

    suspend fun executeAgentPlan(plan: AgentPlan): AgentPlanExecutionResult =
        agentPlans.executeAgentPlan(plan)

    suspend fun importDraft(
        draft: ImportDraft,
        createNewSchedule: Boolean = false,
        expectedScheduleId: Int,
        expectedTargetVersion: String? = null,
        replaceNonCourseItems: Boolean = false,
    ): Int = imports.importDraft(
        draft = draft,
        createNewSchedule = createNewSchedule,
        expectedScheduleId = expectedScheduleId,
        expectedTargetVersion = expectedTargetVersion,
        replaceNonCourseItems = replaceNonCourseItems,
    )

    internal suspend fun applyReviewedRefresh(
        scheduleId: Int,
        before: List<RefreshCourse>,
        timingKey: String,
        selected: List<RefreshCourse>,
        term: RefreshTerm?,
        reviewId: String,
        allowRemovals: Boolean = true,
    ): Boolean = imports.applyReviewedRefresh(scheduleId, before, timingKey, selected, term, reviewId, allowRemovals)

    suspend fun saveConfig(config: ScheduleConfigEntity, periods: List<PeriodEntity>) =
        settings.saveConfig(config, periods)

    suspend fun saveScheduleAdjustments(scheduleId: Int, original: String, updated: String) =
        settings.saveScheduleAdjustments(scheduleId, original, updated)

    suspend fun saveTimeSlotCourse(
        scheduleId: Int,
        original: TimeSlotCourse?,
        updated: TimeSlotCourse?
    ) =
        settings.saveTimeSlotCourse(scheduleId, original, updated)

    suspend fun deleteTimeSlotCourses(scheduleId: Int, originals: List<TimeSlotCourse>) =
        settings.deleteTimeSlotCourses(scheduleId, originals)

    internal suspend fun saveQuickSettings(before: QuickScheduleDraft, edited: QuickScheduleDraft) =
        settings.saveQuickSettings(before, edited)

    suspend fun saveConfigChanges(original: ScheduleConfigEntity, updated: ScheduleConfigEntity) =
        settings.saveConfigChanges(original, updated)

    suspend fun savePersonalizationSnapshot(updated: ScheduleConfigEntity): Boolean =
        settings.savePersonalizationSnapshot(updated)

    suspend fun referencedWallpaperUris(): Set<String> =
        settings.referencedWallpaperUris()

    suspend fun referencedScheduleIds(): Set<Int> =
        settings.referencedScheduleIds()

    suspend fun saveGlobalSettings(config: ScheduleConfigEntity) =
        settings.saveGlobalSettings(config)

    suspend fun saveGlobalSettingsPatch(patch: GlobalSettingsPatch) =
        settings.saveGlobalSettingsPatch(patch)

    suspend fun createSchedule(name: String, publicSchemeId: Long? = null): Int =
        profiles.createSchedule(name, publicSchemeId)

    internal suspend fun createNewTerm(
        original: ScheduleConfigEntity,
        draft: ScheduleConfigEntity,
        startDate: LocalDate,
    ): Int =
        profiles.createNewTerm(original, draft, startDate)

    suspend fun activateSchedule(scheduleId: Int) =
        profiles.activateSchedule(scheduleId)

    suspend fun renameSchedule(scheduleId: Int, name: String) =
        profiles.renameSchedule(scheduleId, name)

    suspend fun deleteSchedule(scheduleId: Int) =
        profiles.deleteSchedule(scheduleId)

    suspend fun referencedAgentMessageContents(): List<String> =
        profiles.referencedAgentMessageContents()
}

/** Both views read the same global records, including inactive and newly imported schemes. */
@Suppress("UNUSED_PARAMETER")
suspend fun ScheduleRepository.loadPeriodSchemeLibrary(
    context: android.content.Context,
    configs: List<ScheduleConfigEntity>,
    scheduleNames: Map<Int, String>,
): List<SavedPeriodScheme> {
    migrateLegacyPeriodSchemeLibrary(context)
    return publicPeriodSchemes()
}
