package com.xiaomanjun.sleepdownschedule.core.identity

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Published Android component class names kept in the root package for manifest, launcher,
 * widget, alarm, notification, and shortcut compatibility.
 */
object AppComponentNames {
    private const val Package = "com.xiaomanjun.sleepdownschedule"

    const val MainActivity = "$Package.MainActivity"
    const val AiImportForegroundService = "$Package.AiImportForegroundService"
    const val DayAgentForegroundService = "$Package.DayAgentForegroundService"
    const val CourseAlarmReceiver = "$Package.CourseAlarmReceiver"
    const val LiveUpdateActionReceiver = "$Package.LiveUpdateActionReceiver"
    const val LiveUpdateForegroundService = "$Package.LiveUpdateForegroundService"
    const val SettingsDetailActivity = "$Package.SettingsDetailActivity"
    const val EduImportActivity = "$Package.EduImportActivity"
    const val AiEduImportProgressActivity = "$Package.AiEduImportProgressActivity"
    const val AiImportHistoryActivity = "$Package.AiImportHistoryActivity"
    const val AiImportHistoryDetailActivity = "$Package.AiImportHistoryDetailActivity"
    const val CourseManagementActivity = "$Package.CourseManagementActivity"
    const val CourseManagementDetailActivity = "$Package.CourseManagementDetailActivity"
    const val TodayCoursesWidgetProvider = "$Package.TodayCoursesWidgetProvider"
    const val TodayCoursesSquareWidgetProvider = "$Package.TodayCoursesSquareWidgetProvider"
    const val TodayTomorrowWidgetProvider = "$Package.TodayTomorrowWidgetProvider"
    const val TodayAssistantWidgetProvider = "$Package.TodayAssistantWidgetProvider"
    const val WeekScheduleWidgetProvider = "$Package.WeekScheduleWidgetProvider"
    const val XiaomiTodayCoursesWidgetProvider = "$Package.XiaomiTodayCoursesWidgetProvider"
    const val XiaomiTodayCoursesSquareWidgetProvider = "$Package.XiaomiTodayCoursesSquareWidgetProvider"
    const val XiaomiTodayTomorrowWidgetProvider = "$Package.XiaomiTodayTomorrowWidgetProvider"
    const val XiaomiTodayAssistantWidgetProvider = "$Package.XiaomiTodayAssistantWidgetProvider"

    fun componentName(context: Context, className: String): ComponentName =
        ComponentName(context.applicationContext.packageName, className)

    fun intentFor(context: Context, className: String): Intent =
        Intent().setComponent(componentName(context, className))
}

internal const val OpenScheduleWeekExtra = "com.xiaomanjun.sleepdownschedule.extra.OPEN_SCHEDULE_WEEK"
internal const val OpenOnboardingImportExtra = "com.xiaomanjun.sleepdownschedule.extra.OPEN_ONBOARDING_IMPORT"
