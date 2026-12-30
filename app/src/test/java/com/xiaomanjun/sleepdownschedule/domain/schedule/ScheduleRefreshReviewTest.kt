package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleRefreshReviewTest {
    private fun course(id: Long, name: String = "数学", weekday: Int = 1) = RefreshCourse.from(
        CourseEntity(id = id, name = name, teacher = "张老师", location = "101", weekday = weekday,
            periods = listOf(1, 2), weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = null))

    @Test fun unchangedContentIgnoresOrderIdsAndLocalColor() {
        val before = listOf(course(8).copy(color = 123), course(9, "英语"))
        val after = before.reversed().map { it.copy(id = 0, color = null, weeks = it.weeks.reversed()) }
        assertTrue(refreshDifferences(before, after).isEmpty())
    }

    @Test fun uniqueLessonCanMoveAndRetainItsIdentityAndColor() {
        val before = listOf(course(8).copy(color = 123))
        val after = listOf(course(0, weekday = 3).copy(location = "202"))
        val changes = refreshDifferences(before, after)
        assertEquals(1, changes.size)
        assertEquals(before, mergeReviewedRefresh(before, changes, emptySet()))
        val chosen = mergeReviewedRefresh(before, changes, setOf(0)).single()
        assertEquals(8L, chosen.id)
        assertEquals(123L, chosen.color)
        assertEquals(3, chosen.weekday)
        assertEquals("202", chosen.location)
    }

    @Test fun ambiguousRepeatedLessonsAreListedSeparatelyInsteadOfGuessing() {
        val before = listOf(course(1, weekday = 1), course(2, weekday = 2))
        val after = listOf(course(0, weekday = 3), course(0, weekday = 4))
        val changes = refreshDifferences(before, after)
        assertEquals(4, changes.size)
        assertTrue(changes.none { it.before != null && it.after != null })
        assertEquals(before, mergeReviewedRefresh(before, changes, emptySet()))
        assertEquals(after, mergeReviewedRefresh(before, changes, changes.indices.toSet()))
    }

    @Test fun individualSelectionKeepsUnchangedAndUnselectedCourses() {
        val before = listOf(course(1), course(2, "英语"), course(3, "物理"))
        val after = listOf(course(0).copy(location = "202"), course(0, "物理"), course(0, "化学"))
        val changes = refreshDifferences(before, after)
        val selected = changes.indices.filter { changes[it].after?.name == "化学" }.toSet()
        val merged = mergeReviewedRefresh(before, changes, selected)
        assertEquals(4, merged.size)
        assertTrue(merged.containsAll(before))
        assertEquals(0L, merged.single { it.name == "化学" }.id)
    }

    @Test fun exactDuplicateMatchesConsumeOneOccurrenceAtATime() {
        val changes = refreshDifferences(listOf(course(1), course(2)), listOf(course(0)))
        assertEquals(1, changes.size)
        assertNull(changes.single().after)
    }

    @Test fun aLongerLastLessonIsOneChangeWithoutLosingEitherLocalIdentity() {
        val regular = course(8).copy(weeks = (1..13).toList(), periods = listOf(12, 13, 14), color = 101)
        val shorter = regular.copy(id = 9, weeks = listOf(14), periods = listOf(12), color = 202)
        val old = listOf(regular, shorter)
        val fetched = listOf(regular.copy(id = 0, weeks = (1..14).toList(), color = null))
        val changes = refreshDifferences(old, fetched)
        assertEquals(shorter, changes.single().displayedBefore)
        assertEquals(listOf(14), changes.single().after!!.weeks)
        assertEquals(old, mergeReviewedRefresh(old, changes, emptySet()))
        val applied = mergeReviewedRefresh(old, changes, setOf(0))
        assertEquals(listOf(regular, shorter.copy(periods = regular.periods)), applied)
        assertTrue(refreshDifferences(applied, fetched).isEmpty())
        assertTrue(refreshDifferences(fetched, applied).isEmpty())
    }

    @Test fun shorterLastLessonSplitsOnlyTheAffectedWeeksAndKeepsTheRest() {
        val whole = course(7).copy(weeks = (1..14).toList(), color = 100)
        val earlier = whole.copy(id = 0, weeks = (1..13).toList(), color = null)
        val last = earlier.copy(weeks = listOf(14), periods = listOf(1))
        val changes = refreshDifferences(listOf(whole), listOf(last, earlier))
        assertEquals(last.weeks, changes.single().displayedBefore!!.weeks)
        assertEquals(listOf(whole), mergeReviewedRefresh(listOf(whole), changes, emptySet()))
        assertEquals(listOf(whole.copy(weeks = earlier.weeks), last.copy(color = 100)),
            mergeReviewedRefresh(listOf(whole), changes, setOf(0)))
    }

    @Test fun ambiguousPartialOrUnrelatedLessonsAreNeverFolded() {
        val whole = course(0).copy(weeks = listOf(1, 2, 3))
        val first = course(3)
        val last = course(4).copy(weeks = listOf(3), periods = listOf(1))
        for (other in listOf(last.copy(weeks = listOf(2, 3)), last.copy(weeks = listOf(4)),
            last.copy(teacher = "另一位老师"), last.copy(location = "302"), last.copy(periods = listOf(7)),
            last.copy(parity = WeekParity.ODD.name))) {
            assertEquals(2, refreshDifferences(listOf(first, other), listOf(whole)).size)
        }
    }

    @Test fun refreshChecksDateRulesOnEachTeachingWeekOnly() {
        val config = defaultConfig().copy(termStartDate = "2026-09-07", activeTimetableComboId = 10)
        val catalog = TimetableCatalog(
            times = listOf(PeriodSchemeTimeEntity(1, 1, "08:00", "08:45")),
            combos = listOf(TimetableComboEntity(10, "秋季", 1)),
            rules = listOf(TimetableDateRuleEntity(10, 0, 2, "2026-09-14", "2026-09-14")),
        )
        val incoming = course(0).entity(1).copy(periods = listOf(1))
        validateRefreshedCourse(incoming.copy(weekParity = WeekParity.ODD), config, emptyList(), catalog)
        assertThrows(IllegalArgumentException::class.java) {
            validateRefreshedCourse(incoming, config, emptyList(), catalog)
        }
    }

    @Test fun timingGuardIgnoresAppearanceButDetectsPeriodAndTermChanges() {
        val config = defaultConfig()
        val periods = listOf(PeriodEntity(1, "08:00", "08:45"))
        val key = refreshTimingKey(config, periods)
        assertEquals(key, refreshTimingKey(config.copy(cardAlpha = 0.5f), periods))
        assertNotEquals(key, refreshTimingKey(config.copy(totalWeeks = 16), periods))
        assertNotEquals(key, refreshTimingKey(config, listOf(periods.single().copy(startTime = "08:10"))))
        val catalogBase = TimetableCatalog(
            times = listOf(PeriodSchemeTimeEntity(1, 1, "08:00", "08:45"), PeriodSchemeTimeEntity(2, 1, "08:30", "09:15")),
            combos = listOf(TimetableComboEntity(10, "秋季", 1)),
            rules = listOf(TimetableDateRuleEntity(10, 0, 2, "2026-09-14", "2026-09-20")),
        )
        val comboConfig = config.copy(activePeriodSchemeId = 1, activeTimetableComboId = 10)
        val comboKey = refreshTimingKey(comboConfig, periods, catalogBase)
        assertNotEquals(key, comboKey)
        assertNotEquals(
            comboKey,
            refreshTimingKey(
                comboConfig,
                periods,
                catalogBase.copy(rules = listOf(TimetableDateRuleEntity(10, 0, 2, "2026-09-15", "2026-09-20"))),
            )
        )
        assertNotEquals(
            comboKey,
            refreshTimingKey(
                comboConfig,
                periods,
                catalogBase.copy(
                    times = listOf(
                        PeriodSchemeTimeEntity(1, 1, "08:00", "08:45"),
                        PeriodSchemeTimeEntity(2, 1, "08:30", "09:15", alias = "冬令"),
                    )
                ),
            )
        )
    }

    @Test fun coursesOutsideShortenedTermDetectsHiddenWeeksRespectingParity() {
        val lateOdd = course(1).entity(1).copy(weeks = listOf(17, 18), weekParity = WeekParity.ODD)
        val lateEvenOnly = course(2).entity(1).copy(weeks = listOf(17), weekParity = WeekParity.EVEN)
        val inTerm = course(3).entity(1).copy(weeks = (1..16).toList(), weekParity = WeekParity.ALL)
        val hidden = coursesOutsideShortenedTerm(listOf(lateOdd, lateEvenOnly, inTerm), 1, 18, 16)
        assertEquals(listOf(1L), hidden.map { it.id })
    }

    @Test fun partialParseDisablesRemovalsAndWeekShorteningWhileKeepingRealUpdatesAndAdditions() {
        val localA = course(1, "高数", weekday = 1).copy(weeks = listOf(1, 2, 3, 4))
        val localB = course(2, "英语", weekday = 2).copy(weeks = listOf(1, 2, 3))
        val remoteAOnly = listOf(localA.copy(id = 0, weeks = listOf(1, 2)))
        // Missing B and missing weeks 3-4 on A must produce no diffs when allowRemovals = false.
        assertTrue(refreshDifferences(listOf(localA, localB), remoteAOnly, allowRemovals = false).isEmpty())

        // Room change on A alongside lost weeks preserves weeks 3-4 and keeps B intact; new C still appears.
        val remoteAUpdated = localA.copy(id = 0, location = "202", weeks = listOf(1, 2))
        val remoteC = course(0, "物理", weekday = 4).copy(weeks = listOf(1, 2))
        val diffs = refreshDifferences(listOf(localA, localB), listOf(remoteAUpdated, remoteC), allowRemovals = false)
        assertEquals(2, diffs.size)
        assertTrue(diffs.none { it.before != null && it.after == null })
        val merged = mergeReviewedRefresh(listOf(localA, localB), diffs, diffs.indices.toSet(), allowRemovals = false)
        assertEquals(3, merged.size)
        assertEquals("202", merged.single { it.name == "高数" }.location)
        assertEquals(listOf(1, 2, 3, 4), merged.single { it.name == "高数" }.weeks)
        assertEquals(localB, merged.single { it.name == "英语" })
        assertEquals(listOf(1, 2), merged.single { it.name == "物理" }.weeks)

        // Direct merge with a fabricated removal or shortened week is rejected when allowRemovals = false.
        val removalDiff = listOf(RefreshDifference(localB, null))
        assertThrows(IllegalArgumentException::class.java) {
            mergeReviewedRefresh(listOf(localA, localB), removalDiff, setOf(0), allowRemovals = false)
        }
        val shortenedDiff = listOf(RefreshDifference(localA, localA.copy(weeks = listOf(1, 2))))
        assertThrows(IllegalArgumentException::class.java) {
            mergeReviewedRefresh(listOf(localA, localB), shortenedDiff, setOf(0), allowRemovals = false)
        }
    }
}
