package com.xiaomanjun.sleepdownschedule.feature.course.card

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.core.wallpaper.hasAnyWallpaper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.text.CourseCardText
import com.xiaomanjun.sleepdownschedule.core.ui.text.courseTextColorForPage
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.model.WeekParity

@Composable
internal fun homeCourseTextColor(
    config: ScheduleConfigEntity,
    course: CourseEntity,
    pageForeground: ComposeColor,
    muted: Boolean
): ComposeColor {
    if (muted || !config.courseCardColoredTextEnabled) return pageForeground
    val seed = courseCardBaseColor(config, course)
    val hasWallpaper = config.hasAnyWallpaper()
    return remember(seed, hasWallpaper, pageForeground) {
        courseTextColorForPage(
            seed = seed,
            hasWallpaper = hasWallpaper,
            lightText = pageForeground.luminance() >= 0.5f
        )
    }
}

internal val DayCourseCardCornerRadius = 24.dp

@Composable
internal fun DayCourseCardTextContent(
    course: CourseEntity,
    periods: List<PeriodEntity>,
    showTime: Boolean,
    showWeeks: Boolean,
    textColor: ComposeColor,
    tabletFontScale: Float,
    config: ScheduleConfigEntity,
    muted: Boolean = false
) {
    val strings = LocalContext.current.resources
    val coloredText = !muted && config.courseCardColoredTextEnabled
    val renderedTextColor = homeCourseTextColor(config, course, textColor, muted)
    val coloredWeight = if (coloredText) FontWeight.Bold else null
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val safeTabletScale = tabletFontScale.coerceAtLeast(1f)
        val titleStyle = MaterialTheme.typography.titleMedium.copy(
            fontSize = MaterialTheme.typography.titleMedium.fontSize * safeTabletScale,
            lineHeight = MaterialTheme.typography.titleMedium.lineHeight * safeTabletScale
        )
        val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = MaterialTheme.typography.bodyMedium.fontSize * safeTabletScale,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * safeTabletScale
        )
        CourseCardText(course.name, style = titleStyle, color = renderedTextColor, coloredText = coloredText, fontWeight = coloredWeight)
        if (showTime) {
            CourseCardText(
                strings.courseHomeTimeDetail(course, periods),
                coloredText = coloredText,
                style = bodyStyle,
                color = renderedTextColor.copy(alpha = 0.86f),
                fontWeight = coloredWeight
            )
        }
        if (!course.location.isNullOrBlank()) {
            CourseCardText(strings.getString(R.string.course_room_label, course.location), style = bodyStyle, color = renderedTextColor.copy(alpha = 0.86f), coloredText = coloredText, fontWeight = if (coloredText) FontWeight.SemiBold else FontWeight.Normal)
        }
        if (course.itemType != CourseItemType.COURSE) {
            val icon = if (course.itemType == CourseItemType.TODO) ScheduleItemIcons.Todo else ScheduleItemIcons.Exam
            val label = stringResource(
                if (course.itemType == CourseItemType.TODO) R.string.schedule_item_todo else R.string.schedule_item_exam
            )
            val tagColor = renderedTextColor.copy(alpha = 0.86f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tagColor,
                    modifier = Modifier.size((15f * safeTabletScale).dp),
                )
                CourseCardText(
                    label,
                    style = bodyStyle,
                    color = tagColor,
                    coloredText = coloredText,
                    fontWeight = if (coloredText) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        } else if (!course.teacher.isNullOrBlank()) {
            CourseCardText(strings.getString(R.string.course_teacher_label, course.teacher), style = bodyStyle, color = renderedTextColor.copy(alpha = 0.86f), coloredText = coloredText, fontWeight = if (coloredText) FontWeight.SemiBold else FontWeight.Normal)
        }
        if (showWeeks) {
            CourseCardText(
                strings.getString(R.string.course_weeks_label, course.weeks.joinToString(","),
                    strings.getString(when (course.weekParity) {
                        WeekParity.ALL -> R.string.course_every
                        WeekParity.ODD -> R.string.course_odd
                        WeekParity.EVEN -> R.string.course_even
                    })),
                coloredText = coloredText,
                style = bodyStyle,
                color = renderedTextColor.copy(alpha = 0.86f),
                fontWeight = coloredWeight
            )
        }
        if (!course.note.isNullOrBlank()) {
            CourseCardText(strings.getString(R.string.course_note_label, course.note), style = bodyStyle, color = renderedTextColor.copy(alpha = 0.86f), coloredText = coloredText, fontWeight = coloredWeight)
        }
    }
}

@Composable
internal fun DayCourseCardContent(
    course: CourseEntity,
    periods: List<PeriodEntity>,
    showTime: Boolean,
    showWeeks: Boolean,
    tabletFontScale: Float,
    config: ScheduleConfigEntity,
    muted: Boolean,
    adjustmentLabel: String?,
    modifier: Modifier = Modifier
) {
    val badgeInset = if (adjustmentLabel != null) {
        (courseBadgeContentInset(with(LocalDensity.current) { courseAdjustmentBadgeHeight() }, DayCourseCardCornerRadius) - 16.dp)
            .coerceAtLeast(0.dp)
    } else 0.dp
    Box(modifier.padding(bottom = badgeInset)) {
        DayCourseCardTextContent(
            course = course, periods = periods, showTime = showTime, showWeeks = showWeeks,
            textColor = homeForegroundColor(config), tabletFontScale = tabletFontScale,
            config = config, muted = muted
        )
    }
}

private fun android.content.res.Resources.courseHomeTimeDetail(course: CourseEntity, periods: List<PeriodEntity>): String =
    if (course.hasCustomTime()) {
        courseTimeLabel(course, periods)
    } else {
        getString(R.string.course_time_period, courseTimeLabel(course, periods), course.periods.joinToString(","))
    }
