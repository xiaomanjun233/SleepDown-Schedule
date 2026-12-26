package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.app.AlarmManager
import android.app.Application
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseQuietSettings
import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseQuietWindow
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseQuietWindows
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TimetableReminderSchedulingTest {
    private val zone = ZoneId.systemDefault()
    private val overrideDate = LocalDate.now(zone).plusDays(1)
    private val baselineDate = overrideDate.plusDays(1)
    private val preferences = LiveUpdatePreferencesSnapshot(true, true, false, LocalTime.of(22, 0))
    private val catalog = TimetableCatalog(
        times = listOf(
            PeriodSchemeTimeEntity(10, 1, "08:00", "08:45"),
            PeriodSchemeTimeEntity(20, 1, "09:00", "09:45"),
            PeriodSchemeTimeEntity(30, 1, "11:00", "11:45"),
        ),
        combos = listOf(TimetableComboEntity(1, "组合", 10)),
        rules = listOf(TimetableDateRuleEntity(1, 0, 20, overrideDate.toString(), overrideDate.toString())),
    )
    private val state = AppState(
        config = defaultConfig().copy(
            autoCurrentWeek = true, termStartDate = overrideDate.minusDays(7).toString(),
            activeTimetableComboId = 1, notificationsEnabled = true, notificationLeadMinutes = 10,
        ),
        periods = listOf(PeriodEntity(1, "08:00", "08:45")),
        timetableCatalog = catalog,
        courses = listOf(
            lesson(1, "日期方案", overrideDate),
            lesson(2, "基准方案", baselineDate),
            lesson(3, "独立作息", overrideDate).copy(independentPeriodSchemeId = 30),
        ),
    )

    @Test fun remindersAndLiveUpdateBoundariesUseEachDatesActualClock() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java))
        for (mode in listOf(NotificationMode.STANDARD, NotificationMode.LIVE_UPDATE)) {
            NotificationScheduler.scheduleToday(context, state.copy(config = state.config.copy(notificationMode = mode)), preferences)
            val triggers = alarm.scheduledAlarms.map { it.triggerAtTime }.toSet()
            for ((date, hour) in listOf(overrideDate to 9, baselineDate to 8, overrideDate to 11)) {
                val start = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
                assertTrue("pre-class alarm for $date $hour, mode $mode", start - 600_000L in triggers)
                if (mode == NotificationMode.LIVE_UPDATE) {
                    assertTrue("live start for $date $hour", start in triggers)
                    assertTrue("live end for $date $hour", start + 45 * 60_000L in triggers)
                }
                val payloads = ReminderPlan.coursePayloadsForDate(state, date, preferences, zone)
                assertEquals(start, ReminderPlan.selectImmediateCoursePayload(payloads, start + 60_000, 10)?.startAtMillis())
            }
        }
    }

    @Test fun tomorrowAlarmKeepsTheFirstCourseAndLocationSeparateInXiaomiIsland() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val course = lesson(2, "高等数学 · 一班", baselineDate).copy(location = "东楼 · A101")
        val scheduledState = state.copy(
            config = state.config.copy(notificationMode = NotificationMode.LIVE_UPDATE),
            courses = listOf(course)
        )
        NotificationScheduler.scheduleToday(context, scheduledState, preferences.copy(tomorrowReminderEnabled = true))
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        val alarm = alarms.first {
            NotificationScheduler.payloadFromIntent(shadowOf(it.operation).savedIntent)
                ?.muteKey == "tomorrow:$baselineDate"
        }
        val payload = checkNotNull(NotificationScheduler.payloadFromIntent(shadowOf(alarm.operation).savedIntent))
        val status = payload.statusAt(alarm.triggerAtTime)
        val fields = JSONObject(XiaomiSuperIsland.parameters(payload, status, "明日课程", alarm.triggerAtTime))
            .getJSONObject("param_v2")
        val island = fields.getJSONObject("param_island").getJSONObject("bigIslandArea")
        assertEquals("明天有1门课", island.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title"))
        assertEquals("08:00开始", island.getJSONObject("textInfo").getString("title"))
        assertEquals("第一节：高等数学 · 一班 · 08:00开始", fields.getJSONObject("baseInfo").getString("content"))
        assertEquals("地点", fields.getJSONObject("hintInfo").getString("subContent"))
        assertEquals("东楼 · A101", fields.getJSONObject("hintInfo").getString("subTitle"))
        assertEquals("记得检查并设置闹钟 · 08:00开始 · 第一节：高等数学 · 一班 · 东楼 · A101", status.detailText)
    }

    @Test fun immediateTomorrowAndScheduledAlarmsUseTheSameTwoDatesAndClock() {
        val prefs = preferences.copy(tomorrowReminderEnabled = true)
        val enabled = state.copy(config = state.config.copy(notificationMode = NotificationMode.LIVE_UPDATE))
        // Choose the second day to make this independent of today's actual wall clock.
        val trigger = overrideDate.atTime(prefs.tomorrowReminderTime).atZone(zone).toInstant().toEpochMilli()
        val alarms = mutableListOf<ReminderPlan.Alarm>()
        ReminderPlan.forEachAlarm(enabled, prefs, overrideDate, trigger - 1, zone, false, alarms::add)
        val tomorrow = alarms.filter { it.payload.muteKey == "tomorrow:$baselineDate" }
        assertEquals(listOf(trigger, trigger + 300_000L), tomorrow.map { it.trigger })
        assertEquals(2, tomorrow.map { it.requestCode }.distinct().size)
        assertEquals(null, ReminderPlan.immediateTomorrowPayload(enabled, prefs, trigger - 1, zone))
        assertEquals(tomorrow.first().payload, ReminderPlan.immediateTomorrowPayload(enabled, prefs, trigger, zone))
        assertEquals(null, ReminderPlan.immediateTomorrowPayload(enabled, prefs, trigger + 300_000L, zone))
    }

    @Test fun automaticQuietWindowsFollowDateRulesAndTheIndependentScheme() {
        val windows = courseQuietWindows(state, CourseQuietSettings(soundEnabled = true), overrideDate, zone)
        fun window(date: LocalDate, hour: Int): CourseQuietWindow {
            val start = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            return CourseQuietWindow(start, start + 45 * 60_000L)
        }
        val firstTwoDays = windows.filter { it.start < baselineDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }
        assertEquals(listOf(window(overrideDate, 9), window(overrideDate, 11), window(baselineDate, 8)), firstTwoDays)
    }

    @Test fun removingAFixedClockReplansTomorrowsDifferentBells() {
        val today = overrideDate.minusDays(1)
        val course = lesson(1, "日期方案", overrideDate)
        val fixed = course.copy(customPeriodTimes = "1,08:00-08:45")
        fun plan(item: CourseEntity): Pair<String, Long> {
            val input = state.copy(courses = listOf(item), config = state.config.copy(notificationMode = NotificationMode.STANDARD))
            val alarms = mutableListOf<ReminderPlan.Alarm>()
            ReminderPlan.forEachAlarm(input, preferences, today, today.atStartOfDay(zone).toInstant().toEpochMilli(),
                zone, false, alarms::add)
            return ReminderPlan.scheduleSignature(input, today) to alarms.minOf { it.trigger }
        }
        val before = plan(fixed)
        val after = plan(course)
        assertEquals(overrideDate.atTime(7, 50).atZone(zone).toInstant().toEpochMilli(), before.second)
        assertEquals(overrideDate.atTime(8, 50).atZone(zone).toInstant().toEpochMilli(), after.second)
        assertNotEquals(before.first, after.first)
        assertEquals(after, plan(course.copy(note = "不影响提醒")))
    }

    @Test fun signaturesReactToDateRulesAndReferencedBells() {
        fun signature(value: TimetableCatalog) =
            ReminderPlan.scheduleSignature(state.copy(timetableCatalog = value), overrideDate)
        val original = signature(catalog)
        assertNotEquals(original, signature(catalog.copy(rules = catalog.rules.map {
            it.copy(endDate = baselineDate.toString())
        })))
        for (id in listOf(10L, 20L, 30L)) {
            assertNotEquals(original, signature(catalog.copy(times = catalog.times.map {
                if (it.schemeId == id) it.copy(endTime = it.endTime.replace(":45", ":40")) else it
            })))
        }
        assertEquals(original, signature(catalog.copy(times = catalog.times + PeriodSchemeTimeEntity(99, 1, "07:00", "07:45"))))
    }

    @Test fun examAndTodoRemindersScheduleIndependentlyEvenWhenClassRemindersDisabled() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java))
        val exam = lesson(10, "线性代数期末", baselineDate).copy(
            itemType = CourseItemType.EXAM,
            location = "逸夫楼 201",
            customStartTime = "09:00",
            customEndTime = "11:00",
        )
        val todoCustomLead = lesson(11, "提交实验报告", baselineDate).copy(
            itemType = CourseItemType.TODO,
            customStartTime = "14:00",
            customEndTime = "14:30",
            reminderEnabled = true,
            reminderLeadMinutes = 5,
        )
        val todoOnTime = lesson(12, "组会签到", baselineDate).copy(
            itemType = CourseItemType.TODO,
            customStartTime = "16:00",
            customEndTime = "16:30",
            reminderEnabled = true,
            reminderLeadMinutes = 0,
        )
        val todoMuted = lesson(13, "免打扰待办", baselineDate).copy(
            itemType = CourseItemType.TODO,
            customStartTime = "18:00",
            customEndTime = "18:30",
            reminderEnabled = false,
            reminderLeadMinutes = 15,
        )
        val regularClass = lesson(14, "普通课程", baselineDate)
        val mixedState = state.copy(
            config = state.config.copy(
                notificationsEnabled = false,
                notificationLeadMinutes = 10,
                notificationMode = NotificationMode.STANDARD,
            ),
            courses = listOf(exam, todoCustomLead, todoOnTime, todoMuted, regularClass),
        )
        val examPrefs = preferences.copy(
            tomorrowReminderEnabled = true,
            examReminderEnabled = true,
            examLeadMinutes = 45,
        )
        NotificationScheduler.scheduleToday(context, mixedState, examPrefs)
        val scheduledByName = alarm.scheduledAlarms.mapNotNull { entry ->
            val payload = NotificationScheduler.payloadFromIntent(shadowOf(entry.operation).savedIntent)
                ?: return@mapNotNull null
            payload.name to (entry.triggerAtTime to payload)
        }.toMap()

        val examStart = baselineDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val todoLeadStart = baselineDate.atTime(14, 0).atZone(zone).toInstant().toEpochMilli()
        val todoOnTimeStart = baselineDate.atTime(16, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals(examStart - 45 * 60_000L, scheduledByName["线性代数期末"]?.first)
        assertEquals(com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind.EXAM, scheduledByName["线性代数期末"]?.second?.kind)
        assertEquals(todoLeadStart - 5 * 60_000L, scheduledByName["提交实验报告"]?.first)
        assertEquals(com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind.TODO, scheduledByName["提交实验报告"]?.second?.kind)
        assertEquals(todoOnTimeStart, scheduledByName["组会签到"]?.first)
        assertTrue("muted todo should not schedule", "免打扰待办" !in scheduledByName)
        assertTrue("disabled class reminders should not schedule courses", "普通课程" !in scheduledByName)
        assertTrue("tomorrow class reminder should not fire when class reminders are off", scheduledByName.keys.none { it.startsWith("明天有") })

        val payloads = ReminderPlan.coursePayloadsForDate(mixedState, baselineDate, examPrefs, zone)
        assertEquals("线性代数期末", ReminderPlan.selectImmediateCoursePayload(payloads, examStart - 40 * 60_000L, 10)?.name)
        assertEquals(null, ReminderPlan.selectImmediateCoursePayload(payloads, todoLeadStart - 8 * 60_000L, 10))
        assertEquals("提交实验报告", ReminderPlan.selectImmediateCoursePayload(payloads, todoLeadStart - 5 * 60_000L, 10)?.name)
        assertEquals(null, ReminderPlan.selectImmediateCoursePayload(payloads, todoOnTimeStart - 60_000L, 10))
        assertEquals("组会签到", ReminderPlan.selectImmediateCoursePayload(payloads, todoOnTimeStart, 10)?.name)
    }

    private fun lesson(id: Long, name: String, date: LocalDate) = CourseEntity(
        id = id, name = name, teacher = null, location = null, weekday = date.dayOfWeek.value,
        periods = listOf(1), weeks = (1..4).toList(), weekParity = WeekParity.ALL, note = null,
    )
}
