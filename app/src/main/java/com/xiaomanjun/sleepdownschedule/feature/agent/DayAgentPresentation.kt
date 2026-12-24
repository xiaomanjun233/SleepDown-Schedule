package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaBucket
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaKind
import com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal data class DayAgentPresentation(val visual: DayAgentCardVisual, val accent: Color, val initialText: String)

@Composable
internal fun rememberDayAgentPresentation(
    facts: DayAgentFacts,
    collapsed: Boolean,
    cardIsDark: Boolean,
    weatherEnabled: Boolean,
    weatherPermissionGranted: Boolean,
    hasApiKey: Boolean,
    showApiKeyHint: Boolean,
    focusOverride: AgentCourseSlot? = null,
    assistantStatusHint: String? = null
): DayAgentPresentation {
    val strings = LocalContext.current.resources
    val now = facts.now
    val date = facts.date
    val weather = facts.weather
    val presentationClock = if (focusOverride == null && now.toLocalDate() != date)
        date.atTime(now.toLocalTime()) else now
    val lesson = remember(facts.today, facts.periodDefinitions, presentationClock, focusOverride) {
        agentLessonFocus(focusOverride?.let(::listOf) ?: facts.today, facts.periodDefinitions, presentationClock)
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
        nextSlot != null || previewTomorrow -> if (cardIsDark) Color(0xFFFFB45C) else Color(0xFFD96A00)
        else -> if (cardIsDark) Color(0xFF62B5FF) else Color(0xFF006EDC)
    }
    val focusSlot = lesson?.slot ?: facts.tomorrow.firstOrNull().takeIf { previewTomorrow }
    val remainingSeconds = lesson?.secondsRemainingAt(presentationClock)
    val remainingMinutes = remainingSeconds?.let { (it + 59L) / 60L }
    val finalTenMinutes = remainingSeconds != null && remainingSeconds <= AgentCountdownWindowSeconds &&
        (focusOverride != null || now.toLocalDate() == date)
    val activityLabel = when {
        lesson?.phase == AgentLessonPhase.IN_CLASS && finalTenMinutes ->
            if (lesson.finalLesson) strings.getString(R.string.assistant_until_end) else strings.getString(R.string.assistant_until_break)
        lesson?.phase == AgentLessonPhase.IN_CLASS -> strings.getString(R.string.assistant_in_class)
        lesson?.phase == AgentLessonPhase.BREAK && finalTenMinutes -> strings.getString(R.string.assistant_until_class)
        lesson?.phase == AgentLessonPhase.BREAK -> strings.getString(R.string.assistant_break)
        lesson?.phase == AgentLessonPhase.BEFORE && finalTenMinutes -> strings.getString(R.string.assistant_until_class)
        lesson?.phase == AgentLessonPhase.BEFORE -> strings.getString(R.string.assistant_next)
        previewTomorrow -> strings.getString(R.string.assistant_first)
        facts.today.isEmpty() -> strings.getString(R.string.assistant_none)
        else -> strings.getString(R.string.assistant_done)
    }
    val countdownText = when {
        finalTenMinutes -> agentCountdownText(remainingSeconds)
        lesson?.phase == AgentLessonPhase.IN_CLASS && remainingMinutes != null ->
            if (lesson.finalLesson) strings.getString(R.string.assistant_class_ends, remainingMinutes) else strings.getString(R.string.assistant_break_starts, remainingMinutes)
        lesson?.phase == AgentLessonPhase.BREAK && remainingMinutes != null -> strings.getString(R.string.assistant_class_starts, remainingMinutes)
        nextSlot != null && remainingMinutes != null && (focusOverride != null || now.toLocalTime() >= LocalTime.of(6, 0)) ->
            strings.getString(R.string.assistant_in_minutes, remainingMinutes)
        previewTomorrow -> ""
        facts.today.isEmpty() -> strings.getString(R.string.assistant_free)
        else -> strings.getString(R.string.assistant_over)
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
        courseName = focusSlot?.course?.name,
        countdownText = countdownText,
        locationText = locationText,
        focusTimeText = focusTimeText,
        courseCountText = if (previewTomorrow) {
            strings.getString(R.string.assistant_tomorrow, facts.tomorrow.size)
        } else {
            strings.getString(R.string.assistant_today, facts.today.size)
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
    val conversationInitialText = when {
        focusSlot == null -> strings.getString(if (facts.today.isEmpty()) R.string.assistant_empty else R.string.assistant_finished)
        else -> {
            val summary = if (previewTomorrow) {
                strings.getString(R.string.assistant_tomorrow_summary, facts.tomorrow.size, focusSlot.course.name)
            } else {
                strings.getString(R.string.assistant_today_summary, facts.today.size, activityLabel, focusSlot.course.name)
            }
            if (locationText.isBlank()) summary else strings.getString(R.string.assistant_with_details, summary, locationText)
        }
    }

    return DayAgentPresentation(cardVisual, activityAccent, conversationInitialText)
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
