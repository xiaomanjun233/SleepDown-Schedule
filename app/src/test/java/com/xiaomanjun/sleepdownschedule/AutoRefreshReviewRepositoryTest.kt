package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.PendingScheduleRefresh
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleProfile
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.RefreshReviewDecision
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.decideRefreshReview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AutoRefreshReviewRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: ScheduleRepository
    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = ScheduleRepository(db)
        repository.ensureDefaults()
        repository.addCourse(CourseEntity(name = "数学", teacher = null, location = "101", weekday = 1,
            periods = listOf(1), weeks = listOf(1, 2), weekParity = WeekParity.ALL, note = "保留笔记",
            customColorArgb = 123))
    }
    @After fun close() { db.close() }
    private suspend fun review(): PendingScheduleRefresh {
        val state = repository.scheduleSnapshot(1)
        val original = db.courseDao().getCourses(1).single()
        return PendingScheduleRefresh.create(AutoRefreshScheduleProfile("test", "学校", "a", "入口", 1),
            state, listOf(original.copy(id = 0, location = "202")), state.config.copy(totalWeeks = 18))
    }

    @Test fun refreshTargetsIncludeInactiveSchedulesMissingFromTheHomeSnapshot() = runBlocking {
        val target = repository.createSchedule("下学期")

        assertTrue(repository.state.first().schedules.isEmpty())
        assertEquals(listOf(1, target), repository.scheduleProfiles.first().map { it.id })
        assertEquals("下学期", repository.scheduleProfiles.first().single { it.id == target }.name)

        repository.deleteSchedule(target)

        assertEquals(listOf(1), repository.scheduleProfiles.first().map { it.id })
    }

    @Test fun pendingRoundTripDoesNotWriteAndReviewKeepsCourseId() = runBlocking {
        val before = db.courseDao().getCourses(1)
        val pending = Json.decodeFromString<PendingScheduleRefresh>(Json.encodeToString(review()))
        assertEquals(before, db.courseDao().getCourses(1))
        repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
            mergeReviewedRefresh(pending.before, pending.differences, setOf(0)), null, pending.id)
        val current = db.courseDao().getCourses(1).single()
        assertEquals(before.single().id, current.id)
        assertEquals("202", current.location)
        assertEquals(before.single().note, current.note)
        assertEquals(before.single().customColorArgb, current.customColorArgb)
        assertEquals(pending.beforeTerm.totalWeeks, db.configDao().getConfig(1)!!.totalWeeks)
    }

    @Test fun acceptingTheLastWeekDoesNotDuplicateTheLessonOrRewriteEarlierWeeks() = runBlocking {
        val regular = db.courseDao().getCourses(1).single().copy(weeks = (1..13).toList(), periods = listOf(1, 2, 3),
            originalPeriodTimes = null)
        db.courseDao().updateCourse(regular)
        repository.addCourse(regular.copy(id = 0, weeks = listOf(14), periods = listOf(1), customColorArgb = 321))
        val state = repository.scheduleSnapshot(1)
        val shortId = state.courses.single { it.weeks == listOf(14) }.id
        val remote = captureOriginalPeriodTimes(regular.copy(id = 0, weeks = (1..14).toList()), state.periods)
        val profile = AutoRefreshScheduleProfile("test", "学校", "a", "入口", 1)
        val pending = PendingScheduleRefresh.create(profile, state, listOf(remote), state.config)
        assertEquals(1, pending.count)
        val selection = mergeReviewedRefresh(pending.before, pending.differences, setOf(0))
        repository.applyReviewedRefresh(1, pending.before, pending.timingKey, selection, null, pending.id)
        val saved = db.courseDao().getCourses(1)
        assertEquals(regular, saved.single { it.id == regular.id })
        val last = saved.single { 14 in it.weeks }
        assertEquals(shortId, last.id)
        assertEquals(321L, last.customColorArgb)
        assertEquals(regular.periods, last.periods)
        assertEquals(0, pending.rebase(repository.scheduleSnapshot(1)).count)
    }

    @Test fun retryAfterCommitOnlyCompletesBookkeeping() = runBlocking {
        val pending = review()
        val selection = mergeReviewedRefresh(pending.before, pending.differences, setOf(0))
        assertTrue(repository.applyReviewedRefresh(1, pending.before, pending.timingKey, selection, null, pending.id))
        val stored = db.courseDao().getCourses(1).single()
        repository.updateCourse(stored, stored.copy(note = "核对后的修改"))
        assertFalse(repository.applyReviewedRefresh(1, pending.before, pending.timingKey, selection, null, pending.id))
        assertEquals("核对后的修改", db.courseDao().getCourses(1).single().note)
    }

    @Test fun staleReviewCannotOverwriteNewEditsOrPartiallyUpdateTerm() = runBlocking {
        val pending = review()
        val original = db.courseDao().getCourses(1).single()
        val edited = original.copy(note = "核对期间新笔记")
        repository.updateCourse(original, edited)
        val result = runCatching {
            repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
                mergeReviewedRefresh(pending.before, pending.differences, setOf(0)), pending.afterTerm, pending.id)
        }
        assertTrue(result.exceptionOrNull() is ScheduleRefreshStaleException)
        assertEquals("核对期间新笔记", db.courseDao().getCourses(1).single().note)
        assertEquals("101", db.courseDao().getCourses(1).single().location)
        assertEquals(pending.beforeTerm.totalWeeks, db.configDao().getConfig(1)!!.totalWeeks)
    }

    @Test fun acceptingTermDoesNotReplaceCoursesOrAppearance() = runBlocking {
        val pending = review()
        val before = db.courseDao().getCourses(1)
        val config = db.configDao().getConfig(1)!!
        db.configDao().upsertConfig(config.copy(cardAlpha = 0.55f))
        repository.applyReviewedRefresh(1, pending.before, pending.timingKey, pending.before, pending.afterTerm, pending.id)
        assertEquals(before, db.courseDao().getCourses(1))
        assertEquals(18, db.configDao().getConfig(1)!!.totalWeeks)
        assertEquals(0.55f, db.configDao().getConfig(1)!!.cardAlpha)
    }

    @Test fun invalidIncomingTimeCannotReplaceCoursesOrConsumeTheReview() = runBlocking {
        val pending = review()
        val original = db.courseDao().getCourses(1)
        val invalid = pending.after.single().copy(periods = listOf(99), originalTimes = null)
        val failure = runCatching {
            repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
                listOf(invalid), pending.afterTerm, pending.id)
        }
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        assertEquals(original, db.courseDao().getCourses(1))
        assertEquals(pending.beforeTerm.totalWeeks, db.configDao().getConfig(1)!!.totalWeeks)

        val valid = invalid.copy(periods = emptyList(), start = "10:30", end = "11:20")
        assertTrue(repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
            listOf(valid), pending.afterTerm, pending.id))
        assertEquals("11:20", db.courseDao().getCourses(1).single().customEndTime)
    }

    @Test fun reviewingATermDoesNotRevalidateUnchangedLegacyCourses() = runBlocking {
        val legacy = db.courseDao().getCourses(1).single().copy(periods = listOf(99), originalPeriodTimes = null)
        db.courseDao().updateCourse(legacy)
        val pending = review()
        assertTrue(repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
            pending.before, pending.afterTerm, pending.id))
        assertEquals(legacy, db.courseDao().getCourses(1).single())
    }

    @Test fun conflictingChangesToOneStoredRowCannotSilentlyReplaceEachOther() = runBlocking {
        val pending = review()
        val row = pending.before.single()
        val duplicate = listOf(row.copy(location = "201"), row.copy(location = "202"))
        val failure = runCatching {
            repository.applyReviewedRefresh(1, pending.before, pending.timingKey, duplicate, null, pending.id)
        }
        assertTrue(failure.exceptionOrNull() is IllegalArgumentException)
        assertEquals("101", db.courseDao().getCourses(1).single().location)
    }

    @Test fun legacyMissingClockDoesNotProduceAFalseDifference() = runBlocking {
        val legacy = db.courseDao().getCourses(1).single().copy(originalPeriodTimes = null)
        db.courseDao().updateCourse(legacy)
        val state = repository.scheduleSnapshot(1)
        val incoming = captureOriginalPeriodTimes(legacy.copy(id = 0), state.periods)
        val pending = PendingScheduleRefresh.create(AutoRefreshScheduleProfile("test", "学校", "a", "入口", 1),
            state, listOf(incoming), state.config)
        assertEquals(0, pending.count)
        assertNull(pending.before.single().originalTimes)
    }

    @Test fun rebaseKeepsIncomingDraftAndRechecksCurrentStoredContents() = runBlocking {
        val pending = review()
        db.courseDao().getCourses(1).single().let { repository.updateCourse(it, it.copy(location = "303")) }
        val rebased = pending.rebase(repository.scheduleSnapshot(1))
        assertNotEquals(pending.id, rebased.id)
        assertEquals(pending.after, rebased.after)
        assertEquals("303", rebased.differences.single().before!!.location)
        assertEquals("202", rebased.differences.single().after!!.location)
    }

    @Test fun freshChecksKeepAnEqualReviewAndReplaceAnOutdatedOne() = runBlocking {
        val pending = review()
        val noChanges = pending.copy(after = pending.before, afterTerm = pending.beforeTerm)
        val later = pending.copy(after = pending.after.map { it.copy(location = "303") })
        assertEquals(RefreshReviewDecision.Keep, decideRefreshReview(pending, pending.copy(id = "new"), false, false))
        assertEquals(RefreshReviewDecision.Replace, decideRefreshReview(pending, later, false, false))
        assertEquals(RefreshReviewDecision.Clear, decideRefreshReview(pending, noChanges, false, false))
        assertEquals(RefreshReviewDecision.Clear, decideRefreshReview(null, pending, false, true))
        assertEquals(RefreshReviewDecision.Replace, decideRefreshReview(null, pending, true, true))
        val newAccount = AutoRefreshScheduleProfile("test", "学校", "a", "入口", 1, bindingId = "new")
        assertFalse(pending.belongsTo(newAccount))
    }

    @Test fun mixedReviewAppliesOnlySelectedAdditionAndRemovalAndKeepsLocalEdit() = runBlocking {
        repository.addCourse(db.courseDao().getCourses(1).single().copy(id = 0, name = "物理", weekday = 2))
        val state = repository.scheduleSnapshot(1)
        val math = state.courses.single { it.name == "数学" }
        val incoming = listOf(math.copy(id = 0, location = "202"), math.copy(id = 0, name = "英语", weekday = 3))
        val pending = PendingScheduleRefresh.create(AutoRefreshScheduleProfile("test", "学校", "a", "入口", 1),
            state, incoming, state.config)
        val selected = pending.differences.indices.filter { index ->
            pending.differences[index].let { it.before?.name == "物理" || it.after?.name == "英语" }
        }.toSet()
        assertEquals(3, pending.differences.size)
        assertEquals(state.courses.map { it.originalArrangement() }.sortedBy { it.id },
            db.courseDao().getCourses(1).sortedBy { it.id })
        repository.applyReviewedRefresh(1, pending.before, pending.timingKey,
            mergeReviewedRefresh(pending.before, pending.differences, selected), null, pending.id)
        val result = db.courseDao().getCourses(1)
        assertEquals(setOf("数学", "英语"), result.map { it.name }.toSet())
        assertEquals(math.originalArrangement(), result.single { it.name == "数学" })
        assertEquals("101", result.single { it.name == "数学" }.location)
        assertTrue(result.single { it.name == "英语" }.id != 0L)
    }
}
