package com.xiaomanjun.sleepdownschedule

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

internal const val APP_DATABASE_VERSION = 51

@Database(
    entities = [
        com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt::class,
        com.xiaomanjun.sleepdownschedule.model.StoredCourseEntity::class,
        com.xiaomanjun.sleepdownschedule.model.CourseSectionEntity::class,
        com.xiaomanjun.sleepdownschedule.model.CourseWeekEntity::class,
        com.xiaomanjun.sleepdownschedule.model.CourseClockSegmentEntity::class,
        com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity::class,
        com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity::class,
        com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity::class,
        com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity::class,
        com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity::class,
        com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity::class,
        com.xiaomanjun.sleepdownschedule.model.PeriodSchemeLibraryMigrationEntity::class,
        com.xiaomanjun.sleepdownschedule.model.AgentDailySessionEntity::class,
        com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity::class,
        com.xiaomanjun.sleepdownschedule.feature.widget.WidgetAppearanceEntity::class
    ],
    views = [com.xiaomanjun.sleepdownschedule.model.PeriodEntity::class],
    version = APP_DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(com.xiaomanjun.sleepdownschedule.data.local.ScheduleConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun commitReceiptDao(): com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceiptDao
    abstract fun timetableDao(): com.xiaomanjun.sleepdownschedule.data.local.TimetableDao
    abstract fun courseDao(): com.xiaomanjun.sleepdownschedule.data.local.CourseDao
    abstract fun configDao(): com.xiaomanjun.sleepdownschedule.data.local.ConfigDao
    abstract fun periodSchemeDao(): com.xiaomanjun.sleepdownschedule.data.local.PeriodSchemeDao
    abstract fun scheduleProfileDao(): com.xiaomanjun.sleepdownschedule.data.local.ScheduleProfileDao
    abstract fun widgetAppearanceDao(): com.xiaomanjun.sleepdownschedule.feature.widget.WidgetAppearanceDao
    abstract fun agentDao(): com.xiaomanjun.sleepdownschedule.data.local.AgentDao
}
