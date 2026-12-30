package com.xiaomanjun.sleepdownschedule.domain.importing

import kotlinx.serialization.Serializable

@Serializable
data class ShiguangCoursePayload(
    val id: String? = null,
    val name: String,
    val teacher: String,
    val position: String,
    val day: Int,
    val startSection: Int? = null,
    val endSection: Int? = null,
    val weeks: List<Int>,
    val isCustomTime: Boolean = false,
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val color: Int? = null,
    val remark: String? = null,
    val customPeriodTimes: String? = null,
    val credit: Float? = null,
    val sleepdown: NativeCourseTimingJson? = null
)

@Serializable
data class ShiguangCourseConfigPayload(
    val semesterStartDate: String? = null,
    val semesterTotalWeeks: Int = 20,
    val defaultClassDuration: Int = 45,
    val defaultBreakDuration: Int = 10,
    val firstDayOfWeek: Int = 1
)

@Serializable
data class ShiguangTimeSlotPayload(
    val number: Int,
    val startTime: String,
    val endTime: String,
    val alias: String? = null
)

@Serializable data class CanonicalScheduleDocument(
    val courses: List<ShiguangCoursePayload>, val timeSlots: List<ShiguangTimeSlotPayload>? = emptyList(),
    val config: ShiguangCourseConfigPayload? = null, val comboSchedule: ComboScheduleJson? = null,
    val sleepdown: NativeScheduleExtension? = null
)
@Serializable data class ComboScheduleJson(val name: String? = null, val publicSchedules: List<PublicScheduleJson> = emptyList())
@Serializable data class PublicScheduleJson(val name: String, val startDate: String, val endDate: String,
    val defaultClassDuration: Int = 45, val defaultBreakDuration: Int = 10, val timeSlots: List<ShiguangTimeSlotPayload>)
@Serializable data class NativeScheduleExtension(
    val version: Int = 1,
    val timetables: List<NativeTimetableJson> = emptyList(),
    val adjustments: List<NativeScheduleAdjustmentJson> = emptyList(),
)
@Serializable data class NativeScheduleAdjustmentJson(
    val date: String,
    val sourceDate: String? = null,
    val label: String = "",
)
@Serializable data class NativeTimetableJson(val id: String, val name: String, val timeSlots: List<ShiguangTimeSlotPayload>)
@Serializable data class NativeLessonJson(val number: Int, val startTime: String, val endTime: String)
@Serializable data class NativeCourseTimingJson(
    val groupId: String, val mode: String, val periods: List<Int>, val timetableId: String? = null,
    val startTime: String? = null, val endTime: String? = null, val lessonTimes: List<NativeLessonJson> = emptyList(),
    val sourcePeriodTimes: String? = null, val colorArgb: Long? = null,
    val itemType: String? = null, val eventDate: String? = null,
    val reminderEnabled: Boolean? = null, val reminderLeadMinutes: Int? = null,
)
