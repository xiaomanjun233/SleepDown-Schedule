package com.xiaomanjun.sleepdownschedule.data.repository

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.domain.schedule.withChangesFrom
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import java.time.LocalDate

/** Profile ownership, active selection and term creation all run against the same Room database. */
internal class ScheduleProfileTransactions(
    private val database: AppDatabase,
    private val queries: ScheduleQueries,
    private val schemeEdits: PeriodSchemeTransactions,
) {
    private val courseDao = database.courseDao()
    private val configDao = database.configDao()
    private val profileDao = database.scheduleProfileDao()
    private val periodSchemeDao = database.periodSchemeDao()

    suspend fun ensureDefaults() {
        database.withTransaction {
            // Only upgrade existing defaults once, even when multiple entry points start together.
            val colors = LocalCommitReceipt.automaticCourseColors
            val receipts = database.commitReceiptDao()
            if (receipts.lastCommit(colors.operation) == null) {
                configDao.upgradeLegacyDefaultCourseColors()
                receipts.record(colors)
            }
            if (profileDao.getProfiles().isEmpty()) {
                profileDao.upsertProfile(ScheduleProfileEntity(id = 1, name = "\u9ED8\u8BA4\u8BFE\u8868", isActive = true))
            }
            if (profileDao.getActiveProfile() == null) {
                profileDao.getProfiles().firstOrNull()?.let { profileDao.activateProfile(it.id) }
            }
            profileDao.getProfiles().forEach { profile ->
                schemeEdits.ensureScheduleData(profile.id)
            }
        }
    }

    suspend fun createSchedule(name: String, publicSchemeId: Long? = null): Int {
        return database.withTransaction {
            val globalConfig = configDao.getConfig() ?: defaultConfig(queries.activeScheduleId())
            val id = profileDao.upsertProfile(ScheduleProfileEntity(name = name, isActive = false)).toInt()
            val config = normalizeConfigForSchedule(defaultConfig(id).withGlobalSettingsFrom(globalConfig), id)
            configDao.upsertConfig(config)
            if (publicSchemeId != null) {
                val selected = periodSchemeDao.getScheme(publicSchemeId) ?: error("作息方案不存在")
                schemeEdits.bindPublicScheme(id, selected, periodSchemeDao.getTimes(selected.id))
            } else {
                val periods = defaultPeriods(id)
                schemeEdits.replaceSchemesWithPeriods(id, config, periods, "默认作息")
            }
            id
        }
    }

    internal suspend fun createNewTerm(
        original: ScheduleConfigEntity,
        draft: ScheduleConfigEntity,
        startDate: LocalDate,
    ): Int = database.withTransaction {
        require(original.id == draft.id) { "课表设置已变化，请重新打开" }
        require(draft.totalWeeks in 1..60) { "总周数必须在 1 到 60 之间" }
        val profiles = profileDao.getProfiles()
        val origin = profiles.firstOrNull { it.id == original.id } ?: error("来源课表已不存在")
        val source = schemeEdits.loadScheduleRoutines(origin.id)

        val usedNames = profiles.mapTo(hashSetOf()) { it.name }
        val stem = "${origin.name} · 新学期"
        val name = (1..(usedNames.size + 1)).asSequence()
            .map { number -> if (number == 1) stem else "$stem $number" }
            .first { it !in usedNames }
        val id = profileDao.upsertProfile(ScheduleProfileEntity(name = name)).toInt()
        val copiedConfig = source.config.withChangesFrom(original, draft).copy(
            id = id,
            currentWeek = 1,
            autoCurrentWeek = true,
            termStartDate = startDate.toString(),
            timeSlotCoursesJson = "",
            activePeriodSchemeId = null,
            activeTimetableComboId = null,
        )
        val config = normalizeConfigForSchedule(copiedConfig, id)
        configDao.upsertConfig(config)
        schemeEdits.copyTermRoutines(source, config)
        activateSchedule(id)
        id
    }

    suspend fun activateSchedule(scheduleId: Int) {
        database.withTransaction {
            require(profileDao.getProfiles().any { it.id == scheduleId }) { "目标课表已不存在" }
            val oldActiveId = queries.activeScheduleId()
            val globalConfig = configDao.getConfig(oldActiveId) ?: defaultConfig(oldActiveId)
            schemeEdits.ensureScheduleData(scheduleId)
            val targetConfig = configDao.getConfig(scheduleId)
                ?: error("课表配置恢复失败：$scheduleId")
            profileDao.activateProfile(scheduleId)
            configDao.upsertConfig(targetConfig.withGlobalSettingsFrom(globalConfig).copy(id = scheduleId))
        }
    }

    suspend fun renameSchedule(scheduleId: Int, name: String) {
        profileDao.renameProfile(scheduleId, name.ifBlank { "\u672A\u547D\u540D\u8BFE\u8868" })
    }

    suspend fun deleteSchedule(scheduleId: Int) {
        database.withTransaction {
            val profiles = profileDao.getProfiles()
            require(profiles.size > 1) { "至少需要保留一个课表" }
            require(profiles.any { it.id == scheduleId }) { "目标课表已不存在" }
            val oldComboId = configDao.getConfig(scheduleId)?.activeTimetableComboId
            if (profiles.any { it.id == scheduleId && it.isActive }) {
                activateSchedule(profiles.first { it.id != scheduleId }.id)
            }
            profileDao.deleteProfile(scheduleId)
            courseDao.deleteBySchedule(scheduleId)
            configDao.deleteConfig(scheduleId)
            database.agentDao().deleteMessagesBySchedule(scheduleId)
            database.agentDao().deleteDailySessionsBySchedule(scheduleId)
            schemeEdits.retireUnusedCombo(oldComboId)
        }
    }

    suspend fun referencedAgentMessageContents(): List<String> =
        database.agentDao().getAllMessageContents()
}
