package com.xiaomanjun.sleepdownschedule.feature.widget

import android.content.Context
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseCardColorResolver
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

/**
 * Widget facade over [CourseCardColorResolver] plus widget text contrast helper.
 */
internal object WidgetCourseColors {
    fun assignments(
        context: Context,
        state: AppState,
        darkMode: Boolean
    ): Map<String, Int> = CourseCardColorResolver.assignments(context, state, darkMode)

    fun color(
        config: ScheduleConfigEntity,
        course: CourseEntity,
        assignments: Map<String, Int>
    ): Int = CourseCardColorResolver.color(config, course, assignments)
}

internal fun readableWidgetTextColor(background: Int): Int =
    if (WidgetBackgroundRenderer.relativeLuminance(background) < 0.46) {
        android.graphics.Color.WHITE
    } else {
        android.graphics.Color.rgb(17, 17, 17)
    }
