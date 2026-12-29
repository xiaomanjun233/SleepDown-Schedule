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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.isAfterScheduleTerm
import com.xiaomanjun.sleepdownschedule.domain.schedule.isBeforeScheduleTerm
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.parseScheduleDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleDayNavigationRange
import com.xiaomanjun.sleepdownschedule.model.AppState
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

/** Tracks the system calendar date reactively across midnight rollovers and resume events. */
@Composable
internal fun rememberCurrentLocalDate(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = LocalDate.now()
        if (now != today) today = now
    }
    LaunchedEffect(Unit) {
        while (true) {
            val zone = ZoneId.systemDefault()
            val current = LocalDate.now(zone)
            if (current != today) today = current
            val nextMidnightMillis = current.plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            val waitMillis = (nextMidnightMillis - System.currentTimeMillis() + 500L)
                .coerceAtLeast(1_000L)
            delay(waitMillis)
            val updated = LocalDate.now()
            if (updated != today) today = updated
        }
    }
    return today
}

/** Week loading, the selected date and the return animation have different lifetimes. */
@Composable
internal fun rememberHomeCalendar(state: AppState): HomeCalendar {
    val config = state.config
    val loaded = state.loaded
    val today = rememberCurrentLocalDate()
    val currentWeek = effectiveCurrentWeek(config, today)
    val before = isBeforeScheduleTerm(config, today)
    val target = if (before) 1 else currentWeek
    val header = remember(config.id) { mutableStateOf<Int?>(null) }
    val week = remember(config.id, loaded) { mutableIntStateOf(target) }
    val date = remember(config.id) { mutableStateOf(today) }
    val returnRequest = remember { mutableIntStateOf(0) }
    LaunchedEffect(loaded, config.id, config.totalWeeks, currentWeek, config.autoCurrentWeek, before) {
        if (!loaded) return@LaunchedEffect
        week.intValue = week.intValue.coerceIn(1, config.totalWeeks.coerceAtLeast(1))
        if (config.autoCurrentWeek) week.intValue = target
    }
    val range = remember(config, today, state.courses) { scheduleDayNavigationRange(config, today, state.courses) }
    return remember(config, today, target, before, header, week, date, returnRequest, range) {
        HomeCalendar(config, today, target, before, header, week, date, returnRequest, range)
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
    returnState: MutableIntState,
    private val range: ClosedRange<LocalDate>? = scheduleDayNavigationRange(config, today),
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
