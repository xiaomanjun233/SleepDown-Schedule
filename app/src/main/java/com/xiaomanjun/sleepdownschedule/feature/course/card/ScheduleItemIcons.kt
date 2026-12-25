package com.xiaomanjun.sleepdownschedule.feature.course.card

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Custom hand-drawn 24dp rounded-stroke vector icons for Schedule Todo & Exam cards.
 * Drawn on the same geometric stroke grid as SleepDown's course editor icons so they remain
 * razor-sharp at compact week-card sizes (9-11dp) and full day-card sizes (15dp).
 */
internal object ScheduleItemIcons {
    /** Rounded checkbox with crisp diagonal checkmark for Todo items on Week/Day grids. */
    val Todo: ImageVector by lazy {
        ImageVector.Builder(
            name = "ScheduleTodo",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(
                "M19.2 12.2 V17.2 Q19.2 19.6 16.8 19.6 H6.8 Q4.4 19.6 4.4 17.2 V7.2 Q4.4 4.8 6.8 4.8 H14.8 " +
                    "M8.8 11.7 L11.7 14.6 L20.0 6.1"
            ).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.15f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    /** Exam sheet with ruled lines and angled pen nib for synced Campus Exam items. */
    val Exam: ImageVector by lazy {
        ImageVector.Builder(
            name = "ScheduleExam",
            defaultWidth = 16.dp,
            defaultHeight = 16.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(
                "M16.8 10.2 V6.0 Q16.8 3.8 14.6 3.8 H6.4 Q4.2 3.8 4.2 6.0 V18.0 Q4.2 20.2 6.4 20.2 H11.4 " +
                    "M7.6 8.4 H13.4 M7.6 12.2 H11.8 M7.6 16.0 H10.0 " +
                    "M14.3 18.7 L19.6 13.4 L21.0 14.8 L15.7 20.1 L13.4 20.6 Z"
            ).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.05f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}
