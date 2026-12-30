package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.domain.schedule.switchCourseCardGlassMode
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.feature.importing.IcsScheduleCodec
import com.xiaomanjun.sleepdownschedule.glass.ui.buildCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.resolvedCourseCardPalette
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ImportAndOccurrenceRepositoryTest {
    private val courseSelects = java.util.concurrent.atomic.AtomicInteger()
    private lateinit var db: AppDatabase
    private lateinit var repository: ScheduleRepository
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .setQueryCallback({ sql, _ ->
                // Room may also check its invalidation log asynchronously. Count course reads only.
                if (sql.startsWith("SELECT", ignoreCase = true) &&
                    sql.contains(" FROM courses", ignoreCase = true)) courseSelects.incrementAndGet()
            }, java.util.concurrent.Executor { it.run() })
            .allowMainThreadQueries().build()
        repository = ScheduleRepository(db)
        repository.ensureDefaults()
    }
    @After fun close() { db.close() }
    private fun course() = CourseEntity(name = "数学", teacher = null, location = null, weekday = 1,
        periods = listOf(1), weeks = listOf(3, 4, 5), weekParity = WeekParity.ALL, note = null)
    private fun calendar(): ImportDraft = IcsScheduleCodec.parse("""
        BEGIN:VCALENDAR
        BEGIN:VEVENT
        DTSTART:20260907T080000
        DTEND:20260907T093000
        SUMMARY:周一课程
        END:VEVENT
        BEGIN:VEVENT
        DTSTART:20260908T083000
        DTEND:20260908T100000
        SUMMARY:周二课程
        END:VEVENT
        END:VCALENDAR
    """.trimIndent().toByteArray(), defaultConfig()).getOrThrow()

    @Test fun editingAndDeletingCoursesDoesNotTouchTheSameNamedExam() = runBlocking {
        repository.addCourse(course())
        repository.addCourse(course().copy(itemType = CourseItemType.EXAM, weekday = 2))
        val courses = db.courseDao().getCourses(1)
        val exam = courses.single { it.itemType == CourseItemType.EXAM }
        val lesson = courses.single { it.itemType == CourseItemType.COURSE }
        repository.updateRelatedCourses(lesson, lesson.copy(teacher = "老师"))
        val updated = db.courseDao().getCourses(1).single { it.id == lesson.id }
        assertEquals("老师", updated.teacher)
        repository.deleteManagedCourses(1, listOf(updated))
        assertEquals(listOf(exam), db.courseDao().getCourses(1))
    }

    @Test fun automaticColorsSurviveRoomAndBothImportTargets() = runBlocking {
        fun checkDefaults(config: ScheduleConfigEntity) {
            for (glass in listOf(true, false)) {
                val active = config.switchCourseCardGlassMode(glass)
                assertEquals(CourseCardColorMode.COLORFUL, active.courseCardColorMode)
                assertTrue(active.courseCardPalette.isBlank())
            }
        }
        val initial = repository.activeSnapshot().config
        checkDefaults(initial)
        fun asSolid(config: ScheduleConfigEntity) = config.copy(
            courseCardColorMode = CourseCardColorMode.SOLID,
            alternateCourseCardColorMode = CourseCardColorMode.SOLID,
        )
        val incoming = calendar().let { it.copy(config = asSolid(it.config)) }
        for (createNew in listOf(true, false)) {
            val current = repository.activeSnapshot().config
            db.configDao().upsertConfig(asSolid(current))
            val target = repository.importDraft(incoming, createNew, current.id)
            repository.ensureDefaults()
            val stored = repository.activeSnapshot()
            assertEquals(target, stored.config.id)
            checkDefaults(stored.config)
            val palette = resolvedCourseCardPalette(stored.config, emptyList())
            assertEquals(2, buildCourseCardColorAssignments(stored.courses, palette).values.distinct().size)
        }
        assertEquals(CourseCardColorMode.SOLID, db.configDao().getConfig(initial.id)?.courseCardColorMode)
    }

    @Test fun calendarCanCreateAndOverwriteWithoutRejectingOverlappingClockRanges() = runBlocking {
        repository.addCourse(course())
        val created = repository.importDraft(calendar(), true, expectedScheduleId = 1)
        assertTrue(created != 1)
        assertEquals(1, db.courseDao().getCourses(1).size)
        assertEquals(2, db.courseDao().getCourses(created).size)
        val overwritten = repository.importDraft(calendar(), false, expectedScheduleId = created)
        assertEquals(created, overwritten)
        assertEquals(2, db.courseDao().getCourses(created).size)
        assertEquals(3, db.configDao().getPeriods(created).size)
    }

    @Test fun fragmentMergeDoesNotRereadAllCoursesForEachRow() = runBlocking {
        repository.addCourse(course())
        suspend fun removeWeek(week: Int): Int {
            val current = db.courseDao().getCourses(1).first { it.name == "数学" }
            courseSelects.set(0)
            repository.deleteCourseSingleWeek(current, week)
            return courseSelects.get()
        }
        val baseline = removeWeek(3)
        repository.addCourses((1..99).map { course().copy(name = "其他$it") })
        val larger = removeWeek(4)
        assertTrue("expected Room SELECT callbacks", baseline > 0)
        assertEquals(baseline, larger)
        val after = db.courseDao().getCourses(1)
        assertEquals(listOf(5), after.single { it.name == "数学" }.weeks)
        assertEquals(99, after.count { it.name.startsWith("其他") && it.weeks == listOf(3, 4, 5) })
    }

    @Test fun switchedScheduleRejectsQueuedOverwrite() = runBlocking {
        repository.addCourse(course())
        val originalId = repository.snapshot().config.id
        repository.importDraft(calendar(), true, originalId)
        val before = repository.snapshot()
        assertTrue(runCatching { repository.importDraft(calendar(), false, originalId) }.isFailure)
        assertEquals(before, repository.snapshot())
    }

    @Test fun staleEditorCannotReplaceOrDeleteNewerCourse() = runBlocking {
        repository.addCourse(course())
        val original = repository.snapshot().courses.single()
        val edited = original.copy(name = "旧窗口")
        repository.updateCourse(original, original.copy(note = "后续修改"))
        val before = repository.snapshot()
        assertTrue(runCatching { repository.updateCourse(original, edited) }.isFailure)
        assertTrue(runCatching { repository.replaceCourseGroup(listOf(original), listOf(edited)) }.isFailure)
        assertTrue(runCatching { repository.updateCourseSingleWeek(original, edited, 3) }.isFailure)
        assertTrue(runCatching { repository.deleteCourses(listOf(original)) }.isFailure)
        assertEquals(before, repository.snapshot())
    }

    @Test fun failedImportLeavesOriginalDataAndAllowsRetry() = runBlocking {
        repository.addCourse(course())
        val before = db.courseDao().getCourses(1)
        val invalid = calendar().copy(courses = listOf(course().copy(customStartTime = "10:00", customEndTime = "08:00")))
        assertTrue(runCatching { repository.importDraft(invalid, false, expectedScheduleId = 1) }.isFailure)
        assertEquals(before, db.courseDao().getCourses(1))
        assertTrue(runCatching { repository.importDraft(invalid, true, expectedScheduleId = 1) }.isFailure)
        assertEquals(1, db.scheduleProfileDao().getProfiles().size)
        repository.importDraft(calendar(), false, expectedScheduleId = 1)
        assertEquals(2, db.courseDao().getCourses(1).size)
    }

    @Test fun singleWeekEditPreservesAnotherRowsSourcePaletteAndIdentity() = runBlocking {
        repository.addCourse(course())
        val original = db.courseDao().getCourses(1).single()
        repository.addCourse(original.copy(id = 0, weekday = 2, weeks = listOf(3), sourcePaletteIndex = 4))
        val imported = db.courseDao().getCourses(1).single { it.sourcePaletteIndex == 4 }

        repository.updateCourseSingleWeek(original, original.copy(weekday = 2, weeks = listOf(3)), 3)

        val result = db.courseDao().getCourses(1)
        assertEquals(imported, result.single { it.id == imported.id })
        assertEquals(listOf(4, 5), result.single { it.weekday == 1 }.weeks)
        assertEquals(listOf(3), result.single { it.weekday == 2 && it.sourcePaletteIndex == null }.weeks)
    }

    @Test fun singleWeekEditMergesIdenticalFragmentWithoutReplacingItsId() = runBlocking {
        repository.addCourse(course())
        val original = db.courseDao().getCourses(1).single()
        val existingOnLaterWeek = original.copy(id = 0, weekday = 2, weeks = listOf(4))
        repository.addCourse(existingOnLaterWeek)
        val existing = db.courseDao().getCourses(1).single { it.weekday == 2 }

        repository.updateCourseSingleWeek(original, original.copy(id = 0, weekday = 2, weeks = listOf(3)), 3)

        val result = db.courseDao().getCourses(1)
        assertEquals(existing.copy(weeks = listOf(3, 4)), result.single { it.weekday == 2 })
        assertEquals(listOf(4, 5), result.single { it.weekday == 1 }.weeks)
    }

    @Test fun sameWeekMoveOntoIdenticalCourseRejectsWithoutDroppingOccurrence() = runBlocking {
        val mondayCourse = course().copy(weekday = 1, periods = listOf(1, 2), weeks = listOf(1))
        val tuesdayIdentical = mondayCourse.copy(weekday = 2)
        val wednesdayDifferent = mondayCourse.copy(name = "物理", weekday = 3)
        repository.addCourses(listOf(mondayCourse, tuesdayIdentical, wednesdayDifferent))
        val stored = db.courseDao().getCourses(1)
        val monday = stored.single { it.weekday == 1 }

        val failure = runCatching {
            repository.updateCourseSingleWeek(monday, monday.copy(weekday = 2, weeks = listOf(1)), 1)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(stored, db.courseDao().getCourses(1))

        // Overlapping a DIFFERENT course remains allowed.
        repository.updateCourseSingleWeek(monday, monday.copy(weekday = 3, weeks = listOf(1)), 1)
        val after = db.courseDao().getCourses(1)
        assertEquals(3, after.size)
        assertEquals(1, after.count { it.name == "数学" && it.weekday == 3 && it.weeks == listOf(1) })
        assertEquals(1, after.count { it.name == "物理" && it.weekday == 3 && it.weeks == listOf(1) })
    }

    @Test fun copyCoursesDetectsDateRuleTimetableConflictInTargetWeek() = runBlocking {
        val termStart = java.time.LocalDate.of(2026, 9, 7)
        val week2Monday = termStart.plusWeeks(1)
        val baseSchemeId = db.periodSchemeDao().upsertScheme(
            com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity(
                scheduleId = 0, name = "常规", publicId = "base-n22",
                morningPeriodCount = 1, noonPeriodCount = 0, afternoonPeriodCount = 0, eveningPeriodCount = 0,
            )
        )
        val shiftedSchemeId = db.periodSchemeDao().upsertScheme(
            com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity(
                scheduleId = 0, name = "延迟作息", publicId = "shifted-n22",
                morningPeriodCount = 1, noonPeriodCount = 0, afternoonPeriodCount = 0, eveningPeriodCount = 0,
            )
        )
        db.periodSchemeDao().upsertTimes(listOf(
            com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity(baseSchemeId, 1, "08:00", "08:45"),
            com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity(shiftedSchemeId, 1, "08:30", "09:15"),
        ))
        val comboId = db.timetableDao().putCombo(
            com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity(name = "测试组合", baseSchemeId = baseSchemeId)
        )
        db.timetableDao().putRules(listOf(
            com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity(
                comboId = comboId, position = 0, schemeId = shiftedSchemeId,
                startDate = week2Monday.toString(), endDate = week2Monday.toString(),
            )
        ))
        val currentConfig = db.configDao().getConfig(1)!!
        db.configDao().upsertConfig(currentConfig.copy(
            termStartDate = termStart.toString(),
            autoCurrentWeek = true,
            activePeriodSchemeId = baseSchemeId,
            activeTimetableComboId = comboId,
        ))

        val fixedBlocker = CourseEntity(
            name = "固定安排", teacher = null, location = null, weekday = 1,
            periods = listOf(1), weeks = listOf(2), weekParity = WeekParity.ALL, note = null,
            customStartTime = "08:55", customEndTime = "09:10", scheduleId = 1,
        )
        repository.addCourse(fixedBlocker)
        val before = db.courseDao().getCourses(1)

        val candidate = CourseEntity(
            name = "待复制课程", teacher = null, location = null, weekday = 1,
            periods = listOf(1), weeks = listOf(2), weekParity = WeekParity.ALL, note = null,
            scheduleId = 1,
        )
        val failure = runCatching { repository.copyCourses(listOf(candidate)) }.exceptionOrNull()
        assertTrue("Expected date-rule conflict failure, got $failure", failure is IllegalArgumentException)
        assertEquals(before, db.courseDao().getCourses(1))
    }

    @Test fun movingOntoAnExistingOccurrenceKeepsBothWeeks() = runBlocking {
        repository.addCourse(course())
        val original = db.courseDao().getCourses(1).single()
        val failure = runCatching {
            repository.updateCourseSingleWeek(original, original.copy(weeks = listOf(4)), 3)
        }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(listOf(original), db.courseDao().getCourses(1))
    }

    @Test fun moveOneOccurrenceAcrossWeeksPreservesAllOtherOccurrences() = runBlocking {
        repository.addCourse(course())
        val original = db.courseDao().getCourses(1).single()
        repository.updateCourseSingleWeek(original, original.copy(weekday = 5, weeks = listOf(4)), 3)
        val result = db.courseDao().getCourses(1)
        assertEquals(listOf(4, 5), result.single { it.weekday == 1 }.weeks)
        assertEquals(listOf(4), result.single { it.weekday == 5 }.weeks)
    }

    @Test fun changingSeveralWeekdaysForOneWeekPreservesOtherWeeksAndTheOverlappingCourse() = runBlocking {
        repository.addCourse(course())
        repository.addCourse(course().copy(name = "英语", weekday = 2, weeks = listOf(3)))
        val before = db.courseDao().getCourses(1)
        val original = before.single { it.name == "数学" }
        val overlap = before.single { it.name == "英语" }

        repository.updateCourseGroupSingleWeek(
            originals = listOf(original),
            edited = listOf(original.copy(weekday = 2), original.copy(weekday = 4)),
            sourceWeek = 3,
            destinationWeek = 3
        )

        val after = db.courseDao().getCourses(1)
        assertEquals(overlap, after.single { it.name == "英语" })
        assertEquals(mapOf(1 to listOf(4, 5), 2 to listOf(3), 4 to listOf(3)),
            after.filter { it.name == "数学" }.associate { it.weekday to it.weeks })
    }

    @Test fun invalidWeekdayInASingleWeekEditLeavesEveryOccurrenceInPlace() = runBlocking {
        repository.addCourse(course())
        val before = db.courseDao().getCourses(1)
        val original = before.single()

        assertTrue(runCatching {
            repository.updateCourseGroupSingleWeek(
                originals = before,
                edited = listOf(original.copy(weekday = 2), original.copy(weekday = 8)),
                sourceWeek = 3,
                destinationWeek = 3
            )
        }.isFailure)
        assertEquals(before, db.courseDao().getCourses(1))
    }

    @Test fun importingNewScheduleDoesNotInheritOldScheduleAdjustments() = runBlocking {
        val oldAdjustments = listOf(
            com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment("2026-12-21", null, "旧表停课"),
            com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleAdjustment("2026-12-26", "2026-12-21", "旧表补课"),
        )
        val current = db.configDao().getConfig(1)!!
        val withOldAdjustments = current.copy(
            scheduleAdjustmentsJson = com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments(oldAdjustments),
        )
        db.configDao().upsertConfig(withOldAdjustments)

        val draftFromIcs = IcsScheduleCodec.parse("""
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART:20260907T080000
            DTEND:20260907T084500
            SUMMARY:新表课程
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray(), withOldAdjustments).getOrThrow()
        assertTrue(com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(draftFromIcs.config.scheduleAdjustmentsJson).isEmpty())

        val newId = repository.importDraft(draftFromIcs, createNewSchedule = true, expectedScheduleId = 1)
        val savedNewConfig = db.configDao().getConfig(newId)!!
        assertTrue(com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(savedNewConfig.scheduleAdjustmentsJson).isEmpty())
        assertEquals(
            oldAdjustments,
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(db.configDao().getConfig(1)!!.scheduleAdjustmentsJson)
        )
    }

    @Test fun overwriteImportPreservesExamsAndTodosByDefaultAndDeletesOnlyWhenExplicitlyRequested() = runBlocking {
        repository.addCourses(listOf(
            course().copy(name = "旧课程"),
            course().copy(name = "高数期末", itemType = CourseItemType.EXAM, weekday = 3),
            course().copy(name = "个人待办", itemType = CourseItemType.TODO, weekday = 4),
        ))

        repository.importDraft(calendar(), createNewSchedule = false, expectedScheduleId = 1)
        val afterDefault = db.courseDao().getCourses(1)
        assertEquals(listOf("周一课程", "周二课程"), afterDefault.filter { it.itemType == CourseItemType.COURSE }.map { it.name }.sorted())
        assertEquals(listOf("高数期末"), afterDefault.filter { it.itemType == CourseItemType.EXAM }.map { it.name })
        assertEquals(listOf("个人待办"), afterDefault.filter { it.itemType == CourseItemType.TODO }.map { it.name })

        repository.importDraft(calendar(), createNewSchedule = false, expectedScheduleId = 1, replaceNonCourseItems = true)
        val afterFullReplace = db.courseDao().getCourses(1)
        assertEquals(2, afterFullReplace.size)
        assertTrue(afterFullReplace.all { it.itemType == CourseItemType.COURSE })
    }

    @Test fun staleImportOverwriteVersionRejectsConcurrentEditToSameScheduleId() = runBlocking {
        repository.addCourse(course().copy(name = "原课程"))
        val snap = repository.activeSnapshot()
        val capturedVersion = com.xiaomanjun.sleepdownschedule.domain.schedule.importOverwriteVersion(
            snap.config, snap.periods, snap.courses, snap.timetableCatalog
        )

        val existing = db.courseDao().getCourses(1).single()
        repository.updateCourse(existing, existing.copy(location = "新教室 302"))
        val beforeAttempt = db.courseDao().getCourses(1)

        val failure = runCatching {
            repository.importDraft(
                draft = calendar(),
                createNewSchedule = false,
                expectedScheduleId = 1,
                expectedTargetVersion = capturedVersion,
            )
        }.exceptionOrNull()
        assertTrue("Expected stale version rejection, got $failure", failure is IllegalArgumentException)
        assertEquals(beforeAttempt, db.courseDao().getCourses(1))
    }
}
