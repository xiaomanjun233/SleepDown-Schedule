package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseEndTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.model.AppState

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import com.xiaomanjun.sleepdownschedule.core.identity.currentIconResId
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceOwner
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.feature.agent.AgentWeatherSnapshot
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentWeatherRepository
import com.xiaomanjun.sleepdownschedule.feature.widget.*
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetDefaultAppearanceId
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val widgetWorkMutex = Mutex()

/** One serialized broadcast or refresh, including its boundary alarm. Never cached across jobs. */
internal class WidgetRefresh(private val repository: ScheduleRepository) {
    private var loaded: AppState? = null

    suspend fun snapshot(): AppState {
        loaded?.let { return it }
        repository.ensureDefaults()
        return repository.activeSnapshot().also { loaded = it }
    }
}

internal fun launchWidgetWork(
    context: Context,
    block: suspend WidgetRefresh.() -> Unit
): Job {
    val app = context.applicationContext as ApplicationScopeOwner
    return app.applicationScope.launch(Dispatchers.IO) {
        widgetWorkMutex.withLock {
            val refresh = WidgetRefresh(context.scheduleData.repository)
            try { refresh.block() } finally {
                WidgetUpdates.scheduleNextBoundaryRefresh(context, refresh)
            }
        }
    }
}

internal fun widgetProviderComponent(context: Context, type: WidgetAppearanceVariant): ComponentName {
    val provider = when (type) {
        WidgetAppearanceVariant.COURSES_LARGE -> AppComponentNames.TodayCoursesWidgetProvider
        WidgetAppearanceVariant.COURSES_SQUARE -> AppComponentNames.TodayCoursesSquareWidgetProvider
        WidgetAppearanceVariant.TODAY_TOMORROW -> AppComponentNames.TodayTomorrowWidgetProvider
        WidgetAppearanceVariant.WEEK_SCHEDULE -> AppComponentNames.WeekScheduleWidgetProvider
        WidgetAppearanceVariant.TODAY_ASSISTANT -> AppComponentNames.TodayAssistantWidgetProvider
    }
    return AppComponentNames.componentName(context, provider)
}

internal suspend fun widgetWeather(context: Context, type: WidgetAppearanceVariant): AgentWeatherSnapshot? =
    if (type == WidgetAppearanceVariant.TODAY_ASSISTANT && DayAgentPreferences.isWeatherEnabled(context)) {
        DayAgentWeatherRepository(context.applicationContext).getWeather()
    } else null

/** Previews and installed widgets use the same renderer for each size. */
internal fun renderWidget(
    context: Context,
    type: WidgetAppearanceVariant,
    state: AppState,
    appearance: WidgetAppearanceEntity,
    size: WidgetRenderSize,
    weather: AgentWeatherSnapshot?,
    transparentBackground: Boolean = false,
    softGlass: Boolean = false,
    useSystemBackgroundId: Boolean = false
): RemoteViews = when (type) {
    WidgetAppearanceVariant.COURSES_LARGE ->
        TodayCoursesWidgetRenderer.buildViews(
            context, state, TodayWidgetVariant.LARGE, appearance, size,
            softGlass = softGlass, useSystemBackgroundId = useSystemBackgroundId
        )
    WidgetAppearanceVariant.COURSES_SQUARE ->
        TodayCoursesWidgetRenderer.buildViews(
            context, state, TodayWidgetVariant.SQUARE, appearance, size,
            softGlass = softGlass, useSystemBackgroundId = useSystemBackgroundId
        )
    WidgetAppearanceVariant.TODAY_TOMORROW ->
        TodayTomorrowWidgetRenderer.buildViews(
            context, state, appearance, size, transparentBackground,
            softGlass = softGlass, useSystemBackgroundId = useSystemBackgroundId
        )
    WidgetAppearanceVariant.WEEK_SCHEDULE ->
        WeekScheduleWidgetRenderer.buildViews(context, state, appearance, size, transparentBackground)
    WidgetAppearanceVariant.TODAY_ASSISTANT ->
        TodayAssistantWidgetRenderer.buildViews(
            context, state, weather, appearance, size,
            softGlass = softGlass, useSystemBackgroundId = useSystemBackgroundId
        )
}

internal object WidgetUpdates {
    private var publishedPreviewIconResId: Int? = null
    private var publishedTodayTomorrowPreview = false
    private val ACTION_REFRESH = "${BuildConfig.APPLICATION_ID}.action.REFRESH_TODAY_WIDGET"

    fun isRefreshAction(action: String?): Boolean =
        action == ACTION_REFRESH ||
            action == Intent.ACTION_USER_PRESENT ||
            action == Intent.ACTION_CONFIGURATION_CHANGED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED

    fun refreshAsync(context: Context, manager: AppWidgetManager, type: WidgetAppearanceVariant, ids: IntArray) =
        launchWidgetWork(context) {
            update(context, manager, type, ids)
            context.vendorWidgetBridgeOrNull()?.providerComponent(context, type)?.let { provider ->
                val vendorIds = manager.getAppWidgetIds(provider)
                if (vendorIds.isNotEmpty()) {
                    update(context, manager, type, vendorIds, vendorWidget = true)
                }
            }
        }

    fun refreshVendorAsync(context: Context, manager: AppWidgetManager, type: WidgetAppearanceVariant, ids: IntArray) =
        launchWidgetWork(context) { update(context, manager, type, ids, vendorWidget = true) }

    fun refreshAllAsync(context: Context): Job = launchWidgetWork(context) {
        refreshAllLocked(context)
    }

    /**
     * Awaitable full widget refresh for restore and schedule-review commits so callers observe
     * real per-widget render/publish failures instead of discarding an async [Job].
     */
    suspend fun refreshAll(context: Context): WidgetRefreshReport = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val repository = appContext.scheduleData.repository
        widgetWorkMutex.withLock {
            val refresh = WidgetRefresh(repository)
            val report = refresh.refreshAllLocked(appContext)
            val alarmFailure = try {
                scheduleNextBoundaryRefresh(appContext, refresh)
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e("ScheduleWidget", "Failed to schedule widget boundary refresh", error)
                WidgetRefreshFailure(
                    variant = null,
                    appWidgetId = null,
                    reason = "boundary refresh: ${error.message ?: error.javaClass.simpleName}"
                )
            }
            if (alarmFailure == null) report else report.copy(failures = report.failures + alarmFailure)
        }
    }

    private suspend fun WidgetRefresh.refreshAllLocked(context: Context): WidgetRefreshReport {
        val manager = AppWidgetManager.getInstance(context)
        var updatedCount = 0
        val failures = mutableListOf<WidgetRefreshFailure>()
        val vendorBridge = context.vendorWidgetBridgeOrNull()
        for (type in WidgetAppearanceVariant.entries) {
            val ids = manager.getAppWidgetIds(widgetProviderComponent(context, type))
            val result = update(context, manager, type, ids)
            updatedCount += result.updatedCount
            failures += result.failures
            vendorBridge?.providerComponent(context, type)?.let { provider ->
                val vendorIds = manager.getAppWidgetIds(provider)
                if (vendorIds.isNotEmpty()) {
                    val vendorResult = update(context, manager, type, vendorIds, vendorWidget = true)
                    updatedCount += vendorResult.updatedCount
                    failures += vendorResult.failures
                }
            }
        }
        try {
            publishPreviews(context, manager)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e("ScheduleWidget", "Failed to publish widget previews", error)
            failures += WidgetRefreshFailure(
                variant = null,
                appWidgetId = null,
                reason = "preview: ${error.message ?: error.javaClass.simpleName}"
            )
        }
        return WidgetRefreshReport(updatedCount = updatedCount, failures = failures)
    }

    private suspend fun WidgetRefresh.update(
        context: Context,
        manager: AppWidgetManager,
        type: WidgetAppearanceVariant,
        ids: IntArray,
        vendorWidget: Boolean = false
    ): WidgetRefreshReport {
        if (ids.isEmpty()) return WidgetRefreshReport()
        val app = context.applicationContext as WidgetAppearanceOwner
        val state = snapshot()
        val weather = widgetWeather(context, type)
        val softGlass = vendorWidget && context.vendorWidgetBridgeOrNull()?.softGlassEnabled == true
        var updatedCount = 0
        val failures = mutableListOf<WidgetRefreshFailure>()
        ids.forEach { id ->
            try {
                val appearance = app.widgetAppearanceRepository.get(type, WidgetDefaultAppearanceId)
                // The scrollable week layout takes the host's single effective size.
                val result = if (type == WidgetAppearanceVariant.WEEK_SCHEDULE) {
                    renderWidget(context, type, state, appearance, widgetRenderSize(manager, id, type), weather)
                } else {
                    widgetResponsiveViews(widgetRenderSizes(manager, id, type).map { size ->
                        size to renderWidget(
                            context = context,
                            type = type,
                            state = state,
                            appearance = appearance,
                            size = size,
                            weather = weather,
                            softGlass = softGlass,
                            useSystemBackgroundId = vendorWidget
                        )
                    })
                }
                manager.updateAppWidget(id, result)
                updatedCount += 1
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e("ScheduleWidget", "Failed to update $type widget $id", error)
                failures += WidgetRefreshFailure(
                    variant = type,
                    appWidgetId = id,
                    reason = "${type.key}#$id: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        }
        return WidgetRefreshReport(updatedCount = updatedCount, failures = failures)
    }

    private fun publishPreviews(context: Context, manager: AppWidgetManager) {
        // Generated previews can reflect preferences; XML previews cannot. A rejected
        // (rate-limited) update is retried only on the next ordinary widget refresh.
        if (Build.VERSION.SDK_INT >= 35) {
            if (!publishedTodayTomorrowPreview) {
                val preview = RemoteViews(context.packageName, R.layout.widget_preview_today_tomorrow)
                val size = canonicalWidgetPreviewSize(WidgetAppearanceVariant.TODAY_TOMORROW)
                publishedTodayTomorrowPreview = manager.setWidgetPreview(
                    widgetProviderComponent(context, WidgetAppearanceVariant.TODAY_TOMORROW),
                    android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    RemoteViews(mapOf(SizeF(size.widthDp.toFloat(), size.heightDp.toFloat()) to preview))
                )
            }
            val iconResId = currentIconResId(context)
            if (publishedPreviewIconResId != iconResId) {
                val preview = RemoteViews(context.packageName, R.layout.widget_preview_today_courses).apply {
                    setImageViewResource(R.id.widget_app_icon, iconResId)
                }
                // Generated previews are measured without an installed widget's host bounds.
                // Publish the same intrinsic 4x2 size as the XML/settings preview so a launcher
                // need not infer a size from match-parent containers and weighted rows.
                val previewSize = canonicalWidgetPreviewSize(WidgetAppearanceVariant.COURSES_LARGE)
                val sizedPreview = RemoteViews(mapOf(
                    SizeF(previewSize.widthDp.toFloat(), previewSize.heightDp.toFloat()) to preview
                ))
                if (manager.setWidgetPreview(
                        widgetProviderComponent(context, WidgetAppearanceVariant.COURSES_LARGE),
                        android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                        sizedPreview
                    )) {
                    publishedPreviewIconResId = iconResId
                }
            }
        }
    }

    private fun refreshPendingIntent(context: Context): PendingIntent {
        val intent = AppComponentNames.intentFor(context, AppComponentNames.TodayCoursesWidgetProvider)
            .setAction(ACTION_REFRESH)
        return PendingIntent.getBroadcast(context, 2402, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    internal suspend fun scheduleNextBoundaryRefresh(context: Context, refresh: WidgetRefresh) {
        val manager = AppWidgetManager.getInstance(context)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val vendorBridge = context.vendorWidgetBridgeOrNull()
        val hasAnyInstalled = WidgetAppearanceVariant.entries.any { type ->
            manager.getAppWidgetIds(widgetProviderComponent(context, type)).isNotEmpty() ||
                vendorBridge?.providerComponent(context, type)?.let {
                    manager.getAppWidgetIds(it).isNotEmpty()
                } == true
        }
        if (!hasAnyInstalled) {
            alarm.cancel(refreshPendingIntent(context))
            return
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val targetDate = if (now >= LocalTime.of(22, 0)) today.plusDays(1) else today
        val targetNow = if (targetDate == today) now else LocalTime.MIN
        val state = refresh.snapshot()
        val nextBoundary = coursesForDate(state, targetDate)
            .flatMap { listOfNotNull(courseStartTime(it, state.periods), courseEndTime(it, state.periods)) }
            .filter { it.isAfter(targetNow) }
            .minOrNull()
        val boundaryTrigger = nextBoundary?.let {
            ZonedDateTime.of(targetDate, it, zone).plusSeconds(2)
        }
        val stateTransitionTrigger = when {
            now >= LocalTime.of(22, 0) ->
                ZonedDateTime.of(today.plusDays(1), LocalTime.MIDNIGHT, zone).plusSeconds(2)
            now < LocalTime.of(6, 0) ->
                ZonedDateTime.of(today, LocalTime.of(6, 0), zone).plusSeconds(2)
            else -> ZonedDateTime.of(today, LocalTime.of(22, 0), zone)
        }
        val trigger = listOfNotNull(boundaryTrigger, stateTransitionTrigger).minOrNull()
            ?: stateTransitionTrigger
        val pending = refreshPendingIntent(context)
        val timestamp = trigger.toInstant().toEpochMilli()
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()) {
                alarm.setExact(AlarmManager.RTC, timestamp, pending)
            } else alarm.set(AlarmManager.RTC, timestamp, pending)
        } catch (_: SecurityException) {
            alarm.set(AlarmManager.RTC, timestamp, pending)
        }
    }
}
