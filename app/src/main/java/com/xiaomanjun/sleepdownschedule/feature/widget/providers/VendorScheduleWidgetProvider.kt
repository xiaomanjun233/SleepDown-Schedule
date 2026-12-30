package com.xiaomanjun.sleepdownschedule.feature.widget.providers

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.xiaomanjun.sleepdownschedule.feature.widget.vendorWidgetBridgeOrNull
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import kotlinx.coroutines.Job

/** Base AppWidgetProvider for vendor-adapted system widgets sharing SleepDown's renderers. */
abstract class VendorScheduleWidgetProvider internal constructor(
    private val type: WidgetAppearanceVariant
) : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val bridge = context.vendorWidgetBridgeOrNull() ?: return
        if (bridge.isVendorUpdateAction(intent.action)) {
            val provider = bridge.providerComponent(context, type) ?: return
            val manager = AppWidgetManager.getInstance(context)
            val matched = bridge.resolveUpdateIds(
                installedIds = manager.getAppWidgetIds(provider),
                requestedIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
            )
            if (matched.isNotEmpty()) {
                onUpdate(context, manager, matched)
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        context.vendorWidgetBridgeOrNull()?.confirmPin(context, type, appWidgetIds)
        keepBroadcastAliveUntil(WidgetUpdates.refreshVendorAsync(context, manager, type, appWidgetIds))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        onUpdate(context, manager, intArrayOf(appWidgetId))
    }

    private fun keepBroadcastAliveUntil(job: Job) {
        val pendingResult = goAsync()
        job.invokeOnCompletion {
            runCatching { pendingResult.finish() }
        }
    }
}
