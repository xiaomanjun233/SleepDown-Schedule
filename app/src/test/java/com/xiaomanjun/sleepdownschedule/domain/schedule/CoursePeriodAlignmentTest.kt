package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.course.editor.courseEditorDraft
import com.xiaomanjun.sleepdownschedule.feature.course.editor.toCourses
import com.xiaomanjun.sleepdownschedule.feature.home.day.weekCourseBuckets
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.remainingCoursesForTodayWidget
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CoursePeriodAlignmentTest {
    @Test fun legacyLessonClocksMapByActualTimeAndOnlyCompleteConsecutiveMatchesBecomePeriods() {
        assertEquals(listOf(1, 2), matchingPeriodIndicesForCourseClock("08:00", "09:40",
            "7,08:00-08:45;8,08:55-09:40", listOf(7, 8), bells))
        assertTrue(matchingPeriodIndicesForCourseClock("08:00", "09:40",
            "1,08:00-08:46;2,08:55-09:40", listOf(1, 2), bells).isEmpty())
        assertTrue(matchingPeriodIndicesForCourseClock("08:00", "10:45",
            "1,08:00-08:45;3,10:00-10:45", listOf(1, 3), bells).isEmpty())
        assertTrue(matchingPeriodIndicesForCourseClock(null, null,
            "1,08:00-08:45", listOf(1, 2), bells).isEmpty())
    }

    private val config = defaultConfig().copy(currentWeek = 1, autoCurrentWeek = false)
    private val bells = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "08:55", "09:40"),
        PeriodEntity(3, "10:00", "10:45"), PeriodEntity(4, "10:55", "11:40"))
    private fun course(indices: List<Int> = listOf(3, 4), start: String? = null, end: String? = null,
        custom: String? = null) = captureOriginalPeriodTimes(CourseEntity(7, "课程", null, null, 1,
        indices, listOf(1, 2), WeekParity.ALL, null, start, end, customPeriodTimes = custom), bells)
    private fun time(course: CourseEntity, targets: List<PeriodEntity>) = projectCourseArrangement(course,
        config.copy(periodAlignmentMode = PeriodAlignmentMode.TIME), targets)

    @Test fun reopeningStoredMixedClocksUsesTheCurrentGridWithoutRewritingSources() {
        val grid = listOf(PeriodEntity(1, "08:30", "09:10"), PeriodEntity(2, "09:15", "09:55"),
            PeriodEntity(3, "10:10", "10:50"), PeriodEntity(4, "10:55", "11:35"),
            PeriodEntity(5, "19:40", "20:20"), PeriodEntity(6, "20:20", "21:00"))
        // Older imports can have exact clocks on every row and no original-time snapshot.
        val ordinary = course(listOf(1, 2), "08:30", "09:55").copy(originalPeriodTimes = null)
        val shifted = course(listOf(3, 4), "10:30", "11:55").copy(id = 8, originalPeriodTimes = null)
        val continuous = course(listOf(6), "19:40", "21:00").copy(id = 9, originalPeriodTimes = null)
        val stored = listOf(ordinary, shifted, continuous)
        PeriodAlignmentMode.entries.forEach { mode ->
            val reopened = AppState(courses = stored, allCourses = stored, periods = grid,
                config = config.copy(periodAlignmentMode = mode)).withEffectiveCourseArrangements()
            assertFalse(reopened.courses[0].hasCustomTime())
            assertTrue(reopened.courses[1].hasCustomTime())
            assertEquals("10:30 - 11:55", courseTimeLabel(reopened.courses[1], grid))
            assertFalse(reopened.courses[2].hasCustomTime())
            assertEquals(listOf(5, 6), reopened.courses[2].displayPeriodIndices())
            assertEquals(stored, reopened.courses.map { it.arrangementForWrite() })
            assertEquals(reopened.courses, reopened.allCourses)
        }
        assertEquals(listOf(1, 2), matchingPeriodIndicesForTimeRange(LocalTime.parse("08:30"), LocalTime.parse("09:55"), grid))
        assertTrue(matchingPeriodIndicesForTimeRange(LocalTime.parse("10:30"), LocalTime.parse("11:55"), grid).isEmpty())
    }

    @Test fun indexUsesCompleteTargetBellsAndPreservesTheSource() {
        val source = course()
        val target = listOf(PeriodEntity(3, "13:00", "14:00"))
        val displayed = projectCourseArrangement(source, config, target)
        assertEquals(listOf(3), displayed.displayPeriodIndices())
        assertEquals(listOf(4), displayed.arrangementProjection!!.hiddenPeriods)
        assertEquals(LocalTime.parse("13:00"), courseStartTime(displayed, target))
        assertEquals(LocalTime.parse("14:00"), courseEndTime(displayed, target))
        assertEquals(source, displayed.originalArrangement())
        assertEquals(source.originalTimeSegments(), displayed.originalTimeSegments())
        assertEquals(listOf(3, 4), projectCourseArrangement(displayed, config, bells).periods)
    }

    @Test fun sourceAuditDoesNotOverrideTheSelectedTimeBinding() {
        val source = course().copy(originalPeriodTimes = "3,08:30-08:40;4,09:00-09:10")
        val displayed = time(source, bells)
        assertEquals(listOf(3, 4), displayed.periods)
        assertEquals(listOf("10:00-10:45", "10:55-11:40"),
            courseTimeSegments(displayed, bells).map { "${it.start}-${it.end}" })
        assertEquals(source.originalPeriodTimes, displayed.originalArrangement().originalPeriodTimes)
    }

    @Test fun onlyPositiveOverlapMatchesAndBreaksNeverSnapToTheLastLesson() {
        listOf("08:45-08:55", "06:00-07:00", "12:00-13:00", "09:40-10:00").forEach { range ->
            val source = freezeLegacyTimeAlignment(course(listOf(3)).copy(originalPeriodTimes = "3,$range"))
            val displayed = time(source,bells)
            assertFalse(range, displayed.isHiddenByPeriodAlignment())
            assertEquals(listOf(3),displayed.periods)
            assertEquals(range.substringBefore('-'),courseStartTime(displayed,bells).toString())
            assertEquals(1,courseReminderSessions(displayed,bells).size)
        }
        assertEquals(listOf(1), time(freezeLegacyTimeAlignment(course(listOf(3)).copy(originalPeriodTimes = "3,08:44-08:55")), bells).displayPeriodIndices())
    }

    @Test fun partialCustomOverrideDoesNotFillAnUnmatchedMiddleLesson() {
        val source = course(listOf(1, 2, 3), custom = "2,12:01-12:19")
        val displayed = time(source, bells)
        val normal = displayed.arrangementProjection!!.times.filterNot { it.exact }.map { it.time.index }
        assertEquals(listOf(1, 3), normal)
        val exact = displayed.arrangementProjection!!.times.single { it.exact }.time
        assertEquals(LocalTime.parse("12:01"), exact.start)
        assertEquals(LocalTime.parse("12:19"), exact.end)
        val fragments = courseAlignmentFragments(displayed, bells)
        assertEquals(3, fragments.size)
        assertTrue(fragments.any { courseNeedsSupplementaryWeekRow(it, bells) })
        assertFalse(fragments.filterNot { it.hasCustomTime() }.any { courseTimeSegments(it,bells).any { time -> time.index==2 } })
    }

    @Test fun wholeCustomTimeRemainsVisibleEvenWithoutItsOriginalNumber() {
        val source = course(listOf(14), "06:01", "06:29")
        PeriodAlignmentMode.entries.forEach { mode ->
            val displayed = projectCourseArrangement(source, config.copy(periodAlignmentMode = mode), bells)
            assertFalse(displayed.isHiddenByPeriodAlignment())
            assertEquals("06:01 - 06:29", courseTimeLabel(displayed, bells))
            assertTrue(courseNeedsSupplementaryWeekRow(displayed, bells))
            assertEquals(source, displayed.originalArrangement())
        }
    }

    @Test fun matchingWholeCustomClockDisplaysAsOrdinaryAndPreservesSavedSource() {
        val source = course(listOf(1, 2), "08:00", "09:40")
        PeriodAlignmentMode.entries.forEach { mode ->
            val displayed = projectCourseArrangement(source, config.copy(periodAlignmentMode = mode), bells)
            assertFalse(displayed.hasCustomTime())
            assertTrue(displayed.arrangementProjection!!.times.none { it.exact })
            assertEquals("08:00",displayed.customStartTime)
            assertFalse(courseAllowsWeekPeriodDrag(displayed))
            assertEquals(listOf(1, 2), courseAlignmentFragments(displayed, bells).single().periods)
            assertEquals(source.copy(name = "改名"), displayed.copy(name = "改名").arrangementForWrite())
        }
    }

    @Test fun matchingLessonClocksUseActualTargetNumbersWithoutLosingOriginalNumbers() {
        val source = course(listOf(13, 14), "08:00", "09:40", "13,08:00-08:45;14,08:55-09:40")
        val displayed = time(source, bells)
        assertEquals(listOf(1, 2), displayed.displayPeriodIndices())
        assertFalse(displayed.hasCustomTime())
        assertEquals(source.customPeriodTimes,displayed.customPeriodTimes)
        assertEquals(source, displayed.arrangementForWrite())
    }

    @Test fun almostMatchingAndPartiallyMatchingClocksKeepTheirExactTimes() {
        val almost = time(course(listOf(1, 2), "08:01", "09:40"), bells)
        assertTrue(almost.hasCustomTime())
        assertEquals(LocalTime.parse("08:01"), courseStartTime(almost, bells))
        val partial = time(course(listOf(1, 2), custom = "1,08:00-08:45;2,08:56-09:40"), bells)
        assertTrue(partial.hasCustomTime())
        val fragments = courseAlignmentFragments(partial, bells)
        assertEquals(2, fragments.size)
        assertFalse(fragments.first().hasCustomTime())
        assertTrue(fragments.last().hasCustomTime())
        assertEquals(LocalTime.parse("08:56"), courseStartTime(fragments.last(), bells))
    }

    @Test fun changingSchemeRestoresTheOriginalCustomClock() {
        val source = course(listOf(1, 2), "08:00", "09:40")
        val ordinary = time(source, bells)
        val shifted = bells.map { it.copy(startTime = LocalTime.parse(it.startTime).plusHours(1).toString(),
            endTime = LocalTime.parse(it.endTime).plusHours(1).toString()) }
        val displayed = time(ordinary, shifted)
        assertTrue(displayed.hasCustomTime())
        assertEquals("08:00 - 09:40", courseTimeLabel(displayed, shifted))
        assertEquals(source, displayed.originalArrangement())
    }

    @Test fun matchingEndpointsDoNotNormalizeOverlappingOrUnorderedLessons() {
        val source = course(listOf(1, 2), "08:00", "09:40")
        val overlapping = listOf(PeriodEntity(1, "08:00", "09:00"), PeriodEntity(2, "08:55", "09:40"))
        assertTrue(time(source, overlapping).hasCustomTime())
        val unordered = listOf(bells[0], PeriodEntity(2, "13:00", "13:45"), bells[1].copy(periodIndex = 3))
        assertTrue(time(source, unordered).hasCustomTime())
    }

    @Test fun completePerLessonCustomClocksRemainExactInBothModes() {
        val source = course(listOf(13, 14), "12:01", "14:29", "13,12:01-12:29;14,14:01-14:29")
        PeriodAlignmentMode.entries.forEach { mode ->
            val displayed = projectCourseArrangement(source, config.copy(periodAlignmentMode = mode), bells)
            assertEquals(listOf("12:01-12:29", "14:01-14:29"),
                courseTimeSegments(displayed, bells).map { "${it.start}-${it.end}" })
            assertEquals(2, courseReminderSessions(displayed, bells).size)
            assertTrue(courseReminderSessions(displayed, bells).all { courseNeedsSupplementaryWeekRow(it, bells) })
        }
    }

    @Test fun exactClocksSharingOneAnchorKeepDistinctProviderIds() {
        val source = course(listOf(13, 14), custom = "13,12:01-12:29;14,14:01-14:29")
        val state = AppState(courses = listOf(source), config = config, periods = bells).withEffectiveCourseArrangements()
        val exported = ColorOSCourseMapper.export(LocalDate.parse("2026-10-05"), state)
        val rows = Json.parseToJsonElement(exported.json).jsonArray
        assertEquals(2, rows.size)
        assertEquals(2, rows.map { it.jsonObject.getValue("id").jsonPrimitive.content }.distinct().size)
        assertEquals(listOf("12:01", "14:01"), rows.map { it.jsonObject.getValue("startTime").jsonPrimitive.content })
    }

    @Test fun partialCustomNormalizationAcceptsOnlyNamedLessons() {
        assertEquals(NormalizedCourseClock(null, null, "2,09:03-09:22"),
            normalizeCourseClock(null, null, "2,09:03-09:22", listOf(1, 2, 3)))
        assertThrows(IllegalArgumentException::class.java) {
            normalizeCourseClock(null, null, "4,09:03-09:22", listOf(1, 2, 3))
        }
    }

    @Test fun editPreviewKeepsMetadataSourceAndCapturesExplicitNewPeriods() {
        val raw = course(listOf(2))
        val target = listOf(PeriodEntity(1, "08:20", "09:15"), PeriodEntity(2, "09:25", "10:10"))
        val state = AppState(courses = listOf(raw), config = config.copy(periodAlignmentMode = PeriodAlignmentMode.TIME),
            periods = target).withEffectiveCourseArrangements()
        val renamed = state.previewCourseEdits(listOf(raw.copy(name = "改名"))).single()
        assertEquals(listOf(2), renamed.periods)
        assertEquals(raw.originalPeriodTimes, renamed.originalArrangement().originalPeriodTimes)
        val edited = state.previewCourseEdits(listOf(raw.copy(periods = listOf(1), originalPeriodTimes = null))).single()
        assertEquals(listOf(1), edited.periods)
        assertEquals("1,08:20-09:15", edited.originalArrangement().originalPeriodTimes)
    }

    @Test fun metadataEditingKeepsHiddenLessonsAndNonContiguousSourceNumbers() {
        val source = course(listOf(1, 3, 4))
        val displayed = projectCourseArrangement(source, config, bells.take(2))
        assertEquals(source.copy(name = "改名"), displayed.copy(name = "改名").arrangementForWrite())
        val original = displayed.originalArrangement()
        val values = listOf(1, 2, 3, 4)
        val draft = courseEditorDraft(listOf(original), values, 16)
        assertEquals(4, draft.periodEnd)
        val renamed = draft.copy(name = "改名").toCourses(listOf(original), values, true).single()
        assertEquals(source.copy(name = "改名"), renamed)
        val explicit = draft.copy(periodEnd = 2).toCourses(listOf(original), values, true).single()
        assertEquals(listOf(1, 2), explicit.periods)
        assertNull(explicit.originalPeriodTimes)
    }

    @Test fun originalClockSurvivesRenamingRetimingOrRemovingTheOldScheme() {
        val source = course()
        val targets = bells.map { it.copy(startTime = LocalTime.parse(it.startTime).plusHours(3).toString(),
            endTime = LocalTime.parse(it.endTime).plusHours(3).toString()) }
        val byIndex = projectCourseArrangement(source, config, targets)
        val byTime = time(byIndex, bells)
        assertEquals(listOf(3, 4), byTime.periods)
        assertEquals(source, byTime.originalArrangement())
    }

    @Test fun everyReadConsumerUsesTheSameEffectiveClockAndSkipsHiddenOrdinaryCourses() {
        val source = course()
        val hidden = course(listOf(4)).copy(id = 8)
        val target = bells.take(3)
        val state = AppState(courses = listOf(source, hidden), config = config, periods = target).withEffectiveCourseArrangements()
        val monday = LocalDate.parse("2026-10-05")
        val today = coursesForDate(state, monday)
        assertEquals(listOf(7L), today.map { it.id })
        assertEquals(today, remainingCoursesForTodayWidget(today, state.periods, java.time.LocalTime.MIN))
        assertEquals(today, weekCourseBuckets(state.courses, 1).visibleCourses)
        assertEquals(LocalTime.parse("10:00"), courseStartTime(today.single(), target))
        assertEquals(LocalTime.parse("10:45"), courseEndTime(today.single(), target))
        val zone = ZoneId.of("Asia/Shanghai")
        val windows = courseQuietWindows(state, CourseQuietSettings(doNotDisturbEnabled = true), monday, zone)
        val window = windows.first()
        assertEquals(monday.atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), window.start)
        assertEquals(monday.atTime(10, 45).atZone(zone).toInstant().toEpochMilli(), window.end)
        val exported = ColorOSCourseMapper.export(monday, state, zone)
        assertEquals(1, exported.exportedCount)
    }

    @Test fun newConflictsAreVisibleInPreviewWithoutChangingEitherSource() {
        val first = course(listOf(1))
        val second = course(listOf(2)).copy(id = 8, name = "第二门",customStartTime="08:50",customEndTime="09:10")
        val impact = previewCourseAlignment(listOf(first, second), config, bells,
            config,bells.map { if(it.periodIndex==1) it.copy(endTime="09:00") else it })
        assertEquals(1, impact.conflicts.size)
        assertEquals(first, impact.courses.first().originalArrangement())
        assertTrue(impact.summary().contains("新增 1 处时间冲突"))
    }
}
