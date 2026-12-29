package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

internal data class DayAgentPresentation(val visual: DayAgentCardVisual, val accent: Color)

/** Keep the same line across recompositions and swipes. The overnight set runs from 22:00 to 05:59. */
internal fun dayAgentIdleLine(now: LocalDateTime, scheduleId: Int, lines: Array<String>): String {
    val shifted = now.plusHours(2)
    val seed = shifted.toLocalDate().toEpochDay() * 31L + scheduleId
    val order = lines.indices.shuffled(Random(seed))
    return lines[order[shifted.hour % lines.size]]
}

@Composable
private fun rememberIdleLine(now: LocalDateTime, scheduleId: Int): String {
    val resId = when (now.hour) {
        in 6..10 -> R.array.assistant_idle_morning
        in 11..13 -> R.array.assistant_idle_noon
        in 14..17 -> R.array.assistant_idle_afternoon
        in 18..21 -> R.array.assistant_idle_evening
        else -> R.array.assistant_idle_night
    }
    val resources = LocalContext.current.resources
    return remember(now.toLocalDate(), now.hour, scheduleId, LocalConfiguration.current) {
        dayAgentIdleLine(now, scheduleId, resources.getStringArray(resId))
    }
}

@Composable
internal fun rememberDayAgentPresentation(
    facts: DayAgentFacts,
    collapsed: Boolean,
    cardIsDark: Boolean,
    weatherEnabled: Boolean,
    weatherPermissionGranted: Boolean,
    hasApiKey: Boolean,
    showApiKeyHint: Boolean,
    assistantStatusHint: String? = null
): DayAgentPresentation {
    val strings = LocalContext.current.resources
    val now = facts.now
    val date = facts.date
    val weather = facts.weather
    val presentationClock = if (now.toLocalDate() != date)
        date.atTime(now.toLocalTime()) else now
    val lesson = remember(facts.today, facts.periodDefinitions, presentationClock) {
        agentLessonFocus(facts.today, facts.periodDefinitions, presentationClock)
    }
    val currentSlot = lesson?.slot?.takeIf { lesson.phase != AgentLessonPhase.BEFORE }
    val nextSlot = lesson?.slot?.takeIf { lesson.phase == AgentLessonPhase.BEFORE }
    val previewTomorrow = now.toLocalDate() == date &&
        now.toLocalTime() >= LocalTime.of(22, 0) &&
        currentSlot == null &&
        nextSlot == null &&
        facts.tomorrow.isNotEmpty()
    val activityAccent = when {
        currentSlot != null -> if (cardIsDark) Color(0xFFFF7474) else Color(0xFFD92D2D)
        nextSlot != null -> if (cardIsDark) Color(0xFFFFB45C) else Color(0xFFD96A00)
        else -> if (cardIsDark) Color(0xFF62B5FF) else Color(0xFF006EDC)
    }
    val focusSlot = lesson?.slot ?: facts.tomorrow.firstOrNull().takeIf { previewTomorrow }
    val remainingSeconds = lesson?.secondsRemainingAt(presentationClock)
    val remainingMinutes = remainingSeconds?.let { (it + 59L) / 60L }
    val finalTenMinutes = remainingSeconds != null && remainingSeconds <= AgentCountdownWindowSeconds &&
        now.toLocalDate() == date
    val itemType = lesson?.slot?.course?.itemType
    val special = itemType == CourseItemType.EXAM || itemType == CourseItemType.TODO
    val hasOtherItems = remember(facts.today) { facts.today.any { it.course.itemType != CourseItemType.COURSE } }
    val activityLabel = when {
        lesson == null -> rememberIdleLine(now, facts.scheduleId)
        special && currentSlot != null && finalTenMinutes -> strings.getString(R.string.assistant_until_finish)
        itemType == CourseItemType.EXAM -> strings.getString(when {
            currentSlot != null -> R.string.notification_live_in_exam
            finalTenMinutes -> R.string.assistant_until_exam
            else -> R.string.schedule_item_exam
        })
        itemType == CourseItemType.TODO -> strings.getString(when {
            currentSlot != null -> R.string.notification_live_in_todo
            finalTenMinutes -> R.string.assistant_until_start
            else -> R.string.schedule_item_todo
        })
        lesson.phase == AgentLessonPhase.IN_CLASS && finalTenMinutes ->
            if (lesson.finalLesson) strings.getString(R.string.assistant_until_end) else strings.getString(R.string.assistant_until_break)
        lesson.phase == AgentLessonPhase.IN_CLASS -> strings.getString(R.string.assistant_in_class)
        finalTenMinutes -> strings.getString(R.string.assistant_until_class)
        lesson.phase == AgentLessonPhase.BREAK -> strings.getString(R.string.assistant_break)
        else -> strings.getString(R.string.assistant_next)
    }
    val countdownText = when {
        finalTenMinutes -> agentCountdownText(remainingSeconds)
        special && currentSlot != null && remainingMinutes != null ->
            strings.getString(R.string.assistant_item_ends, remainingMinutes)
        lesson?.phase == AgentLessonPhase.IN_CLASS && remainingMinutes != null ->
            if (lesson.finalLesson) strings.getString(R.string.assistant_class_ends, remainingMinutes) else strings.getString(R.string.assistant_break_starts, remainingMinutes)
        lesson?.phase == AgentLessonPhase.BREAK && remainingMinutes != null -> strings.getString(R.string.assistant_class_starts, remainingMinutes)
        nextSlot != null && remainingMinutes != null && now.toLocalTime() >= LocalTime.of(6, 0) ->
            strings.getString(R.string.assistant_in_minutes, remainingMinutes)
        else -> ""
    }
    // Class and break both read down for their whole duration; the final ten minutes only
    // change the countdown typography to MM:SS.
    val phaseProgress = lesson
        ?.takeIf { it.phase != AgentLessonPhase.BEFORE }
        ?.progressAt(presentationClock)
    val locationText = focusSlot?.course?.let { course ->
        listOfNotNull(course.location?.takeIf(String::isNotBlank), course.teacher?.takeIf(String::isNotBlank)).joinToString(" | ")
    }.orEmpty()
    val focusTimeText = lesson?.segment?.let {
        val formatter = DateTimeFormatter.ofPattern("HH:mm")
        "${it.start.format(formatter)} - ${it.end.format(formatter)}"
    } ?: focusSlot?.let {
        val formatter = DateTimeFormatter.ofPattern("HH:mm")
        "${it.start.format(formatter)} - ${it.end.format(formatter)}"
    }.orEmpty()
    val weatherText = when {
        !weatherEnabled -> strings.getString(R.string.assistant_weather_off)
        weather != null -> {
            val icon = weatherEmoji(weather.summary)
            val condition = weather.summary.substringBefore('，')
            "$icon ${weather.temperature}°C $condition"
        }
        !weatherPermissionGranted -> strings.getString(R.string.assistant_enable_weather)
        else -> strings.getString(R.string.assistant_loading_weather)
    }
    val weatherAlertText = weather?.let { weatherAlertText(it, strings) }
    val assistantHintText = if (weatherAlertText == null) {
        when {
            hasApiKey -> assistantStatusHint ?: strings.getString(R.string.assistant_chat)
            showApiKeyHint -> strings.getString(R.string.assistant_setup)
            else -> null
        }
    } else null
    val cardVisual = DayAgentCardVisual(
        activityLabel = activityLabel,
        courseName = lesson?.slot?.course?.name,
        countdownText = countdownText,
        locationText = locationText,
        focusTimeText = focusTimeText,
        courseCountText = when {
            previewTomorrow && focusSlot != null -> strings.getString(
                R.string.assistant_tomorrow_at, focusSlot.start.format(DateTimeFormatter.ofPattern("HH:mm")), focusSlot.course.name
            )
            lesson == null -> ""
            hasOtherItems -> strings.getString(R.string.assistant_today_items, facts.today.size)
            else -> strings.getString(R.string.assistant_today, facts.today.size)
        },
        weatherText = weatherText,
        trailingStatus = weatherAlertText?.let { "⚠️ $it" } ?: assistantHintText,
        weatherAlert = weatherAlertText != null,
        collapsed = collapsed,
        cardIsDark = cardIsDark,
        countdownSeconds = remainingSeconds?.takeIf { finalTenMinutes },
        countdownProgress = phaseProgress,
        transitionKey = lesson?.transitionKey
    )
    return DayAgentPresentation(cardVisual, activityAccent)
}

@Composable
internal fun rememberFreeAiChatCardHint(hasApiKey: Boolean): String? {
    val context = LocalContext.current
    val aiVersion by AiImportSettingsStore.changes.collectAsStateWithLifecycle()
    val quotaState by FreeAiQuotaStore.state.collectAsStateWithLifecycle()
    val isManagedFree = remember(aiVersion, hasApiKey) {
        hasApiKey && AiProviderPresets.isManagedFreeId(
            (AiImportSettingsStore.loadForRuntime(context) ?: AiImportSettingsStore.load(context)).profile.id
        )
    }
    if (!isManagedFree) return null
    val effective = quotaState ?: remember(isManagedFree) { FreeAiQuotaStore.current(context) }
    val bucket = effective?.bucket(FreeAiQuotaKind.CHAT) ?: return null
    return freeAiChatCardHint(bucket, context.resources)
}

internal fun freeAiChatCardHint(bucket: FreeAiQuotaBucket, resources: Resources? = null): String? = when {
    bucket.isPaused -> resources?.getString(R.string.assistant_free_chat_paused_card)
        ?: "免费 AI 对话暂未开放 · 点击配置 API Key"
    bucket.isExhausted -> resources?.getString(R.string.assistant_free_chat_exhausted_card)
        ?: "今日免费对话已用完 · 点击配置 API Key"
    else -> null
}
