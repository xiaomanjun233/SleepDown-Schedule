package com.xiaomanjun.sleepdownschedule.feature.home.day

import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownTimeSectionDivider
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.text.LocalCourseTextMotionFrozen
import com.xiaomanjun.sleepdownschedule.domain.schedule.ScheduleDisplayDay
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleDisplayDay
import com.xiaomanjun.sleepdownschedule.feature.agent.homeCountdownShockwave
import com.xiaomanjun.sleepdownschedule.feature.home.HomeReadableText
import com.xiaomanjun.sleepdownschedule.feature.home.homeSwitchGroup
import com.xiaomanjun.sleepdownschedule.glass.ui.BlueStatusGlassPill
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassPill
import com.xiaomanjun.sleepdownschedule.glass.ui.TimeSlotGlassSurface
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodDayPart
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import java.time.LocalDate
import java.time.LocalDateTime

internal class DayScheduleSection(
    val day: ScheduleDisplayDay,
    val remaining: List<CourseEntity>,
    val groups: List<Pair<PeriodDayPart?, List<CourseEntity>>>
)

@Composable
internal fun rememberDaySection(state: AppState, date: LocalDate, now: LocalDateTime): DayScheduleSection {
    val day = remember(state.config, state.periods, state.timetableCatalog, state.courses, date) {
        scheduleDisplayDay(state, date)
    }
    // Only the current day's course visibility changes with the minute clock.
    val clock = now.takeIf { it.toLocalDate() == date }
    val remaining = remember(day, clock) {
        if (clock == null) day.courses else day.courses.filterNot { hasDayCourseEnded(it, day.periods, date, clock) }
    }
    return remember(day, remaining, state.config) {
        DayScheduleSection(day, remaining, groupDayCourses(state.config, remaining))
    }
}

internal fun LazyListScope.dayScheduleItems(
    section: DayScheduleSection,
    config: ScheduleConfigEntity,
    isToday: Boolean,
    secondaryBadge: String?,
    cardColor: ComposeColor,
    textColor: ComposeColor,
    backdrop: Backdrop?,
    pillBackdrop: Backdrop? = backdrop,
    tabletFontScale: Float,
    scrolling: () -> Boolean,
    onCourseClick: (CourseEntity, Int, Rect?) -> Unit
) {
    val day = section.day
    val date = day.date
    val secondary = secondaryBadge != null
    val prefix = if (secondary) "secondary" else "primary"
    if (secondaryBadge != null) item(key = "secondary-date-$date") {
        DayDateSectionHeader(secondaryBadge, pillBackdrop, config)
    }
    if (section.remaining.isEmpty()) item(key = "$prefix-empty-$date") {
                val strings = LocalContext.current.resources
            val message = when {
            secondary -> if (day.courses.isEmpty()) strings.getString(R.string.home_next_empty) else strings.getString(R.string.home_next_done)
            !isToday -> strings.getString(R.string.home_no_classes)
            day.courses.isEmpty() -> strings.getString(R.string.home_empty)
            else -> strings.getString(R.string.home_finished)
        }
        DayEmptyCoursePill(message, pillBackdrop, config, textColor)
    }
    val headerColor = if (secondary) textColor.copy(alpha = 0.82f) else textColor
    section.groups.forEach { (part, courses) ->
        item(key = "$prefix-day-part-$date-${part?.name ?: "OTHER"}") {
            DayPartHeader(part, courses, day.periods, headerColor)
        }
        items(courses, key = { "$prefix-$date-${it.id}" }) { course ->
            CompositionLocalProvider(LocalCourseTextMotionFrozen provides rememberUpdatedState(scrolling())) {
                DayTimelineCourse(
                    course = course,
                    currentWeek = day.weekFor(course) ?: effectiveCurrentWeek(config, date),
                    periods = day.periods,
                    cardColor = cardColor,
                    backdrop = backdrop,
                    config = config,
                    onCourseClick = onCourseClick,
                    tabletFontScale = tabletFontScale,
                    readOnly = day.readOnly(course),
                    occurrenceDate = date,
                    muted = day.muted(course)
                )
            }
        }
    }
}

private fun dayPartLabel(part: PeriodDayPart?, strings: android.content.res.Resources): String = when (part) {
    PeriodDayPart.MORNING -> strings.getString(R.string.home_morning)
    PeriodDayPart.NOON -> strings.getString(R.string.home_noon)
    PeriodDayPart.AFTERNOON -> strings.getString(R.string.home_afternoon)
    PeriodDayPart.EVENING -> strings.getString(R.string.home_evening)
    null -> strings.getString(R.string.home_other)
}

@Composable
private fun DayEmptyCoursePill(
    text: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    textColor: ComposeColor,
) {
    Box(Modifier.fillMaxWidth().homeSwitchGroup(), contentAlignment = Alignment.Center) {
        val label: @Composable () -> Unit = {
            HomeReadableText(
                text, color = textColor,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (LocalVisualEffects.current.usesGlowMaterials) {
            TimeSlotGlassSurface(backdrop, config, debugLabel = "DayEmptyCoursePill", content = label)
        } else {
            GlassPill(backdrop = backdrop, config = config, content = label)
        }
    }
}

@Composable
internal fun DayStatusGlassPill(
    text: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    special: Boolean = false
) {
    BlueStatusGlassPill(
        backdrop = backdrop,
        config = config,
        modifier = modifier,
        accentColor = if (special) ComposeColor(0xFFFFC247) else ComposeColor(0xFF0A84FF)
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 80.dp)
                .heightIn(min = 34.dp)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = ComposeColor.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DayDateSectionHeader(
    badge: String,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp)
            .homeSwitchGroup()
            .homeCountdownShockwave(0.75f),
        contentAlignment = Alignment.Center
    ) {
        DayStatusGlassPill(
            text = badge,
            backdrop = backdrop,
            config = config
        )
    }
}

@Composable
private fun DayPartHeader(
    part: PeriodDayPart?,
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    textColor: ComposeColor
) {
    val timeRange = remember(courses, periods) {
        val start = courses.mapNotNull { courseStartTime(it, periods) }.minOrNull()
        val end = courses.mapNotNull { courseEndTime(it, periods) }.maxOrNull()
        if (start != null && end != null) "$start–$end" else null
    }
    SleepDownTimeSectionDivider(modifier = Modifier.homeSwitchGroup().homeCountdownShockwave(0.75f), textColor = textColor, label = {
        HomeReadableText(
            text = dayPartLabel(part, LocalContext.current.resources),
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }, time = {
        timeRange?.let {
            HomeReadableText(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = textColor.copy(alpha = 0.66f)
            )
        }
    })
}
