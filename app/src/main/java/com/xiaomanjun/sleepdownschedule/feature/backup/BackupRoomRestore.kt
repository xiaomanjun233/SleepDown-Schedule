package com.xiaomanjun.sleepdownschedule.feature.backup
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.model.AgentDailySessionEntity
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.model.DockAlignment
import com.xiaomanjun.sleepdownschedule.model.HomeStartMode
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeMode
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekCardContentLayout
import com.xiaomanjun.sleepdownschedule.model.WeekCardTextAlignment
import com.xiaomanjun.sleepdownschedule.model.WeekParity

import com.xiaomanjun.sleepdownschedule.feature.agent.*
import com.xiaomanjun.sleepdownschedule.model.MulticolorCourseCardArgb

import androidx.room.withTransaction
import com.xiaomanjun.sleepdownschedule.data.local.LocalCommitReceipt
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

data class BackupRoomRestoreRows(
    val schedules: List<ScheduleProfileEntity>,
    val configs: List<ScheduleConfigEntity>,
    val periods: List<PeriodEntity>,
    val courses: List<CourseEntity>,
    val periodSchemes: List<PeriodSchemeEntity>,
    val periodSchemeTimes: List<PeriodSchemeTimeEntity>,
    val agentDailySessions: List<AgentDailySessionEntity>,
    val agentMessages: List<AgentMessageEntity>,
    val widgetAppearances: List<WidgetAppearanceEntity>,
    val restoreOperationId: String = "",
    val deduplicateLegacySchemes: Boolean = true,
    val timetableCombos: List<com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity> = emptyList(),
    val timetableRules: List<com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity> = emptyList(),
    val readOnlyAgentMessageIdsBySchedule: Map<Int, Set<Long>> = emptyMap(),
)

/**
 * Maps an already codec-validated archive to target Room entities. The only IDs entering this
 * boundary come from the explicit ImportPlan; neither source nor array order is used as a key.
 */
object BackupRoomRestoreMapper {
    fun map(
        archive: DecodedBackupArchive,
        plan: BackupImportPlan,
        assetUrisById: Map<String, String> = emptyMap(),
        attachmentFileNamesByAssetId: Map<String, String> = emptyMap()
    ): BackupRoomRestoreRows {
        val schedules = archive.data.schedules
        val schemeGraph = backupSchemeGraph(archive)
        // A restore journal created by an older app mapped only its local scheme rows. Extend
        // that immutable plan deterministically for legacy library/visible-timeline additions.
        val schemeIds = completeBackupSchemeIds(plan.schemeIds, schemeGraph.schemes.map { it.id })
        val comboIds = archive.data.timetableCombos.mapIndexed { index, combo -> combo.id to (index + 1).toLong() }.toMap()
        require(plan.scheduleIds.keys == schedules.mapTo(linkedSetOf()) { it.id }) {
            "ImportPlan schedule 映射与 archive 不一致"
        }

        val activeSchedules = schedules.filter { it.isActive }
        require(activeSchedules.size <= 1) { "备份不能包含多个 active schedule" }
        val selectedActiveId = activeSchedules.singleOrNull()?.id ?: schedules.firstOrNull()?.id
        val assetsById = archive.assets.associateBy { it.assetId }
        require(assetsById.size == archive.assets.size) { "archive 包含重复 asset ID" }
        val descriptorsById = archive.manifest.assets.associateBy { it.assetId }
        require(descriptorsById.size == archive.manifest.assets.size) { "manifest 包含重复 asset ID" }

        fun assetUri(
            assetId: String?,
            category: String,
            purpose: String,
            ownerId: String
        ): String? {
            if (assetId == null) return null
            val asset = assetsById[assetId] ?: error("引用了不存在的 asset: $assetId")
            val descriptor = descriptorsById[assetId] ?: error("asset 缺少 manifest descriptor: $assetId")
            require(asset.category == category && descriptor.category == category) {
                "asset category 与引用槽位不一致: $assetId"
            }
            require(asset.purpose == purpose && descriptor.purpose == purpose) {
                "asset purpose 与引用槽位不一致: $assetId"
            }
            require(asset.ownerId == ownerId && descriptor.ownerId == ownerId) {
                "asset owner 与引用槽位不一致: $assetId"
            }
            if (!asset.isPresent) return null
            return assetUrisById[assetId]
                ?: error("present asset 尚未生成目标私有 URI: $assetId")
        }

        val schedulesByStableId = schedules.associateBy { it.id }
        val sessionsByStableId = buildMap {
            schedules.forEach { schedule ->
                schedule.agentDailySessions.forEach { session ->
                    check(put(session.id, session to schedule.id) == null) {
                        "Agent session stable ID 重复: ${session.id}"
                    }
                }
            }
        }

        val configRows = schedules.map { schedule ->
            val targetScheduleId = plan.scheduleIds.getValue(schedule.id)
            val config = schedule.config
            require(config.totalWeeks in 1..60) {
                "总周数必须在 1 到 60 之间: ${config.totalWeeks}"
            }
            require(config.currentWeek in 1..config.totalWeeks) {
                "当前周次超出学期总周数范围: ${config.currentWeek}/${config.totalWeeks}"
            }
            val activeScheme = schemeGraph.schemes.firstOrNull { it.id == schemeGraph.activeIds[schedule.id] }
            ScheduleConfigEntity(
                id = targetScheduleId,
                activePeriodSchemeId = schemeGraph.activeIds[schedule.id]?.let(schemeIds::getValue),
                activeTimetableComboId = schedule.activeTimetableComboId?.let(comboIds::getValue),
                totalWeeks = config.totalWeeks,
                currentWeek = config.currentWeek,
                notificationLeadMinutes = config.notificationLeadMinutes,
                termStartDate = config.termStartDate,
                autoCurrentWeek = config.autoCurrentWeek,
                termState = strictBackupEnum<ScheduleTermState>(config.termState, "termState"),
                notificationsEnabled = config.notificationsEnabled,
                notificationMode = strictBackupEnum<NotificationMode>(config.notificationMode, "notificationMode"),
                wallpaperUri = assetUri(
                    assetId = config.wallpaperAssetId,
                    category = BackupAssetCategory.WALLPAPERS,
                    purpose = BackupAssetPurpose.SCHEDULE_WALLPAPER,
                    ownerId = schedule.id
                ),
                wallpaperBlur = config.wallpaperBlur,
                wallpaperBrightness = config.wallpaperBrightness,
                wallpaperPortraitCenterX = config.wallpaperPortraitCenterX,
                wallpaperPortraitCenterY = config.wallpaperPortraitCenterY,
                wallpaperPortraitScale = config.wallpaperPortraitScale,
                wallpaperLandscapeCenterX = config.wallpaperLandscapeCenterX,
                wallpaperLandscapeCenterY = config.wallpaperLandscapeCenterY,
                wallpaperLandscapeScale = config.wallpaperLandscapeScale,
                wallpaperSourceWidth = config.wallpaperSourceWidth,
                wallpaperSourceHeight = config.wallpaperSourceHeight,
                cardColorArgb = config.cardColorArgb,
                cardAlpha = config.cardAlpha,
                courseCardBlur = config.courseCardBlur,
                courseCardGlassEnabled = config.courseCardGlassEnabled,
                courseCardOutlineLightEnabled = config.courseCardOutlineLightEnabled,
                courseCardRefractionStrength = config.courseCardRefractionStrength.coerceIn(0f, 1f),
                courseCardGaussianBlurEnabled = config.courseCardGaussianBlurEnabled,
                courseCardColoredTextEnabled = config.courseCardColoredTextEnabled,
                courseCardFontScale = config.courseCardFontScale,
                courseCardColorMode = if (
                    config.cardColorArgb == MulticolorCourseCardArgb &&
                    config.courseCardColorMode == CourseCardColorMode.SOLID.name
                ) {
                    CourseCardColorMode.COLORFUL
                } else {
                    strictBackupEnum<CourseCardColorMode>(
                        config.courseCardColorMode,
                        "courseCardColorMode"
                    )
                },
                courseCardPalette = config.courseCardPalette,
                alternateCardColorArgb = config.alternateCardColorArgb,
                alternateCardAlpha = config.alternateCardAlpha,
                alternateCourseCardBlur = config.alternateCourseCardBlur,
                alternateCourseCardFontScale = config.alternateCourseCardFontScale,
                alternateCourseCardColorMode = if (
                    config.alternateCardColorArgb == MulticolorCourseCardArgb &&
                    config.alternateCourseCardColorMode == CourseCardColorMode.SOLID.name
                ) {
                    CourseCardColorMode.COLORFUL
                } else {
                    strictBackupEnum<CourseCardColorMode>(
                        config.alternateCourseCardColorMode,
                        "alternateCourseCardColorMode"
                    )
                },
                alternateCourseCardPalette = config.alternateCourseCardPalette,
                weekCardHeightDp = config.weekCardHeightDp,
                weekCardHeightScale = config.weekCardHeightScale,
                weekCardCornerProgress = config.weekCardCornerProgress,
                weekCardShowLocation = config.weekCardShowLocation,
                weekCardShowTeacher = config.weekCardShowTeacher,
                weekCardTextAlignment = strictBackupEnum<com.xiaomanjun.sleepdownschedule.model.WeekCardTextAlignment>(
                    // Legacy layout enum values preserve their own horizontal alignment.
                    config.weekCardTextAlignment, "weekCardTextAlignment"
                ),
                showNonCurrentWeekCourses = config.showNonCurrentWeekCourses,
                weekStartsOnSunday = config.weekStartsOnSunday,
                weekCardContentLayout = strictBackupEnum<com.xiaomanjun.sleepdownschedule.model.WeekCardContentLayout>(
                    config.weekCardContentLayout, "weekCardContentLayout"
                ),
                homeTextLight = config.homeTextLight,
                homeChromeBlurScale = config.homeChromeBlurScale,
                homeChromeSamplingScale = config.homeChromeSamplingScale,
                followSystemDarkMode = config.followSystemDarkMode,
                darkMode = config.darkMode,
                defaultWallpaperStyle = strictBackupEnum<DefaultWallpaperStyle>(
                    config.defaultWallpaperStyle,
                    "defaultWallpaperStyle"
                ),
                hideEmptyWeekends = config.hideEmptyWeekends,
                scheduleAdjustmentsJson = config.scheduleAdjustmentsJson,
                timeSlotCoursesJson = config.timeSlotCoursesJson,
                periodAlignmentMode = com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode.INDEX,
                dockAlignment = strictBackupEnum<DockAlignment>(config.dockAlignment, "dockAlignment"),
                defaultHomeMode = strictBackupEnum<HomeStartMode>(config.defaultHomeMode, "defaultHomeMode"),
                liveUpdateActionsEnabled = config.liveUpdateActionsEnabled,
                liveUpdateChipTextMode = strictBackupEnum<LiveUpdateChipTextMode>(
                    config.liveUpdateChipTextMode,
                    "liveUpdateChipTextMode"
                ),
                classDurationMinutes = activeScheme?.classDurationMinutes ?: config.classDurationMinutes,
                breakDurationMinutes = activeScheme?.breakDurationMinutes ?: config.breakDurationMinutes,
                morningPeriodCount = activeScheme?.morningPeriodCount ?: config.morningPeriodCount,
                noonPeriodCount = activeScheme?.noonPeriodCount ?: config.noonPeriodCount,
                afternoonPeriodCount = activeScheme?.afternoonPeriodCount ?: config.afternoonPeriodCount,
                eveningPeriodCount = activeScheme?.eveningPeriodCount ?: config.eveningPeriodCount,
                hideFromRecents = config.hideFromRecents,
                autoCheckUpdates = config.autoCheckUpdates
            )
        }

        val scheduleRows = schedules.map { schedule ->
            ScheduleProfileEntity(
                id = plan.scheduleIds.getValue(schedule.id),
                name = schedule.name,
                isActive = schedule.id == selectedActiveId
            )
        }

        val periodRows = schedules.flatMap { schedule ->
            val targetScheduleId = plan.scheduleIds.getValue(schedule.id)
            val active = schemeGraph.schemes.firstOrNull { it.id == schemeGraph.activeIds[schedule.id] }
            val periods = active?.times?.map { BackupPeriod(it.periodIndex, it.startTime, it.endTime, it.alias) }
                ?: schedule.periods
            periods.map { period ->
                PeriodEntity(
                    periodIndex = period.periodIndex,
                    startTime = period.startTime,
                    endTime = period.endTime,
                    scheduleId = targetScheduleId,
                    alias = period.alias
                )
            }
        }

        val courseRows = schedules.flatMap { schedule ->
            val targetScheduleId = plan.scheduleIds.getValue(schedule.id)
            schedule.courses.map { course ->
                val source = CourseEntity(
                    id = plan.courseIds.getValue(course.id),
                    name = course.name,
                    teacher = course.teacher,
                    location = course.location,
                    weekday = course.weekday,
                    periods = course.periods,
                    weeks = course.weeks,
                    weekParity = strictBackupEnum<WeekParity>(course.weekParity, "weekParity"),
                    note = course.note,
                    customStartTime = course.customStartTime,
                    customEndTime = course.customEndTime,
                    customColorArgb = course.customColorArgb,
                    customPeriodTimes = course.customPeriodTimes,
                    originalPeriodTimes = course.originalPeriodTimes,
                    scheduleId = targetScheduleId,
                    independentPeriodSchemeId = course.independentPeriodSchemeId?.let(schemeIds::getValue),
                    credit = course.credit, timingReviewReason = course.timingReviewReason,
                    legacyTimingSourceJson = course.legacyTimingSourceJson,
                    sourcePaletteIndex = course.sourcePaletteIndex,
                    itemType = CourseItemType.entries.firstOrNull { it.name == course.itemType } ?: CourseItemType.COURSE,
                    externalKey = course.externalKey,
                    reminderEnabled = course.reminderEnabled,
                    reminderLeadMinutes = course.reminderLeadMinutes
                )
                val converted = if (archive.data.dataVersion < 2 && schedule.config.periodAlignmentMode == "TIME")
                    com.xiaomanjun.sleepdownschedule.domain.schedule.freezeLegacyTimeAlignment(source) else source
                if (converted.timingReviewReason != null) converted else
                    com.xiaomanjun.sleepdownschedule.domain.schedule.captureOriginalPeriodTimes(converted,
                        schedule.periods.map { PeriodEntity(it.periodIndex, it.startTime, it.endTime, targetScheduleId, it.alias) })
            }
        }

        val schemeRows = schemeGraph.schemes.map { scheme ->
                PeriodSchemeEntity(
                    id = schemeIds.getValue(scheme.id),
                    scheduleId = 0,
                    publicId = scheme.publicId.ifBlank { scheme.id },
                    sourceScheduleName = scheme.sourceScheduleName,
                    morningPeriodCount = scheme.morningPeriodCount,
                    noonPeriodCount = scheme.noonPeriodCount,
                    afternoonPeriodCount = scheme.afternoonPeriodCount,
                    eveningPeriodCount = scheme.eveningPeriodCount,
                    name = scheme.name,
                    mode = strictBackupEnum<PeriodSchemeMode>(scheme.mode, "period scheme mode"),
                    isActive = false,
                    classDurationMinutes = scheme.classDurationMinutes,
                    breakDurationMinutes = scheme.breakDurationMinutes,
                    morningStartTime = scheme.morningStartTime,
                    noonStartTime = scheme.noonStartTime,
                    afternoonStartTime = scheme.afternoonStartTime,
                    eveningStartTime = scheme.eveningStartTime,
                    specialBreaksJson = scheme.specialBreaksJson,
                    overridesJson = scheme.overridesJson
                )
        }

        val schemeTimeRows = schemeGraph.schemes.flatMap { scheme ->
                val targetSchemeId = schemeIds.getValue(scheme.id)
                scheme.times.map { time ->
                    PeriodSchemeTimeEntity(
                        schemeId = targetSchemeId,
                        periodIndex = time.periodIndex,
                        startTime = time.startTime,
                        endTime = time.endTime,
                        alias = time.alias
                    )
                }
        }

        val sessionRows = schedules.flatMap { schedule ->
            val targetScheduleId = plan.scheduleIds.getValue(schedule.id)
            schedule.agentDailySessions.map { session ->
                AgentDailySessionEntity(
                    scheduleId = targetScheduleId,
                    date = session.date,
                    dailyPackJson = session.dailyPackJson,
                    providerId = session.providerId,
                    model = session.model,
                    createdAt = session.createdAt,
                    updatedAt = session.updatedAt,
                    generationStatus = session.generationStatus,
                    lastError = session.lastError
                )
            }
        }

        val readOnlyAgentMessagesBySchedule = linkedMapOf<Int, MutableSet<Long>>()
        val messageRows = schedules.flatMap { schedule ->
            val targetScheduleId = plan.scheduleIds.getValue(schedule.id)
            schedule.agentMessages.map { message ->
                val session = message.sessionId?.let { sessionId ->
                    val source = sessionsByStableId[sessionId]
                        ?: error("Agent message 引用了不存在的 session: $sessionId")
                    require(source.second == schedule.id && source.first.date == message.sessionDate) {
                        "Agent message session/date 与所属 schedule 不一致: ${message.id}"
                    }
                    source.first
                }
                val attachmentIds = message.attachmentAssetIds.distinct()
                val rawPlainContent = parseAgentMessageContent(message.content).text
                val restoredActionContent = if (message.role == "assistant") {
                    BackupAgentActionRemapper.restoreFromBackup(
                        text = rawPlainContent,
                        scheduleRoomIds = plan.scheduleIds,
                        courseRoomIds = plan.courseIds,
                    )
                } else {
                    RestoredAgentMessageActions(rawPlainContent, readOnlyActions = false)
                }
                val targetMessageId = plan.messageIds.getValue(message.id)
                if (restoredActionContent.readOnlyActions) {
                    readOnlyAgentMessagesBySchedule.getOrPut(targetScheduleId) { linkedSetOf() } += targetMessageId
                }
                val attachmentFileNames = attachmentIds.mapNotNull { assetId ->
                    val asset = assetsById[assetId] ?: error("Agent message 引用了不存在的 asset: $assetId")
                    val descriptor = descriptorsById[assetId] ?: error("Agent attachment 缺少 manifest descriptor")
                    require(asset.purpose == BackupAssetPurpose.AGENT_ATTACHMENT &&
                        descriptor.purpose == BackupAssetPurpose.AGENT_ATTACHMENT &&
                        asset.ownerId == message.id && descriptor.ownerId == message.id
                    ) { "Agent attachment owner/purpose 不匹配: $assetId" }
                    if (!asset.isPresent) null else attachmentFileNamesByAssetId[assetId]
                        ?: error("Agent attachment 尚未生成目标文件名: $assetId")
                }
                AgentMessageEntity(
                    id = targetMessageId,
                    scheduleId = targetScheduleId,
                    sessionDate = session?.date ?: message.sessionDate,
                    role = message.role,
                    content = agentMessageContent(restoredActionContent.content, attachmentFileNames),
                    createdAt = message.createdAt,
                    status = message.status
                )
            }
        }

        val widgetRows = archive.data.widgetAppearances.mapNotNull { appearance ->
            val target = plan.widgetTargets[appearance.id]
                ?: error("widget appearance 缺少 ImportPlan: ${appearance.id}")
            val appWidgetId = target.appWidgetId ?: return@mapNotNull null
            require(target.variant == appearance.variant) { "widget target variant 不一致: ${appearance.id}" }
            require(WidgetAppearanceVariant.entries.any { it.key == appearance.variant }) {
                "未知 widget variant: ${appearance.variant}"
            }
            WidgetAppearanceEntity(
                variant = appearance.variant,
                appWidgetId = appWidgetId,
                enabled = appearance.enabled,
                wallpaperUri = assetUri(
                    assetId = appearance.wallpaperAssetId,
                    category = BackupAssetCategory.WIDGETS,
                    purpose = BackupAssetPurpose.WIDGET_WALLPAPER,
                    ownerId = appearance.id
                ),
                centerX = appearance.centerX,
                centerY = appearance.centerY,
                scale = appearance.scale,
                sourceWidth = appearance.sourceWidth,
                sourceHeight = appearance.sourceHeight,
                blurDp = appearance.blurDp,
                brightness = appearance.brightness,
                updatedAt = 0L
            ).normalized()
        }

        return BackupRoomRestoreRows(
            schedules = scheduleRows,
            configs = configRows,
            periods = periodRows,
            courses = courseRows,
            periodSchemes = schemeRows,
            periodSchemeTimes = schemeTimeRows,
            agentDailySessions = sessionRows,
            agentMessages = messageRows,
            widgetAppearances = widgetRows,
            restoreOperationId = plan.operationId,
            deduplicateLegacySchemes = archive.data.sharedPeriodSchemes == null,
            timetableCombos = archive.data.timetableCombos.map { combo ->
                com.xiaomanjun.sleepdownschedule.model.TimetableComboEntity(comboIds.getValue(combo.id),combo.name,schemeIds.getValue(combo.baseSchemeId))
            },
            timetableRules = archive.data.timetableCombos.flatMap { combo -> combo.rules.mapIndexed { index, rule ->
                com.xiaomanjun.sleepdownschedule.model.TimetableDateRuleEntity(comboIds.getValue(combo.id),index,
                    schemeIds.getValue(rule.schemeId),rule.startDate,rule.endDate)
            } },
            readOnlyAgentMessageIdsBySchedule = readOnlyAgentMessagesBySchedule.mapValues { it.value.toSet() },
        )
    }
}

class BackupRoomReplaceTransaction(private val database: AppDatabase) {
    suspend fun replace(rows: BackupRoomRestoreRows, commitToken: String = java.util.UUID.randomUUID().toString()) {
        database.withTransaction {
            val schemeDao = database.periodSchemeDao()
            val merge = mergeBackupSchemeRows(schemeDao.getAllSchemes(), schemeDao.getAllTimes(),
                rows.periodSchemes, rows.periodSchemeTimes, rows.restoreOperationId, rows.deduplicateLegacySchemes)
            if (merge.additions.isNotEmpty()) schemeDao.upsertSchemes(merge.additions)
            if (merge.times.isNotEmpty()) schemeDao.upsertTimes(merge.times)
            database.timetableDao().deleteAllCombos()
            database.agentDao().deleteAllMessages()
            database.agentDao().deleteAllDailySessions()
            database.widgetAppearanceDao().deleteAll()
            database.courseDao().deleteAllRows()
            database.configDao().deleteAllConfigs()
            database.scheduleProfileDao().deleteAllProfiles()

            if (rows.schedules.isNotEmpty()) database.scheduleProfileDao().upsertProfiles(rows.schedules)
            val comboIds = rows.timetableCombos.associate { combo -> combo.id to database.timetableDao().putCombo(
                combo.copy(id = 0, baseSchemeId = merge.ids.getValue(combo.baseSchemeId))) }
            database.timetableDao().putRules(rows.timetableRules.map { it.copy(comboId = comboIds.getValue(it.comboId),schemeId = merge.ids.getValue(it.schemeId)) })
            if (rows.configs.isNotEmpty()) database.configDao().upsertConfigs(rows.configs.map {
                it.copy(activePeriodSchemeId = it.activePeriodSchemeId?.let(merge.ids::getValue),
                    activeTimetableComboId = it.activeTimetableComboId?.let(comboIds::getValue))
            })
            if (rows.periods.isNotEmpty()) database.configDao().upsertPeriods(rows.periods)
            if (rows.courses.isNotEmpty()) database.courseDao().insertCourses(rows.courses.map {
                it.copy(independentPeriodSchemeId = it.independentPeriodSchemeId?.let(merge.ids::getValue))
            })
            if (rows.agentDailySessions.isNotEmpty()) database.agentDao().upsertDailySessions(rows.agentDailySessions)
            if (rows.agentMessages.isNotEmpty()) database.agentDao().upsertMessages(rows.agentMessages)
            rows.widgetAppearances.forEach { database.widgetAppearanceDao().upsert(it) }
            // An explicit restore owns the saved colors, even before the first normal startup.
            database.commitReceiptDao().record(LocalCommitReceipt.automaticCourseColors)
            database.commitReceiptDao().record(LocalCommitReceipt(LocalCommitReceipt.RESTORE, commitToken))
        }
    }
}

private inline fun <reified T : Enum<T>> strictBackupEnum(value: String, label: String): T =
    runCatching { enumValueOf<T>(value) }
        .getOrElse { throw IllegalArgumentException("未知 $label: $value") }
