package com.xiaomanjun.sleepdownschedule.model

import java.time.LocalTime

/** Pure timetable value types shared between `:schedule-domain` and `:app`. */
enum class WeekParity { ALL, ODD, EVEN }

enum class ScheduleTermState { MANUAL, UPCOMING, ACTIVE, ENDED, INVALID }

/** A course clock value shared by saved courses and domain projections. */
data class CoursePeriodTime(val index: Int, val start: LocalTime, val end: LocalTime)
