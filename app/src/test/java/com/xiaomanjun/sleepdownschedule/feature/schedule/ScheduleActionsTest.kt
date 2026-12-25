package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.app.Application
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import android.graphics.Bitmap
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.SchedulePickerState
import com.xiaomanjun.sleepdownschedule.feature.schedule.picker.forSchedule
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.domain.schedule.encodeScheduleAdjustments
import com.xiaomanjun.sleepdownschedule.model.ScheduleAdjustment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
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
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN")
class ScheduleActionsTest {
    private lateinit var app: Application
    private lateinit var database: AppDatabase
    private lateinit var repository: ScheduleRepository
    private var refreshes = 0
    private val messages = mutableListOf<String>()

    @Before fun setUp() = runBlocking {
        app = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repository = ScheduleRepository(database)
        repository.ensureDefaults()
    }

    @Test fun incompleteOrUpdatedSchedulesCannotUseStalePreviews() = runBlocking {
        val second = repository.createSchedule("B")
        val snapshot = repository.snapshot()
        val picker = SchedulePickerState()
        val image = Bitmap.createBitmap(12, 10, Bitmap.Config.ARGB_8888)
        picker.snapshots[second] = image
        picker.reset()
        assertTrue(picker.snapshots.isEmpty())
        assertNull(snapshot.copy(allConfigs = listOf(snapshot.config)).forSchedule(second))
        assertNull(snapshot.copy(allPeriods = snapshot.periods).forSchedule(second))
        assertNotNull(snapshot.forSchedule(second))

        ScheduleSnapshotStore.save(app, second, image, snapshot, HomeMode.Week)
        assertNotNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Week))
        assertNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Day))
        ScheduleSnapshotStore.save(app, second, image, snapshot, HomeMode.Day)
        assertNotNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Week))
        assertNotNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Day))
        ScheduleSnapshotStore.save(app, second, image, snapshot, HomeMode.Week)
        assertNotNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Day))
        val config = android.content.res.Configuration(app.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag(if (config.locales[0].language == "en") "zh-CN" else "en"))
        assertNull(ScheduleSnapshotStore.load(app.createConfigurationContext(config), second, snapshot, HomeMode.Week))
        val changed = snapshot.copy(allConfigs = snapshot.allConfigs.map {
            if (it.id == second) it.copy(hideEmptyWeekends = !it.hideEmptyWeekends) else it
        })
        assertNull(ScheduleSnapshotStore.load(app, second, changed, HomeMode.Week))
        ScheduleSnapshotStore.save(app, second, image, changed, HomeMode.Week)
        assertNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Day))
        assertNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Week))
        assertNotNull(ScheduleSnapshotStore.load(app, second, changed, HomeMode.Week))
        ScheduleSnapshotStore.save(app, second, image, changed, HomeMode.Day)
        actions().deleteScheduleProfile(second)
        assertNull(ScheduleSnapshotStore.load(app, second, changed, HomeMode.Week))
        assertNull(ScheduleSnapshotStore.load(app, second, changed, HomeMode.Day))
        assertNull(ScheduleSnapshotStore.loadWithFallback(app, second, changed, HomeMode.Week))
    }

    @Test fun persistedSnapshotsSurviveConfigChangesAndModeSwitchesAsFallback() = runBlocking {
        val second = repository.createSchedule("B")
        val snapshot = repository.snapshot()
        // Portrait bitmap matching default Robolectric portrait orientation.
        val portrait = Bitmap.createBitmap(10, 20, Bitmap.Config.ARGB_8888)
        ScheduleSnapshotStore.save(app, second, portrait, snapshot, HomeMode.Week)
        ScheduleSnapshotStore.save(app, second, portrait, snapshot, HomeMode.Day)

        val exact = ScheduleSnapshotStore.loadWithFallback(app, second, snapshot, HomeMode.Week)
        assertNotNull(exact)
        assertTrue(exact!!.isExact)

        // Changing config invalidates strict load() but loadWithFallback() still serves the
        // persisted preview immediately so the picker does not spin on cold launch.
        val changed = snapshot.copy(allConfigs = snapshot.allConfigs.map {
            if (it.id == second) it.copy(hideEmptyWeekends = !it.hideEmptyWeekends) else it
        })
        assertNull(ScheduleSnapshotStore.load(app, second, changed, HomeMode.Week))
        val staleWeek = ScheduleSnapshotStore.loadWithFallback(app, second, changed, HomeMode.Week)
        assertNotNull(staleWeek)
        assertFalse(staleWeek!!.isExact)

        // Saving the refreshed Week snapshot demotes stale Day to a fallback file so Day
        // remains immediately displayable while strict load() still rejects old snapshot state.
        ScheduleSnapshotStore.save(app, second, portrait, changed, HomeMode.Week)
        assertNull(ScheduleSnapshotStore.load(app, second, snapshot, HomeMode.Day))
        val staleDay = ScheduleSnapshotStore.loadWithFallback(app, second, changed, HomeMode.Day)
        assertNotNull(staleDay)
        assertFalse(staleDay!!.isExact)

        // Wrong orientation (landscape viewport with only portrait bitmap on disk) is not stretched.
        val landscapeCfg = android.content.res.Configuration(app.resources.configuration).apply {
            orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 915
            screenHeightDp = 411
        }
        assertNull(ScheduleSnapshotStore.loadWithFallback(app.createConfigurationContext(landscapeCfg), second, changed, HomeMode.Week))

        actions().deleteScheduleProfile(second)
        assertNull(ScheduleSnapshotStore.loadWithFallback(app, second, changed, HomeMode.Week))
        assertNull(ScheduleSnapshotStore.loadWithFallback(app, second, changed, HomeMode.Day))
    }

    @Test fun lastProfileAndMissingProfileFailWithoutRefreshingOrChangingSelection() = runBlocking {
        val before = repository.snapshot()
        assertTrue(runCatching { actions().deleteScheduleProfile(before.config.id) }.isFailure)
        assertTrue(runCatching { actions().activateScheduleProfile(999) }.isFailure)
        assertEquals(before, repository.snapshot())
        assertEquals(0, refreshes)
    }

    @After fun tearDown() { database.close() }

    @Test fun createSwitchesBeforeRefreshingAndReturningTheCreatedId() = runBlocking {
        val created = actions().createScheduleProfile("第二课表", activate = true) {
            assertEquals(it, repository.snapshot().config.id)
        }
        assertEquals(1, refreshes)
        val snapshot = repository.snapshot()
        assertEquals(created, snapshot.config.id)
        assertEquals(created, snapshot.schedules.single { it.isActive }.id)
    }

    @Test fun creatingWithoutActivationKeepsTheOriginalContext() = runBlocking {
        val original = repository.snapshot().config.id
        val created = actions().createScheduleProfile("待切换", activate = false)
        assertEquals(original, repository.snapshot().config.id)
        assertTrue(repository.snapshot().schedules.any { it.id == created })
        actions().activateScheduleProfile(created)
        assertEquals(2, refreshes)
        assertEquals(created, repository.snapshot().config.id)
    }

    @Test fun deletingTheActiveScheduleRefreshesOnlyAfterAReplacementIsActive() = runBlocking {
        val original = repository.snapshot().config.id
        val other = repository.createSchedule("保留")
        actions().deleteScheduleProfile(original)
        assertEquals(other, repository.snapshot().config.id)
        assertEquals(listOf(other), repository.snapshot().schedules.map { it.id })
        assertEquals(1, refreshes)
    }

    @Test fun adjustmentsCommitOnlyTheirFieldBeforeTheSuccessCallback() = runBlocking {
        val original = repository.snapshot().config
        val updated = encodeScheduleAdjustments(listOf(ScheduleAdjustment("2026-10-24", "2026-10-26", "补课")))
        var succeeded = false
        actions().saveScheduleAdjustments(original.id, original.scheduleAdjustmentsJson, updated,
            onSuccess = { assertEquals(1, refreshes); succeeded = true }).join()
        assertTrue(succeeded)
        assertEquals(original.copy(scheduleAdjustmentsJson = updated), repository.snapshot().config)
        assertEquals(listOf("调休安排已保存"), messages)
    }

    @Test fun staleAdjustmentDraftPreservesTheNewerValueAndReturnsFailureWithoutRefresh() = runBlocking {
        val original = repository.snapshot().config
        val newer = encodeScheduleAdjustments(listOf(ScheduleAdjustment("2026-10-24", label = "停课")))
        repository.saveScheduleAdjustments(original.id, original.scheduleAdjustmentsJson, newer)
        var failed = false
        actions().saveScheduleAdjustments(original.id, original.scheduleAdjustmentsJson, "[]",
            onSuccess = { fail("stale draft was committed") }, onFailure = { failed = true }).join()
        assertTrue(failed)
        assertEquals(newer, repository.snapshot().config.scheduleAdjustmentsJson)
        assertEquals(0, refreshes)
        assertEquals(1, messages.size)
    }

    @Test fun cancelledOwnerCannotStartAWriteOrDeliverAnActivityResult() = runBlocking {
        val before = repository.snapshot()
        val owner = CoroutineScope(coroutineContext + Job())
        owner.cancel()
        var callback = false
        owner.launch { owner.actions().createScheduleProfile("不应保存", false) { callback = true } }.join()
        assertEquals(before, repository.snapshot())
        assertFalse(callback)
        assertEquals(0, refreshes)
    }

    private fun CoroutineScope.actions() = ScheduleActions(app, repository, this,
        requestRefresh = { refreshes++ }, onMessage = { messages += it })
}
