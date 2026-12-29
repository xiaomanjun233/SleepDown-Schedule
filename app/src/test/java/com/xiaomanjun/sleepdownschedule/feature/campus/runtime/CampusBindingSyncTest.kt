package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseStartTime
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import com.xiaomanjun.sleepdownschedule.feature.agent.loadAgentCampusSnapshot
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.PendingScheduleRefresh
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = CampusBindingSyncTest.TestApp::class)
class CampusBindingSyncTest {
    class TestApp : Application(), ScheduleDataOwner {
        override val database by lazy {
            Room.inMemoryDatabaseBuilder(this, AppDatabase::class.java).allowMainThreadQueries().build()
        }
        override val repository by lazy { ScheduleRepository(database) }
    }

    private val app get() = RuntimeEnvironment.getApplication() as TestApp
    private val packs = CampusPackRepository()
    private val store = CampusCredentialStore
    private val encrypt = store.encryptor
    private val decrypt = store.decryptor
    private val pack = "fixture"
    private val rows = listOf(
        CampusRecord("早场", fields = mapOf("time" to "2026-03-11 06:45-07:45")),
        CampusRecord("跨节", fields = mapOf("time" to "2026-03-12 07:30-09:00")),
    )

    @Before fun bind() {
        store.encryptor = { it }
        store.decryptor = { it }
        packs.loadDebugPack("""
            {"protocol_version":2,"id":"fixture","name":"Test","version":"1.0.0","fields":[],
             "capabilities":[{"id":"exams","kind":"records","request":{"url":"'https://example.invalid/'"},
             "rows":"body['rows']","rowTitle":"row","columns":[]}]}
        """.trimIndent())
        store.save(app, pack, mapOf("user" to "first"))
        packs.selectPack(app, pack)
    }

    @After fun close() {
        store.encryptor = encrypt
        store.decryptor = decrypt
        app.database.close()
    }

    @Test fun changedCredentialsAndSignOutInvalidateAllCapabilitiesAndLateResponses() {
        val first = store.bindingId(app, pack)
        CampusCacheStore.commitRecords(app, pack, first, "grades", 10L) {
            CampusCacheStore.saveGrades(app, pack, rows)
            CampusCacheStore.saveCredits(app, pack, rows)
            CampusCacheStore.saveExams(app, pack, CampusExamParser.toEntries(pack, rows))
        }
        store.save(app, pack, mapOf("user" to "first"))
        assertEquals(first, store.bindingId(app, pack))
        assertEquals(2, loadAgentCampusSnapshot(app).grades.size)
        store.save(app, pack, mapOf("user" to "second"))
        packs.selectPack(app, pack)
        val second = store.bindingId(app, pack)
        assertNotEquals(first, second)
        assertTrue(CampusCacheStore.loadMeta(app).capabilitySyncedAt.isEmpty())
        val clean = loadAgentCampusSnapshot(app)
        assertTrue(clean.grades.isEmpty() && clean.credits.isEmpty() && clean.exams.isEmpty())
        CampusCacheStore.saveGrades(app, pack, rows.take(1))
        assertThrows(IllegalStateException::class.java) {
            CampusCacheStore.commitRecords(app, pack, first, "grades", 20L) {
                CampusCacheStore.saveGrades(app, pack, rows)
            }
        }
        assertEquals(1, loadAgentCampusSnapshot(app).grades.size)
        packs.signOut(app, pack)
        assertTrue(CampusCacheStore.loadGrades(app).records.isEmpty())
        store.save(app, pack, mapOf("user" to "third"))
        packs.selectPack(app, pack)
        assertTrue(loadAgentCampusSnapshot(app).grades.isEmpty())
    }

    @Test fun legacyCacheHasNoVerifiedOwnerButUpgradeKeepsTheTimetableTarget() {
        val dir = CampusCacheStore.rootDir(app)
        dir.resolve("grades.json").writeText("""{"packId":"fixture","records":[{"title":"old"}]}""")
        dir.resolve("meta.json").writeText("""
            {"selectedPackId":"fixture","capabilitySyncedAt":{"grades":10},
             "update":{"targetScheduleId":7,"intervalHours":168,"lastTotal":9}}
        """.trimIndent())
        val meta = CampusCacheStore.loadMeta(app)
        assertTrue(CampusCacheStore.loadGrades(app).records.isEmpty())
        assertTrue(meta.capabilitySyncedAt.isEmpty())
        assertEquals(7, meta.update.targetScheduleId)
        assertEquals(168, meta.update.intervalHours)
        assertEquals(0, meta.update.lastTotal)
    }

    @Test fun switchingSchoolsInvalidatesAnOpenReviewWithoutWaitingForAnotherRead() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val snapshot = repo.activeSnapshot()
        val review = PendingScheduleRefresh.createForCampusPack(pack, store.bindingId(app, pack), "Test",
            snapshot, emptyList(), snapshot.config)
        AutoRefreshReviewStore.save(app, review)
        val observed = AutoRefreshReviewStore.observe(app)
        assertEquals(review.id, observed.value?.id)
        packs.clearSelection(app)
        AutoRefreshReviewStore.invalidateStaleBinding(app)
        assertNull(observed.value)
        assertThrows(IllegalArgumentException::class.java) { AutoRefreshReviewStore.save(app, review) }
        assertNull(AutoRefreshReviewStore.load(app))
    }

    @Test fun staleBindingCannotStageReviewOrClearExamsAndCachedReplaysCannotPrune() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        app.database.configDao().upsertConfig(repo.activeSnapshot().config.copy(
            autoCurrentWeek = true, termStartDate = "2026-03-02"))
        val binding = store.bindingId(app, pack)
        saveFetchedCampusExams(app, pack, binding, rows, 10L)
        val snapshot = repo.activeSnapshot()
        val entries = CampusCacheStore.loadExams(app).exams.take(1)
        CampusCacheStore.saveExams(app, pack, entries, 11L)
        autoSyncCampusExamsToSchedule(app, pack, entries)
        assertEquals(snapshot.courses, repo.activeSnapshot().courses)
        val history = CampusRecord("旧学期", fields = mapOf("time" to "2025-03-11 06:45-07:45"))
        assertEquals(1 to 0, saveFetchedCampusExams(app, pack, binding, listOf(history), 12L))
        assertEquals(snapshot.courses, repo.activeSnapshot().courses)
        val review = PendingScheduleRefresh.createForCampusPack(pack, binding, "Test",
            snapshot, emptyList(), snapshot.config)
        AutoRefreshReviewStore.save(app, review)
        assertEquals(review.id, AutoRefreshReviewStore.load(app)?.id)
        store.save(app, pack, mapOf("user" to "second"))
        assertNull(AutoRefreshReviewStore.load(app))
        assertThrows(IllegalArgumentException::class.java) { AutoRefreshReviewStore.save(app, review) }
        val late = runCatching { saveFetchedCampusExams(app, pack, binding, emptyList(), 30L) }
        assertTrue(late.exceptionOrNull() is IllegalStateException)
        assertTrue(CampusCacheStore.loadExams(app).exams.isEmpty())
        assertEquals(snapshot.courses, repo.activeSnapshot().courses)
    }

    @Test fun invalidSnapshotPreservesCacheAndRoomWhileConfirmedEmptyClearsOnlyThisPack() = runBlocking {
        val repository = app.repository
        repository.ensureDefaults()
        val config = repository.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val ordinary = CourseEntity(0L, "普通课", null, null, 1, listOf(1), listOf(1), WeekParity.ALL, null)
        val exam = ordinary.copy(name = "手工考试", itemType = CourseItemType.EXAM)
        app.database.courseDao().insertCourses(listOf(ordinary, exam,
            exam.copy(name = "其他学校", externalKey = "campus_exam:other:id")))
        val binding = store.bindingId(app, pack)
        assertEquals(2 to 2, saveFetchedCampusExams(app, pack, binding, rows, 10L))
        val saved = repository.activeSnapshot()
        val cache = CampusCacheStore.loadExams(app)
        fun time(date: String) = courseStartTime(coursesForDate(saved, LocalDate.parse(date)).single(), saved.periods)
        assertEquals(LocalTime.of(6, 45), time("2026-03-11"))
        assertEquals(LocalTime.of(7, 30), time("2026-03-12"))
        val switched = runCatching { saveFetchedCampusExams(app, pack, binding, emptyList(), 15L, config.id + 1) }
        assertTrue(switched.exceptionOrNull() is IllegalArgumentException)
        assertEquals(saved.courses, repository.activeSnapshot().courses)
        assertEquals(cache, CampusCacheStore.loadExams(app))
        val invalid = CampusRecord("待通知")
        for (input in listOf(rows.take(1) + invalid, listOf(invalid, invalid),
            listOf(CampusRecord("错误时间", fields = mapOf("time" to "2026-03-12 25:30-26:00"))))) {
            val result = runCatching { saveFetchedCampusExams(app, pack, binding, input, 20L) }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertEquals(saved.courses, repository.activeSnapshot().courses)
            assertEquals(cache, CampusCacheStore.loadExams(app))
            assertEquals(10L, CampusCacheStore.loadMeta(app).capabilitySyncedAt["exams"])
        }
        assertEquals(0 to 0, saveFetchedCampusExams(app, pack, binding, emptyList(), 30L))
        assertEquals(setOf("普通课", "手工考试", "其他学校"), repository.activeSnapshot().courses.map { it.name }.toSet())
        assertTrue(CampusCacheStore.loadExams(app).exams.isEmpty())
    }

    @Test fun agentRenameAcceptsExistingPostTermExamWithoutChangingItsWeeks() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val week = repo.activeSnapshot().config.totalWeeks + 1
        repo.addCourse(CourseEntity(0L, "期末", null, null, 1, listOf(1), listOf(week),
            WeekParity.ALL, null, itemType = CourseItemType.EXAM))
        val before = repo.snapshot()
        val (_, after) = repo.commitAgentSettingPlan(before, before.config, before.periods, null, "新名称", emptyList())
        assertEquals("新名称", after.schedules.single().name)
        assertEquals(before.courses, after.courses)
    }
}
