package com.xiaomanjun.sleepdownschedule.data.repository
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.domain.schedule.parityMatches
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamKeys
import com.xiaomanjun.sleepdownschedule.domain.course.checkConflictsForAddedCourses
import com.xiaomanjun.sleepdownschedule.domain.course.planCourseFragmentMerges
import com.xiaomanjun.sleepdownschedule.domain.course.wouldBeAbsorbedBy
import com.xiaomanjun.sleepdownschedule.domain.schedule.arrangementForWrite
import com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.originalArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import com.xiaomanjun.sleepdownschedule.model.managedCourseGroupKey

/** Owns editor writes and their optimistic checks. Imports and confirmed AI plans reuse the same normalization inside their own transaction. */
internal class CourseTransactions(
    private val database: AppDatabase,
    private val activeScheduleId: suspend () -> Int
) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()

    suspend fun addCourse(course: CourseEntity) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            courseDao.insertCourse(normalizeCoursesForSchedule(listOf(course.copy(id = 0)), scheduleId).single())
        }
    }

    suspend fun addCourses(courses: List<CourseEntity>, expectedScheduleId: Int? = null) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            require(expectedScheduleId == null || expectedScheduleId == scheduleId) { "课表已切换，请重新选择添加位置" }
            courseDao.insertCourses(
                normalizeCoursesForSchedule(courses.map { it.copy(id = 0) }, scheduleId)
            )
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    /** Validate the chosen empty slot again inside the same transaction that creates the copy. */
    suspend fun copyCourses(courses: List<CourseEntity>) {
        require(courses.isNotEmpty()) { "没有可复制的课程" }
        val expectedScheduleId = courses.map { it.scheduleId }.distinct().single()
        database.withTransaction {
            require(activeScheduleId() == expectedScheduleId) { "课表已切换，请重新选择复制位置" }
            val normalized = normalizeCoursesForSchedule(
                courses.map { it.copy(id = 0, externalKey = null) },
                expectedScheduleId,
            )
            val config = configDao.getConfig(expectedScheduleId) ?: error("课表不存在")
            val periods = configDao.getPeriods(expectedScheduleId)
            val catalog = TimetableCatalog(
                database.periodSchemeDao().getAllSchemes(),
                database.periodSchemeDao().getAllTimes(),
                database.timetableDao().getCombos(),
                database.timetableDao().getRules(),
            )
            val check = checkConflictsForAddedCourses(
                added = normalized,
                courses = courseDao.getCourses(expectedScheduleId),
                config = config,
                periods = periods,
                catalog = catalog,
            )
            require(check.conflictWeeks.isEmpty()) { "目标位置已有课程，请重新选择复制位置" }
            require(check.unresolvedTimingReason == null) { check.unresolvedTimingReason!! }
            courseDao.insertCourses(normalized)
            mergeCompatibleCourseFragments(expectedScheduleId)
        }
    }

    suspend fun updateCourse(original: CourseEntity, course: CourseEntity) {
        require(original.id == course.id) { "课程记录已变化，请重新打开" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            requireCurrentCourse(scheduleId, original)
            courseDao.updateCourse(normalizeCoursesForSchedule(listOf(course), scheduleId).single())
        }
    }

    suspend fun replaceCourseGroup(originals: List<CourseEntity>, replacements: List<CourseEntity>) {
        require(originals.isNotEmpty()) { "没有可更新的课程" }
        require(replacements.isNotEmpty()) { "请至少选择一个上课星期和周次" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val originalIds = requireCurrentCourses(scheduleId, originals).mapTo(hashSetOf(), CourseEntity::id)
            val normalized = normalizeCoursesForSchedule(
                replacements.map { replacement ->
                    replacement.copy(
                        id = replacement.id.takeIf(originalIds::contains) ?: 0,
                        scheduleId = scheduleId
                    )
                },
                scheduleId
            )
            originalIds.forEach { courseDao.deleteCourse(it) }
            courseDao.insertCourses(normalized)
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    suspend fun updateCourseSingleWeek(original: CourseEntity, edited: CourseEntity, targetWeek: Int) =
        updateCourseGroupSingleWeek(
            listOf(original), listOf(edited), targetWeek, edited.weeks.distinct().singleOrNull() ?: targetWeek
        )

    suspend fun updateCourseGroupSingleWeek(
        originals: List<CourseEntity>,
        edited: List<CourseEntity>,
        sourceWeek: Int,
        destinationWeek: Int
    ) {
        require(originals.isNotEmpty() && edited.isNotEmpty()) { "没有可更新的课程" }
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val occurrences = requireCurrentCourses(scheduleId, originals)
            require(occurrences.all { sourceWeek in it.weeks && parityMatches(it.weekParity, sourceWeek) }) {
                "所选周次没有这条课程，请重新打开"
            }
            val config = configDao.getConfig(scheduleId) ?: error("课表已不存在")
            require(destinationWeek in 1..config.totalWeeks) { "目标周次超出学期范围" }
            val replacements = normalizeCoursesForSchedule(edited.map { incoming ->
                val validSnapshot = incoming.originalPeriodTimes?.let { raw ->
                    parseCoursePeriodTimes(raw).all { bell -> bell.index in incoming.periods }
                } ?: true
                incoming.copy(
                    id = 0,
                    weeks = listOf(destinationWeek),
                    weekParity = WeekParity.ALL,
                    originalPeriodTimes = if (validSnapshot) incoming.originalPeriodTimes else null,
                )
            }, scheduleId)
            val allExisting = courseDao.getCourses(scheduleId)
            val occurrenceIds = occurrences.mapTo(hashSetOf(), CourseEntity::id)
            val remainingAfterRemoval = buildList {
                allExisting.filterNotTo(this) { it.id in occurrenceIds }
                occurrences.forEach { source ->
                    val remainingWeeks = source.weeks.filterNot { it == sourceWeek }
                    if (remainingWeeks.isNotEmpty()) add(source.copy(weeks = remainingWeeks))
                }
            }
            val normalizedRemaining = normalizeCoursesForSchedule(remainingAfterRemoval, scheduleId, existing = allExisting)
            require(replacements.none { replacement ->
                normalizedRemaining.any { other -> replacement.wouldBeAbsorbedBy(other, destinationWeek) }
            }) { "目标周已有相同安排，请选择其他时段" }
            require(replacements.indices.none { index ->
                val candidate = replacements[index]
                replacements.drop(index + 1).any { other -> candidate.wouldBeAbsorbedBy(other, destinationWeek) }
            }) { "目标周已有相同安排，请选择其他时段" }
            occurrences.forEach { removeCourseOccurrence(it, sourceWeek) }
            courseDao.insertCourses(replacements)
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    private suspend fun removeCourseOccurrence(course: CourseEntity, week: Int) {
        val remaining = course.weeks.filterNot { it == week }
        if (remaining.isEmpty()) courseDao.deleteCourse(course.id)
        else courseDao.updateCourse(course.copy(weeks = remaining))
    }

    suspend fun deleteCourseSingleWeek(course: CourseEntity, targetWeek: Int) =
        deleteCoursesSingleWeek(listOf(course), targetWeek)

    suspend fun updateRelatedCourses(original: CourseEntity, edited: CourseEntity) {
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourse(scheduleId, original)
            val originalName = current.name.trim()
            val related = courseDao.getCourses(scheduleId).filter {
                it.id == current.id || (
                    it.itemType == current.itemType &&
                        it.externalKey == current.externalKey &&
                        it.name.trim() == originalName
                    )
            }.map {
                it.copy(
                    name = edited.name,
                    teacher = edited.teacher,
                    location = edited.location,
                    note = edited.note
                )
            }
            if (related.isNotEmpty()) {
                courseDao.insertCourses(normalizeCoursesForSchedule(related, scheduleId))
            }
        }
    }

    suspend fun deleteCourse(course: CourseEntity) = deleteCourses(listOf(course))

    suspend fun deleteCourses(courses: List<CourseEntity>) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            requireCurrentCourses(scheduleId, courses).forEach { courseDao.deleteCourse(it.id) }
        }
    }

    suspend fun deleteManagedCourses(
        scheduleId: Int,
        courses: List<CourseEntity>,
        retainedIds: Set<Long> = emptySet(),
    ) {
        if (courses.isEmpty()) return
        database.withTransaction {
            require(activeScheduleId() == scheduleId) { "当前课表已变化，请重新选择课程" }
            val expected = courses.map { it.originalArrangement() }.toSet()
            val keys = expected.map(::managedCourseGroupKey).toSet()
            val current = courseDao.getCourses(scheduleId).filter { managedCourseGroupKey(it) in keys }
            require(current.toSet() == expected) { "所选课程的安排已变化，请重新确认" }
            current.filterNot { it.id in retainedIds }.forEach { courseDao.deleteCourse(it.id) }
        }
    }

    suspend fun deleteCoursesSingleWeek(courses: List<CourseEntity>, targetWeek: Int) {
        if (courses.isEmpty()) return
        database.withTransaction {
            val scheduleId = activeScheduleId()
            val current = requireCurrentCourses(scheduleId, courses)
            require(current.all { targetWeek in it.weeks && parityMatches(it.weekParity, targetWeek) }) {
                "所选周次没有这条课程，请重新打开"
            }
            current.forEach { removeCourseOccurrence(it, targetWeek) }
            mergeCompatibleCourseFragments(scheduleId)
        }
    }

    private suspend fun requireCurrentCourse(scheduleId: Int, original: CourseEntity): CourseEntity =
        requireCurrentCourses(scheduleId, listOf(original)).single()

    private suspend fun requireCurrentCourses(scheduleId: Int, originals: List<CourseEntity>): List<CourseEntity> {
        val current = courseDao.getCourses(scheduleId).associateBy(CourseEntity::id)
        return originals.map { original ->
            val row = current[original.id] ?: error("课表已切换或课程已被删除，请重新打开")
            require(row == original.originalArrangement()) { "课程已在其他操作中变更，请重新打开" }
            row
        }.distinctBy(CourseEntity::id)
    }

    suspend fun normalizeCoursesForSchedule(courses: List<CourseEntity>, scheduleId: Int,
        sourcePeriods: List<PeriodEntity>? = null, existing: List<CourseEntity>? = null): List<CourseEntity> {
        val previous = if (courses.any { it.id > 0 }) {
            (existing ?: courseDao.getCourses(scheduleId)).associateBy(CourseEntity::id)
        } else emptyMap()
        val definitions = sourcePeriods ?: configDao.getPeriods(scheduleId)
        return courses.map { incoming ->
            val it = incoming.arrangementForWrite()
            if (it.timingReviewReason != null) return@map it.copy(scheduleId = scheduleId)
            val clock = com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock(
                it.customStartTime, it.customEndTime, it.customPeriodTimes, it.periods
            )
            require(it.weekday in 1..7 && it.weeks.isNotEmpty() && it.weeks.all { week -> week > 0 }) { "课程星期或周次无效" }
            require(it.periods.isNotEmpty() || clock.start != null) { "请选择节次或自定义时间" }
            captureOriginalPeriodTimes(it.copy(
                weekday = it.weekday,
                periods = it.periods.filter { period -> period > 0 }.distinct().sorted(),
                weeks = it.weeks.distinct().sorted(),
                customStartTime = clock.start,
                customEndTime = clock.end,
                customPeriodTimes = clock.periodTimes,
                scheduleId = scheduleId
            ), definitions, previous[it.id])
        }
    }

    suspend fun normalizeImportedCoursesForSchedule(courses: List<CourseEntity>, scheduleId: Int): List<CourseEntity> {
        return normalizeCoursesForSchedule(courses.map { it.copy(id = 0, arrangementProjection = null) }, scheduleId)
    }

    suspend fun mergeCompatibleCourseFragments(scheduleId: Int) {
        val stored = courseDao.getCourses(scheduleId)
        val courses = normalizeCoursesForSchedule(stored, scheduleId, existing = stored)
        planCourseFragmentMerges(courses).forEach { merge ->
            merge.replacement?.let { courseDao.updateCourse(it.copy(scheduleId = scheduleId)) }
            merge.redundantIds.forEach { courseDao.deleteCourse(it) }
        }
    }

    /**
     * Only a fresh snapshot can remove exams owned by the same `(packId, bindingId)`.
     * Previous accounts' synced exams, legacy unowned rows, regular courses, todos, and manual entries are preserved.
     * Commits the sync version receipt in the same transaction so stale caches can never replay deleted exams.
     */
    suspend fun syncCampusExams(
        config: ScheduleConfigEntity,
        packId: String,
        bindingId: String,
        exams: List<CourseEntity>,
        replaceMissing: Boolean,
        syncVersion: Long = 0L,
        stillCurrent: () -> Boolean,
    ): Int = database.withTransaction {
        val targetId = config.id
        val prefix = CampusExamKeys.bindingPrefix(packId, bindingId)
        require(exams.all { it.externalKey?.startsWith(prefix) == true })
        val current = configDao.getConfig(targetId)
        require(activeScheduleId() == targetId && current != null && current.totalWeeks == config.totalWeeks &&
            scheduleWeekStartDate(current, 1) == scheduleWeekStartDate(config, 1)) { "课表已变更，请重新刷新" }
        check(stillCurrent()) { "学校账号已切换，请重新刷新" }
        val receipts = database.commitReceiptDao()
        val receiptKey = LocalCommitReceipt.campusExamSyncKey(packId, bindingId, targetId)
        val committedVersion = receipts.lastCommit(receiptKey)?.toLongOrNull()
        if (!replaceMissing && committedVersion != null) {
            return@withTransaction 0
        }
        if (replaceMissing && syncVersion > 0L && committedVersion != null && syncVersion < committedVersion) {
            return@withTransaction 0
        }
        val existing = courseDao.getCourses(targetId)
        val existingSynced = existing.filter {
            it.itemType == CourseItemType.EXAM && it.externalKey?.startsWith(prefix) == true
        }
        val existingByKey = existingSynced.groupBy { CampusExamKeys.identityKey(it.externalKey) }
            .mapValues { (_, rows) -> rows.minBy { it.id } }
        val packLegacyPrefix = "campus_exam:$packId:"
        val legacyByKey = existing.filter {
            it.itemType == CourseItemType.EXAM &&
                it.externalKey?.startsWith(packLegacyPrefix) == true &&
                !it.externalKey.startsWith(prefix)
        }.groupBy { CampusExamKeys.identityKey(it.externalKey) }

        // First match by exact scoped externalKey identity (ignoring trailing @date) or unambiguous legacy key.
        val exactMatches = HashMap<Int, CourseEntity>()
        val claimedIds = HashSet<Long>()
        exams.forEachIndexed { index, exam ->
            val examId = CampusExamKeys.examIdFromScopedKey(packId, bindingId, exam.externalKey)
            val matched = CampusExamKeys.identityKey(exam.externalKey)?.let(existingByKey::get)
                ?: examId?.let { id ->
                    legacyByKey[CampusExamKeys.legacyKey(packId, id)]?.singleOrNull()
                }
            if (matched != null && claimedIds.add(matched.id)) {
                exactMatches[index] = matched
            }
        }
        // Fallback within the same (packId, bindingId, scheduleId): if an exam's time/date or legacy hash changed,
        // preserve local color/reminder only when the normalized title maps unambiguously 1-to-1.
        val unmatchedExistingByName = existingSynced
            .filterNot { it.id in claimedIds }
            .groupBy { it.name.trim().lowercase() }
        val unmatchedIncomingByName = exams.indices
            .filterNot { it in exactMatches }
            .groupBy { exams[it].name.trim().lowercase() }
        for ((normalizedName, incomingIndices) in unmatchedIncomingByName) {
            val incomingIdx = incomingIndices.singleOrNull() ?: continue
            val existingRow = unmatchedExistingByName[normalizedName]?.singleOrNull() ?: continue
            if (claimedIds.add(existingRow.id)) {
                exactMatches[incomingIdx] = existingRow
            }
        }

        val normalized = if (exams.isEmpty()) emptyList() else {
            normalizeCoursesForSchedule(
                exams.mapIndexed { index, exam ->
                    val preserved = exactMatches[index]
                    exam.copy(
                        id = preserved?.id ?: 0L,
                        scheduleId = targetId,
                        itemType = CourseItemType.EXAM,
                        customColorArgb = preserved?.customColorArgb ?: exam.customColorArgb,
                        reminderEnabled = preserved?.reminderEnabled ?: exam.reminderEnabled,
                        reminderLeadMinutes = preserved?.reminderLeadMinutes ?: exam.reminderLeadMinutes,
                    )
                },
                targetId,
                existing = existing,
            )
        }
        if (replaceMissing) {
            val keepIds = normalized.mapTo(hashSetOf()) { it.id }
            existingSynced.filterNot { it.id in keepIds }.forEach { courseDao.deleteCourse(it.id) }
        }
        if (normalized.isNotEmpty()) {
            courseDao.insertCourses(normalized)
        }
        if (replaceMissing && syncVersion > 0L) {
            receipts.record(LocalCommitReceipt(receiptKey, syncVersion.toString()))
        }
        check(stillCurrent()) { "学校账号已切换，请重新刷新" }
        normalized.size
    }
}
