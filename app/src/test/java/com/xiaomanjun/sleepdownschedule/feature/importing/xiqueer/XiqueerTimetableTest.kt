package com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer

import com.xiaomanjun.sleepdownschedule.model.AppState
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class XiqueerTimetableTest {
    @Test fun weeklyOccurrencesPreserveMakeUpLocationsAndDoNotRestoreCancelledClasses() {
        val assembler = XiqueerTimetable(JSONObject().put("zc", "02").put("qssj", "2026-09-10"), 4, 1)
        assembler.addWeek(1, week(1, course("A101")))
        assembler.addWeek(2, week(2))
        assembler.addWeek(3, week(3, course("A103")))
        assembler.addWeek(4, week(4, course("A101")))

        val draft = assembler.draft(AppState(), emptyList())
        assertEquals("2026-08-31", draft.config.termStartDate)
        assertEquals(4, draft.config.totalWeeks)
        assertEquals(mapOf("A101" to listOf(1, 4), "A103" to listOf(3)),
            draft.courses.associate { it.location to it.weeks })
        assertTrue(draft.courses.all { it.periods == listOf(1, 2, 4) && it.weekday == 3 })
    }

    @Test fun incompleteOrMislabelledWeekNeverProducesARefreshDraft() {
        val assembler = XiqueerTimetable(JSONObject(), 2, 1)
        assembler.addWeek(1, week(1, course("A101")))
        assertThrows(IllegalStateException::class.java) { assembler.addWeek(2, week(1)) }
        val incomplete = week(2).apply { remove("week7") }
        assertThrows(IllegalStateException::class.java) { assembler.addWeek(2, incomplete) }
        assertThrows(IllegalStateException::class.java) { assembler.draft(AppState(), emptyList()) }
    }

    @Test fun acceptsEncodedBellProfilesAndMatchesReferenceProtocol() {
        val bells = parseXiqueerBellTimes(
            """[{"jieci":"第1节","time":"8:10","shichang":"45"}]""", 7
        )
        assertEquals("08:10", bells.single().startTime)
        assertEquals("08:55", bells.single().endTime)
        assertEquals(7, bells.single().scheduleId)
        assertEquals(LocalDate.parse("2026-09-07"), xiqueerTermStart("2026-09-08", 1))
        assertEquals("3lx3wi3k3r9y30hl773qmjfj3ob2t62g7wp43t2b4b001xbw", xiqueerEncode("action=getAgent&xxmc=测试"))
        assertEquals("Aa7%40%2B%25%3D%u6C49%u1F642", xiqueerEscape("Aa7@+%=汉🙂"))
    }

    private fun week(number: Int, vararg courses: JSONObject): JSONObject = JSONObject()
        .put("zc", number.toString().padStart(2, '0'))
        .apply { (1..7).forEach { put("week$it", if (it == 3) JSONArray(courses.toList()) else JSONArray()) } }

    private fun course(room: String): JSONObject = JSONObject()
        .put("kcmc", "选修课")
        .put("rkjs", "任课教师")
        .put("skdd", room)
        .put("jcxx", "第1～2节、4节")
        .put("skzs", "1-4周")
}
