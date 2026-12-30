package com.xiaomanjun.sleepdownschedule.domain.reminder

import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

internal enum class LiveUpdateKind { COURSE, EXAM, TODO, TOMORROW }

internal data class LiveUpdateSegment(
    val startAtMillis: Long,
    val endAtMillis: Long
)

internal enum class LiveUpdatePhase { BEFORE_CLASS, IN_CLASS, BREAK, FINISHED, TOMORROW }

internal enum class LiveUpdateTransitionKind { CLASS_START, BREAK_START, END }

internal data class LiveUpdateStatus(
    val phase: LiveUpdatePhase,
    val statusText: String,
    val detailText: String,
    val minutesToTransition: Int,
    val nextTransitionAtMillis: Long?,
    val progressPercent: Int? = null,
    val transitionKind: LiveUpdateTransitionKind? = null,
)

internal data class LiveUpdatePayload(
    val kind: LiveUpdateKind = LiveUpdateKind.COURSE,
    val name: String,
    val timeText: String,
    val location: String,
    val showActions: Boolean,
    val muteKey: String,
    val muteUntil: String,
    val chipTextMode: LiveUpdateChipTextMode,
    val segments: List<LiveUpdateSegment> = emptyList(),
    val duringClassEnabled: Boolean = false,
    val breakStatusEnabled: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val tomorrowCourseCount: Int = 0,
    val tomorrowFirstCourseName: String? = null,
    /** Explicit lead time in minutes; negative values fall back to schedule default. */
    val leadMinutes: Int = -1
) {
    companion object {
        const val PREFS = "live_update_service_state"
        const val ON_TIME_WINDOW_MILLIS = 5 * 60_000L
    }

    fun startAtMillis(): Long? = segments.firstOrNull()?.startAtMillis

    /** Minute ticks share an identity; a class/break boundary gets a fresh notification. */
    fun notificationIdentityAt(nowMillis: Long): String {
        val status = statusAt(nowMillis)
        return "$kind|$muteKey|$muteUntil|${status.phase}|${status.nextTransitionAtMillis}"
    }

    fun endAtMillis(): Long? = segments.lastOrNull()?.endAtMillis

    fun startTime(): LocalTime? = startAtMillis()?.let(::localTimeAt)
        ?: runCatching { LocalTime.parse(timeText.substringBefore("-").trim()) }.getOrNull()

    fun isPreview(): Boolean = muteKey.startsWith("preview:")

    /** Normalized HH:mm start time for tomorrow reminders, including legacy `"08:00开始"` alarms. */
    fun tomorrowStartTimeText(): String? {
        if (timeText.isBlank()) return null
        val trimmed = timeText.trim()
        val stripped = trimmed.removeSuffix("开始").trim()
        return stripped.takeIf { it.isNotEmpty() && trimmed.endsWith("开始") }
    }

    private fun preparationOnlyStopAtMillis(): Long? {
        val start = startAtMillis() ?: return null
        if (leadMinutes != 0) return start
        val end = endAtMillis() ?: return start + ON_TIME_WINDOW_MILLIS
        return minOf(end, start + ON_TIME_WINDOW_MILLIS)
    }

    fun shouldStop(nowMillis: Long = System.currentTimeMillis()): Boolean = when {
        expiresAtMillis > 0L && nowMillis >= expiresAtMillis -> true
        kind == LiveUpdateKind.TOMORROW -> false
        isPreview() -> startAtMillis()?.let { nowMillis >= it } ?: false
        duringClassEnabled -> endAtMillis()?.let { nowMillis >= it } ?: false
        else -> preparationOnlyStopAtMillis()?.let { nowMillis >= it } ?: false
    }

    private fun mergedTimeline(): List<LiveUpdateSegment> {
        val sorted = segments.filter { it.endAtMillis > it.startAtMillis }.sortedBy { it.startAtMillis }
        if (sorted.size <= 1) return sorted
        val merged = mutableListOf(sorted.first())
        for (index in 1 until sorted.size) {
            val next = sorted[index]
            val previous = merged.last()
            if (next.startAtMillis <= previous.endAtMillis) {
                merged[merged.lastIndex] = previous.copy(endAtMillis = maxOf(previous.endAtMillis, next.endAtMillis))
            } else {
                merged += next
            }
        }
        return merged
    }

    fun refreshBoundaries(): List<Long> = buildList {
        if (duringClassEnabled && !isPreview()) {
            mergedTimeline().forEach {
                add(it.startAtMillis)
                add(it.endAtMillis)
            }
        } else {
            startAtMillis()?.let { add(it) }
            preparationOnlyStopAtMillis()?.let { add(it) }
        }
        if (expiresAtMillis > 0L) add(expiresAtMillis)
    }.distinct().sorted()

    /** Refresh minute text when its displayed value changes, or at an earlier phase/expiry. */
    fun nextRefreshAtMillis(nowMillis: Long): Long? {
        if (shouldStop(nowMillis)) return null
        val boundary = refreshBoundaries().firstOrNull { it > nowMillis }
        val minuteTextTick = statusAt(nowMillis).nextTransitionAtMillis
            ?.takeIf { it > nowMillis }
            ?.let { target ->
                // minutesUntil uses ceil. Align to the target's seconds, not the wall-clock
                // minute: for an 08:00:30 class, "11分钟" becomes "10分钟" at 07:50:30.
                val remaining = target - nowMillis
                nowMillis + (remaining - 1L) % 60_000L + 1L
            }
        return listOfNotNull(boundary, minuteTextTick).minOrNull()
    }

    fun statusAt(nowMillis: Long = System.currentTimeMillis()): LiveUpdateStatus {
        if (kind == LiveUpdateKind.TOMORROW) {
            // Older alarms stored the complete first-course summary in the location field.
            val firstCourseSummary = tomorrowFirstCourseName?.let { name ->
                listOf("第一节：$name", location).filter(String::isNotBlank).joinToString(" · ")
            } ?: location
            return LiveUpdateStatus(
                phase = LiveUpdatePhase.TOMORROW,
                statusText = "明日课程提醒",
                detailText = listOf("记得检查并设置闹钟", timeText, firstCourseSummary)
                    .filter(String::isNotBlank)
                    .joinToString(" · "),
                minutesToTransition = 0,
                nextTransitionAtMillis = null
            )
        }
        val timeline = mergedTimeline()
        val first = timeline.firstOrNull()
        val last = timeline.lastOrNull()
        val readyLabel = when (kind) {
            LiveUpdateKind.EXAM -> "准备考试"
            LiveUpdateKind.TODO -> "即将开始"
            else -> "准备上课"
        }
        val activeLabel = when (kind) {
            LiveUpdateKind.EXAM -> "考试中"
            LiveUpdateKind.TODO -> "进行中"
            else -> "上课中"
        }
        val endVerb = when (kind) {
            LiveUpdateKind.EXAM, LiveUpdateKind.TODO -> "结束"
            else -> "下课"
        }
        val finishedLabel = when (kind) {
            LiveUpdateKind.EXAM -> "考试已结束"
            LiveUpdateKind.TODO -> "待办已结束"
            else -> "已下课"
        }
        val finishedDetail = when (kind) {
            LiveUpdateKind.EXAM -> "本次考试已经结束"
            LiveUpdateKind.TODO -> "本次待办已经结束"
            else -> "本次课程已经结束"
        }
        if (first == null || last == null) {
            return LiveUpdateStatus(
                phase = LiveUpdatePhase.BEFORE_CLASS,
                statusText = readyLabel,
                detailText = timeText,
                minutesToTransition = 0,
                nextTransitionAtMillis = null
            )
        }
        if (nowMillis < first.startAtMillis) {
            val minutes = minutesUntil(nowMillis, first.startAtMillis)
            val countdownLabel = when (kind) {
                LiveUpdateKind.EXAM -> "还有${minutes}分钟开考"
                LiveUpdateKind.TODO -> "还有${minutes}分钟开始"
                else -> "还有${minutes}分钟上课"
            }
            return LiveUpdateStatus(
                phase = LiveUpdatePhase.BEFORE_CLASS,
                statusText = if (minutes <= 0) readyLabel else countdownLabel,
                detailText = timeText,
                minutesToTransition = minutes,
                nextTransitionAtMillis = first.startAtMillis,
                transitionKind = LiveUpdateTransitionKind.CLASS_START,
            )
        }
        timeline.forEachIndexed { index, segment ->
            if (nowMillis < segment.endAtMillis) {
                val nextSegment = timeline.getOrNull(index + 1)
                val transition = if (breakStatusEnabled && nextSegment != null) {
                    segment.endAtMillis
                } else {
                    last.endAtMillis
                }
                val minutes = minutesUntil(nowMillis, transition)
                val target = if (breakStatusEnabled && nextSegment != null) {
                    "${formatTime(segment.endAtMillis)}课间"
                } else {
                    "${formatTime(last.endAtMillis)}$endVerb"
                }
                return LiveUpdateStatus(
                    phase = LiveUpdatePhase.IN_CLASS,
                    statusText = activeLabel,
                    detailText = "$target · 还有${minutes}分钟",
                    minutesToTransition = minutes,
                    nextTransitionAtMillis = transition,
                    progressPercent = elapsedPercent(
                        nowMillis,
                        if (breakStatusEnabled) segment.startAtMillis else first.startAtMillis,
                        transition
                    ),
                    transitionKind = if (breakStatusEnabled && nextSegment != null) {
                        LiveUpdateTransitionKind.BREAK_START
                    } else {
                        LiveUpdateTransitionKind.END
                    },
                )
            }
            val nextSegment = timeline.getOrNull(index + 1)
            if (nextSegment != null && nowMillis < nextSegment.startAtMillis) {
                if (!breakStatusEnabled) {
                    val minutes = minutesUntil(nowMillis, last.endAtMillis)
                    return LiveUpdateStatus(
                        phase = LiveUpdatePhase.IN_CLASS,
                        statusText = activeLabel,
                        detailText = "${formatTime(last.endAtMillis)}$endVerb · 还有${minutes}分钟",
                        minutesToTransition = minutes,
                        nextTransitionAtMillis = last.endAtMillis,
                        progressPercent = elapsedPercent(nowMillis, first.startAtMillis, last.endAtMillis),
                        transitionKind = LiveUpdateTransitionKind.END,
                    )
                }
                val minutes = minutesUntil(nowMillis, nextSegment.startAtMillis)
                return LiveUpdateStatus(
                    phase = LiveUpdatePhase.BREAK,
                    statusText = "课间休息",
                    detailText = "${formatTime(nextSegment.startAtMillis)}上课 · 还有${minutes}分钟",
                    minutesToTransition = minutes,
                    nextTransitionAtMillis = nextSegment.startAtMillis,
                    progressPercent = elapsedPercent(nowMillis, segment.endAtMillis, nextSegment.startAtMillis),
                    transitionKind = LiveUpdateTransitionKind.CLASS_START,
                )
            }
        }
        return LiveUpdateStatus(
            phase = LiveUpdatePhase.FINISHED,
            statusText = finishedLabel,
            detailText = finishedDetail,
            minutesToTransition = 0,
            nextTransitionAtMillis = null
        )
    }
}

private fun minutesUntil(nowMillis: Long, targetMillis: Long): Int =
    ceil((targetMillis - nowMillis).coerceAtLeast(0L) / 60_000.0).toInt()

private fun elapsedPercent(nowMillis: Long, startMillis: Long, endMillis: Long): Int {
    val duration = endMillis - startMillis
    return ((nowMillis - startMillis).coerceIn(0L, duration) * 100L / duration).toInt()
}

private fun formatTime(epochMillis: Long): String =
    localTimeAt(epochMillis).format(DateTimeFormatter.ofPattern("HH:mm"))

private fun localTimeAt(epochMillis: Long): LocalTime =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
