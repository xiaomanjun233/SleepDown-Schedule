package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeCalendarTest {
    private val start = LocalDate.of(2026, 9, 7)
    private fun calendar(today: LocalDate, automatic: Boolean = true) = HomeCalendar(
        defaultConfig().copy(termStartDate = start.toString(), totalWeeks = 3, autoCurrentWeek = automatic),
        today, 1, today < start, mutableStateOf(null), mutableIntStateOf(1), mutableStateOf(today), mutableIntStateOf(0)
    )

    @Test
    fun beforeTermReturnClearsPreviewAndSelectsFirstTeachingDay() {
        val state = calendar(start.minusDays(5))
        state.previewWeek = 3
        assertTrue(state.showingAnotherDate(HomeMode.Week))
        assertEquals(1, state.week)
        state.returnToCurrentWeek()
        assertNull(state.previewWeek)
        assertEquals(start, state.date)
        assertEquals(1, state.returnRequest)
        assertFalse(state.showingAnotherDate(HomeMode.Week))
    }

    @Test
    fun dayNavigationIncludesTodayBeforeTermAndManualModeDoesNotClamp() {
        val today = start.minusDays(5)
        val automatic = calendar(today)
        automatic.swipeDay(-1)
        assertEquals(today, automatic.date)
        val manual = calendar(today, automatic = false)
        manual.swipeDay(-1)
        assertEquals(today.minusDays(1), manual.date)
    }

    @Test
    fun weekSwipeClampsAndPreviewDoesNotCommit() {
        val state = calendar(start)
        state.swipeWeek(8)
        assertEquals(3, state.week)
        state.previewWeek = 2
        assertEquals(2, state.headerWeek)
        assertEquals(3, state.week)
        state.previewWeek = null
        state.swipeWeek(-8)
        assertEquals(1, state.headerWeek)
    }
}
