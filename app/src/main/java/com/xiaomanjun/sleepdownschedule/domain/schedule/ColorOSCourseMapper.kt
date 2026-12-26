package com.xiaomanjun.sleepdownschedule.domain.schedule

import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class ColorOSCourseExport(
    val json: String,
    val exportedCount: Int,
    val skippedCount: Int
)

internal object ColorOSCourseMapper {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun export(
        date: LocalDate,
        state: AppState,
        zoneId: ZoneId = ZoneId.systemDefault(),
        colorForCourse: (CourseEntity) -> Int = { course ->
            (course.customColorArgb ?: state.config.cardColorArgb).toInt()
        },
        nowMillis: Long = Long.MIN_VALUE,
        includeExams: Boolean = true,
        includeTodos: Boolean = true
    ): ColorOSCourseExport {
        val exported = mutableListOf<ExportedCourse>()
        var skippedCount = 0
        projectedCoursesForDate(state, date).forEach { course ->
            when (course.itemType) {
                CourseItemType.EXAM -> if (!includeExams) return@forEach
                CourseItemType.TODO -> if (!includeTodos || !course.reminderEnabled) return@forEach
                CourseItemType.COURSE -> Unit
            }
            if (course.isHiddenByPeriodAlignment()) {
                skippedCount++
                return@forEach
            }
            val sessions = exportSessions(course, state.periods, colorForCourse(course))
            if (sessions.isEmpty()) {
                skippedCount++
            } else {
                exported += sessions
            }
        }
        val ordered = exported.filter { date.atTime(it.endTime).atZone(zoneId).toInstant().toEpochMilli() > nowMillis }
            .sortedWith(compareBy<ExportedCourse> { it.startTime }.thenBy { it.id })
        val json = buildJsonArray {
            ordered.forEach { course ->
                add(buildJsonObject {
                    put("id", course.id)
                    put("courseName", course.courseName)
                    put("room", course.room)
                    put("teacher", course.teacher)
                    put("startTime", course.startTime.format(timeFormatter))
                    put("endTime", course.endTime.format(timeFormatter))
                    put("color", course.color)
                    put("extra", "")
                    put("startTimestamp", date.atTime(course.startTime).atZone(zoneId).toEpochSecond())
                    put("endTimestamp", date.atTime(course.endTime).atZone(zoneId).toEpochSecond())
                })
            }
        }.toString()
        return ColorOSCourseExport(json, ordered.size, skippedCount)
    }

    private fun exportSessions(
        course: CourseEntity,
        periodDefinitions: List<PeriodEntity>,
        color: Int
    ): List<ExportedCourse> {
        return courseReminderSessions(course, periodDefinitions).mapNotNull { session ->
            // Each fragment retains the full source course. Its own first lesson identifies it
            // even when earlier lessons disappear or two exact times share a display row.
            val times = courseTimeSegments(session, periodDefinitions)
            val first = times.minByOrNull { it.start } ?: return@mapNotNull null
            exportedCourse(session, first.index, first.start, times.maxOf { it.end }, color)
        }
    }

    private fun exportedCourse(
        course: CourseEntity,
        groupStart: Int,
        startTime: LocalTime,
        endTime: LocalTime,
        color: Int
    ) = ExportedCourse(
        id = stableCourseId(course.id, groupStart),
        courseName = course.name,
        room = course.location.orEmpty(),
        teacher = course.teacher.orEmpty(),
        startTime = startTime,
        endTime = endTime,
        color = "#%08x".format(color.toLong() and 0xFFFF_FFFFL)
    )

    private fun stableCourseId(courseId: Long, groupStart: Int): Long = runCatching {
        Math.addExact(Math.multiplyExact(courseId, 1_000L), groupStart.toLong())
    }.getOrElse {
        courseId xor (groupStart.toLong() shl 32)
    }

    private data class ExportedCourse(
        val id: Long,
        val courseName: String,
        val room: String,
        val teacher: String,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val color: String
    )

}
