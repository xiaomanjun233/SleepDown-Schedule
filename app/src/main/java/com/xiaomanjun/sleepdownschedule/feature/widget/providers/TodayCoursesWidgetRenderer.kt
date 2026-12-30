package com.xiaomanjun.sleepdownschedule.feature.widget.providers
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekForDateOrNull
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.core.locale.termStatusLabel
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.feature.widget.*
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

private fun RemoteViews.applyCoursesWidgetLayout(
    context: Context,
    variant: TodayWidgetVariant,
    metrics: CoursesWidgetLayoutMetrics
) {
    val density = context.resources.displayMetrics.density
    fun px(dp: Int): Int = (dp * density).roundToInt()

    setViewPadding(
        R.id.widget_content,
        px(metrics.horizontalPaddingDp),
        px(metrics.verticalPaddingDp),
        px(metrics.horizontalPaddingDp),
        px(metrics.verticalPaddingDp)
    )
    setWidgetHeight(R.id.widget_header, metrics.headerHeightDp)
    if (variant == TodayWidgetVariant.SQUARE && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        setInt(R.id.widget_header, "setMinimumHeight", px(metrics.headerHeightDp))
    }
    val (listRows, listContents) = if (variant == TodayWidgetVariant.LARGE) {
        intArrayOf(
            R.id.widget_course_row_1,
            R.id.widget_course_row_2,
            R.id.widget_course_row_3,
            R.id.widget_course_row_4
        ) to intArrayOf(
            R.id.widget_course_content_1,
            R.id.widget_course_content_2,
            R.id.widget_course_content_3,
            R.id.widget_course_content_4
        )
    } else {
        intArrayOf(R.id.widget_compact_row_1, R.id.widget_compact_row_2) to
            intArrayOf(R.id.widget_compact_content_1, R.id.widget_compact_content_2)
    }
    listRows.indices.forEach { index ->
        val row = listRows[index]
        setWidgetHeight(row, metrics.groupHeightDp)
        if (variant == TodayWidgetVariant.SQUARE && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            setInt(row, "setMinimumHeight", px(metrics.groupHeightDp))
        }
        setViewPadding(
            listContents[index],
            px(if (variant == TodayWidgetVariant.LARGE) 10 else 7),
            px(metrics.groupVerticalPaddingDp),
            px(if (variant == TodayWidgetVariant.LARGE) 10 else 7),
            px(metrics.groupVerticalPaddingDp)
        )
        setWidgetCornerRadius(row, metrics.groupCornerRadiusDp)
    }
    if (variant == TodayWidgetVariant.LARGE) {
        intArrayOf(
            R.id.widget_grid_row_1,
            R.id.widget_grid_row_2,
            R.id.widget_grid_row_3,
            R.id.widget_grid_row_4
        ).forEach { setWidgetHeight(it, metrics.groupHeightDp) }
        intArrayOf(
            R.id.widget_grid_content_1,
            R.id.widget_grid_content_2,
            R.id.widget_grid_content_3,
            R.id.widget_grid_content_4,
            R.id.widget_grid_content_5,
            R.id.widget_grid_content_6,
            R.id.widget_grid_content_7,
            R.id.widget_grid_content_8
        ).forEach { content ->
            setViewPadding(
                content,
                px(7),
                px(metrics.groupVerticalPaddingDp),
                px(7),
                px(metrics.groupVerticalPaddingDp)
            )
        }
        intArrayOf(
            R.id.widget_grid_cell_1,
            R.id.widget_grid_cell_2,
            R.id.widget_grid_cell_3,
            R.id.widget_grid_cell_4,
            R.id.widget_grid_cell_5,
            R.id.widget_grid_cell_6,
            R.id.widget_grid_cell_7,
            R.id.widget_grid_cell_8
        ).forEach { cell ->
            setWidgetCornerRadius(cell, metrics.groupCornerRadiusDp)
        }
    }
}

internal object TodayCoursesWidgetRenderer {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun buildViews(
        context: Context,
        state: AppState,
        variant: TodayWidgetVariant,
        appearance: WidgetAppearanceEntity,
        size: WidgetRenderSize,
        softGlass: Boolean = false,
        useSystemBackgroundId: Boolean = false
    ): RemoteViews {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val targetDate = if (now >= LocalTime.of(22, 0)) today.plusDays(1) else today
        val currentWeek = scheduleWeekForDateOrNull(state.config, targetDate)
        val termStatus = context.resources.termStatusLabel(state.config, targetDate)
        val scheduled = coursesForDate(state, targetDate)
        val allCourses = if (targetDate == today) remainingCoursesForTodayWidget(scheduled, state.periods, now) else scheduled
        val compactText = if (variant == TodayWidgetVariant.SQUARE) allCourses.take(2).map { course ->
            course.name to compactCourseDetail(context, course, state.periods)
        } else emptyList()
        val metrics = coursesWidgetLayoutMetrics(
            size = size,
            variant = variant,
            courseCount = allCourses.size,
            fontScale = context.resources.configuration.fontScale,
            context = context,
            squareCourseText = compactText,
        )
        val courses = allCourses.take(metrics.maxCourses)
        val layout = when (variant) {
            TodayWidgetVariant.LARGE -> if (useSystemBackgroundId) {
                R.layout.widget_xiaomi_today_courses
            } else {
                R.layout.widget_today_courses_card_adaptive_v4
            }
            TodayWidgetVariant.SQUARE -> if (useSystemBackgroundId) {
                R.layout.widget_xiaomi_today_courses_square
            } else {
                R.layout.widget_today_courses_square_adaptive_v2
            }
        }
        val dark = widgetUsesDarkTheme(context)
        val custom = WidgetBackgroundRenderer.render(
            context = context,
            appearance = appearance,
            size = size,
            courseCount = courses.size,
            darkMode = dark,
            coursesMetrics = metrics
        )
        val courseColorAssignments = WidgetCourseColors.assignments(context, state, dark)
        val typography = coursesWidgetTypography(variant, metrics)
        return RemoteViews(context.packageName, layout).apply {
            if (variant == TodayWidgetVariant.LARGE) {
                setImageViewResource(R.id.widget_app_icon, currentIconResId(context))
            }
            applyTheme(dark, variant, softGlass, useSystemBackgroundId, hasCustomBackground = custom != null)
            applyCustomBackground(custom, useSystemBackgroundId)
            applyCoursesWidgetLayout(context, variant, metrics)
            setWidgetTextSize(R.id.widget_title, typography.titleSp)
            setWidgetTextSize(R.id.widget_subtitle, typography.subtitleSp)
            setWidgetTextSize(R.id.widget_empty, typography.emptySp)
            val dayLabel = localizedWeekday(context, targetDate)
            setTextViewText(
                R.id.widget_title,
                when (variant) {
                    TodayWidgetVariant.LARGE -> context.getString(
                        if (targetDate == today) R.string.widget_today_label else R.string.widget_tomorrow_label, dayLabel)
                    TodayWidgetVariant.SQUARE -> context.getString(
                        if (targetDate == today) R.string.widget_today_classes else R.string.widget_tomorrow_classes)
                }
            )
            setTextViewText(R.id.widget_subtitle, currentWeek?.let { context.getString(R.string.widget_week_number, it) } ?: termStatus.orEmpty())
            if (variant != TodayWidgetVariant.LARGE) {
                setViewVisibility(R.id.widget_subtitle, View.GONE)
            }
            setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context))
            setViewVisibility(R.id.widget_empty, if (courses.isEmpty()) View.VISIBLE else View.GONE)
            setTextViewText(
                R.id.widget_empty,
                termStatus ?: context.getString(if (targetDate == today) R.string.widget_today_no_classes else R.string.widget_tomorrow_no_classes)
            )
            when (variant) {
                TodayWidgetVariant.LARGE -> {
                    setViewVisibility(
                        R.id.widget_large_courses,
                        if (!metrics.useGrid && courses.isNotEmpty()) View.VISIBLE else View.GONE
                    )
                    setViewVisibility(R.id.widget_grid_courses, if (metrics.useGrid) View.VISIBLE else View.GONE)
                    if (metrics.useGrid) {
                        fillGridCourses(
                            context,
                            state,
                            courses,
                            dark,
                            custom,
                            typography,
                            metrics,
                            courseColorAssignments,
                            softGlass
                        )
                    } else {
                        fillLargeCourses(
                            context,
                            state,
                            courses,
                            dark,
                            custom,
                            typography,
                            metrics,
                            courseColorAssignments,
                            softGlass
                        )
                    }
                }
                TodayWidgetVariant.SQUARE -> fillCompactCourses(
                    context,
                    state,
                    courses,
                    dark,
                    2,
                    custom,
                    typography,
                    metrics,
                    courseColorAssignments,
                    softGlass
                )
            }
        }
    }

    private fun RemoteViews.applyCustomBackground(
        custom: WidgetBackgroundResult?,
        useSystemBackgroundId: Boolean
    ) {
        if (custom == null) {
            setViewVisibility(R.id.widget_background_image, View.GONE)
            return
        }
        setViewVisibility(R.id.widget_background_image, View.VISIBLE)
        setImageViewBitmap(R.id.widget_background_image, custom.bitmap)
        if (useSystemBackgroundId) {
            setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
        }
        setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
        setTextColor(R.id.widget_title, custom.header)
        setTextColor(R.id.widget_subtitle, custom.headerSecondary)
        setTextColor(R.id.widget_empty, custom.headerSecondary)
    }

    private fun RemoteViews.fillLargeCourses(
        context: Context,
        state: AppState,
        courses: List<CourseEntity>,
        dark: Boolean,
        custom: WidgetBackgroundResult?,
        typography: CoursesWidgetTypography,
        metrics: CoursesWidgetLayoutMetrics,
        courseColorAssignments: Map<String, Int>,
        softGlass: Boolean = false
    ) {
        val rows = intArrayOf(
            R.id.widget_course_row_1, R.id.widget_course_row_2,
            R.id.widget_course_row_3, R.id.widget_course_row_4
        )
        val starts = intArrayOf(
            R.id.widget_course_time_1, R.id.widget_course_time_2,
            R.id.widget_course_time_3, R.id.widget_course_time_4
        )
        val ends = intArrayOf(
            R.id.widget_course_end_1, R.id.widget_course_end_2,
            R.id.widget_course_end_3, R.id.widget_course_end_4
        )
        val indicators = intArrayOf(
            R.id.widget_course_indicator_1, R.id.widget_course_indicator_2,
            R.id.widget_course_indicator_3, R.id.widget_course_indicator_4
        )
        val names = intArrayOf(
            R.id.widget_course_name_1, R.id.widget_course_name_2,
            R.id.widget_course_name_3, R.id.widget_course_name_4
        )
        val details = intArrayOf(
            R.id.widget_course_detail_1, R.id.widget_course_detail_2,
            R.id.widget_course_detail_3, R.id.widget_course_detail_4
        )
        val backgrounds = intArrayOf(
            R.id.widget_course_background_1, R.id.widget_course_background_2,
            R.id.widget_course_background_3, R.id.widget_course_background_4
        )
        val courseBackground = when {
            softGlass && dark -> R.drawable.widget_xiaomi_glass_card_dark
            softGlass -> R.drawable.widget_xiaomi_glass_card_light
            dark -> R.drawable.widget_course_background_dark
            else -> R.drawable.widget_course_background
        }
        rows.indices.forEach { index ->
            val course = courses.getOrNull(index)
            setViewVisibility(
                rows[index],
                when {
                    course != null -> View.VISIBLE
                    courses.isNotEmpty() -> View.GONE
                    else -> View.GONE
                }
            )
            if (course != null) {
                applyWidgetCourseCardBackground(
                    rowId = rows[index],
                    backgroundId = backgrounds[index],
                    custom = custom,
                    cardIndex = index,
                    defaultBackground = courseBackground
                )
                setTextViewText(starts[index], courseStartTime(course, state.periods)?.format(timeFormatter).orEmpty())
                setTextViewText(ends[index], courseEndTime(course, state.periods)?.format(timeFormatter).orEmpty())
                setTextViewText(names[index], course.name)
                setTextViewText(details[index], widgetCourseDetail(context, course))
                setWidgetTextSize(starts[index], typography.timeSp)
                setWidgetTextSize(ends[index], typography.timeSp)
                setWidgetTextSize(names[index], typography.courseNameSp)
                setWidgetTextSize(details[index], typography.courseDetailSp)
                setWidgetIndicatorHeight(indicators[index], metrics.indicatorHeightDp)
                setInt(
                    indicators[index],
                    "setColorFilter",
                    WidgetCourseColors.color(state.config, course, courseColorAssignments)
                )
                val primary = custom?.content?.getOrNull(index) ?: custom?.header
                val secondary = custom?.contentSecondary?.getOrNull(index) ?: custom?.headerSecondary
                setTextColor(starts[index], primary ?: if (dark) Color.argb(210, 255, 255, 255) else Color.argb(180, 17, 17, 17))
                setTextColor(ends[index], secondary ?: if (dark) Color.argb(140, 255, 255, 255) else Color.argb(105, 17, 17, 17))
                setTextColor(names[index], primary ?: if (dark) Color.WHITE else Color.rgb(17, 17, 17))
                setTextColor(details[index], secondary ?: if (dark) Color.argb(150, 255, 255, 255) else Color.argb(105, 17, 17, 17))
            }
        }
    }

    private fun RemoteViews.fillGridCourses(
        context: Context,
        state: AppState,
        courses: List<CourseEntity>,
        dark: Boolean,
        custom: WidgetBackgroundResult?,
        typography: CoursesWidgetTypography,
        metrics: CoursesWidgetLayoutMetrics,
        courseColorAssignments: Map<String, Int>,
        softGlass: Boolean = false
    ) {
        val rows = intArrayOf(
            R.id.widget_grid_row_1,
            R.id.widget_grid_row_2,
            R.id.widget_grid_row_3,
            R.id.widget_grid_row_4
        )
        val cells = intArrayOf(
            R.id.widget_grid_cell_1, R.id.widget_grid_cell_2,
            R.id.widget_grid_cell_3, R.id.widget_grid_cell_4,
            R.id.widget_grid_cell_5, R.id.widget_grid_cell_6,
            R.id.widget_grid_cell_7, R.id.widget_grid_cell_8
        )
        val indicators = intArrayOf(
            R.id.widget_grid_indicator_1, R.id.widget_grid_indicator_2,
            R.id.widget_grid_indicator_3, R.id.widget_grid_indicator_4,
            R.id.widget_grid_indicator_5, R.id.widget_grid_indicator_6,
            R.id.widget_grid_indicator_7, R.id.widget_grid_indicator_8
        )
        val names = intArrayOf(
            R.id.widget_grid_name_1, R.id.widget_grid_name_2,
            R.id.widget_grid_name_3, R.id.widget_grid_name_4,
            R.id.widget_grid_name_5, R.id.widget_grid_name_6,
            R.id.widget_grid_name_7, R.id.widget_grid_name_8
        )
        val details = intArrayOf(
            R.id.widget_grid_detail_1, R.id.widget_grid_detail_2,
            R.id.widget_grid_detail_3, R.id.widget_grid_detail_4,
            R.id.widget_grid_detail_5, R.id.widget_grid_detail_6,
            R.id.widget_grid_detail_7, R.id.widget_grid_detail_8
        )
        val backgrounds = intArrayOf(
            R.id.widget_grid_background_1, R.id.widget_grid_background_2,
            R.id.widget_grid_background_3, R.id.widget_grid_background_4,
            R.id.widget_grid_background_5, R.id.widget_grid_background_6,
            R.id.widget_grid_background_7, R.id.widget_grid_background_8
        )
        val courseBackground = when {
            softGlass && dark -> R.drawable.widget_xiaomi_glass_card_compact_dark
            softGlass -> R.drawable.widget_xiaomi_glass_card_compact_light
            dark -> R.drawable.widget_course_background_compact_dark
            else -> R.drawable.widget_course_background_compact
        }
        val usedRows = ceil(courses.size / 2f).toInt()
        rows.indices.forEach { index ->
            setViewVisibility(rows[index], if (index < usedRows) View.VISIBLE else View.GONE)
        }
        cells.indices.forEach { index ->
            val course = courses.getOrNull(index)
            setViewVisibility(cells[index], if (course == null) View.INVISIBLE else View.VISIBLE)
            if (course != null) {
                applyWidgetCourseCardBackground(
                    rowId = cells[index],
                    backgroundId = backgrounds[index],
                    custom = custom,
                    cardIndex = index,
                    defaultBackground = courseBackground
                )
                setTextViewText(names[index], course.name)
                setTextViewText(details[index], compactCourseDetail(context, course, state.periods))
                setWidgetTextSize(names[index], typography.compactNameSp)
                setWidgetTextSize(details[index], typography.compactDetailSp)
                setWidgetIndicatorHeight(indicators[index], metrics.indicatorHeightDp)
                setInt(
                    indicators[index],
                    "setColorFilter",
                    WidgetCourseColors.color(state.config, course, courseColorAssignments)
                )
                setTextColor(names[index], custom?.content?.getOrNull(index) ?: custom?.header ?: if (dark) Color.WHITE else Color.rgb(17, 17, 17))
                setTextColor(details[index], custom?.contentSecondary?.getOrNull(index) ?: custom?.headerSecondary ?: if (dark) Color.argb(150, 255, 255, 255) else Color.argb(105, 17, 17, 17))
            }
        }
    }

    private fun RemoteViews.fillCompactCourses(
        context: Context,
        state: AppState,
        courses: List<CourseEntity>,
        dark: Boolean,
        count: Int,
        custom: WidgetBackgroundResult?,
        typography: CoursesWidgetTypography,
        metrics: CoursesWidgetLayoutMetrics,
        courseColorAssignments: Map<String, Int>,
        softGlass: Boolean = false
    ) {
        val rows = intArrayOf(R.id.widget_compact_row_1, R.id.widget_compact_row_2, R.id.widget_compact_row_3)
        val indicators = intArrayOf(R.id.widget_compact_indicator_1, R.id.widget_compact_indicator_2, R.id.widget_compact_indicator_3)
        val names = intArrayOf(R.id.widget_compact_name_1, R.id.widget_compact_name_2, R.id.widget_compact_name_3)
        val details = intArrayOf(R.id.widget_compact_detail_1, R.id.widget_compact_detail_2, R.id.widget_compact_detail_3)
        val backgrounds = intArrayOf(R.id.widget_compact_background_1, R.id.widget_compact_background_2, R.id.widget_compact_background_3)
        val courseBackground = when {
            softGlass && dark -> R.drawable.widget_xiaomi_glass_card_compact_dark
            softGlass -> R.drawable.widget_xiaomi_glass_card_compact_light
            dark -> R.drawable.widget_course_background_compact_dark
            else -> R.drawable.widget_course_background_compact
        }
        repeat(count) { index ->
            val course = courses.getOrNull(index)
            setViewVisibility(
                rows[index],
                when {
                    course != null -> View.VISIBLE
                    courses.isNotEmpty() -> View.GONE
                    else -> View.GONE
                }
            )
            if (course != null) {
                applyWidgetCourseCardBackground(
                    rowId = rows[index],
                    backgroundId = backgrounds[index],
                    custom = custom,
                    cardIndex = index,
                    defaultBackground = courseBackground
                )
                setTextViewText(names[index], course.name)
                setTextViewText(details[index], compactCourseDetail(context, course, state.periods))
                setWidgetTextSize(names[index], typography.compactNameSp)
                setWidgetTextSize(details[index], typography.compactDetailSp)
                setWidgetIndicatorHeight(indicators[index], metrics.indicatorHeightDp)
                setInt(
                    indicators[index],
                    "setColorFilter",
                    WidgetCourseColors.color(state.config, course, courseColorAssignments)
                )
                setTextColor(names[index], custom?.content?.getOrNull(index) ?: custom?.header ?: if (dark) Color.WHITE else Color.rgb(17, 17, 17))
                setTextColor(details[index], custom?.contentSecondary?.getOrNull(index) ?: custom?.headerSecondary ?: if (dark) Color.argb(150, 255, 255, 255) else Color.argb(105, 17, 17, 17))
            }
        }
    }

    private fun compactCourseDetail(context: Context, course: CourseEntity, periods: List<PeriodEntity>): String =
        listOfNotNull(
            courseStartTime(course, periods)?.format(timeFormatter),
            course.location?.takeIf(String::isNotBlank),
        ).joinToString(" · ")

    private fun RemoteViews.applyTheme(
        dark: Boolean,
        variant: TodayWidgetVariant,
        softGlass: Boolean,
        useSystemBackgroundId: Boolean,
        hasCustomBackground: Boolean
    ) {
        if (softGlass && useSystemBackgroundId && !hasCustomBackground) {
            setInt(
                android.R.id.background,
                "setBackgroundResource",
                when (variant) {
                    TodayWidgetVariant.SQUARE -> if (dark) {
                        R.drawable.widget_xiaomi_glass_background_compact_dark
                    } else {
                        R.drawable.widget_xiaomi_glass_background_compact_light
                    }
                    TodayWidgetVariant.LARGE -> if (dark) {
                        R.drawable.widget_xiaomi_glass_background_dark
                    } else {
                        R.drawable.widget_xiaomi_glass_background_light
                    }
                }
            )
            setWidgetCornerRadius(
                android.R.id.background,
                if (variant == TodayWidgetVariant.SQUARE) 16 else 18
            )
            setInt(R.id.widget_root, "setBackgroundColor", Color.TRANSPARENT)
        } else {
            if (useSystemBackgroundId) {
                setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
            }
            setInt(
                R.id.widget_root,
                "setBackgroundResource",
                when (variant) {
                    TodayWidgetVariant.SQUARE -> if (dark) R.drawable.widget_today_background_compact_dark else R.drawable.widget_today_background_compact
                    TodayWidgetVariant.LARGE -> if (dark) R.drawable.widget_today_background_dark else R.drawable.widget_today_background
                }
            )
        }
        setTextColor(R.id.widget_title, if (dark) Color.WHITE else Color.rgb(17, 17, 17))
        setTextColor(R.id.widget_subtitle, if (dark) Color.argb(170, 255, 255, 255) else Color.argb(150, 0, 0, 0))
        setTextColor(R.id.widget_empty, if (dark) Color.argb(170, 255, 255, 255) else Color.argb(150, 0, 0, 0))
    }

    private fun localizedWeekday(context: Context, date: LocalDate): String =
        context.resources.weekdayName(date.dayOfWeek.value)

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
        return PendingIntent.getActivity(context, 2401, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
