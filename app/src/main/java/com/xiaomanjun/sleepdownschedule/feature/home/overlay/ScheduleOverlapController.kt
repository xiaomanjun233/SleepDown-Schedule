package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.occurrenceOverrideKey
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Stable
data class ScheduleOverlapEntry(
    val key: String,
    val course: CourseEntity,
    val weekday: Int,
    val week: Int,
    val startSlot: Double,
    val endSlot: Double,
    val editingAllowed: Boolean = true,
    val muted: Boolean = false,
    val adjustmentLabel: String? = null,
    val adjustedOccurrenceDate: LocalDate? = null,
    val isTopInGrid: Boolean = false
)

enum class ScheduleOverlapPhase { Idle, Opening, Open, Closing }

@Stable
data class ScheduleOverlapSession(
    val entries: List<ScheduleOverlapEntry>,
    val anchorKey: String,
    val anchorSourceRect: Rect,
    val sourceCornerPx: Float,
    val weekday: Int,
    val week: Int
)

@Stable
data class OverlapEditorTarget(
    val course: CourseEntity,
    val targetWeek: Int?,
    val contextMessage: String?
)

@Stable
class ScheduleOverlapController(
    private val scope: CoroutineScope
) {
    var session by mutableStateOf<ScheduleOverlapSession?>(null)
        private set

    var phase by mutableStateOf(ScheduleOverlapPhase.Idle)
        private set

    val progress = Animatable(0f)

    var interruptedFromRects by mutableStateOf<Map<String, Rect>?>(null)
        private set

    var interruptedStartRaw by mutableStateOf<Float?>(null)
        private set

    val liveCardRects = mutableStateMapOf<String, Rect>()

    var activeEditorEntry by mutableStateOf<ScheduleOverlapEntry?>(null)
        private set

    internal val editorPageSync = com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorPageSync()

    private var activeJob: Job? = null

    val isEditorHosted: Boolean
        get() = activeEditorEntry != null

    val visible: Boolean
        get() = session != null

    val backgroundActive: Boolean
        get() = session != null && (isEditorHosted || phase != ScheduleOverlapPhase.Idle || progress.value > 0.001f)

    val backgroundZoomProgress: Float
        get() = if (session != null) progress.value.coerceIn(0f, 1f) else 0f

    val backgroundBlurProgress: Float
        get() = if (session != null) progress.value.coerceIn(0f, 1f) else 0f

    fun hides(course: CourseEntity, weekday: Int, week: Int): Boolean {
        val current = session ?: return false
        if (current.week != week || current.weekday != weekday) return false
        val courseKey = course.occurrenceOverrideKey()
        return current.entries.any {
            it.course.id == course.id && it.course.occurrenceOverrideKey() == courseKey
        }
    }

    fun open(
        entries: List<ScheduleOverlapEntry>,
        anchorKey: String,
        sourceRect: Rect,
        sourceCornerPx: Float
    ) {
        if (entries.size <= 1) return
        val current = session
        val currentRaw = progress.value.coerceIn(0f, 1f)
        val reOpeningSameGroup =
            activeEditorEntry == null &&
                current != null &&
                phase == ScheduleOverlapPhase.Closing &&
                current.weekday == entries.first().weekday &&
                current.week == entries.first().week &&
                current.entries.map { it.key } == entries.map { it.key }

        activeEditorEntry = null
        activeJob?.cancel()
        if (reOpeningSameGroup && currentRaw > 0.02f && currentRaw < 0.98f && liveCardRects.isNotEmpty()) {
            interruptedFromRects = liveCardRects.toMap()
            interruptedStartRaw = currentRaw
        } else {
            interruptedFromRects = null
            interruptedStartRaw = null
            liveCardRects.clear()
        }

        val first = entries.first()
        session = ScheduleOverlapSession(
            entries = entries,
            anchorKey = anchorKey,
            anchorSourceRect = sourceRect,
            sourceCornerPx = sourceCornerPx,
            weekday = first.weekday,
            week = first.week
        )
        phase = ScheduleOverlapPhase.Opening
        activeJob = scope.launch {
            try {
                if (!reOpeningSameGroup) {
                    progress.snapTo(0f)
                }
                val startVal = progress.value.coerceIn(0f, 1f)
                val duration = ((1f - startVal) * ScheduleOverlapMotion.OpenDurationMs)
                    .roundToInt()
                    .coerceAtLeast(1)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = duration, easing = LinearEasing)
                )
                interruptedFromRects = null
                interruptedStartRaw = null
                phase = ScheduleOverlapPhase.Open
            } catch (_: CancellationException) {
                // Superseded by dismiss() or reset().
            }
        }
    }

    fun openEditor(entry: ScheduleOverlapEntry) {
        if (session == null || phase != ScheduleOverlapPhase.Open || activeEditorEntry != null) return
        activeEditorEntry = entry
        editorPageSync.reset()
    }

    fun closeEditor() {
        activeEditorEntry = null
        editorPageSync.reset()
    }

    /**
     * Keeps an open/hosted overlap deck synchronized with live timetable edits and exits cleanly
     * back to the grid if overlapping entries drop to one or fewer.
     */
    fun syncWithLiveEntries(updatedEntries: List<ScheduleOverlapEntry>): ScheduleOverlapEntry? {
        val current = session ?: return null
        if (updatedEntries.size <= 1) {
            activeEditorEntry = null
            dismiss()
            return null
        }
        val oldActiveEntry = activeEditorEntry
        val nextAnchorKey = updatedEntries.firstOrNull { it.key == current.anchorKey }?.key
            ?: updatedEntries.last().key
        session = current.copy(
            entries = updatedEntries,
            anchorKey = nextAnchorKey
        )
        if (oldActiveEntry == null) return null
        val matched = updatedEntries.firstOrNull { it.key == oldActiveEntry.key }
            ?: updatedEntries.firstOrNull { it.course.id == oldActiveEntry.course.id }
            ?: updatedEntries.firstOrNull { it.course.name == oldActiveEntry.course.name }
        if (matched != null && matched.key != oldActiveEntry.key) {
            liveCardRects[oldActiveEntry.key]?.let { rect ->
                liveCardRects[matched.key] = rect
            }
        }
        activeEditorEntry = matched
        return matched
    }

    fun dismiss(immediate: Boolean = false, onFinished: (() -> Unit)? = null) {
        if (session == null || activeEditorEntry != null) {
            onFinished?.invoke()
            return
        }
        if (!immediate && phase == ScheduleOverlapPhase.Closing) {
            return
        }
        activeJob?.cancel()
        if (immediate) {
            reset()
            onFinished?.invoke()
            return
        }
        val currentRaw = progress.value.coerceIn(0f, 1f)
        if (phase != ScheduleOverlapPhase.Open && currentRaw > 0.02f && currentRaw < 0.98f && liveCardRects.isNotEmpty()) {
            interruptedFromRects = liveCardRects.toMap()
            interruptedStartRaw = currentRaw
        } else {
            interruptedFromRects = null
            interruptedStartRaw = null
        }
        phase = ScheduleOverlapPhase.Closing
        activeJob = scope.launch {
            try {
                val duration = (currentRaw * ScheduleOverlapMotion.CloseDurationMs)
                    .roundToInt()
                    .coerceAtLeast(1)
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = duration, easing = LinearEasing)
                )
                interruptedFromRects = null
                interruptedStartRaw = null
                liveCardRects.clear()
                phase = ScheduleOverlapPhase.Idle
                session = null
                onFinished?.invoke()
            } catch (_: CancellationException) {
                // Superseded by re-open().
            }
        }
    }

    fun reset() {
        activeEditorEntry = null
        activeJob?.cancel()
        interruptedFromRects = null
        interruptedStartRaw = null
        liveCardRects.clear()
        phase = ScheduleOverlapPhase.Idle
        session = null
        scope.launch {
            progress.snapTo(0f)
        }
    }
}

val LocalCourseOverlapPreview = compositionLocalOf<ScheduleOverlapController?> { null }

internal fun overlapEntryKey(course: CourseEntity, weekday: Int, startSlot: Double, endSlot: Double): String =
    "${course.id}_${course.occurrenceOverrideKey()}_${weekday}_${(startSlot * 100).roundToInt()}_${(endSlot * 100).roundToInt()}"
