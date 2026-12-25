package com.xiaomanjun.sleepdownschedule.domain.festive

import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDateSchedule
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidayIndex
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidaySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FestiveDateMatcherTest {

    private val noLunar = LunarCalendarResolver { null }

    @Test
    fun matchesSolarRangeNormalAndYearWrap() {
        val christmas = FestiveDateSchedule.SolarRange(12, 23, 12, 26)
        assertFalse(FestiveDateMatcher.matches(christmas, LocalDate.of(2026, 12, 22), noLunar))
        assertTrue(FestiveDateMatcher.matches(christmas, LocalDate.of(2026, 12, 25), noLunar))
        assertFalse(FestiveDateMatcher.matches(christmas, LocalDate.of(2026, 12, 27), noLunar))

        val newYear = FestiveDateSchedule.SolarRange(12, 31, 1, 3)
        assertFalse(FestiveDateMatcher.matches(newYear, LocalDate.of(2026, 12, 30), noLunar))
        assertTrue(FestiveDateMatcher.matches(newYear, LocalDate.of(2026, 12, 31), noLunar))
        assertTrue(FestiveDateMatcher.matches(newYear, LocalDate.of(2027, 1, 1), noLunar))
        assertTrue(FestiveDateMatcher.matches(newYear, LocalDate.of(2027, 1, 3), noLunar))
        assertFalse(FestiveDateMatcher.matches(newYear, LocalDate.of(2027, 1, 4), noLunar))
    }

    @Test
    fun matchesLunarRangeWithYearWrapLeapMonthGuardAndOverrides() {
        val spring = FestiveDateSchedule.LunarRange(
            startMonth = 12,
            startDay = 28,
            endMonth = 1,
            endDay = 7,
            overrides = mapOf(2027 to (LocalDate.of(2027, 2, 4) to LocalDate.of(2027, 2, 12))),
        )
        val fakeLunar = LunarCalendarResolver { date ->
            when (date) {
                LocalDate.of(2026, 2, 16) -> LunarDate(12, 29, isLeapMonth = false)
                LocalDate.of(2026, 2, 20) -> LunarDate(1, 4, isLeapMonth = false)
                LocalDate.of(2026, 3, 20) -> LunarDate(1, 4, isLeapMonth = true)
                else -> LunarDate(6, 15, isLeapMonth = false)
            }
        }
        assertTrue(FestiveDateMatcher.matches(spring, LocalDate.of(2026, 2, 16), fakeLunar))
        assertTrue(FestiveDateMatcher.matches(spring, LocalDate.of(2026, 2, 20), fakeLunar))
        assertFalse(FestiveDateMatcher.matches(spring, LocalDate.of(2026, 3, 20), fakeLunar))
        // Year override takes precedence even when lunar resolver returns a non-matching date.
        assertTrue(FestiveDateMatcher.matches(spring, LocalDate.of(2027, 2, 6), fakeLunar))
        assertFalse(FestiveDateMatcher.matches(spring, LocalDate.of(2027, 2, 13), fakeLunar))
    }

    @Test
    fun resolvesHighestPriorityAndFindsNextUpcomingHoliday() {
        val index = FestiveHolidayIndex(
            protocolVersion = 1,
            revision = 1,
            refreshIntervalHours = 24,
            holidays = listOf(
                FestiveHolidaySummary(
                    id = "christmas",
                    nameZh = "圣诞节",
                    nameEn = "Christmas",
                    version = 1,
                    path = "themes/christmas.json",
                    sha256 = null,
                    priority = 10,
                    schedule = FestiveDateSchedule.SolarRange(12, 23, 12, 26),
                ),
                FestiveHolidaySummary(
                    id = "new_year",
                    nameZh = "元旦",
                    nameEn = "New Year",
                    version = 1,
                    path = "themes/new_year.json",
                    sha256 = null,
                    priority = 20,
                    schedule = FestiveDateSchedule.SolarRange(12, 31, 1, 3),
                ),
                FestiveHolidaySummary(
                    id = "special_dec25",
                    nameZh = "特别日",
                    nameEn = "Special",
                    version = 1,
                    path = "themes/special_dec25.json",
                    sha256 = null,
                    priority = 30,
                    schedule = FestiveDateSchedule.ExactDates(setOf(LocalDate.of(2026, 12, 25))),
                ),
            ),
        )

        assertEquals(
            "special_dec25",
            FestiveDateMatcher.resolveActiveHoliday(index, LocalDate.of(2026, 12, 25), noLunar)?.id,
        )
        assertEquals(
            "christmas",
            FestiveDateMatcher.resolveActiveHoliday(index, LocalDate.of(2026, 12, 24), noLunar)?.id,
        )
        assertNull(FestiveDateMatcher.resolveActiveHoliday(index, LocalDate.of(2026, 12, 28), noLunar))
        assertEquals(
            "new_year",
            FestiveDateMatcher.nextUpcomingHoliday(index, LocalDate.of(2026, 12, 28), noLunar)?.id,
        )
    }
}
