package com.xiaomanjun.sleepdownschedule

import android.content.Context
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.ScheduleWidgetProvider
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

class TodayCoursesWidgetProvider : ScheduleWidgetProvider(WidgetAppearanceVariant.COURSES_LARGE) {
    companion object {
        fun refreshAll(context: Context) {
            refreshAllAsync(context)
        }

        internal fun refreshAllAsync(context: Context) = WidgetUpdates.refreshAllAsync(context)
    }
}
