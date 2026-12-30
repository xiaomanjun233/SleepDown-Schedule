package com.xiaomanjun.sleepdownschedule.feature.widget.providers
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.domain.schedule.hasCustomTime
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.xiaomanjun.sleepdownschedule.feature.widget.*
import java.time.LocalTime

internal fun RemoteViews.setWidgetTextSize(viewId: Int, sp: Float) {
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sp)
}

internal fun RemoteViews.setWidgetIndicatorHeight(viewId: Int, heightDp: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewLayoutHeight(viewId, heightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
    }
}

internal fun RemoteViews.setWidgetHeight(viewId: Int, heightDp: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewLayoutHeight(viewId, heightDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
    }
}

internal fun RemoteViews.setWidgetWidth(viewId: Int, widthDp: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewLayoutWidth(viewId, widthDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
    }
}

internal fun RemoteViews.setWidgetCornerRadius(viewId: Int, radiusDp: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setViewOutlinePreferredRadius(viewId, radiusDp.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        setBoolean(viewId, "setClipToOutline", true)
    }
}

internal fun RemoteViews.applyWidgetCourseCardBackground(
    rowId: Int,
    backgroundId: Int,
    custom: WidgetBackgroundResult?,
    cardIndex: Int,
    defaultBackground: Int
) {
    if (custom == null) {
        setViewVisibility(backgroundId, View.GONE)
        setInt(rowId, "setBackgroundResource", defaultBackground)
    } else {
        setInt(rowId, "setBackgroundColor", Color.TRANSPARENT)
        setViewVisibility(backgroundId, View.VISIBLE)
        setImageViewBitmap(backgroundId, custom.cardBackgrounds[cardIndex])
    }
}

internal fun widgetCourseDetail(context: Context, course: CourseEntity, periods: List<PeriodEntity> = emptyList()): String {
    val range = when {
        course.hasCustomTime() -> courseTimeLabel(course, periods)
        course.periods.isEmpty() -> null
        course.periods.size == 1 -> context.getString(R.string.widget_period_single, course.periods.first())
        else -> context.getString(R.string.widget_period_range, course.periods.minOrNull(), course.periods.maxOrNull())
    }
    return listOfNotNull(
        range,
        course.location?.takeIf(String::isNotBlank),
        course.teacher?.takeIf(String::isNotBlank)
    ).joinToString(" | ")
}

internal fun widgetUsesDarkTheme(context: Context): Boolean {
    // RemoteViews belong to the launcher, independently of the app's selected theme.
    val mode = context.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return mode == Configuration.UI_MODE_NIGHT_YES
}

internal fun remainingCoursesForTodayWidget(
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    now: LocalTime
): List<CourseEntity> = courses.filter { course ->
    courseEndTime(course, periods)?.isAfter(now) != false
}
