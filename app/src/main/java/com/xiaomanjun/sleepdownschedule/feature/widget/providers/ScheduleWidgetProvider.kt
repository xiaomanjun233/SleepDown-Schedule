package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceOwner
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import kotlinx.coroutines.Job

/** Each manifest entry keeps its own class name, while broadcasts share the same job lifetime. */
abstract class ScheduleWidgetProvider internal constructor(
    private val type: WidgetAppearanceVariant
) : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (type.handlesWidgetRefreshBroadcasts() && WidgetUpdates.isRefreshAction(intent.action)) {
            keepBroadcastAliveUntil(WidgetUpdates.refreshAllAsync(context))
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        keepBroadcastAliveUntil(WidgetUpdates.refreshAsync(context, manager, type, appWidgetIds))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        onUpdate(context, manager, intArrayOf(appWidgetId))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val app = context.applicationContext as WidgetAppearanceOwner
        keepBroadcastAliveUntil(
            launchWidgetWork(context) {
                appWidgetIds.forEach { app.widgetAppearanceRepository.deleteInstance(type, it) }
            }
        )
    }

    private fun keepBroadcastAliveUntil(job: Job) {
        val pendingResult = goAsync()
        job.invokeOnCompletion {
            runCatching { pendingResult.finish() }
        }
    }
}

internal fun WidgetAppearanceVariant.handlesWidgetRefreshBroadcasts(): Boolean = when (this) {
    WidgetAppearanceVariant.COURSES_LARGE,
    WidgetAppearanceVariant.TODAY_TOMORROW,
    WidgetAppearanceVariant.WEEK_SCHEDULE -> true
    WidgetAppearanceVariant.COURSES_SQUARE,
    WidgetAppearanceVariant.TODAY_ASSISTANT -> false
}
