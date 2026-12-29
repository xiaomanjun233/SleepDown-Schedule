package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.graphics.withClip
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.domain.course.WeekConflictGroup
import com.xiaomanjun.sleepdownschedule.domain.course.buildWeekConflictGroups
import com.xiaomanjun.sleepdownschedule.domain.schedule.displayPeriodIndices
import com.xiaomanjun.sleepdownschedule.domain.schedule.followsTeachingCalendar
import com.xiaomanjun.sleepdownschedule.domain.schedule.postTermWeekForDateOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleDisplayWeek
import com.xiaomanjun.sleepdownschedule.domain.schedule.visibleWeekdaysForBuckets
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetCourseColors
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetRenderSize
import com.xiaomanjun.sleepdownschedule.feature.widget.readableWidgetTextColor
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekForDateOrNull
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekStartDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

internal object WeekScheduleWidgetRenderer {
    internal fun buildViews(
        context: Context,
        state: AppState,
        appearance: WidgetAppearanceEntity,
        size: WidgetRenderSize,
        transparentBackground: Boolean = false
    ): RemoteViews {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val displayWeek = scheduleWeekForDateOrNull(state.config, today)
            ?: postTermWeekForDateOrNull(state.config, today)?.takeIf { week ->
                state.courses.any { !it.followsTeachingCalendar && week in it.weeks }
            } ?: effectiveCurrentWeek(state.config, today)
        val weekStart = scheduleWeekStartDate(state.config, displayWeek, today)
        val (weekPeriods, weekBuckets) = scheduleDisplayWeek(state, displayWeek, today)
        val effectiveState = if (weekPeriods == state.periods) state else state.copy(periods = weekPeriods)
        // A cancelled day keeps its cards in the app as a greyed reminder, but the widget only
        // shows classes that actually take place.
        val widgetCourses = weekBuckets.visibleCourses.filter { !it.followsTeachingCalendar || it.weekday !in weekBuckets.cancelledWeekdays }
        val weekdays = visibleWeekdaysForBuckets(weekBuckets, effectiveState.config.hideEmptyWeekends, effectiveState.config.weekStartsOnSunday)
        // Every scroll row and the legacy background use the same whole-day lane assignments.
        val coursesByDay = widgetCourses.groupBy(CourseEntity::weekday)
        val periodIndexes = weekPeriods.map(PeriodEntity::periodIndex)
        val groupsByDay = weekdays.associateWith { day ->
            buildWeekConflictGroups(coursesByDay[day].orEmpty(), periodIndexes)
        }
        val dark = widgetUsesDarkTheme(context)
        val surface = createExpandedWidgetSurface(
            context,
            appearance,
            size,
            dark,
            transparentBackground
        )
        val blurred = createCardBlur(surface, effectiveState)
        val metrics = weekWidgetLayoutMetrics(
            size,
            context.resources.configuration.fontScale
        )
        val periodWindow = weekWidgetPeriodWindow(weekPeriods, size, now)
        val scrollable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val surfacePeriodWindow = if (scrollable) {
            WeekWidgetPeriodWindow(0, minOf(5, weekPeriods.size))
        } else {
            periodWindow
        }
        val courseColors = WidgetCourseColors.assignments(context, effectiveState, dark)
        drawWeekScheduleSurfaces(
            bitmap = surface.output,
            blurred = blurred,
            state = effectiveState,
            size = size,
            weekStart = weekStart,
            today = today,
            weekdays = weekdays,
            groupsByDay = groupsByDay,
            surface = surface,
            metrics = metrics,
            periodWindow = surfacePeriodWindow,
            courseColors = courseColors,
            includeCourseSurfaces = !scrollable
        )
        recycleSurface(surface, blurred)
        val bitmap = finishExpandedWidgetBitmap(surface, transparentBackground)

        val layoutId = if (scrollable) {
            R.layout.widget_week_schedule_adaptive_v8
        } else {
            R.layout.widget_week_schedule_adaptive_v7
        }
        return RemoteViews(context.packageName, layoutId).apply {
            setImageViewResource(R.id.widget_app_icon, currentIconResId(context))
            setInt(
                R.id.widget_week_root,
                "setBackgroundResource",
                if (surface.dark) R.drawable.widget_today_background_dark else R.drawable.widget_today_background
            )
            if (transparentBackground) {
                setInt(R.id.widget_week_root, "setBackgroundColor", Color.TRANSPARENT)
                setInt(R.id.widget_week_image, "setBackgroundColor", Color.TRANSPARENT)
            }
            setImageViewBitmap(R.id.widget_week_image, bitmap)
            if (scrollable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                applyWeekScrollableContent(
                    context = context,
                    state = effectiveState,
                    size = size,
                    displayWeek = displayWeek,
                    weekStart = weekStart,
                    today = today,
                    now = now,
                    weekdays = weekdays,
                    groupsByDay = groupsByDay,
                    surface = surface,
                    metrics = metrics,
                    courseColors = courseColors
                )
            } else {
                applyWeekNativeContent(
                    context = context,
                    state = effectiveState,
                    size = size,
                    displayWeek = displayWeek,
                    weekStart = weekStart,
                    today = today,
                    now = now,
                    weekdays = weekdays,
                    visibleCourses = widgetCourses,
                    surface = surface,
                    metrics = metrics,
                    periodWindow = periodWindow,
                    courseColors = courseColors
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setWidgetCornerRadius(R.id.widget_week_root, 18)
                setWidgetCornerRadius(R.id.widget_week_image, 18)
            }
            setOnClickPendingIntent(R.id.widget_week_root, openAppPendingIntent(context))
        }
    }

    private fun RemoteViews.applyWeekNativeContent(
        context: Context,
        state: AppState,
        size: WidgetRenderSize,
        displayWeek: Int,
        weekStart: LocalDate,
        today: LocalDate,
        now: LocalTime,
        weekdays: List<Int>,
        visibleCourses: List<CourseEntity>,
        surface: ExpandedWidgetSurface,
        metrics: WeekWidgetLayoutMetrics,
        periodWindow: WeekWidgetPeriodWindow,
        courseColors: Map<String, Int>
    ) {
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        fun id(name: String): Int = context.resources.getIdentifier(name, "id", context.packageName)
        val periodIndexes = state.periods.map(PeriodEntity::periodIndex)
        val currentPeriodIndex = weekWidgetCurrentPeriodIndex(state.periods, now)
        setViewPadding(
            R.id.widget_week_content,
            px(metrics.paddingDp),
            px(metrics.paddingDp),
            px(metrics.paddingDp),
            px(metrics.paddingDp)
        )
        setWidgetHeight(R.id.widget_week_header, metrics.headerHeightDp)
        setWidgetHeight(R.id.widget_week_day_header, metrics.weekdayHeaderHeightDp)
        setWidgetWidth(R.id.widget_week_period_header_spacer, metrics.periodLabelWidthDp)
        setTextViewText(R.id.widget_week_title, context.getString(R.string.widget_week_schedule_title))
        setTextViewText(R.id.widget_week_meta, context.getString(R.string.widget_week_number, displayWeek))
        setTextColor(R.id.widget_week_title, surface.primary)
        setTextColor(R.id.widget_week_meta, surface.secondary)
        setWidgetTextSize(R.id.widget_week_title, (17.5f * metrics.textScale).coerceAtLeast(12f))
        setWidgetTextSize(R.id.widget_week_meta, (15f * metrics.textScale).coerceAtLeast(10f))

        val visibleDays = weekdays.toSet()
        (1..7).forEach { weekday ->
            val dayContainer = id("widget_week_day_container_$weekday")
            val dayName = id("widget_week_day_name_$weekday")
            val dayDate = id("widget_week_day_date_$weekday")
            val visible = weekday in visibleDays
            setViewVisibility(dayContainer, if (visible) View.VISIBLE else View.GONE)
            if (visible) {
                val date = weekStart.plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(state.config, weekday))
                setTextViewText(dayName, context.resources.weekdayName(weekday))
                setTextViewText(dayDate, date.dayOfMonth.toString())
                setWidgetTextSize(dayName, (12.5f * metrics.textScale).coerceAtLeast(9.7f))
                setWidgetTextSize(dayDate, (10f * metrics.textScale).coerceAtLeast(7.8f))
                val isToday = date == today
                setInt(
                    dayContainer,
                    "setBackgroundResource",
                    android.R.color.transparent
                )
                setTextColor(dayName, if (isToday) Color.WHITE else surface.primary)
                setTextColor(
                    dayDate,
                    if (isToday) surface.accent else surface.secondary
                )
            }
        }

        val visiblePositionsByCourse = visibleCourses.associateWith { course ->
            course.displayPeriodIndices()
                .mapNotNull(periodIndexes::indexOf)
                .filter { it in periodWindow.firstPosition until periodWindow.lastExclusive }
                .distinct()
                .sorted()
        }
        val startsByCell = visibleCourses.groupBy { course ->
            course.weekday to visiblePositionsByCourse.getValue(course).firstOrNull()
        }
        val timelineTopDp = metrics.paddingDp + metrics.headerHeightDp + 6f +
            metrics.weekdayHeaderHeightDp
        val timelineBottomDp = size.heightDp - metrics.paddingDp - 6f
        val rowHeightDp = if (periodWindow.count > 0) {
            ((timelineBottomDp - timelineTopDp) / periodWindow.count.toFloat()).coerceAtLeast(8f)
        } else {
            8f
        }
        val gridWidthDp = (
            size.widthDp - metrics.paddingDp * 2f - 12f - metrics.periodLabelWidthDp
        ).coerceAtLeast(10f)
        val columnWidthDp = (gridWidthDp / weekdays.size.coerceAtLeast(1).toFloat())
            .coerceAtLeast(10f)

        repeat(12) { rowSlot ->
            val rowId = id("widget_week_row_${rowSlot + 1}")
            val visibleRow = rowSlot < periodWindow.count
            setViewVisibility(rowId, if (visibleRow) View.VISIBLE else View.GONE)
            if (!visibleRow) return@repeat
            val absolutePosition = periodWindow.firstPosition + rowSlot
            val periodIndex = periodIndexes.getOrNull(absolutePosition) ?: return@repeat
            val periodLabel = id("widget_week_period_${rowSlot + 1}")
            setWidgetWidth(periodLabel, metrics.periodLabelWidthDp)
            setTextViewText(periodLabel, periodIndex.toString())
            val isCurrentPeriod = periodIndex == currentPeriodIndex
            setInt(
                periodLabel,
                "setBackgroundResource",
                if (isCurrentPeriod) {
                    R.drawable.widget_week_current_period_pill
                } else {
                    android.R.color.transparent
                }
            )
            setTextColor(periodLabel, if (isCurrentPeriod) Color.WHITE else surface.secondary)
            setWidgetTextSize(periodLabel, (8.5f * metrics.textScale).coerceAtLeast(6.8f))
            (1..7).forEach { weekday ->
                val cell = id("widget_week_cell_${rowSlot + 1}_$weekday")
                val name = id("widget_week_cell_name_${rowSlot + 1}_$weekday")
                val detail = id("widget_week_cell_detail_${rowSlot + 1}_$weekday")
                val teacher = id("widget_week_cell_teacher_${rowSlot + 1}_$weekday")
                val dayVisible = weekday in visibleDays
                setViewVisibility(cell, if (dayVisible) View.VISIBLE else View.GONE)
                if (!dayVisible) return@forEach
                setWidgetHeight(cell, rowHeightDp.roundToInt())
                val starting = startsByCell[weekday to absolutePosition].orEmpty()
                if (starting.isEmpty()) {
                    setTextViewText(name, "")
                    setTextViewText(detail, "")
                    setTextViewText(teacher, "")
                    return@forEach
                }
                val first = starting.first()
                val positions = starting
                    .flatMap { visiblePositionsByCourse[it].orEmpty() }
                    .distinct()
                    .sorted()
                val span = positions
                    .takeIf { it.isNotEmpty() }
                    ?.let { it.last() - it.first() + 1 }
                    ?.coerceAtLeast(1)
                    ?: 1
                val cardHeightDp = rowHeightDp * span
                val cardWidthDp = if (starting.size > 1) {
                    (
                        columnWidthDp - (starting.size - 1) * metrics.columnGapDp
                    ) / starting.size.toFloat()
                } else {
                    columnWidthDp
                }.coerceAtLeast(8f)
                val primary = if (state.config.courseCardGlassEnabled) {
                    surface.primary
                } else {
                    readableWidgetTextColor(
                        WidgetCourseColors.color(state.config, first, courseColors)
                    )
                }
                val hasConflict = starting.size > 1
                val detailText = if (hasConflict) context.getString(R.string.widget_week_conflict) else first.location.orEmpty()
                val teacherText = if (hasConflict) "" else first.teacher.orEmpty()
                val textMetrics = weekWidgetCourseTextMetrics(
                    cardWidthDp = cardWidthDp,
                    cardHeightDp = cardHeightDp,
                    hasLocation = detailText.isNotBlank(),
                    hasTeacher = teacherText.isNotBlank(),
                    courseFontScale = state.config.courseCardFontScale,
                    systemFontScale = context.resources.configuration.fontScale
                )
                setWidgetHeight(cell, cardHeightDp.roundToInt())
                setViewPadding(
                    cell,
                    px(textMetrics.horizontalPaddingDp),
                    px(textMetrics.verticalPaddingDp),
                    px(textMetrics.horizontalPaddingDp),
                    px(textMetrics.verticalPaddingDp)
                )
                setTextViewText(name, starting.joinToString(" / ") { it.name })
                setTextViewText(detail, detailText)
                setTextViewText(teacher, teacherText)
                setViewVisibility(detail, if (detailText.isNotBlank()) View.VISIBLE else View.GONE)
                setViewVisibility(
                    teacher,
                    if (textMetrics.showTeacher && teacherText.isNotBlank()) View.VISIBLE else View.GONE
                )
                setTextColor(name, primary)
                setTextColor(detail, withAlpha(primary, 199))
                setTextColor(teacher, withAlpha(primary, 148))
                setWidgetTextSize(name, textMetrics.nameSp)
                setWidgetTextSize(detail, textMetrics.locationSp)
                setWidgetTextSize(teacher, textMetrics.teacherSp)
                setInt(detail, "setMaxLines", textMetrics.locationMaxLines.coerceAtLeast(1))
                setInt(name, "setMaxLines", textMetrics.nameMaxLines)
                val centerPadding = (textMetrics.centerReserveDp * density).roundToInt()
                setViewPadding(name, 0, centerPadding, 0, centerPadding)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun RemoteViews.applyWeekScrollableContent(
        context: Context,
        state: AppState,
        size: WidgetRenderSize,
        displayWeek: Int,
        weekStart: LocalDate,
        today: LocalDate,
        now: LocalTime,
        weekdays: List<Int>,
        groupsByDay: Map<Int, List<WeekConflictGroup>>,
        surface: ExpandedWidgetSurface,
        metrics: WeekWidgetLayoutMetrics,
        courseColors: Map<String, Int>
    ) {
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        fun id(name: String): Int = context.resources.getIdentifier(name, "id", context.packageName)
        setViewPadding(
            R.id.widget_week_content,
            px(metrics.paddingDp),
            px(metrics.paddingDp),
            px(metrics.paddingDp),
            px(metrics.paddingDp)
        )
        setWidgetHeight(R.id.widget_week_header, metrics.headerHeightDp)
        setWidgetHeight(R.id.widget_week_day_header, metrics.weekdayHeaderHeightDp)
        setWidgetWidth(R.id.widget_week_period_header_spacer, metrics.periodLabelWidthDp)
        setTextViewText(R.id.widget_week_title, context.getString(R.string.widget_week_schedule_title))
        setTextViewText(R.id.widget_week_meta, context.getString(R.string.widget_week_number, displayWeek))
        setTextColor(R.id.widget_week_title, surface.primary)
        setTextColor(R.id.widget_week_meta, surface.secondary)
        setWidgetTextSize(R.id.widget_week_title, (17.5f * metrics.textScale).coerceAtLeast(12f))
        setWidgetTextSize(R.id.widget_week_meta, (15f * metrics.textScale).coerceAtLeast(10f))

        val visibleDays = weekdays.toSet()
        (1..7).forEach { weekday ->
            val dayName = id("widget_week_day_name_$weekday")
            val visible = weekday in visibleDays
            setViewVisibility(dayName, if (visible) View.VISIBLE else View.GONE)
            if (visible) {
                val isToday = weekStart.plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(state.config, weekday)) == today
                setTextViewText(
                    dayName,
                    context.resources.weekdayName(weekday)
                )
                setWidgetTextSize(dayName, (12.5f * metrics.textScale).coerceAtLeast(9.7f))
                setTextColor(dayName, if (isToday) Color.WHITE else surface.primary)
            }
        }

        val timelineTopDp = metrics.paddingDp + metrics.headerHeightDp + 6f +
            metrics.weekdayHeaderHeightDp
        val timelineBottomDp = size.heightDp - metrics.paddingDp - 6f
        val rowHeightDp = ((timelineBottomDp - timelineTopDp) / 5f).coerceAtLeast(24f)
        val rowWidthDp = (
            size.widthDp - metrics.paddingDp * 2f - 12f
        ).coerceAtLeast(96f)
        val collectionBuilder = RemoteViews.RemoteCollectionItems.Builder()
            .setHasStableIds(true)
            .setViewTypeCount(1)
        val currentPeriod = weekWidgetCurrentPeriodIndex(state.periods, now)
        val scrollPeriods = state.periods
        scrollPeriods.forEachIndexed { position, period ->
            val row = RemoteViews(context.packageName, R.layout.widget_week_scroll_row).apply {
                setWidgetHeight(R.id.widget_week_scroll_row_root, rowHeightDp.roundToInt())
                setImageViewBitmap(
                    R.id.widget_week_scroll_row_image,
                    renderWeekScrollableRow(
                        state = state,
                        rowWidthDp = rowWidthDp,
                        rowHeightDp = rowHeightDp,
                        position = position,
                        weekdays = weekdays,
                        groupsByDay = groupsByDay,
                        surface = surface,
                        metrics = metrics,
                        courseColors = courseColors,
                        currentPeriod = currentPeriod
                    )
                )
                setOnClickFillInIntent(R.id.widget_week_scroll_row_root, Intent())
            }
            collectionBuilder.addItem(period.periodIndex.toLong(), row)
        }
        setRemoteAdapter(R.id.widget_week_period_list, collectionBuilder.build())
        setPendingIntentTemplate(R.id.widget_week_period_list, openAppPendingIntent(context))
        setScrollPosition(
            R.id.widget_week_period_list,
            weekWidgetInitialScrollPosition(scrollPeriods, now, 5)
        )
    }

    private fun renderWeekScrollableRow(
        state: AppState,
        rowWidthDp: Float,
        rowHeightDp: Float,
        position: Int,
        weekdays: List<Int>,
        groupsByDay: Map<Int, List<WeekConflictGroup>>,
        surface: ExpandedWidgetSurface,
        metrics: WeekWidgetLayoutMetrics,
        courseColors: Map<String, Int>,
        currentPeriod: Int?
    ): Bitmap {
        // Scale rows slightly when there are more than 12 periods to keep widget IPC memory bounded.
        val renderScale = if (state.periods.size > 12) {
            (1.6f * kotlin.math.sqrt(12f / state.periods.size)).coerceIn(1.1f, 1.6f)
        } else 1.6f
        val bitmap = Bitmap.createBitmap(
            (rowWidthDp * renderScale).roundToInt().coerceAtLeast(1),
            (rowHeightDp * renderScale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(renderScale, renderScale)
        val period = state.periods.getOrNull(position) ?: return bitmap
        val labelRect = RectF(0f, 0f, metrics.periodLabelWidthDp.toFloat(), rowHeightDp)
        val periodPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = if (period.periodIndex == currentPeriod) Color.WHITE else surface.secondary
            textSize = 10.2f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        if (period.periodIndex == currentPeriod) {
            val pillSize = minOf(22f, rowHeightDp - 5f).coerceAtLeast(14f)
            val pill = RectF(
                labelRect.centerX() - pillSize / 2f,
                labelRect.centerY() - pillSize / 2f,
                labelRect.centerX() + pillSize / 2f,
                labelRect.centerY() + pillSize / 2f
            )
            canvas.drawPath(
                continuousRoundedRectPath(pill, pillSize * 0.38f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface.accent }
            )
        }
        canvas.drawText(
            period.periodIndex.toString(),
            labelRect.centerX(),
            centeredTextBaseline(labelRect, periodPaint),
            periodPaint
        )

        if (weekdays.isEmpty()) return bitmap
        val gridLeftDp = metrics.periodLabelWidthDp.toFloat()
        val columnWidthDp = ((rowWidthDp - gridLeftDp) / weekdays.size.toFloat())
            .coerceAtLeast(10f)
        weekdays.forEachIndexed { dayIndex, weekday ->
            val groups = groupsByDay.getValue(weekday)
            val dayLeftDp = gridLeftDp + dayIndex * columnWidthDp
            groups.forEach { group ->
                val lanes = group.segments.size.coerceAtLeast(1)
                group.segments.forEachIndexed { lane, segment ->
                    if (position !in segment.startPosition..segment.endPosition) {
                        return@forEachIndexed
                    }
                    val laneGapDp = 1.4f
                    val laneWidthDp = (
                        columnWidthDp - laneGapDp * (lanes - 1).coerceAtLeast(0)
                    ) / lanes
                    val left = dayLeftDp + lane * (laneWidthDp + laneGapDp) + 1.2f
                    val right = left + laneWidthDp - 2.4f
                    val top = (segment.startPosition - position) * rowHeightDp + 1.2f
                    val bottom = (segment.endPosition - position + 1) * rowHeightDp - 1.2f
                    if (right <= left || bottom <= top) return@forEachIndexed
                    val fullCard = RectF(left, top, right, bottom)
                    val radius = minOf(18f, fullCard.width() * 0.46f, fullCard.height() * 0.42f)
                        .coerceAtLeast(5f)
                    val path = continuousRoundedRectPath(fullCard, radius)
                    val courseColor = WidgetCourseColors.color(
                        state.config,
                        segment.course,
                        courseColors
                    )
                    val opaque = surface.custom == null
                    val fillAlpha = if (opaque) {
                        255
                    } else if (state.config.courseCardGlassEnabled) {
                        196
                    } else {
                        (state.config.cardAlpha.coerceIn(0.86f, 1f) * 255f).roundToInt()
                    }
                    canvas.drawPath(
                        path,
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                            color = withAlpha(courseColor, fillAlpha)
                        }
                    )
                    if (!opaque) {
                        canvas.drawPath(
                            path,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.STROKE
                                strokeWidth = 0.8f
                                color = withAlpha(if (surface.dark) Color.WHITE else Color.BLACK, 42)
                            }
                        )
                    }

                    val textColor = if (opaque) {
                        readableWidgetTextColor(courseColor)
                    } else {
                        surface.primary
                    }
                    val availableWidth = (fullCard.width() - 8f).coerceAtLeast(2f)
                    val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                        color = textColor
                        textSize = 11.8f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        textAlign = Paint.Align.CENTER
                    }
                    val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                        color = withAlpha(textColor, 205)
                        textSize = 9.4f
                        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                        textAlign = Paint.Align.CENTER
                    }
                    val teacherPaint = TextPaint(detailPaint).apply {
                        color = withAlpha(textColor, 170)
                        textSize = 9f
                    }
                    canvas.withClip(path) {
                        val location = segment.course.location.orEmpty()
                        if (location.isNotBlank()) {
                            drawText(
                                ellipsizedWidgetText(location, detailPaint, availableWidth),
                                fullCard.centerX(),
                                fullCard.top + 4f - detailPaint.fontMetrics.ascent,
                                detailPaint
                            )
                        }
                        drawText(
                            ellipsizedWidgetText(segment.course.name, namePaint, availableWidth),
                            fullCard.centerX(),
                            centeredTextBaseline(fullCard, namePaint),
                            namePaint
                        )
                        val teacher = segment.course.teacher.orEmpty()
                        if (teacher.isNotBlank() && fullCard.height() >= 48f) {
                            drawText(
                                ellipsizedWidgetText(teacher, teacherPaint, availableWidth),
                                fullCard.centerX(),
                                fullCard.bottom - 4f - teacherPaint.fontMetrics.descent,
                                teacherPaint
                            )
                        }
                    }
                }
            }
        }
        return bitmap
    }

    private fun drawWeekScheduleSurfaces(
        bitmap: Bitmap,
        blurred: Bitmap?,
        state: AppState,
        size: WidgetRenderSize,
        weekStart: LocalDate,
        today: LocalDate,
        weekdays: List<Int>,
        groupsByDay: Map<Int, List<WeekConflictGroup>>,
        surface: ExpandedWidgetSurface,
        metrics: WeekWidgetLayoutMetrics,
        periodWindow: WeekWidgetPeriodWindow,
        courseColors: Map<String, Int>,
        includeCourseSurfaces: Boolean = true
    ) {
        val canvas = Canvas(bitmap)
        val sx = bitmap.width / size.widthDp.toFloat()
        val sy = bitmap.height / size.heightDp.toFloat()
        val unit = minOf(sx, sy)
        fun x(dp: Float) = dp * sx
        fun y(dp: Float) = dp * sy
        fun u(dp: Float) = dp * unit

        val padding = metrics.paddingDp.toFloat()
        val bodyTopDp = padding + metrics.headerHeightDp + 2f
        val bodyRect = RectF(
            x(padding),
            y(bodyTopDp),
            x(size.widthDp - padding),
            y(size.heightDp - padding)
        )
        if (bodyRect.width() <= u(40f) || bodyRect.height() <= u(48f)) return
        drawNeutralGlassSurface(
            canvas,
            blurred,
            bodyRect,
            u(18f),
            sx,
            sy,
            surface.dark,
            strong = true,
            showOutline = weekWidgetPresetOutlineEnabled(surface.custom != null),
        )
        if (periodWindow.count <= 0 || weekdays.isEmpty()) return

        val innerLeftDp = padding + 6f
        val innerRightDp = size.widthDp - padding - 6f
        val weekdayTopDp = bodyTopDp + 4f
        val timelineTopDp = weekdayTopDp + metrics.weekdayHeaderHeightDp
        val timelineBottomDp = size.heightDp - padding - 6f
        if (timelineBottomDp <= timelineTopDp) return
        val gridLeftDp = innerLeftDp + metrics.periodLabelWidthDp
        val gridRightDp = innerRightDp
        val columnWidthDp = ((gridRightDp - gridLeftDp) / weekdays.size.toFloat())
            .coerceAtLeast(10f)
        val rowHeightDp = ((timelineBottomDp - timelineTopDp) / periodWindow.count.toFloat())
            .coerceAtLeast(8f)
        weekdays.forEachIndexed { dayIndex, weekday ->
            val leftDp = gridLeftDp + dayIndex * columnWidthDp
            val pillHeightDp = minOf(20f, metrics.weekdayHeaderHeightDp * 0.57f)
            val pillTopDp = if (includeCourseSurfaces) {
                weekdayTopDp + 2.5f
            } else {
                weekdayTopDp + (metrics.weekdayHeaderHeightDp - pillHeightDp) / 2f
            }
            val pillRect = RectF(
                x(leftDp + 2f),
                y(pillTopDp),
                x(leftDp + columnWidthDp - 2f),
                y(pillTopDp + pillHeightDp)
            )
            if (pillRect.width() <= u(6f) || pillRect.height() <= u(8f)) {
                return@forEachIndexed
            }
            val isToday = weekStart.plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(state.config, weekday)) == today
            val pillColor = if (isToday) {
                surface.accent
            } else {
                withAlpha(surface.primary, if (surface.dark) 34 else 20)
            }
            canvas.drawPath(
                continuousRoundedRectPath(pillRect, pillRect.height() / 2f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillColor }
            )
        }
        if (!includeCourseSurfaces) return
        weekdays.forEachIndexed { dayIndex, weekday ->
            val groups = groupsByDay.getValue(weekday)
            val dayLeftDp = gridLeftDp + dayIndex * columnWidthDp
            groups.forEach { group ->
                val lanes = group.segments.size.coerceAtLeast(1)
                group.segments.forEachIndexed { lane, segment ->
                    if (
                        segment.endPosition < periodWindow.firstPosition ||
                        segment.startPosition >= periodWindow.lastExclusive
                    ) return@forEachIndexed
                    val laneGapDp = 1f
                    val laneWidthDp = (
                        columnWidthDp - laneGapDp * (lanes - 1).coerceAtLeast(0)
                    ) / lanes
                    val visibleStart = maxOf(segment.startPosition, periodWindow.firstPosition)
                    val visibleEnd = minOf(segment.endPosition + 1, periodWindow.lastExclusive)
                    val leftDp = dayLeftDp + lane * (laneWidthDp + laneGapDp) + 1f
                    val rightDp = leftDp + laneWidthDp - 2f
                    val topDp = timelineTopDp +
                        (visibleStart - periodWindow.firstPosition) * rowHeightDp + 1f
                    val bottomDp = timelineTopDp +
                        (visibleEnd - periodWindow.firstPosition) * rowHeightDp - 1f
                    if (rightDp <= leftDp || bottomDp <= topDp) return@forEachIndexed
                    val region = RectF(x(leftDp), y(topDp), x(rightDp), y(bottomDp))
                    val radius = minOf(u(16.5f), region.width() * 0.42f, region.height() * 0.40f)
                        .coerceAtLeast(u(4.5f))
                    drawCourseGlassSurface(
                        canvas,
                        blurred,
                        region,
                        radius,
                        sx,
                        sy,
                        surface.dark,
                        state,
                        WidgetCourseColors.color(state.config, segment.course, courseColors),
                        showOutline = weekWidgetPresetOutlineEnabled(surface.custom != null),
                        forceOpaque = surface.custom == null
                    )
                }
            }
        }
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
        return PendingIntent.getActivity(
            context,
            2701,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
