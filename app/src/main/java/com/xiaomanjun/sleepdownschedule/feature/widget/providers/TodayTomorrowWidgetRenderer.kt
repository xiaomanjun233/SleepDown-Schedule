package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.feature.widget.TodayTomorrowWidgetLayoutMetrics
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetBackgroundRenderer
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetBackgroundResult
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetCourseColors
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetRenderSize
import com.xiaomanjun.sleepdownschedule.feature.widget.todayTomorrowWidgetLayoutMetrics
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekForDateOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

internal object TodayTomorrowWidgetRenderer {
    private fun localizedWeekday(context: Context, date: LocalDate): String =
        context.resources.weekdayName(date.dayOfWeek.value)

    internal fun buildViews(
        context: Context,
        state: AppState,
        appearance: WidgetAppearanceEntity,
        size: WidgetRenderSize,
        transparentBackground: Boolean = false,
        softGlass: Boolean = false,
        useSystemBackgroundId: Boolean = false
    ): RemoteViews {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val dates = listOf(today, today.plusDays(1))
        val metrics = todayTomorrowWidgetLayoutMetrics(
            size,
            context.resources.configuration.fontScale
        )
        val allCourses = dates.mapIndexed { index, date ->
            val courses = coursesForDate(state, date)
            if (index == 0) remainingCoursesForTodayWidget(courses, state.periods, now) else courses
        }
        val dark = widgetUsesDarkTheme(context)
        val shownCourses = allCourses.map { it.take(metrics.maxCoursesPerDay.coerceAtMost(6)) }
        val custom = WidgetBackgroundRenderer.render(
            context = context,
            appearance = appearance,
            size = size,
            courseCount = shownCourses.sumOf(List<CourseEntity>::size),
            darkMode = dark,
            dayCourseCounts = shownCourses.map(List<CourseEntity>::size),
            todayTomorrowMetrics = metrics
        )
        val globallyDark = custom?.darkBackground ?: dark
        val primary = custom?.header ?: if (globallyDark) Color.WHITE else Color.rgb(17, 17, 17)
        val secondary = custom?.headerSecondary ?: if (globallyDark) {
            Color.argb(170, 255, 255, 255)
        } else {
            Color.argb(150, 0, 0, 0)
        }
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        val courseColors = WidgetCourseColors.assignments(context, state, dark)
        val week = scheduleWeekForDateOrNull(state.config, today)
            ?: effectiveCurrentWeek(state.config, today)

        val layoutId = if (useSystemBackgroundId) {
            R.layout.widget_xiaomi_today_tomorrow
        } else {
            R.layout.widget_today_tomorrow_adaptive_v4
        }
        return RemoteViews(context.packageName, layoutId).apply {
            setImageViewResource(R.id.widget_app_icon, currentIconResId(context))
            if (useSystemBackgroundId) {
                if (transparentBackground || custom != null) {
                    setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
                } else if (softGlass) {
                    setInt(
                        android.R.id.background,
                        "setBackgroundResource",
                        if (globallyDark) R.drawable.widget_xiaomi_glass_background_dark
                        else R.drawable.widget_xiaomi_glass_background_light
                    )
                    setWidgetCornerRadius(android.R.id.background, 18)
                } else {
                    setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
                }
            }
            if (softGlass && useSystemBackgroundId && custom == null && !transparentBackground) {
                setInt(R.id.widget_tt_root, "setBackgroundColor", Color.TRANSPARENT)
            } else {
                setInt(
                    R.id.widget_tt_root,
                    "setBackgroundResource",
                    if (globallyDark) R.drawable.widget_today_background_dark else R.drawable.widget_today_background
                )
            }
            if (custom != null && !transparentBackground) {
                setViewVisibility(R.id.widget_tt_background_image, View.VISIBLE)
                setImageViewBitmap(R.id.widget_tt_background_image, custom.bitmap)
                setInt(R.id.widget_tt_root, "setBackgroundColor", Color.TRANSPARENT)
            } else {
                setViewVisibility(R.id.widget_tt_background_image, View.GONE)
            }
            if (transparentBackground) {
                setInt(R.id.widget_tt_root, "setBackgroundColor", Color.TRANSPARENT)
            }
            setViewPadding(
                R.id.widget_tt_content,
                px(metrics.horizontalPaddingDp),
                px(metrics.verticalPaddingDp),
                px(metrics.horizontalPaddingDp),
                px(metrics.verticalPaddingDp)
            )
            setWidgetHeight(R.id.widget_tt_header, metrics.headerHeightDp)
            setWidgetHeight(R.id.widget_tt_today_title, metrics.dayHeaderHeightDp)
            setWidgetHeight(R.id.widget_tt_tomorrow_title, metrics.dayHeaderHeightDp)
            setTextViewText(R.id.widget_tt_schedule, context.getString(R.string.widget_today_tomorrow_title))
            setTextViewText(R.id.widget_tt_meta, context.getString(R.string.widget_week_number, week))
            setTextViewText(R.id.widget_tt_today_title, context.getString(R.string.widget_today_label, localizedWeekday(context, today)))
            setTextViewText(R.id.widget_tt_tomorrow_title, context.getString(R.string.widget_tomorrow_label, localizedWeekday(context, dates.last())))
            setTextViewText(R.id.widget_tt_today_empty, context.getString(R.string.widget_tt_empty_today))
            setTextViewText(R.id.widget_tt_tomorrow_empty, context.getString(R.string.widget_tt_empty_tomorrow))
            setTextColor(R.id.widget_tt_schedule, primary)
            setTextColor(R.id.widget_tt_meta, secondary)
            setTextColor(R.id.widget_tt_today_title, primary)
            setTextColor(R.id.widget_tt_tomorrow_title, primary)
            setTextColor(R.id.widget_tt_today_empty, secondary)
            setTextColor(R.id.widget_tt_tomorrow_empty, secondary)
            setWidgetTextSize(R.id.widget_tt_schedule, (17.5f * metrics.textScale).coerceAtLeast(12.5f))
            setWidgetTextSize(R.id.widget_tt_meta, (14.5f * metrics.textScale).coerceAtLeast(10.5f))
            setWidgetTextSize(R.id.widget_tt_today_title, (13f * metrics.textScale).coerceAtLeast(10f))
            setWidgetTextSize(R.id.widget_tt_tomorrow_title, (13f * metrics.textScale).coerceAtLeast(10f))
            setWidgetTextSize(R.id.widget_tt_today_empty, (11.2f * metrics.textScale).coerceAtLeast(9f))
            setWidgetTextSize(R.id.widget_tt_tomorrow_empty, (11.2f * metrics.textScale).coerceAtLeast(9f))
            setInt(
                R.id.widget_tt_divider,
                "setBackgroundColor",
                if (globallyDark) Color.argb(30, 255, 255, 255) else Color.argb(24, 0, 0, 0)
            )
            fillStaticDay(
                context = context,
                state = state,
                dayKey = "today",
                courses = shownCourses[0],
                contentOffset = 0,
                emptyId = R.id.widget_tt_today_empty,
                metrics = metrics,
                dark = globallyDark,
                custom = custom,
                courseColors = courseColors,
                softGlass = softGlass
            )
            fillStaticDay(
                context = context,
                state = state,
                dayKey = "tomorrow",
                courses = shownCourses[1],
                contentOffset = shownCourses[0].size,
                emptyId = R.id.widget_tt_tomorrow_empty,
                metrics = metrics,
                dark = globallyDark,
                custom = custom,
                courseColors = courseColors,
                softGlass = softGlass
            )
            setOnClickPendingIntent(R.id.widget_tt_root, openAppPendingIntent(context))
        }
    }

    private fun RemoteViews.fillStaticDay(
        context: Context,
        state: AppState,
        dayKey: String,
        courses: List<CourseEntity>,
        contentOffset: Int,
        emptyId: Int,
        metrics: TodayTomorrowWidgetLayoutMetrics,
        dark: Boolean,
        custom: WidgetBackgroundResult?,
        courseColors: Map<String, Int>,
        softGlass: Boolean = false
    ) {
        val courseBackground = when {
            softGlass && dark -> R.drawable.widget_xiaomi_glass_card_compact_dark
            softGlass -> R.drawable.widget_xiaomi_glass_card_compact_light
            dark -> R.drawable.widget_course_background_compact_dark
            else -> R.drawable.widget_course_background_compact
        }
        setViewVisibility(emptyId, if (courses.isEmpty()) View.VISIBLE else View.GONE)
        repeat(6) { index ->
            fun id(suffix: String): Int = context.resources.getIdentifier(
                "widget_tt_${dayKey}_${suffix}_${index + 1}",
                "id",
                context.packageName
            )
            val rowId = id("row")
            val backgroundId = id("background")
            val timeColumnId = id("time_column")
            val startId = id("start")
            val endId = id("end")
            val indicatorId = id("indicator")
            val nameId = id("name")
            val detailId = id("detail")
            val course = courses.getOrNull(index)
            setViewVisibility(rowId, if (course == null) View.GONE else View.VISIBLE)
            if (course == null) return@repeat
            setWidgetHeight(rowId, metrics.rowHeightDp)
            setWidgetCornerRadius(rowId, metrics.rowCornerRadiusDp)
            setWidgetWidth(timeColumnId, metrics.timeColumnWidthDp)
            applyWidgetCourseCardBackground(
                rowId = rowId,
                backgroundId = backgroundId,
                custom = custom,
                cardIndex = contentOffset + index,
                defaultBackground = courseBackground
            )
            setWidgetIndicatorHeight(
                indicatorId,
                (metrics.rowHeightDp - 12).coerceIn(12, 42)
            )
            setInt(
                indicatorId,
                "setColorFilter",
                WidgetCourseColors.color(state.config, course, courseColors)
            )
            setTextViewText(
                startId,
                courseStartTime(course, state.periods)?.format(WidgetTimeFormatter).orEmpty()
            )
            setTextViewText(
                endId,
                courseEndTime(course, state.periods)?.format(WidgetTimeFormatter).orEmpty()
            )
            setTextViewText(nameId, course.name)
            setTextViewText(detailId, widgetCourseDetail(context, course))
            setWidgetTextSize(startId, (9.8f * metrics.textScale).coerceAtLeast(8f))
            setWidgetTextSize(endId, (9.8f * metrics.textScale).coerceAtLeast(8f))
            setWidgetTextSize(nameId, (12.4f * metrics.textScale).coerceAtLeast(9.5f))
            setWidgetTextSize(detailId, (9.4f * metrics.textScale).coerceAtLeast(7.5f))
            val primary = custom?.content?.getOrNull(contentOffset + index) ?: custom?.header
                ?: if (dark) Color.WHITE else Color.rgb(17, 17, 17)
            val secondary = custom?.contentSecondary?.getOrNull(contentOffset + index) ?: custom?.headerSecondary
                ?: if (dark) Color.argb(156, 255, 255, 255) else Color.argb(112, 17, 17, 17)
            setTextColor(startId, primary)
            setTextColor(endId, secondary)
            setTextColor(nameId, primary)
            setTextColor(detailId, secondary)
        }
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
        return PendingIntent.getActivity(
            context,
            2601,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
