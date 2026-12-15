package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.RemoteViews
import android.widget.TextView
import com.xiaomanjun.sleepdownschedule.feature.widget.WidgetRenderSize
import kotlin.math.ceil
import kotlin.math.roundToInt

internal enum class TodayWidgetVariant { LARGE, SQUARE }

internal data class CoursesWidgetLayoutMetrics(
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val headerHeightDp: Int,
    val courseTopMarginDp: Int,
    val groupGapDp: Int,
    val groupHeightDp: Int,
    val groupVerticalPaddingDp: Int,
    val rowCapacity: Int,
    val maxCourses: Int,
    val useGrid: Boolean,
    val indicatorHeightDp: Int,
    val groupCornerRadiusDp: Int,
    val textScale: Float
)

internal fun coursesWidgetLayoutMetrics(
    size: WidgetRenderSize,
    variant: TodayWidgetVariant,
    courseCount: Int,
    fontScale: Float = 1f,
    context: Context? = null,
    squareCourseText: List<Pair<String, String>> = emptyList(),
): CoursesWidgetLayoutMetrics {
    fun progress(value: Int, compact: Int, comfortable: Int): Float =
        ((value - compact).toFloat() / (comfortable - compact).toFloat()).coerceIn(0f, 1f)

    val isSquare = variant == TodayWidgetVariant.SQUARE
    val heightProgress = progress(size.heightDp, 96, 160)
    val expansionProgress = if (isSquare) 0f else progress(size.heightDp, 168, 340)
    val widthProgress = progress(size.widthDp, if (isSquare) 110 else 220, if (isSquare) 168 else 336)
    val horizontalPaddingDp = if (isSquare) {
        (8f + 3f * widthProgress).roundToInt()
    } else {
        (10f + 4f * widthProgress).roundToInt()
    }
    val preferredVerticalPaddingDp = (8f + (if (isSquare) 3f else 6f) * heightProgress).roundToInt()
    val courseTopMarginDp = 4
    val groupGapDp = 4
    val preferredGroupHeightDp = if (isSquare) 50 else (54f + 12f * expansionProgress).roundToInt()
    val fontCompensation = (1f / (1f + (fontScale.coerceAtLeast(1f) - 1f) * 0.52f))
        .coerceIn(0.82f, 1f)
    fun textScaleAt(rowHeight: Int): Float = minOf(
        0.86f + 0.20f * progress(rowHeight, 34, preferredGroupHeightDp) + 0.06f * expansionProgress,
        0.96f + 0.12f * widthProgress,
        fontCompensation,
    )
    val textProbe = context?.takeIf { isSquare }?.let {
        TextView(it).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            setSingleLine()
            includeFontPadding = false
        }
    }
    fun lineHeight(sp: Float, bold: Boolean, sample: String): Int =
        textProbe?.let { widgetTextLineHeightDp(it, sp, bold, sample) } ?: ceil(sp * fontScale * 1.20f).toInt()
    val compactText = squareCourseText.ifEmpty { listOf("课程" to "00:00 · 教室") }
    val compactTextHeights = mutableMapOf<Pair<Float, Int>, Int>()
    fun compactTextHeight(scale: Float, rowCount: Int): Int = compactTextHeights.getOrPut(scale to rowCount) {
        compactText.take(rowCount).maxOf { (name, detail) ->
            lineHeight(compactNameSp(scale), bold = true, sample = name) +
                lineHeight(compactDetailSp(scale), bold = false, sample = detail)
        }
    }

    val normalHeaderHeight = (22f + 2f * heightProgress).roundToInt()
    fun squareHeaderHeight(scale: Float): Int = maxOf(
        normalHeaderHeight,
        lineHeight((16f * scale).coerceAtLeast(12f), bold = true, sample = "今日课程"),
    )
    // XML margins and RemoteViews heights round independently at fractional densities.
    fun availableHeight(headerHeight: Int, verticalPadding: Int): Int =
        (size.heightDp - verticalPadding * 2 - courseTopMarginDp - headerHeight).coerceAtLeast(34)
    fun rowBudget(count: Int, headerHeight: Int, verticalPadding: Int): Int =
        (availableHeight(headerHeight, verticalPadding) - groupGapDp * (count - 1) - 1) / count
    val minRowPadding = 2
    val regularSquareScale = textScaleAt(preferredGroupHeightDp)
    val compactRows = if (isSquare && courseCount >= 2) {
        // Step through the narrow layout before hiding a course. The typography's existing
        // minimum sizes still apply, and the title is measured at the same scale as the rows.
        val preferred = textScaleAt(rowBudget(2, normalHeaderHeight, preferredVerticalPaddingDp))
        (0..10).asSequence().map { (preferred - it * 0.025f).coerceAtLeast(0.75f) }.distinct().firstNotNullOfOrNull { scale ->
            val needed = maxOf(24, compactTextHeight(scale, 2)) + 2 * minRowPadding
            val pad = (size.heightDp - courseTopMarginDp - squareHeaderHeight(scale) - groupGapDp - 1 - needed * 2) / 2
            if (pad < 6 || needed > preferredGroupHeightDp) null else scale to minOf(pad, preferredVerticalPaddingDp)
        }
    } else null
    val twoRowScale = compactRows?.first
    val verticalPaddingDp = compactRows?.second ?: preferredVerticalPaddingDp
    val headerHeightDp = if (isSquare) squareHeaderHeight(twoRowScale ?: regularSquareScale) else normalHeaderHeight
    val rowCapacity = if (isSquare) if (twoRowScale != null) 2 else 1 else {
        val availableHeightDp = availableHeight(headerHeightDp, verticalPaddingDp)
        val minimumGroupHeightDp = (48f + 12f * expansionProgress).roundToInt()
        ((availableHeightDp + groupGapDp) / (minimumGroupHeightDp + groupGapDp)).coerceIn(1, 4)
    }
    // Fold into two columns only when the host's real height cannot fit the visible courses.
    val useGrid = !isSquare && courseCount > rowCapacity
    val maxCourses = when {
        isSquare -> rowCapacity.coerceAtMost(2)
        useGrid -> rowCapacity * 2
        else -> rowCapacity
    }
    val visibleCourses = courseCount.coerceAtMost(maxCourses).coerceAtLeast(1)
    val usedRows = if (useGrid) ceil(visibleCourses / 2f).toInt() else visibleCourses
    val preferredHeight = if (isSquare && usedRows == 1) maxOf(
        preferredGroupHeightDp, compactTextHeight(regularSquareScale, 1) + 2 * minRowPadding,
    ) else preferredGroupHeightDp
    val groupHeightDp = rowBudget(usedRows, headerHeightDp, verticalPaddingDp)
        .coerceIn(if (isSquare) 28 else 34, preferredHeight)
    val textScale = twoRowScale ?: textScaleAt(groupHeightDp)
    val preferredPadding = (3f + 2f * progress(groupHeightDp, 38, preferredGroupHeightDp)).roundToInt()
    val groupVerticalPaddingDp = if (isSquare) {
        minOf(preferredPadding, ((groupHeightDp - compactTextHeight(textScale, usedRows)) / 2).coerceAtLeast(0))
    } else preferredPadding
    val indicatorHeightDp = ((groupHeightDp - groupVerticalPaddingDp * 2) * 0.82f)
        .roundToInt()
        .coerceIn(8, 44)
    val shortSideProgress = progress(minOf(size.widthDp, size.heightDp), 100, 320)
    val groupCornerRadiusDp = (
        11f + 3f * progress(groupHeightDp, 34, preferredGroupHeightDp) + 2f * shortSideProgress
    ).roundToInt()

    return CoursesWidgetLayoutMetrics(
        horizontalPaddingDp = horizontalPaddingDp,
        verticalPaddingDp = verticalPaddingDp,
        headerHeightDp = headerHeightDp,
        courseTopMarginDp = courseTopMarginDp,
        groupGapDp = groupGapDp,
        groupHeightDp = groupHeightDp,
        groupVerticalPaddingDp = groupVerticalPaddingDp,
        rowCapacity = rowCapacity,
        maxCourses = maxCourses,
        useGrid = useGrid,
        indicatorHeightDp = indicatorHeightDp,
        groupCornerRadiusDp = groupCornerRadiusDp,
        textScale = textScale
    )
}

internal fun courseIndicatorHeightDp(
    size: WidgetRenderSize,
    variant: TodayWidgetVariant,
    compactGrid: Boolean = false
): Int = coursesWidgetLayoutMetrics(
    size = size,
    variant = variant,
    courseCount = if (compactGrid) 4 else 2
).indicatorHeightDp

internal data class CoursesWidgetTypography(
    val titleSp: Float,
    val subtitleSp: Float,
    val emptySp: Float,
    val timeSp: Float,
    val courseNameSp: Float,
    val courseDetailSp: Float,
    val compactNameSp: Float,
    val compactDetailSp: Float
)

private fun compactNameSp(scale: Float): Float = (13f * scale).coerceAtLeast(9.8f)
private fun compactDetailSp(scale: Float): Float = (10.2f * scale).coerceAtLeast(8f)

private fun widgetTextLineHeightDp(probe: TextView, sp: Float, bold: Boolean, sample: String): Int {
    val typeface = android.graphics.Typeface.DEFAULT
    probe.setTypeface(typeface, if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    probe.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    probe.text = sample
    val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    probe.measure(free, free)
    return ceil((maxOf(probe.measuredHeight, probe.layout?.height ?: 0) + 1) / probe.resources.displayMetrics.density).toInt()
}

internal fun coursesWidgetTypography(
    variant: TodayWidgetVariant,
    metrics: CoursesWidgetLayoutMetrics
): CoursesWidgetTypography {
    val scale = metrics.textScale
    fun sp(base: Float, minimum: Float): Float = (base * scale).coerceAtLeast(minimum)
    return CoursesWidgetTypography(
        titleSp = sp(if (variant == TodayWidgetVariant.SQUARE) 16f else 15f, 12f),
        subtitleSp = sp(if (variant == TodayWidgetVariant.SQUARE) 12f else 12.5f, 10f),
        emptySp = sp(if (variant == TodayWidgetVariant.SQUARE) 13f else 15f, 10.5f),
        timeSp = sp(13.8f, 9.8f),
        courseNameSp = sp(16f, 11f),
        courseDetailSp = sp(11.8f, 8.7f),
        compactNameSp = compactNameSp(scale),
        compactDetailSp = compactDetailSp(scale)
    )
}
