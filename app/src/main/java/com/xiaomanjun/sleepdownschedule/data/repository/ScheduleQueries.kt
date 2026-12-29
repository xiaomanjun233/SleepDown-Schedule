package com.xiaomanjun.sleepdownschedule.data.repository
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.domain.schedule.withEffectiveCourseArrangements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn

private data class MultiScheduleSnapshot(
    val courses: List<CourseEntity>,
    val allCourses: List<CourseEntity>,
    val schedules: List<ScheduleProfileEntity>,
    val allConfigs: List<ScheduleConfigEntity>,
    val allPeriods: List<PeriodEntity>
)

/** Read models and one-shot snapshots share the same timetable projection. */
internal class ScheduleQueries(private val database: AppDatabase) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()
    private val timetableDao = database.timetableDao()

    private val timetableCatalog = combine(timetableDao.observeSchemes(), timetableDao.observeTimes(),
        timetableDao.observeCombos(), timetableDao.observeRules()) { schemes, times, combos, rules ->
        com.xiaomanjun.sleepdownschedule.model.TimetableCatalog(schemes, times, combos, rules)
    }
    suspend fun readTimetableCatalog() = com.xiaomanjun.sleepdownschedule.model.TimetableCatalog(
        periodSchemeDao.getAllSchemes(), periodSchemeDao.getAllTimes(), timetableDao.getCombos(), timetableDao.getRules())

    internal val scheduleProfiles = profileDao.observeProfiles().distinctUntilChanged()

    private fun List<ScheduleProfileEntity>.activeId(): Int? =
        firstOrNull { it.isActive }?.id ?: firstOrNull()?.id

    private val multiScheduleState = combine(
        courseDao.observeAllCourses(),
        scheduleProfiles,
        configDao.observeAllConfigs(),
        configDao.observeAllPeriods()
    ) { allCourses, schedules, allConfigs, allPeriods ->
        val activeId = schedules.activeId()
        MultiScheduleSnapshot(
            courses = if (activeId == null) emptyList() else allCourses.filter { it.scheduleId == activeId },
            allCourses = allCourses,
            schedules = schedules,
            allConfigs = allConfigs,
            allPeriods = allPeriods
        )
    }

    val allSchedulesState = multiScheduleState.combine(timetableCatalog) { snapshot, catalog ->
        val activeId = snapshot.schedules.activeId()
        val storedConfig = activeId?.let { id -> snapshot.allConfigs.firstOrNull { it.id == id } }
        val config = storedConfig ?: defaultConfig(activeId ?: 1)
        val storedPeriods = activeId?.let { id -> snapshot.allPeriods.filter { it.scheduleId == id } }.orEmpty()
        val periods = storedPeriods.ifEmpty { defaultPeriods(activeId ?: 1) }
        AppState(
            courses = snapshot.courses,
            allCourses = snapshot.allCourses,
            schedules = snapshot.schedules,
            allConfigs = snapshot.allConfigs,
            allPeriods = snapshot.allPeriods,
            config = config,
            periods = periods,
            loaded = activeId != null && storedConfig != null && storedPeriods.isNotEmpty(),
            timetableCatalog = catalog
        ).withEffectiveCourseArrangements()
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val state = profileDao.observeActiveProfileId()
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { activeId ->
            combine(
                courseDao.observeCourses(activeId).distinctUntilChanged(),
                configDao.observeConfig(activeId).distinctUntilChanged(),
                configDao.observePeriods(activeId).distinctUntilChanged(), timetableCatalog
            ) { courses, config, periods, catalog ->
                val storedConfig = config?.copy(id = activeId)
                AppState(
                    courses = courses,
                    schedules = emptyList(),
                    config = storedConfig ?: defaultConfig(activeId),
                    periods = periods.ifEmpty { defaultPeriods(activeId) },
                    loaded = storedConfig != null && periods.isNotEmpty(),
                    timetableCatalog = catalog
                ).withEffectiveCourseArrangements()
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    suspend fun snapshot(): AppState = database.withTransaction {
        val activeId = activeScheduleId()
        AppState(
            courses = courseDao.getCourses(activeId),
            allCourses = courseDao.getAllCourses(),
            schedules = profileDao.getProfiles().ifEmpty {
                listOf(
                    ScheduleProfileEntity(
                        id = activeId,
                        name = "\u9ED8\u8BA4\u8BFE\u8868",
                        isActive = true
                    )
                )
            },
            allConfigs = configDao.getAllConfigs(),
            allPeriods = configDao.getAllPeriods(),
            config = configDao.getConfig(activeId) ?: defaultConfig(activeId),
            periods = configDao.getPeriods(activeId).ifEmpty { defaultPeriods(activeId) },
            loaded = true, timetableCatalog = readTimetableCatalog()
        ).withEffectiveCourseArrangements()
    }

    /**
     * Coherent current-schedule snapshot for notifications, widgets and previews.
     * These callers never need every schedule's courses, so avoid a full-table read
     * while keeping all related rows pinned to one active schedule transaction.
     */
    suspend fun activeSnapshot(): AppState = database.withTransaction {
        readSchedule(activeScheduleId())
    }

    suspend fun scheduleSnapshot(scheduleId: Int): AppState = database.withTransaction {
        require(profileDao.getProfiles().any { it.id == scheduleId }) { "自动刷新绑定的课表已不存在" }
        readSchedule(scheduleId)
    }

    private suspend fun readSchedule(scheduleId: Int): AppState =
        AppState(
            courses = courseDao.getCourses(scheduleId),
            config = configDao.getConfig(scheduleId) ?: defaultConfig(scheduleId),
            periods = configDao.getPeriods(scheduleId).ifEmpty { defaultPeriods(scheduleId) },
            loaded = true, timetableCatalog = readTimetableCatalog()
        ).withEffectiveCourseArrangements()

    suspend fun activeScheduleId(): Int {
        return profileDao.getActiveProfile()?.id ?: 1
    }
}
