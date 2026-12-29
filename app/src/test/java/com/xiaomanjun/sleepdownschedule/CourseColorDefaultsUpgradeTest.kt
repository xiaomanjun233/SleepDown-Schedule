package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import android.app.Application
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRoomReplaceTransaction
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRoomRestoreRows
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CourseColorDefaultsUpgradeTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val legacy = defaultConfig().copy(
        courseCardColorMode = CourseCardColorMode.SOLID,
        alternateCourseCardColorMode = CourseCardColorMode.SOLID,
        courseCardColoredTextEnabled = false,
        cardAlpha = 0.72f,
    )

    @After fun close() = db.close()

    @Test fun upgradeChangesOnlyFactoryPairsOnceAcrossProfiles() = runBlocking {
        val configs = listOf(
            legacy,
            legacy.copy(id = 2, cardColorArgb = 0xFFE9DCFF, alternateCardColorArgb = 0xFFE9DCFF),
            legacy.copy(id = 3, cardColorArgb = 0xFFFFC4D6),
            legacy.copy(id = 4, alternateCourseCardColorMode = CourseCardColorMode.GRADIENT),
            legacy.copy(id = 5, courseCardPalette = "FF44CC99"),
            legacy.copy(id = 6, alternateCardColorArgb = 0xFFFFD166),
            legacy.copy(id = 7, courseCardColorMode = CourseCardColorMode.COLORFUL),
        )
        db.scheduleProfileDao().upsertProfiles(configs.map {
            ScheduleProfileEntity(id = it.id, name = "Test ${it.id}", isActive = it.id == 1)
        })
        db.configDao().upsertConfigs(configs)
        ScheduleRepository(db).ensureDefaults()
        for (before in configs) {
            val after = requireNotNull(db.configDao().getConfig(before.id))
            val expected = if (before.id <= 2) CourseCardColorMode.COLORFUL else before.courseCardColorMode
            assertEquals(expected, after.courseCardColorMode)
            assertEquals(if (before.id <= 2) expected else before.alternateCourseCardColorMode, after.alternateCourseCardColorMode)
            assertEquals(before.courseCardPalette, after.courseCardPalette)
            assertEquals(before.cardColorArgb, after.cardColorArgb)
            assertEquals(before.cardAlpha, after.cardAlpha)
            assertEquals(before.courseCardColoredTextEnabled, after.courseCardColoredTextEnabled)
        }
        val chosen = requireNotNull(db.configDao().getConfig(1)).copy(
            courseCardColorMode = CourseCardColorMode.SOLID,
            alternateCourseCardColorMode = CourseCardColorMode.SOLID,
        )
        db.configDao().upsertConfig(chosen)
        ScheduleRepository(db).ensureDefaults()
        assertEquals(chosen, db.configDao().getConfig(1))
    }

    @Test fun restoreBeforeFirstStartupKeepsTheSavedSingleColor() = runBlocking {
        BackupRoomReplaceTransaction(db).replace(BackupRoomRestoreRows(
            schedules = listOf(ScheduleProfileEntity(id = 1, name = "Restored", isActive = true)),
            configs = listOf(legacy), periods = emptyList(), courses = emptyList(),
            periodSchemes = emptyList(), periodSchemeTimes = emptyList(),
            agentDailySessions = emptyList(), agentMessages = emptyList(), widgetAppearances = emptyList(),
        ))
        val repository = ScheduleRepository(db)
        repository.ensureDefaults()
        val restored = repository.activeSnapshot().config
        assertEquals(CourseCardColorMode.SOLID, restored.courseCardColorMode)
        assertEquals(CourseCardColorMode.SOLID, restored.alternateCourseCardColorMode)
    }
}
