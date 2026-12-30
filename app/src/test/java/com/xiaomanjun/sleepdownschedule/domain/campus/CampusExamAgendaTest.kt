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
        val agenda = CampusExamAgenda(CampusExamParser.toEntries("fixture", records), LocalDate.of(2026, 9, 2).atStartOfDay())
        assertEquals(listOf("短学期", "2025-2026-2", "2025-2026-1"), agenda.pastByTerm.keys.toList())
        assertEquals(listOf("2026-01-08", "2025-09-02"),
            agenda.pastByTerm.getValue("2025-2026-1").map { it.entry.date })
        assertEquals(listOf("08:00", "14:00", "12:00"), agenda.upcoming.map { it.entry.startTime })
        assertEquals(listOf(0, 0, 29), agenda.upcoming.map { it.daysLeft })
    }

    @Test fun atTheEndMinuteOnlyTheFinishedExamMovesToHistory() {
        val date = LocalDate.of(2026, 12, 29)
        val exams = CampusExamParser.toEntries("fixture", listOf(
            CampusRecord("上午", fields = mapOf("time" to "$date 09:00-11:07")),
            CampusRecord("下午", fields = mapOf("time" to "$date 14:00-16:00")),
        ))
        val before = CampusExamAgenda(exams, date.atTime(11, 6, 59))
        assertEquals(2, before.upcoming.size)
        assertEquals(false, before.isCurrentAt(date.atTime(11, 7)))
        val atEnd = CampusExamAgenda(exams, date.atTime(11, 7))
        assertEquals(listOf("下午"), atEnd.upcoming.map { it.entry.title })
        val finished = atEnd.pastByTerm.values.single().single()
        assertEquals("上午", finished.entry.title)
        assertEquals(true, finished.finished)
        assertEquals(0, finished.daysLeft)
        assertEquals(false, atEnd.isCurrentAt(date.atTime(11, 6)))
        assertEquals(true, atEnd.isCurrentAt(date.atTime(15, 59)))
        assertEquals(false, atEnd.isCurrentAt(date.atTime(16, 0)))
        val after = CampusExamAgenda(exams, date.atTime(16, 0))
        assertEquals(emptyList<CampusDatedExam>(), after.upcoming)
        assertEquals(false, after.isCurrentAt(date.plusDays(1).atStartOfDay()))
    }

    @Test fun unusableEndDoesNotFinishAnExamPrematurely() {
        val date = LocalDate.of(2026, 12, 29)
        val exam = CampusExamEntry("1", "补考", date.toString(), "12:00", "", "", "", "")
        assertEquals(1, CampusExamAgenda(listOf(exam), date.atTime(23, 59)).upcoming.size)
        assertEquals(0, CampusExamAgenda(listOf(exam), date.plusDays(1).atStartOfDay()).upcoming.size)
    }

    @Test fun explicitlyUnscheduledExamsKeepDisplayEntriesWhileInvalidTimesStillFail() {
        val records = listOf(
            CampusRecord("内科学", fields = mapOf("note" to "2027-01-10 时间未安排")),
            CampusRecord("外科学", fields = mapOf("note" to "时间未安排")),
            CampusRecord("生理学", fields = mapOf("time" to "暂未安排")),
            CampusRecord("病理学", fields = mapOf("time" to "2027-01-12 时间待定")),
            CampusRecord("已安排", fields = mapOf("time" to "2027-01-05 09:00-11:00")),
            CampusRecord("仅日期", fields = mapOf("time" to "2027-01-15")),
        )
        val entries = CampusExamParser.toEntries("ahmu", records)
        assertEquals(6, entries.size)
        val byTitle = entries.associateBy { it.title }
        assertEquals("2027-01-10", byTitle.getValue("内科学").date)
        assertEquals("", byTitle.getValue("内科学").startTime)
        assertEquals("", byTitle.getValue("内科学").endTime)
        assertEquals("", byTitle.getValue("外科学").date)
        assertEquals("", byTitle.getValue("生理学").date)
        assertEquals("2027-01-12", byTitle.getValue("病理学").date)
        assertEquals("2027-01-15", byTitle.getValue("仅日期").date)

        val agenda = CampusExamAgenda(entries, LocalDate.of(2027, 1, 1).atStartOfDay())
        assertEquals(
            listOf("已安排", "内科学", "病理学", "仅日期"),
            agenda.upcoming.take(4).map { it.entry.title },
        )
        assertEquals(setOf("外科学", "生理学"), agenda.upcoming.drop(4).map { it.entry.title }.toSet())

        for (bad in listOf(
            CampusRecord("待通知"),
            CampusRecord("非法时刻", fields = mapOf("time" to "2027-01-10 25:30-26:00")),
            CampusRecord("非法文本", fields = mapOf("time" to "2027-01-10 abc")),
        )) {
            assertEquals(true, runCatching { CampusExamParser.toEntries("ahmu", listOf(bad)) }.isFailure)
        }
    }
}
