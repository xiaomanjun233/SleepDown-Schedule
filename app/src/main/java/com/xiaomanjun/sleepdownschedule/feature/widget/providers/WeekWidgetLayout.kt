package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.currentTimelinePeriod
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetRenderSize
import java.time.LocalTime
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class WeekWidgetLayoutMetrics(
    val paddingDp: Int,
    val headerHeightDp: Int,
    val weekdayHeaderHeightDp: Int,
    val periodLabelWidthDp: Int,
    val columnGapDp: Float,
    val textScale: Float
)

internal fun weekWidgetLayoutMetrics(
    size: WidgetRenderSize,
    fontScale: Float = 1f
): WeekWidgetLayoutMetrics {
    fun progress(value: Int, compact: Int, comfortable: Int): Float =
        ((value - compact).toFloat() / (comfortable - compact).toFloat()).coerceIn(0f, 1f)

    val widthProgress = progress(size.widthDp, 220, 480)
    val heightProgress = progress(size.heightDp, 180, 560)
    val fontCompensation = (1f / (1f + (fontScale.coerceAtLeast(1f) - 1f) * 0.52f))
        .coerceIn(0.84f, 1f)
    return WeekWidgetLayoutMetrics(
        paddingDp = (9f + 4f * minOf(widthProgress, heightProgress)).roundToInt(),
        headerHeightDp = (30f + 8f * heightProgress).roundToInt(),
        weekdayHeaderHeightDp = (30f + 7f * heightProgress).roundToInt(),
        periodLabelWidthDp = (19f + 7f * widthProgress).roundToInt(),
        columnGapDp = 1.8f + 1.2f * widthProgress,
        textScale = minOf(0.96f + 0.08f * widthProgress, 0.94f + 0.10f * heightProgress, fontCompensation)
    )
}

internal data class WeekWidgetPeriodWindow(
    val firstPosition: Int,
    val count: Int
) {
    val lastExclusive: Int get() = firstPosition + count
}

internal fun weekWidgetPeriodWindow(
    periods: List<PeriodEntity>,
    size: WidgetRenderSize,
    now: LocalTime
): WeekWidgetPeriodWindow {
    if (periods.isEmpty()) return WeekWidgetPeriodWindow(0, 0)
    val metrics = weekWidgetLayoutMetrics(size)
    val availableHeight = (
        size.heightDp - metrics.paddingDp * 2 - metrics.headerHeightDp -
            metrics.weekdayHeaderHeightDp - 12
    ).coerceAtLeast(1)
    val maxSupportedPeriods = minOf(periods.size, 12)
    val visibleCount = floor(availableHeight / 27f)
        .toInt()
        .coerceAtLeast(1)
        .coerceAtMost(maxSupportedPeriods)
    if (visibleCount >= periods.size) return WeekWidgetPeriodWindow(0, periods.size)

    val anchor = periods.indexOfFirst { period ->
        val end = runCatching { LocalTime.parse(period.endTime) }.getOrNull()
        end != null && !now.isAfter(end)
    }.let { if (it >= 0) it else periods.lastIndex }
    val preferredBefore = (visibleCount / 3).coerceAtLeast(1)
    val first = (anchor - preferredBefore).coerceIn(0, periods.size - visibleCount)
    return WeekWidgetPeriodWindow(first, visibleCount)
}

internal fun weekWidgetCurrentPeriodIndex(
    periods: List<PeriodEntity>,
    now: LocalTime
): Int? = currentTimelinePeriod(periods, now)?.periodIndex

internal fun weekWidgetInitialScrollPosition(
    periods: List<PeriodEntity>,
    now: LocalTime,
    visiblePeriodCount: Int = 5
): Int {
    if (periods.isEmpty()) return 0
    val visibleCount = visiblePeriodCount.coerceAtLeast(1).coerceAtMost(periods.size)
    val anchor = periods.indexOfFirst { period ->
        val end = runCatching { LocalTime.parse(period.endTime) }.getOrNull()
        end != null && !now.isAfter(end)
    }.let { if (it >= 0) it else periods.lastIndex }
    return (anchor - 1).coerceIn(0, (periods.size - visibleCount).coerceAtLeast(0))
}

internal fun weekWidgetPresetOutlineEnabled(hasCustomWallpaper: Boolean): Boolean =
    hasCustomWallpaper

internal data class WeekWidgetCourseTextMetrics(
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val nameSp: Float,
    val locationSp: Float,
    val teacherSp: Float,
    val nameMaxLines: Int,
    val locationMaxLines: Int,
    val centerReserveDp: Float,
    val showTeacher: Boolean
)

internal fun weekWidgetCourseTextMetrics(
    cardWidthDp: Float,
    cardHeightDp: Float,
    hasLocation: Boolean,
    hasTeacher: Boolean,
    courseFontScale: Float = 1f,
    systemFontScale: Float = 1f
): WeekWidgetCourseTextMetrics {
    val tiny = cardHeightDp < 52f
    val compact = cardHeightDp < 78f
    val horizontalPadding = if (cardWidthDp < 54f) 4 else 5
    val verticalPadding = when {
        tiny -> 1
        compact -> 2
        else -> 3
    }
    val effectiveScale = courseFontScale.coerceIn(0.80f, 1.35f) /
        systemFontScale.coerceAtLeast(1f)
    val nameBase = if (tiny) 9.5f else if (compact) 10.4f else 11.4f
    val locationBase = if (tiny) 8.7f else if (compact) 9.4f else 10.2f
    val nameLineHeight = (if (tiny) 8.9f else if (compact) 9.8f else 10.7f) * effectiveScale
    val locationLineHeight = (if (tiny) 8.6f else if (compact) 9.2f else 10f) * effectiveScale
    val teacherLineHeight = 8.5f * effectiveScale
    val locationMaxLines = when {
        !hasLocation -> 0
        cardHeightDp >= 150f -> 4
        cardHeightDp >= 96f -> 2
        else -> 1
    }
    val showTeacher = hasTeacher && cardHeightDp >= 52f
    val locationReserve = if (locationMaxLines > 0) locationLineHeight * locationMaxLines else 0f
    val teacherReserve = if (showTeacher) teacherLineHeight else 0f
    val centerReserve = maxOf(locationReserve, teacherReserve) + if (hasLocation || showTeacher) 1f else 0f
    val availableNameHeight = (
        cardHeightDp - verticalPadding * 2f - centerReserve * 2f
    ).coerceAtLeast(nameLineHeight)
    val appMaximumNameLines = when {
        cardHeightDp >= 150f -> 12
        cardHeightDp >= 112f -> 9
        cardHeightDp >= 78f -> 6
        else -> 4
    }
    val nameMaxLines = floor(availableNameHeight / nameLineHeight.coerceAtLeast(1f))
        .toInt()
        .coerceIn(1, appMaximumNameLines)
    return WeekWidgetCourseTextMetrics(
        horizontalPaddingDp = horizontalPadding,
        verticalPaddingDp = verticalPadding,
        nameSp = nameBase * effectiveScale,
        locationSp = locationBase * effectiveScale,
        teacherSp = 9f * effectiveScale,
        nameMaxLines = nameMaxLines,
        locationMaxLines = locationMaxLines,
        centerReserveDp = centerReserve,
        showTeacher = showTeacher
    )
}
