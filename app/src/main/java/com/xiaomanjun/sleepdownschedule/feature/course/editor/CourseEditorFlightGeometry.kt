package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.staticCompositionLocalOf
import com.xiaomanjun.sleepdownschedule.ui.interaction.CardForeground
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.sleepdown.backdrop.Backdrop
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.roundToInt

internal val LocalCourseEditorFlightRegistry = staticCompositionLocalOf<CourseEditorFlightRegistry?> { null }

/** The rendered day occurrence can differ from the original course being edited. */
data class CourseEditorDayAppearance(
    val course: CourseEntity,
    val periods: List<PeriodEntity>,
    val showTime: Boolean,
    val showWeeks: Boolean,
    val tabletFontScale: Float,
    val muted: Boolean,
    val adjustmentLabel: String?,
    val cornerRadius: Dp = 24.dp,
    /** Use the actual material input at the source endpoint, including shared wallpaper blur. */
    val backdrop: Backdrop? = null
)

data class CourseEditorWeekAppearance(
    val course: CourseEntity,
    val cornerRadius: Dp,
    val layoutWidth: Dp,
    val columnWidth: Dp,
    val textHeight: Dp,
    val backdrop: Backdrop?,
    val muted: Boolean,
    val adjustmentLabel: String?,
)

/** Keep the measured card body proportional inside the growing editor shell. */
internal fun courseEditorSourceScale(source: Rect, current: Rect): Float = minOf(
    current.width / source.width.coerceAtLeast(1f),
    current.height / source.height.coerceAtLeast(1f)
)

/** The original corner hands off to the editor together with the source content. */
internal fun courseEditorDayCornerRadius(
    sourceRadius: Float, sourceScale: Float, targetRadius: Float, destinationAlpha: Float
): Float {
    val fraction = destinationAlpha.coerceIn(0f, 1f)
    val radius = sourceRadius * sourceScale
    return radius + (targetRadius - radius) * fraction
}

internal data class CourseEditorClickedSource(
    val bounds: Rect,
    val visibleBounds: Rect,
    val foreground: CardForeground,
    val dayAppearance: CourseEditorDayAppearance? = null,
    val weekAppearance: CourseEditorWeekAppearance? = null,
)

internal class CourseEditorFlightRegistry {
    val tapGate = com.xiaomanjun.sleepdownschedule.ui.interaction.SinglePointerTapGate()
    var frozen = false
    private val grids = mutableMapOf<Int, CourseEditorWeekGrid>()
    private var clickedSource: CourseEditorClickedSource? = null
    private data class Target(val week: Int?, val day: Boolean, val bounds: () -> Rect?, val open: () -> Unit)
    private val targets = linkedMapOf<Any, Target>()
    fun registerTarget(owner: Any, week: Int?, day: Boolean, bounds: () -> Rect?, open: () -> Unit) {
        targets[owner] = Target(week, day, bounds, open)
    }
    fun removeTarget(owner: Any) { targets.remove(owner) }
    fun openTargetAt(position: Offset, week: Int, day: Boolean): Boolean {
        val target = targets.values.lastOrNull {
            it.day == day && (day || it.week == week) && it.bounds()?.contains(position) == true
        } ?: return false
        target.open()
        return true
    }
    fun captureSource(bounds: Rect, visibleBounds: Rect, foreground: CardForeground, appearance: CourseEditorDayAppearance) {
        clickedSource = CourseEditorClickedSource(bounds, visibleBounds, foreground, dayAppearance = appearance)
    }
    fun captureSource(bounds: Rect, visibleBounds: Rect, foreground: CardForeground, appearance: CourseEditorWeekAppearance) {
        clickedSource = CourseEditorClickedSource(bounds, visibleBounds, foreground, weekAppearance = appearance)
    }
    fun consumeSource(bounds: Rect?): CourseEditorClickedSource? {
        val source = clickedSource
        clickedSource = null
        return source?.takeIf { it.bounds == bounds || it.visibleBounds == bounds }
    }
    fun record(week: Int, grid: CourseEditorWeekGrid) { if (!frozen) grids[week] = grid }
    fun grid(week: Int) = grids[week]
    fun remove(week: Int) { grids.remove(week) }
}

/** Captured before background depth transforms; independent of a particular course's shape. */
data class CourseEditorWeekGrid(
    val origin: Offset,
    val width: Float,
    val rowHeight: Float,
    val gap: Float,
    val periodIndexes: List<Int>,
    val scroll: ScrollState?,
    val scrollAtCapture: Int,
    val rightToLeft: Boolean,
    val rowTops: List<Float> = emptyList()
) {
    val contentHeight: Float get() = rowBottom(periodIndexes.size.toFloat())
    fun rowTop(row: Float): Float {
        val index = kotlin.math.floor(row).toInt()
        if (index < 0) return (rowTops.firstOrNull() ?: 0f) + row * rowHeight
        val start = rowTops.getOrNull(index) ?: if (rowTops.isNotEmpty() && index >= rowTops.size)
            rowTops.last() + (index - rowTops.lastIndex) * rowHeight else index * rowHeight
        return start + (row - index) * rowHeight
    }
    fun rowBottom(row: Float): Float = if (row > 0 && row == kotlin.math.floor(row))
        rowTop(row - 1) + rowHeight else rowTop(row)
    fun isLessonY(y: Float): Boolean = periodIndexes.indices.any { y >= rowTop(it.toFloat()) && y < rowTop(it.toFloat()) + rowHeight }

    suspend fun reveal(course: CourseEntity, weekdays: List<Int>): Rect? {
        val column = weekdays.indexOf(course.weekday).takeIf { it >= 0 } ?: return null
        val positions = course.periods.map(periodIndexes::indexOf).filter { it >= 0 }.distinct().sorted()
        val first = positions.firstOrNull() ?: return null
        val firstRun = positions.takeWhile { it - first == positions.indexOf(it) }.size
        val cellWidth = width / weekdays.size
        val physicalColumn = if (rightToLeft) weekdays.lastIndex - column else column
        val left = origin.x + physicalColumn * cellWidth + gap / 2f
        // Bring the selected period near the viewport center while preserving the grid's
        // configured header offset. scrollTo clamps against the actual measured scroll range.
        if (scroll != null && scroll.viewportSize > 0) {
            val rowCenter = (rowTop(first.toFloat()) + rowBottom((first + firstRun).toFloat())) / 2f
            scroll.scrollTo((rowCenter - scroll.viewportSize * 0.45f).roundToInt().coerceAtLeast(0))
        }
        val top = origin.y + rowTop(first.toFloat()) + gap / 2f - ((scroll?.value ?: scrollAtCapture) - scrollAtCapture)
        return Rect(left, top, left + cellWidth - gap, top + (rowBottom((first + firstRun).toFloat()) - rowTop(first.toFloat()) - gap).coerceAtLeast(1f))
    }
}

/** Establish a gentle taper early, then restore it evenly over the rest of either animation. */
internal fun courseEditorOpeningTaper(
    progress: Float, sourceDeltaY: Float, targetHeight: Float, closing: Boolean = false
): Float {
    val p = progress.coerceIn(0f, 1f)
    val elapsed = if (closing) 1f - p else p
    val entry = (elapsed / 0.12f).coerceIn(0f, 1f)
    val envelope = entry * entry * (3f - 2f * entry) * (1f - elapsed)
    val travel = (abs(sourceDeltaY) / targetHeight.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return -sign(sourceDeltaY) * 0.16f * envelope * kotlin.math.sqrt(travel)
}

/** Shared projective transform for the shell outline and everything drawn inside it. */
internal fun courseEditorTaperTransform(width: Float, height: Float, taper: Float): FloatArray {
    if (width <= 0f || height <= 0f || taper == 0f) {
        return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    }
    val topInset = taper.coerceIn(0f, 0.45f)
    val bottomInset = (-taper).coerceIn(0f, 0.45f)
    val topWidth = 1f - 2f * topInset
    val perspective = topWidth / (1f - 2f * bottomInset)
    return floatArrayOf(
        topWidth, width * (bottomInset * perspective - topInset) / height, topInset * width,
        0f, perspective, 0f,
        0f, (perspective - 1f) / height, 1f
    )
}

/** Uses the measured source column, so density, hidden weekends and scroll offset stay aligned. */
internal fun courseEditorWeekLandingBounds(
    source: Rect,
    original: CourseEntity,
    destination: CourseEntity,
    periodIndexes: List<Int>,
    rowHeight: Float,
    gap: Float
): Rect? {
    val start = original.periods.map(periodIndexes::indexOf).filter { it >= 0 }.minOrNull() ?: return null
    val positions = destination.periods.map(periodIndexes::indexOf).filter { it >= 0 }.sorted()
    val targetStart = positions.firstOrNull() ?: return null
    val left = source.left + (destination.weekday - original.weekday) * (source.width + gap)
    val top = source.top + (targetStart - start) * rowHeight
    val height = rowHeight * (positions.last() - targetStart + 1) - gap
    return Rect(left, top, left + source.width, top + height.coerceAtLeast(1f))
}
