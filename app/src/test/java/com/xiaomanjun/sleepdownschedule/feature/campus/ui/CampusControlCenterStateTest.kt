package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.app.ui.home.page.buildHomeFrameKeySignature
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamAgenda
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExtension
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusLocalizedText
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceLink
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse
import com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshTerm
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.PendingScheduleRefresh
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CampusControlCenterStateTest {

    @Test
    fun `preview layoutKey and hasCampusServices reflect pack vs auto-refresh vs guest`() {
        val guest = CampusControlPreview()
        assertEquals("guest", guest.layoutKey)
        assertFalse(guest.autoRefreshOnly)
        assertFalse(guest.hasCampusServices)

        val autoRefreshOnly = CampusControlPreview(scheduleSchoolId = "sch-1")
        assertEquals("schedule:sch-1", autoRefreshOnly.layoutKey)
        assertTrue(autoRefreshOnly.autoRefreshOnly)
        assertFalse(autoRefreshOnly.hasCampusServices)

        val packUpdateOnly = CampusControlPreview(
            packId = "demo-pack",
            academic = listOf(CampusServiceId.Update),
        )
        assertEquals("pack:demo-pack", packUpdateOnly.layoutKey)
        assertFalse(packUpdateOnly.autoRefreshOnly)
        assertFalse(packUpdateOnly.hasCampusServices)

        val packWithAcademic = packUpdateOnly.copy(
            academic = listOf(CampusServiceId.Update, CampusServiceId.Exams),
        )
        assertTrue(packWithAcademic.hasCampusServices)
    }

    @Test
    fun `withExamAgenda updates upcoming count, next exam, daysLeft and attached records`() {
        val now = LocalDateTime.of(2026, 6, 1, 9, 0)
        val exams = listOf(
            CampusExamEntry(
                id = "past",
                title = "Old Quiz",
                date = "2026-05-28",
                startTime = "08:00",
                endTime = "10:00",
                location = "Room 101",
                seat = "12",
                note = "",
            ),
            CampusExamEntry(
                id = "next",
                title = "Linear Algebra",
                date = "2026-06-03",
                startTime = "14:00",
                endTime = "16:00",
                location = "Hall B",
                seat = "24",
                note = "",
            ),
            CampusExamEntry(
                id = "later",
                title = "Physics",
                date = "2026-06-10",
                startTime = "09:00",
                endTime = "11:00",
                location = "Hall C",
                seat = "31",
                note = "",
            ),
        )
        val initialAgenda = CampusExamAgenda(emptyList(), now)
        val records = CampusRecordsSnapshot(
            pack = null,
            configured = true,
            exams = exams,
            grades = emptyList(),
            gradeSummary = CampusCreditSummary(0.0, 0.0, 0, 0, 0),
            requirements = emptyList(),
            averageScore = null,
            weightedGpa = null,
            examAgenda = initialAgenda,
            extension = null,
        )
        val updatedAgenda = CampusExamAgenda(exams, now)
        val preview = CampusControlPreview(records = records, examCount = exams.size)
            .withExamAgenda(updatedAgenda)

        assertEquals(2, preview.upcomingExamCount)
        assertEquals("Linear Algebra", preview.nextExam?.title)
        assertEquals(2, preview.nextExamDaysLeft)
        assertEquals(updatedAgenda, preview.records?.examAgenda)

        val cleared = preview.withExamAgenda(CampusExamAgenda(emptyList(), now))
        assertEquals(0, cleared.upcomingExamCount)
        assertNull(cleared.nextExam)
        assertNull(cleared.nextExamDaysLeft)
    }

    @Test
    fun `pendingCampusReviewCount isolates campus pack reviews from legacy auto-refresh reviews`() {
        val termBefore = RefreshTerm(startDate = "2026-03-02", totalWeeks = 18)
        val termAfter = RefreshTerm(startDate = "2026-03-09", totalWeeks = 18)
        val packReview = PendingScheduleRefresh(
            scheduleId = 1,
            schoolId = "demo-pack",
            adapterId = "demo-pack",
            bindingId = "${PendingScheduleRefresh.CampusBindingPrefix}demo-pack:bind1",
            schoolName = "Demo University",
            before = emptyList<RefreshCourse>(),
            beforeOriginalTimes = emptyMap(),
            after = emptyList<RefreshCourse>(),
            beforeTerm = termBefore,
            afterTerm = termAfter,
            timingKey = "k",
        )
        val legacyReview = packReview.copy(bindingId = "legacy:1")

        assertEquals(1, pendingCampusReviewCount(packReview, packId = "demo-pack"))
        assertEquals(0, pendingCampusReviewCount(packReview, packId = "other-pack"))
        assertEquals(0, pendingCampusReviewCount(packReview, packId = null))

        assertEquals(1, pendingCampusReviewCount(legacyReview, packId = null))
        assertEquals(0, pendingCampusReviewCount(legacyReview, packId = "demo-pack"))
        assertEquals(0, pendingCampusReviewCount(null, packId = "demo-pack"))
    }

    @Test
    fun `availableCampusServices resolves guest, pack academic, extensions and assistant order`() {
        val guestServices = availableCampusServices(CampusControlPreview(), hasAssistantPage = false)
        assertEquals(listOf(CampusServiceId.Login, CampusServiceId.Update), guestServices)

        val autoRefreshServices = availableCampusServices(
            CampusControlPreview(scheduleSchoolId = "sch-1", schoolConfigured = true),
            hasAssistantPage = true,
        )
        assertEquals(
            listOf(CampusServiceId.Login, CampusServiceId.Update, CampusServiceId.Assistant),
            autoRefreshServices,
        )

        val extension = CampusExtension(
            version = "1",
            services = listOf(
                CampusServiceLink(
                    id = "electricity",
                    title = CampusLocalizedText(mapOf("zh" to "电费", "en" to "Electricity")),
                    url = null,
                ),
            ),
        )
        val records = CampusRecordsSnapshot(
            pack = null,
            configured = true,
            exams = emptyList(),
            grades = emptyList(),
            gradeSummary = CampusCreditSummary(0.0, 0.0, 0, 0, 0),
            requirements = emptyList(),
            averageScore = null,
            weightedGpa = null,
            examAgenda = CampusExamAgenda(emptyList(), LocalDateTime.of(2026, 6, 1, 9, 0)),
            extension = extension,
        )
        val packServices = availableCampusServices(
            CampusControlPreview(
                records = records,
                packId = "demo-pack",
                schoolConfigured = true,
                academic = listOf(CampusServiceId.Exams, CampusServiceId.Grades),
            ),
            hasAssistantPage = true,
        )
        assertEquals(
            listOf(
                CampusServiceId.Login,
                CampusServiceId.Exams,
                CampusServiceId.Grades,
                CampusServiceId.Utilities,
                CampusServiceId.Assistant,
            ),
            packServices,
        )
    }

    @Test
    fun `home frame key signature tracks dayCardHidden and editingCourseIds order-insensitively`() {
        val base = buildHomeFrameKeySignature(
            sessionIdentity = 42,
            windowSize = IntSize(1080, 2400),
            density = 3f,
            fontScale = 1f,
            contentWidth = 360.dp,
            parallelPhoneNavigation = true,
            captureRenderToken = 1,
            configHash = 10,
            coursesHash = 20,
            periodsHash = 30,
            wallpaperRenderKey = "wp",
            hasWallpaperSource = true,
            wallpaperRecordKeyHash = 99,
            courseColorSignatureHash = 77,
            homeMode = HomeMode.Week,
            displayWeek = 5,
            displayDate = LocalDate.of(2026, 4, 10),
            editingCourseId = null,
            editingCourseIds = setOf(3L, 1L),
            activeHomeAnchoredOverlay = null,
            addButtonHidden = false,
            overlapAnchorKey = null,
            rootMoving = false,
            modeMoving = false,
            dayCardHidden = false,
        )
        val reorderedEditing = buildHomeFrameKeySignature(
            sessionIdentity = 42,
            windowSize = IntSize(1080, 2400),
            density = 3f,
            fontScale = 1f,
            contentWidth = 360.dp,
            parallelPhoneNavigation = true,
            captureRenderToken = 1,
            configHash = 10,
            coursesHash = 20,
            periodsHash = 30,
            wallpaperRenderKey = "wp",
            hasWallpaperSource = true,
            wallpaperRecordKeyHash = 99,
            courseColorSignatureHash = 77,
            homeMode = HomeMode.Week,
            displayWeek = 5,
            displayDate = LocalDate.of(2026, 4, 10),
            editingCourseId = null,
            editingCourseIds = setOf(1L, 3L),
            activeHomeAnchoredOverlay = null,
            addButtonHidden = false,
            overlapAnchorKey = null,
            rootMoving = false,
            modeMoving = false,
            dayCardHidden = false,
        )
        val withDayCardHidden = buildHomeFrameKeySignature(
            sessionIdentity = 42,
            windowSize = IntSize(1080, 2400),
            density = 3f,
            fontScale = 1f,
            contentWidth = 360.dp,
            parallelPhoneNavigation = true,
            captureRenderToken = 1,
            configHash = 10,
            coursesHash = 20,
            periodsHash = 30,
            wallpaperRenderKey = "wp",
            hasWallpaperSource = true,
            wallpaperRecordKeyHash = 99,
            courseColorSignatureHash = 77,
            homeMode = HomeMode.Week,
            displayWeek = 5,
            displayDate = LocalDate.of(2026, 4, 10),
            editingCourseId = null,
            editingCourseIds = setOf(1L, 3L),
            activeHomeAnchoredOverlay = null,
            addButtonHidden = false,
            overlapAnchorKey = null,
            rootMoving = false,
            modeMoving = false,
            dayCardHidden = true,
        )

        assertEquals(base, reorderedEditing)
        assertNotEquals(base, withDayCardHidden)
        assertTrue(withDayCardHidden.endsWith("|day-card-hidden"))
    }
}
