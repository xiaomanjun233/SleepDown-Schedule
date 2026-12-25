package com.xiaomanjun.sleepdownschedule.domain.campus

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CampusExamAgendaTest {
    @Test fun schoolTermWinsAndOldDatesStayInAcademicOrder() {
        val records = listOf(
            "2025-09-02 09:00", "2026-01-08 10:00", "2026-06-15 13:00",
            "2026-09-02 14:00", "2026-09-02 08:00", "2026-10-01 12:00",
        ).map { time -> CampusRecord(time, fields = mapOf("time" to time)) } +
            CampusRecord("补考", details = listOf("学期：短学期", "考试时间：2026-08-15 09:00"))
        val agenda = CampusExamAgenda(CampusExamParser.toEntries("fixture", records), LocalDate.of(2026, 9, 2))
        assertEquals(listOf("短学期", "2025-2026-2", "2025-2026-1"), agenda.pastByTerm.keys.toList())
        assertEquals(listOf("2026-01-08", "2025-09-02"),
            agenda.pastByTerm.getValue("2025-2026-1").map { it.entry.date })
        assertEquals(listOf("08:00", "14:00", "12:00"), agenda.upcoming.map { it.entry.startTime })
        assertEquals(listOf(0, 0, 29), agenda.upcoming.map { it.daysLeft })
    }
}
