package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.isAfterScheduleTerm
import com.xiaomanjun.sleepdownschedule.isBeforeScheduleTerm
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.scheduleDayNavigationRange
import java.time.LocalDate

/** Week loading, the selected date and the return animation have different lifetimes. */
@Composable
internal fun rememberHomeCalendar(visualState: AppState): HomeCalendar {
    val config = visualState.config
    val today = LocalDate.now()
    val currentWeek = effectiveCurrentWeek(config, today)
    val before = isBeforeScheduleTerm(config, today)
    val target = if (before) 1 else currentWeek
    val header = remember(config.id) { mutableStateOf<Int?>(null) }
    val week = remember(config.id, visualState.loaded) { mutableIntStateOf(target) }
    val date = remember(config.id) { mutableStateOf(today) }
    val returnRequest = remember { mutableIntStateOf(0) }
    LaunchedEffect(visualState.loaded, config.id, config.totalWeeks, currentWeek, config.autoCurrentWeek, before) {
        if (!visualState.loaded) return@LaunchedEffect
        week.intValue = week.intValue.coerceIn(1, config.totalWeeks.coerceAtLeast(1))
        if (config.autoCurrentWeek) week.intValue = target
    }
    return remember(config, today, target, before, header, week, date, returnRequest) {
        HomeCalendar(config, today, target, before, header, week, date, returnRequest)
    }
}

internal class HomeCalendar(
    private val config: ScheduleConfigEntity,
    val today: LocalDate,
    val returnWeek: Int,
    val beforeTerm: Boolean,
    headerState: MutableState<Int?>,
    weekState: MutableIntState,
    dateState: MutableState<LocalDate>,
    returnState: MutableIntState
) {
    val afterTerm = isAfterScheduleTerm(config, today)
    var week by weekState
    var date by dateState
        private set
    var previewWeek by headerState
    val headerWeek get() = previewWeek ?: week
    var returnRequest by returnState
        private set

    fun showingAnotherDate(mode: HomeMode): Boolean = when (mode) {
        HomeMode.Day -> date != today
        HomeMode.Week -> headerWeek != returnWeek
    }

    fun swipeWeek(delta: Int) {
        week = (week + delta).coerceIn(1, config.totalWeeks.coerceAtLeast(1))
    }

    fun swipeDay(delta: Int) {
        val requested = date.plusDays(delta.toLong())
        val range = scheduleDayNavigationRange(config, today)
        date = if (range == null) requested else requested.coerceIn(range.start, range.endInclusive)
    }

    fun returnToToday() {
        date = LocalDate.now()
    }

    fun returnToCurrentWeek() {
        previewWeek = null
        returnRequest++
        date = if (beforeTerm) parseScheduleDate(config.termStartDate) ?: LocalDate.now() else LocalDate.now()
        week = returnWeek
    }
}
