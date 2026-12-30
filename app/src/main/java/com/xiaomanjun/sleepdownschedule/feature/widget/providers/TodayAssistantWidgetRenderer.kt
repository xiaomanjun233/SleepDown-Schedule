package com.xiaomanjun.sleepdownschedule.feature.widget.providers
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.model.AppState

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentWeatherSnapshot
import com.xiaomanjun.sleepdownschedule.feature.agent.buildDayAgentFacts
import com.xiaomanjun.sleepdownschedule.feature.widget.*
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private data class AssistantWidgetTypography(
    val activitySp: Float,
    val courseSp: Float,
    val countdownSp: Float,
    val detailSp: Float,
    val timeSp: Float,
    val countSp: Float,
    val weatherSp: Float,
    val trailingSp: Float
)

internal data class AssistantWidgetLayoutMetrics(
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val textScale: Float
)

/**
 * Launchers report widget bounds in dp, independent of the device's physical dpi. Use those real
 * bounds and font scale continuously so compact grids, display-size changes and large fonts all
 * converge on a layout that fits; there are deliberately no model or dpi special cases here.
 */
internal fun assistantWidgetLayoutMetrics(
    size: WidgetRenderSize,
    fontScale: Float
): AssistantWidgetLayoutMetrics {
    fun normalized(value: Int, compact: Int, comfortable: Int): Float =
        ((value - compact).toFloat() / (comfortable - compact).toFloat()).coerceIn(0f, 1f)

    val heightProgress = normalized(size.heightDp, 96, 156)
    val widthProgress = normalized(size.widthDp, 200, 340)
    val fontCompensation = (1f / (1f + (fontScale.coerceAtLeast(1f) - 1f) * 0.52f))
        .coerceIn(0.84f, 1f)
    val heightScale = 0.84f + 0.20f * heightProgress
    val widthScale = 0.94f + 0.10f * widthProgress
    return AssistantWidgetLayoutMetrics(
        horizontalPaddingDp = (9f + 5f * widthProgress).roundToInt(),
        verticalPaddingDp = (6f + 6f * heightProgress * fontCompensation).roundToInt(),
        textScale = minOf(heightScale, widthScale, fontCompensation)
    )
}

private fun assistantWidgetTypography(context: Context, size: WidgetRenderSize): AssistantWidgetTypography {
    val scale = assistantWidgetLayoutMetrics(
        size = size,
        fontScale = context.resources.configuration.fontScale
    ).textScale
    fun sp(base: Float, minimum: Float): Float = (base * scale).coerceAtLeast(minimum)
    return AssistantWidgetTypography(
        activitySp = sp(19f, 14.5f),
        courseSp = sp(19f, 14.5f),
        countdownSp = sp(17f, 13f),
        detailSp = sp(13f, 10.5f),
        timeSp = sp(13f, 10.5f),
        countSp = sp(17f, 13f),
        weatherSp = sp(15f, 12f),
        trailingSp = sp(14f, 11f)
    )
}

internal object TodayAssistantWidgetRenderer {
    private const val AccentLight = 0xFF006EDC.toInt()
    private const val AccentDark = 0xFF62B5FF.toInt()

    internal fun buildViews(
        context: Context,
        state: AppState,
        weather: AgentWeatherSnapshot?,
        appearance: WidgetAppearanceEntity,
        size: WidgetRenderSize,
        softGlass: Boolean = false,
        useSystemBackgroundId: Boolean = false
    ): RemoteViews {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val facts = buildDayAgentFacts(
            courses = state.courses,
            timetableCatalog = state.timetableCatalog,
            periods = state.periods,
            config = state.config,
            date = now.toLocalDate(),
            weather = weather,
            now = now
        )
        val current = facts.today.firstOrNull { !now.toLocalTime().isBefore(it.start) && now.toLocalTime().isBefore(it.end) }
        val next = facts.today.firstOrNull { now.toLocalTime().isBefore(it.start) }
        val currentSlots = facts.today.filter {
            !now.toLocalTime().isBefore(it.start) && now.toLocalTime().isBefore(it.end)
        }
        val nextSlots = next?.let { firstNext ->
            facts.today.filter { it.start == firstNext.start }
        }.orEmpty()
        val previewTomorrow = now.toLocalTime() >= LocalTime.of(22, 0) &&
            current == null &&
            next == null &&
            facts.tomorrow.isNotEmpty()
        val focus = current ?: next ?: facts.tomorrow.firstOrNull().takeIf { previewTomorrow }
        val focusSlots = when {
            current != null -> currentSlots
            next != null -> nextSlots
            focus != null -> listOf(focus)
            else -> emptyList()
        }
        val focusTitle = focusSlots.joinToString(context.getString(R.string.ui_list_separator)) { it.course.name }
        val remaining = (current?.end ?: next?.start)?.let {
            Duration.between(now.toLocalTime(), it).toMinutes().coerceAtLeast(0)
        }
        val activity = when {
            current != null -> context.getString(R.string.assistant_current)
            next != null -> context.getString(R.string.assistant_next_class)
            previewTomorrow -> context.getString(R.string.assistant_tomorrow_first)
            facts.today.isEmpty() -> context.getString(R.string.assistant_no_classes_today)
            else -> context.getString(R.string.assistant_classes_ended)
        }
        val countdown = when {
            current != null && remaining != null -> context.getString(R.string.assistant_minutes_until_end, remaining)
            next != null && remaining != null && now.toLocalTime() >= LocalTime.of(6, 0) ->
                context.getString(R.string.assistant_minutes_until, remaining)
            previewTomorrow -> ""
            facts.today.isEmpty() -> context.getString(R.string.assistant_easy_day)
            else -> context.getString(R.string.assistant_day_finished)
        }
        val detail = focus?.course?.let { course ->
            listOfNotNull(course.location?.takeIf(String::isNotBlank), course.teacher?.takeIf(String::isNotBlank))
                .joinToString(" | ")
        }.orEmpty()
        val timeText = focus?.let {
            val formatter = DateTimeFormatter.ofPattern("HH:mm")
            "${it.start.format(formatter)} - ${it.end.format(formatter)}"
        }.orEmpty()
        val weatherText = when {
            !DayAgentPreferences.isWeatherEnabled(context) -> context.getString(R.string.assistant_weather_disabled)
            weather != null -> "${widgetWeatherEmoji(weather.summary)} ${weather.temperature}°C ${weather.summary.substringBefore('，')}"
            else -> context.getString(R.string.assistant_weather_loading)
        }
        val alert = weather?.let { widgetWeatherAlert(context, it) }
        val trailingText = alert?.let { "⚠️ $it" }.orEmpty()
        val dark = widgetUsesDarkTheme(context)
        val custom = WidgetBackgroundRenderer.render(context, appearance, size, 2, dark)
        val typography = assistantWidgetTypography(context, size)
        val layout = assistantWidgetLayoutMetrics(size, context.resources.configuration.fontScale)
        val primary = custom?.header ?: if (dark) Color.WHITE else Color.rgb(17, 17, 17)
        val secondary = custom?.headerSecondary ?: if (dark) Color.argb(170, 255, 255, 255) else Color.argb(150, 0, 0, 0)
        val accent = custom?.accent ?: if (dark) AccentDark else AccentLight
        val layoutId = if (useSystemBackgroundId) {
            R.layout.widget_xiaomi_today_assistant
        } else {
            R.layout.widget_today_assistant
        }
        return RemoteViews(context.packageName, layoutId).apply {
            val density = context.resources.displayMetrics.density
            val horizontalPadding = (layout.horizontalPaddingDp * density).roundToInt()
            val verticalPadding = (layout.verticalPaddingDp * density).roundToInt()
            setViewPadding(
                R.id.widget_agent_content,
                horizontalPadding,
                verticalPadding,
                horizontalPadding,
                verticalPadding
            )
            if (useSystemBackgroundId) {
                if (custom != null) {
                    setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
                } else if (softGlass) {
                    setInt(
                        android.R.id.background,
                        "setBackgroundResource",
                        if (dark) R.drawable.widget_xiaomi_glass_background_dark
                        else R.drawable.widget_xiaomi_glass_background_light
                    )
                    setWidgetCornerRadius(android.R.id.background, 18)
                } else {
                    setInt(android.R.id.background, "setBackgroundColor", Color.TRANSPARENT)
                }
            }
            if (softGlass && useSystemBackgroundId && custom == null) {
                setInt(R.id.widget_agent_root, "setBackgroundColor", Color.TRANSPARENT)
            } else {
                setInt(R.id.widget_agent_root, "setBackgroundResource", if (dark) R.drawable.widget_today_background_dark else R.drawable.widget_today_background)
            }
            if (custom == null) {
                setViewVisibility(R.id.widget_agent_background_image, View.GONE)
            } else {
                setViewVisibility(R.id.widget_agent_background_image, View.VISIBLE)
                setImageViewBitmap(R.id.widget_agent_background_image, custom.bitmap)
                setInt(R.id.widget_agent_root, "setBackgroundColor", Color.TRANSPARENT)
            }
            setTextViewText(R.id.widget_agent_activity, activity)
            setTextViewText(R.id.widget_agent_course, focusTitle)
            setViewVisibility(R.id.widget_agent_course, if (focus == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.widget_agent_countdown, countdown)
            setViewVisibility(
                R.id.widget_agent_countdown,
                if (countdown.isBlank()) View.GONE else View.VISIBLE
            )
            setTextViewText(R.id.widget_agent_detail, detail)
            setTextViewText(R.id.widget_agent_time, timeText)
            setViewVisibility(R.id.widget_agent_time, if (focus == null) View.GONE else View.VISIBLE)
            setTextViewText(
                R.id.widget_agent_count,
                if (previewTomorrow) {
                    context.getString(R.string.assistant_tomorrow_count, facts.tomorrow.size)
                } else {
                    context.getString(R.string.assistant_today_count, facts.today.size)
                }
            )
            setTextViewText(R.id.widget_agent_weather, weatherText)
            setTextViewText(R.id.widget_agent_trailing, trailingText)
            setViewVisibility(R.id.widget_agent_trailing, if (trailingText.isBlank()) View.GONE else View.VISIBLE)
            setWidgetTextSize(R.id.widget_agent_activity, typography.activitySp)
            setWidgetTextSize(R.id.widget_agent_course, typography.courseSp)
            setWidgetTextSize(R.id.widget_agent_countdown, typography.countdownSp)
            setWidgetTextSize(R.id.widget_agent_detail, typography.detailSp)
            setWidgetTextSize(R.id.widget_agent_time, typography.timeSp)
            setWidgetTextSize(R.id.widget_agent_count, typography.countSp)
            setWidgetTextSize(R.id.widget_agent_weather, typography.weatherSp)
            setWidgetTextSize(R.id.widget_agent_trailing, typography.trailingSp)
            setTextColor(R.id.widget_agent_activity, accent)
            setTextColor(R.id.widget_agent_countdown, accent)
            setTextColor(R.id.widget_agent_course, primary)
            setTextColor(R.id.widget_agent_count, primary)
            setTextColor(R.id.widget_agent_detail, secondary)
            setTextColor(R.id.widget_agent_time, secondary)
            setTextColor(R.id.widget_agent_weather, secondary)
            setTextColor(R.id.widget_agent_trailing, if (alert == null) secondary else Color.rgb(255, 149, 0))
            setInt(R.id.widget_agent_divider, "setBackgroundColor", if (dark) Color.argb(28, 255, 255, 255) else Color.argb(22, 0, 0, 0))
            setOnClickPendingIntent(R.id.widget_agent_root, openAppPendingIntent(context))
        }
    }

    private fun widgetWeatherEmoji(summary: String): String {
        val condition = summary.substringBefore('，').substringBefore(',').trim()
        return when {
            "雷" in condition -> "⛈️"
            "雪" in condition -> "🌨️"
            "雨" in condition -> "🌧️"
            "雾" in condition || "霾" in condition -> "🌫️"
            "阴" in condition -> "☁️"
            "云" in condition -> "⛅"
            "晴" in condition -> "☀️"
            else -> "🌤️"
        }
    }

    private fun widgetWeatherAlert(context: Context, weather: AgentWeatherSnapshot): String? {
        val condition = weather.summary.substringBefore('，').substringBefore(',').trim()
        return buildList {
            when {
                "雷" in condition -> add(context.getString(R.string.assistant_alert_thunder))
                "雪" in condition -> add(context.getString(R.string.assistant_alert_snow))
                "暴雨" in condition -> add(context.getString(R.string.assistant_alert_heavy_rain))
                weather.precipitationProbability >= 60 -> add(context.getString(R.string.assistant_alert_rain))
            }
            if (weather.temperature >= 35 || weather.apparentTemperature >= 38) add(context.getString(R.string.assistant_alert_hot))
            if (weather.temperature <= 5 || weather.apparentTemperature <= 2) add(context.getString(R.string.assistant_alert_cold))
            if (weather.windSpeed >= 35) add(context.getString(R.string.assistant_alert_wind))
        }.distinct().takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: AppComponentNames.intentFor(context, AppComponentNames.MainActivity)
        return PendingIntent.getActivity(context, 2501, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
