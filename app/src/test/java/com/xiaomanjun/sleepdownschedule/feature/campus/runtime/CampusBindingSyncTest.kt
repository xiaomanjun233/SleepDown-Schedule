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
        resetCampusExamSyncStateForTest()
        AutoRefreshReviewStore.clear(app)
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
        resetCampusExamSyncStateForTest()
        AutoRefreshReviewStore.clear(app)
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

    @Test fun switchingAccountInSamePackWithEmptyExamsPreservesPreviousAccountLegacyAndManualExams() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val manual = CourseEntity(
            0L, "手工考试", null, null, 1, listOf(1), listOf(1),
            WeekParity.ALL, null, itemType = CourseItemType.EXAM,
        )
        val legacy = manual.copy(name = "历史同步考试", externalKey = "campus_exam:$pack:legacy_exam_1")
        app.database.courseDao().insertCourses(listOf(manual, legacy))

        val bindingA = store.bindingId(app, pack)
        assertEquals(2 to 2, saveFetchedCampusExams(app, pack, bindingA, rows, 10L))

        // Switch to account B under the same campus pack and same active schedule.
        store.save(app, pack, mapOf("user" to "second"))
        packs.selectPack(app, pack)
        val bindingB = store.bindingId(app, pack)
        assertNotEquals(bindingA, bindingB)

        // Account B has no exams: A's synced exams, legacy exams, and manual exams must all remain.
        assertEquals(0 to 0, saveFetchedCampusExams(app, pack, bindingB, emptyList(), 20L))
        assertEquals(
            setOf("手工考试", "历史同步考试", "早场", "跨节"),
            repo.activeSnapshot().courses.map { it.name }.toSet(),
        )

        // Account B later syncs its own exam and then clears it: only B's exam is removed.
        val examB = CampusRecord("B的考试", fields = mapOf("time" to "2026-03-13 14:00-16:00"))
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, bindingB, listOf(examB), 30L))
        assertEquals(
            setOf("手工考试", "历史同步考试", "早场", "跨节", "B的考试"),
            repo.activeSnapshot().courses.map { it.name }.toSet(),
        )
        assertEquals(0 to 0, saveFetchedCampusExams(app, pack, bindingB, emptyList(), 40L))
        assertEquals(
            setOf("手工考试", "历史同步考试", "早场", "跨节"),
            repo.activeSnapshot().courses.map { it.name }.toSet(),
        )
    }

    @Test fun copyingSyncedExamClearsExternalKeySoSubsequentExamSyncKeepsManualCopyIndependent() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val binding = store.bindingId(app, pack)
        assertEquals(2 to 2, saveFetchedCampusExams(app, pack, binding, rows, 10L))

        val syncedExam = repo.activeSnapshot().courses.first { it.name == "早场" }
        assertNotNull(syncedExam.externalKey)

        // Copy the synced exam to another slot through copyCourses.
        repo.copyCourses(listOf(syncedExam.copy(weekday = 5, customStartTime = "14:00", customEndTime = "15:00", periods = listOf(5))))
        val afterCopy = repo.activeSnapshot().courses.filter { it.name == "早场" }
        assertEquals(2, afterCopy.size)
        val manualCopy = afterCopy.single { it.weekday == 5 }
        assertNull(manualCopy.externalKey)

        // Updating and then cancelling the original synced exam must not touch the manual copy.
        val updatedRow = CampusRecord("早场", fields = mapOf("time" to "2026-03-11 08:00-09:00", "location" to "新教室"))
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, binding, listOf(updatedRow), 20L))
        assertTrue(repo.activeSnapshot().courses.any { it.id == manualCopy.id && it.weekday == 5 && it.externalKey == null })

        assertEquals(0 to 0, saveFetchedCampusExams(app, pack, binding, emptyList(), 30L))
        val remaining = repo.activeSnapshot().courses
        assertEquals(1, remaining.size)
        assertEquals(manualCopy.id, remaining.single().id)
        assertNull(remaining.single().externalKey)
    }

    @Test fun partialCampusTimetableReviewBlocksDeletionAndWeekShorteningAtPreviewAndCommit(): Unit = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(totalWeeks = 18)
        app.database.configDao().upsertConfig(config)
        val courseA = CourseEntity(0L, "高数", "王老师", "101", 1, listOf(1, 2), listOf(1, 2, 3, 4), WeekParity.ALL, null)
        val courseB = CourseEntity(0L, "英语", "李老师", "202", 2, listOf(3, 4), listOf(1, 2, 3), WeekParity.ALL, null)
        app.database.courseDao().insertCourses(listOf(courseA, courseB))

        val before = repo.activeSnapshot()
        val partialIncoming = listOf(courseA.copy(id = 0L, location = "303", weeks = listOf(1, 2)))
        val review = PendingScheduleRefresh.createForCampusPack(
            packId = pack,
            bindingId = store.bindingId(app, pack),
            schoolName = "Test",
            state = before,
            courses = partialIncoming,
            config = before.config.copy(totalWeeks = 16),
            skippedCourseCount = 1,
        )
        assertTrue(review.isPartialParse)
        assertEquals(18, review.effectiveAfterTerm.totalWeeks)
        assertFalse(review.termChanged)
        assertEquals(1, review.differences.size)
        assertEquals("高数", review.differences.single().after?.name)
        assertEquals(listOf(1, 2, 3, 4), review.differences.single().after?.weeks)

        val merged = com.xiaomanjun.sleepdownschedule.domain.schedule.mergeReviewedRefresh(
            review.before, review.differences, review.differences.indices.toSet(), allowRemovals = false,
        )
        assertTrue(
            repo.applyReviewedRefresh(
                scheduleId = review.scheduleId,
                before = review.before,
                timingKey = review.timingKey,
                selected = merged,
                term = null,
                reviewId = review.id,
                allowRemovals = false,
            )
        )
        val after = repo.activeSnapshot()
        assertEquals(2, after.courses.size)
        assertEquals("303", after.courses.single { it.name == "高数" }.location)
        assertEquals(listOf(1, 2, 3, 4), after.courses.single { it.name == "高数" }.weeks)
        assertEquals("202", after.courses.single { it.name == "英语" }.location)

        // Repository also rejects direct commit attempting deletion when allowRemovals = false.
        val afterRefresh = after.courses.map(com.xiaomanjun.sleepdownschedule.domain.schedule.RefreshCourse::from)
        val timingKey = com.xiaomanjun.sleepdownschedule.domain.schedule.refreshTimingKey(
            after.config, after.periods, after.timetableCatalog,
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repo.applyReviewedRefresh(
                    scheduleId = after.config.id,
                    before = afterRefresh,
                    timingKey = timingKey,
                    selected = afterRefresh.filter { it.name == "高数" },
                    term = null,
                    reviewId = "reject-delete",
                    allowRemovals = false,
                )
            }
        }
        Unit
    }

    @Test fun examRoomOrSeatChangeKeepsIdentityAndLocalColorAndReminder() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val binding = store.bindingId(app, pack)

        val initial = listOf(
            CampusRecord("高数", fields = mapOf("time" to "2026-03-11 09:00-11:00", "location" to "A101", "seat" to "1")),
        )
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, binding, initial, 100L))
        val firstRow = repo.activeSnapshot().courses.single()
        val customized = firstRow.copy(customColorArgb = 0xFF336699, reminderEnabled = false, reminderLeadMinutes = 45)
        app.database.courseDao().updateCourse(customized)

        // Room and seat change: parser must keep the same stable ID and preserve local settings.
        val updatedSeat = listOf(
            CampusRecord("高数", fields = mapOf("time" to "2026-03-11 09:00-11:00", "location" to "B202", "seat" to "2")),
        )
        assertEquals(CampusExamParser.toEntries(pack, initial).single().id, CampusExamParser.toEntries(pack, updatedSeat).single().id)
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, binding, updatedSeat, 200L))
        val afterSeat = repo.activeSnapshot().courses.single()
        assertEquals(firstRow.id, afterSeat.id)
        assertEquals("B202 · 2座", afterSeat.location)
        assertEquals(0xFF336699L, afterSeat.customColorArgb)
        assertFalse(afterSeat.reminderEnabled)
        assertEquals(45, afterSeat.reminderLeadMinutes)

        // Even if the unique exam's date/time also moves within the same account/schedule, identity & color stay intact.
        val movedTime = listOf(
            CampusRecord("高数", fields = mapOf("time" to "2026-03-12 14:00-16:00", "location" to "C303", "seat" to "9")),
        )
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, binding, movedTime, 300L))
        val afterMove = repo.activeSnapshot().courses.single()
        assertEquals(firstRow.id, afterMove.id)
        assertEquals("C303 · 9座", afterMove.location)
        assertEquals(0xFF336699L, afterMove.customColorArgb)
    }

    @Test fun staleConcurrentExamFetchCannotOverwriteNewerCommittedRefresh() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val binding = store.bindingId(app, pack)

        // Background request starts first (token 1), manual request starts second (token 2) and commits first.
        val olderToken = beginCampusExamFetch()
        val newerToken = beginCampusExamFetch()
        val newerRows = listOf(
            CampusRecord("新考试", fields = mapOf("time" to "2026-03-11 09:00-11:00")),
        )
        assertEquals(1 to 1, saveFetchedCampusExams(app, pack, binding, newerRows, 200L, config.id, requestToken = newerToken))
        assertEquals(listOf("新考试"), repo.activeSnapshot().courses.map { it.name })

        // Older snapshot arrives later (empty or old rows) with a larger wall timestamp: must be ignored.
        val staleResult = saveFetchedCampusExams(app, pack, binding, emptyList(), 300L, config.id, requestToken = olderToken)
        assertEquals(0 to 0, staleResult)
        assertEquals(listOf("新考试"), repo.activeSnapshot().courses.map { it.name })
        assertEquals(listOf("新考试"), CampusCacheStore.loadExams(app).exams.map { it.title })
    }

    @Test fun staleExamCacheReplayCannotReinsertCancelledExamAfterRoomCommit() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val config = repo.activeSnapshot().config.copy(autoCurrentWeek = true, termStartDate = "2026-03-02")
        app.database.configDao().upsertConfig(config)
        val binding = store.bindingId(app, pack)

        // Sync exam A, snapshot its cache, then confirm exam A is cancelled in Room (empty fresh sync).
        assertEquals(2 to 2, saveFetchedCampusExams(app, pack, binding, rows, 100L))
        val oldCacheEntries = CampusCacheStore.loadExams(app).exams
        assertEquals(0 to 0, saveFetchedCampusExams(app, pack, binding, emptyList(), 200L))
        assertTrue(repo.activeSnapshot().courses.isEmpty())

        // Simulate process crash before cache overwrite: put old cache back on disk and reset in-memory state.
        CampusCacheStore.saveExams(app, pack, oldCacheEntries, 100L)
        resetCampusExamSyncStateForTest()
        assertEquals(0, autoSyncCampusExamsToSchedule(app, pack, oldCacheEntries, repo.activeSnapshot()))
        assertTrue(repo.activeSnapshot().courses.isEmpty())
    }

    @Test fun campusAndEduPendingReviewsStayIsolatedInStoreAndTargetRevisionBlocksStaleOverwrite() = runBlocking {
        val repo = app.repository
        repo.ensureDefaults()
        val s1 = repo.activeSnapshot()
        val s2Id = repo.createSchedule("第二课表")
        val binding = store.bindingId(app, pack)

        val campusReview = PendingScheduleRefresh.createForCampusPack(
            packId = pack,
            bindingId = binding,
            schoolName = "CampusTest",
            state = s1,
            courses = listOf(CourseEntity(0L, "校园课", null, null, 1, listOf(1), listOf(1), WeekParity.ALL, null)),
            config = s1.config,
        )
        val eduProfile = com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleProfile(
            schoolId = "edu_1",
            schoolName = "EduTest",
            adapterId = "adapter_1",
            adapterName = "Adapter",
            scheduleId = s1.config.id,
            bindingId = "edu_bind_1",
            isolatedBrowser = true,
        )
        val eduReview = PendingScheduleRefresh.create(
            profile = eduProfile,
            state = s1,
            courses = listOf(CourseEntity(0L, "教务课", null, null, 2, listOf(1), listOf(1), WeekParity.ALL, null)),
            config = s1.config,
        )

        AutoRefreshReviewStore.save(app, campusReview)
        AutoRefreshReviewStore.save(app, eduReview)
        assertEquals(campusReview.id, AutoRefreshReviewStore.loadForCampusPack(app, pack)?.id)
        assertEquals(eduReview.id, AutoRefreshReviewStore.loadForEdu(app, eduProfile)?.id)

        // Clearing edu review must not wipe campus review.
        AutoRefreshReviewStore.clearEdu(app, eduProfile.bindingId)
        assertNull(AutoRefreshReviewStore.loadForEdu(app, eduProfile))
        assertEquals(campusReview.id, AutoRefreshReviewStore.loadForCampusPack(app, pack)?.id)

        // Target schedule selection increments targetRevision and clears only stale campus review.
        val updatedMeta = CampusTimetableRefreshCoordinator.selectTargetSchedule(app, pack, binding, s2Id)
        assertEquals(s2Id, updatedMeta.update.targetScheduleId)
        assertTrue(updatedMeta.update.targetRevision > 0L)
        assertNull(AutoRefreshReviewStore.loadForCampusPack(app, pack))
    }
}
