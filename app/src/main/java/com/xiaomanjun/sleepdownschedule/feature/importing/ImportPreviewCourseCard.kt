package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.sleepDownPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.core.ui.text.readableAccentColor
import com.xiaomanjun.sleepdownschedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes
import com.xiaomanjun.sleepdownschedule.domain.schedule.isHiddenByPeriodAlignment
import com.xiaomanjun.sleepdownschedule.domain.schedule.projectCourseArrangement
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveArrangementOrNull
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.parityLabel
import com.xiaomanjun.sleepdownschedule.weekdayLabel

@Composable
fun ImportPreviewCourseCard(
    course: CourseEntity,
    periods: List<PeriodEntity>,
    config: ScheduleConfigEntity = defaultConfig()
) {
    val effective = remember(course, periods, config.periodAlignmentMode) {
        if (course.effectiveArrangementOrNull() != null) course else projectCourseArrangement(captureOriginalPeriodTimes(course, periods), config, periods)
    }
    // A preview is an artifact on a known page surface, independent of live wallpaper materials.
    val visualConfig = settingsVisualConfig(config)
    val seed = courseCardBaseColor(visualConfig, course)
    val surface = androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surface, seed, 0.04f).copy(alpha = 1f)
    val textColor = readableAccentColor(sleepDownPanelForegroundColor(visualConfig), surface)
    val titleColor = if (visualConfig.courseCardColoredTextEnabled) readableAccentColor(seed, surface) else textColor
    Box(Modifier.fillMaxWidth().background(surface, RoundedRectangle(16.dp))
        .border(1.dp, textColor.copy(alpha = 0.10f), RoundedRectangle(16.dp))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(7.dp).background(titleColor, androidx.compose.foundation.shape.CircleShape))
                Text(course.name, style = MaterialTheme.typography.titleMedium, color = titleColor, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = "周${weekdayLabel(course.weekday)} · " +
                    if (effective.isHiddenByPeriodAlignment()) "暂不显示 · 原始${com.xiaomanjun.sleepdownschedule.domain.schedule.compactPeriodsLabel(course.periods)}"
                    else if (effective.hasCustomTime()) courseTimeLabel(effective, periods)
                    else courseTimeLabel(effective, periods) + " · " + com.xiaomanjun.sleepdownschedule.domain.schedule.compactPeriodsLabel(course.periods),
                color = textColor, style = MaterialTheme.typography.bodyMedium
            )
            if (!course.location.isNullOrBlank()) Text("地点：" + course.location, color = textColor, style = MaterialTheme.typography.bodyMedium)
            if (!course.teacher.isNullOrBlank()) Text("教师：" + course.teacher, color = textColor, style = MaterialTheme.typography.bodyMedium)
            Text("周次：" + com.xiaomanjun.sleepdownschedule.domain.schedule.compactWeeksLabel(course.weeks, "未指定周次") +
                " · " + parityLabel(course.weekParity), color = textColor, style = MaterialTheme.typography.bodyMedium)
            if (!course.note.isNullOrBlank()) Text("备注：" + course.note, color = textColor, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
