package com.xiaomanjun.sleepdownschedule.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.TodayCoursesWidgetProvider

internal fun requiresManualWidgetPin(brand: String, manufacturer: String): Boolean =
    brand.lowercase(java.util.Locale.ROOT) in setOf("xiaomi", "redmi", "poco") ||
        manufacturer.equals("xiaomi", ignoreCase = true)

/** The launcher owns the consent dialog; BIND_APPWIDGET is a host-only permission. */
internal fun requestWidgetPin(context: Context, provider: ComponentName, preview: Bundle) {
    val manager = AppWidgetManager.getInstance(context)
    val message = try {
        if (!manager.isRequestPinAppWidgetSupported) {
            context.getString(R.string.widget_pin_unsupported)
        } else {
            val callback = PendingIntent.getBroadcast(context, provider.className.hashCode(),
                Intent(context, WidgetPinnedReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (manager.requestPinAppWidget(provider, preview, callback)) {
                context.getString(R.string.widget_pin_requested)
            } else context.getString(R.string.widget_pin_rejected)
        }
    } catch (_: SecurityException) {
        context.getString(R.string.widget_pin_blocked)
    } catch (_: IllegalStateException) {
        context.getString(R.string.widget_pin_foreground_required)
    }
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Toast.makeText(context, context.getString(R.string.widget_pin_added), Toast.LENGTH_SHORT).show()
        val pending = goAsync()
        TodayCoursesWidgetProvider.refreshAllAsync(context).invokeOnCompletion { pending.finish() }
    }
}
