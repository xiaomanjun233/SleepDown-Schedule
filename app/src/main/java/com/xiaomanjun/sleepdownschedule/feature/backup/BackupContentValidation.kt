package com.xiaomanjun.sleepdownschedule.feature.backup

import com.xiaomanjun.sleepdownschedule.model.MaxHomeChromeBlurScale
import com.xiaomanjun.sleepdownschedule.model.MinHomeChromeBlurScale
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeMode
import java.nio.charset.StandardCharsets

/** Same semantic checks for export and restore, before any database write. */
internal object BackupContentValidation {
    fun validate(
        data: BackupData,
        preferences: BackupPreferences,
        assetIds: Set<String>,
        assetOwnerIds: Iterable<String?>
    ) {
        validateData(data, assetIds)
        validatePreferences(preferences, assetIds)
        val ids = HashSet<String>()

        fun add(id: String, prefix: String, label: String) {
            BackupStableId.requireValid(id, prefix)
            if (!ids.add(id)) invalidBackup("重复 $label stable ID: $id")
        }

        data.schedules.forEach { schedule ->
            add(schedule.id, BackupStableId.SCHEDULE_PREFIX, "schedule")
            schedule.courses.forEach { add(it.id, BackupStableId.COURSE_PREFIX, "course") }
            schedule.periodSchemes.forEach { add(it.id, BackupStableId.SCHEME_PREFIX, "period scheme") }
            schedule.agentDailySessions.forEach { add(it.id, BackupStableId.SESSION_PREFIX, "agent session") }
            schedule.agentMessages.forEach { add(it.id, BackupStableId.MESSAGE_PREFIX, "agent message") }
        }
        data.sharedPeriodSchemes.orEmpty().forEach { add(it.id, BackupStableId.SCHEME_PREFIX, "shared period scheme") }
        data.widgetAppearances.forEach { add(it.id, BackupStableId.WIDGET_PREFIX, "widget appearance") }
        preferences.aiImportHistory.forEach { add(it.id, BackupStableId.HISTORY_PREFIX, "AI history") }
        assetIds.forEach { add(it, BackupStableId.ASSET_PREFIX, "asset") }
        assetOwnerIds.forEach { ownerId ->
            if (ownerId != null && ownerId !in ids) {
                invalidBackup("asset owner 引用了不存在的 stable ID: $ownerId")
            }
        }
    }

    private fun validateData(data: BackupData, assetIds: Set<String>) {
        if (data.dataVersion !in 1..BackupFormatV1.DATA_VERSION) invalidBackup("未知 dataVersion=${data.dataVersion}")
        if (data.schedules.size > BackupCodecLimits.MAX_ENTRY_COUNT) invalidBackup("schedule 数量超过限制")
        val scheduleIds = HashSet<String>()
        var activeCount = 0
        val sharedSchemes = data.sharedPeriodSchemes
        val sharedById = sharedSchemes.orEmpty().associateBy { it.id }
        val sharedIds = sharedSchemes.orEmpty().mapTo(hashSetOf()) { it.id }
        sharedSchemes?.let { schemes ->
            if (schemes.size > BackupCodecLimits.MAX_ENTRY_COUNT) invalidBackup("共享作息数量超过限制")
            validateUniqueIds(schemes.map { it.id }, BackupStableId.SCHEME_PREFIX, "shared period scheme")
            if (schemes.map { it.publicId }.distinct().size != schemes.size) invalidBackup("共享作息公开编号重复")
            schemes.forEach { scheme ->
                try {
                    com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodScheme(
                        id = scheme.publicId, name = scheme.name,
                        morningPeriodCount = scheme.morningPeriodCount, noonPeriodCount = scheme.noonPeriodCount,
                        afternoonPeriodCount = scheme.afternoonPeriodCount, eveningPeriodCount = scheme.eveningPeriodCount,
                        classDurationMinutes = scheme.classDurationMinutes, breakDurationMinutes = scheme.breakDurationMinutes,
                        morningStartTime = scheme.morningStartTime, noonStartTime = scheme.noonStartTime,
                        afternoonStartTime = scheme.afternoonStartTime, eveningStartTime = scheme.eveningStartTime,
                        mode = PeriodSchemeMode.valueOf(scheme.mode), specialBreaksJson = scheme.specialBreaksJson,
                        overridesJson = scheme.overridesJson,
                        times = scheme.times.map { com.xiaomanjun.sleepdownschedule.domain.schedule.SavedPeriodTime(
                            it.periodIndex, it.startTime, it.endTime) }
                    ).validate()
                } catch (error: IllegalArgumentException) {
                    invalidBackup("共享作息无效: ${error.message}")
                }
                validateBackupText("shared scheme source", scheme.sourceScheduleName)
                validateBackupText("shared scheme special breaks", scheme.specialBreaksJson)
                validateBackupText("shared scheme overrides", scheme.overridesJson)
            }
        }
        validateUniqueIds(data.timetableCombos.map { it.id }, "combo", "timetable combo")
        val comboIds = data.timetableCombos.mapTo(hashSetOf()) { it.id }
        data.timetableCombos.forEach { combo ->
            validateBackupText("combo name",combo.name)
            if (combo.baseSchemeId !in sharedIds) invalidBackup("组合作息引用不存在的基准作息")
            combo.rules.forEach { rule ->
                if (rule.schemeId !in sharedIds) invalidBackup("日期规则引用不存在的作息")
                val start = runCatching { java.time.LocalDate.parse(rule.startDate) }.getOrNull() ?: invalidBackup("日期规则开始日期无效")
                val end = runCatching { java.time.LocalDate.parse(rule.endDate) }.getOrNull() ?: invalidBackup("日期规则结束日期无效")
                if (end < start) invalidBackup("日期规则范围无效")
            }
        }
        data.schedules.forEach { schedule ->
            schedule.activeTimetableComboId?.let { if (it !in comboIds) invalidBackup("课表引用不存在的组合作息") }
            schedule.activePeriodSchemeId?.let { if (it !in sharedIds) invalidBackup("课表引用了不存在的共享作息") }
            BackupStableId.requireValid(schedule.id, BackupStableId.SCHEDULE_PREFIX)
            if (!scheduleIds.add(schedule.id)) invalidBackup("重复 schedule stable ID")
            validateBackupText("schedule name", schedule.name)
            if (schedule.isActive) activeCount += 1
            validateConfig(schedule.config, assetIds)
            val periodIndexes = HashSet<Int>()
            schedule.periods.forEach { period ->
                if (period.periodIndex < 0) invalidBackup("periodIndex 非法")
                if (!periodIndexes.add(period.periodIndex)) invalidBackup("重复 periodIndex")
                validateBackupShortText("period startTime", period.startTime, allowBlank = false)
                validateBackupShortText("period endTime", period.endTime, allowBlank = false)
            }
            val selectedSharedScheme = schedule.activePeriodSchemeId?.let(sharedById::getValue)
            val effectivePeriodIndexes = selectedSharedScheme?.times?.mapTo(hashSetOf()) { it.periodIndex }
                ?: periodIndexes
            validateUniqueIds(schedule.courses.map { it.id }, BackupStableId.COURSE_PREFIX, "course")
            schedule.courses.forEach { course ->
                course.independentPeriodSchemeId?.let { if (it !in sharedIds) invalidBackup("课程引用不存在的独立作息") }
                course.credit?.let { if (!it.isFinite() || it < 0f) invalidBackup("课程学分无效") }
                course.timingReviewReason?.let { validateBackupText("course review reason",it) }
                course.legacyTimingSourceJson?.let { validateBackupText("legacy timing source",it) }
                validateBackupText("course name", course.name)
                course.teacher?.let { validateBackupText("course teacher", it) }
                course.location?.let { validateBackupText("course location", it) }
                course.note?.let { validateBackupText("course note", it) }
                course.customStartTime?.let { validateBackupShortText("course customStartTime", it, allowBlank = false) }
                course.customEndTime?.let { validateBackupShortText("course customEndTime", it, allowBlank = false) }
                if ((course.customStartTime == null) != (course.customEndTime == null)) {
                    invalidBackup("课程自定义起止时间必须同时存在")
                }
                if (course.customStartTime != null && course.customEndTime != null) {
                    val start = runCatching { java.time.LocalTime.parse(course.customStartTime) }.getOrNull()
                        ?: invalidBackup("课程自定义开始时间非法")
                    val end = runCatching { java.time.LocalTime.parse(course.customEndTime) }.getOrNull()
                        ?: invalidBackup("课程自定义结束时间非法")
                    if (!end.isAfter(start)) invalidBackup("课程自定义结束时间必须晚于开始时间")
                }
                course.customPeriodTimes?.let { validateBackupText("course customPeriodTimes", it) }
                course.originalPeriodTimes?.let { snapshot ->
                    validateBackupText("course originalPeriodTimes", snapshot)
                    runCatching {
                        require(com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes(snapshot)
                            .all { it.index in course.periods })
                    }.getOrElse { invalidBackup("课程原始时间快照非法") }
                }
                runCatching {
                    com.xiaomanjun.sleepdownschedule.domain.schedule.normalizeCourseClock(
                        course.customStartTime, course.customEndTime, course.customPeriodTimes, course.periods
                    )
                }.getOrElse { invalidBackup("课程逐节时间非法: ${it.message}") }
                if (course.weekday !in 1..7) invalidBackup("课程 weekday 非法")
                if (course.periods.any { it < 0 } || course.weeks.any { it < 0 }) invalidBackup("课程 periods/weeks 非法")
                if (course.originalPeriodTimes == null && course.customStartTime == null && course.timingReviewReason == null) {
                    val customIndexes = com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes(course.customPeriodTimes)
                        .mapTo(hashSetOf()) { it.index }
                    val referenced = course.independentPeriodSchemeId?.let(sharedById::getValue)?.times?.mapTo(hashSetOf()) { it.periodIndex }
                        ?: effectivePeriodIndexes
                    if (course.periods.any { it !in referenced && it !in customIndexes }) {
                        invalidBackup("课程引用了所选作息中不存在的 periodIndex，且缺少原始安排")
                    }
                }
                if (schedule.config.periodAlignmentMode == "TIME") {
                    val customIndexes = com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes(course.customPeriodTimes)
                        .mapTo(hashSetOf()) { it.index }
                    val sourceIndexes = course.originalPeriodTimes?.let {
                        com.xiaomanjun.sleepdownschedule.domain.schedule.parseCoursePeriodTimes(it).mapTo(hashSetOf()) { time -> time.index }
                    } ?: periodIndexes
                    val wholeCustom = customIndexes.isEmpty() && course.customStartTime != null
                    if (!wholeCustom && course.periods.any { it !in customIndexes && it !in sourceIndexes }) {
                        invalidBackup("按时间对齐的课程缺少完整原始时间")
                    }
                }
                validateBackupShortText("course weekParity", course.weekParity, allowBlank = false)
            }
            selectedSharedScheme?.let { selected ->
                val projected = schedule.periods.sortedBy { it.periodIndex }
                    .map { Triple(it.periodIndex, it.startTime, it.endTime) }
                val shared = selected.times.sortedBy { it.periodIndex }
                    .map { Triple(it.periodIndex, it.startTime, it.endTime) }
                if (projected != shared) invalidBackup("课表节次与所选共享作息不一致")
            }
            validateUniqueIds(schedule.periodSchemes.map { it.id }, BackupStableId.SCHEME_PREFIX, "period scheme")
            if (schedule.periodSchemes.count { it.isActive } > 1) invalidBackup("一个 schedule 不能有多个 active period scheme")
            schedule.periodSchemes.forEach { scheme ->
                validateBackupText("scheme name", scheme.name)
                validateBackupShortText("scheme mode", scheme.mode, allowBlank = false)
                if (scheme.classDurationMinutes < 0 || scheme.breakDurationMinutes < 0) {
                    invalidBackup("scheme 时长参数非法")
                }
                validateBackupShortText("scheme morningStartTime", scheme.morningStartTime, allowBlank = false)
                validateBackupShortText("scheme noonStartTime", scheme.noonStartTime, allowBlank = false)
                validateBackupShortText("scheme afternoonStartTime", scheme.afternoonStartTime, allowBlank = false)
                validateBackupShortText("scheme eveningStartTime", scheme.eveningStartTime, allowBlank = false)
                validateBackupText("scheme specialBreaksJson", scheme.specialBreaksJson)
                validateBackupText("scheme overridesJson", scheme.overridesJson)
                val schemePeriodIndexes = HashSet<Int>()
                scheme.times.forEach { time ->
                    if (time.periodIndex < 0) invalidBackup("scheme time periodIndex 非法")
                    if (!schemePeriodIndexes.add(time.periodIndex)) invalidBackup("重复 scheme time periodIndex")
                    if (time.periodIndex !in periodIndexes) invalidBackup("scheme time 引用了不存在的 periodIndex")
                    validateBackupShortText("scheme time start", time.startTime, allowBlank = false)
                    validateBackupShortText("scheme time end", time.endTime, allowBlank = false)
                }
            }
            validateUniqueIds(schedule.agentDailySessions.map { it.id }, BackupStableId.SESSION_PREFIX, "agent session")
            validateUniqueIds(schedule.agentMessages.map { it.id }, BackupStableId.MESSAGE_PREFIX, "agent message")
            schedule.agentDailySessions.forEach { session ->
                validateBackupShortText("agent session date", session.date, allowBlank = false)
                validateBackupText("agent dailyPackJson", session.dailyPackJson)
                validateBackupShortText("agent providerId", session.providerId)
                validateBackupShortText("agent model", session.model)
                validateBackupShortText("agent generationStatus", session.generationStatus, allowBlank = false)
                session.lastError?.let { validateBackupText("agent lastError", it) }
            }
            val sessionIds = schedule.agentDailySessions.mapTo(HashSet()) { it.id }
            schedule.agentMessages.forEach { message ->
                message.sessionId?.let {
                    BackupStableId.requireValid(it, BackupStableId.SESSION_PREFIX)
                    if (it !in sessionIds) invalidBackup("Agent message 引用了不存在的 session")
                }
                validateBackupShortText("agent sessionDate", message.sessionDate, allowBlank = false)
                validateBackupShortText("agent role", message.role, allowBlank = false)
                validateBackupText("agent content", message.content)
                validateBackupShortText("agent status", message.status, allowBlank = false)
                message.attachmentAssetIds.forEach { assetId ->
                    BackupStableId.requireValid(assetId, BackupStableId.ASSET_PREFIX)
                    if (assetId !in assetIds) invalidBackup("Agent message 引用了未声明的 asset")
                }
            }
        }
        if (activeCount > 1) invalidBackup("备份不能包含多个 active schedule")
        validateUniqueIds(data.widgetAppearances.map { it.id }, BackupStableId.WIDGET_PREFIX, "widget appearance")
        data.widgetAppearances.forEach { appearance ->
            validateBackupShortText("widget variant", appearance.variant, allowBlank = false)
            if (appearance.scope != "default" && appearance.scope != "instance") invalidBackup("widget scope 非法")
            appearance.wallpaperAssetId?.let { assetId ->
                BackupStableId.requireValid(assetId, BackupStableId.ASSET_PREFIX)
                if (assetId !in assetIds) invalidBackup("widget 引用了未声明的 asset")
            }
        }
    }

    private fun validatePreferences(preferences: BackupPreferences, assetIds: Set<String>) {
        preferences.materialLevel?.let { value ->
            if (com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.entries.none { it.name == value })
                invalidBackup("未知材质档位")
        }
        try {
            preferences.savedPeriodSchemes?.let { schemes ->
                require(schemes.map { it.id }.distinct().size == schemes.size) { "作息库编号重复" }
                schemes.forEach { it.validate() }
            }
            preferences.courseQuietSettings?.validate()
        } catch (invalid: IllegalArgumentException) { invalidBackup(invalid.message ?: "作息库或课程勿扰设置无效") }
        if (preferences.preferencesVersion != BackupFormatV1.PREFERENCES_VERSION) {
            invalidBackup("未知 preferencesVersion=${preferences.preferencesVersion}")
        }
        if (preferences.aiImportHistoryRetentionDays !in BackupFormatV1.AI_IMPORT_HISTORY_RETENTION_OPTIONS) {
            invalidBackup("AI import history retentionDays 非法")
        }
        preferences.appIcon?.let { appIcon ->
            validateBackupShortText("app icon mode", appIcon.mode, allowBlank = false)
        }
        preferences.dayAgent?.let { dayAgent ->
            validateBackupText("day agent memory", dayAgent.memory)
            dayAgent.memoryTurnDay?.let { validateBackupShortText("day agent memoryTurnDay", it) }
            dayAgent.memoryLastAgentUpdateDay?.let { validateBackupShortText("day agent memoryLastAgentUpdateDay", it) }
            dayAgent.appliedActionsBySchedule.forEach { (scheduleId, actions) ->
                BackupStableId.requireValid(scheduleId, BackupStableId.SCHEDULE_PREFIX)
                actions.forEach { validateBackupShortText("day agent action", it) }
            }
        }
        preferences.aiImport?.let { ai ->
            validateBackupShortText("selectedProviderId", ai.selectedProviderId)
            val providerIds = HashSet<String>()
            ai.providers.forEach { provider ->
                validateBackupShortText("AI provider id", provider.id, allowBlank = false)
                if (!providerIds.add(provider.id)) invalidBackup("重复 AI provider ID")
                validateBackupText("AI provider displayName", provider.displayName)
                validateBackupShortText("AI provider providerType", provider.providerType, allowBlank = false)
                validateBackupText("AI provider baseUrl", provider.baseUrl)
                validateBackupShortText("AI provider model", provider.model)
                validateBackupShortText("AI provider authType", provider.authType, allowBlank = false)
                validateBackupShortText("AI provider endpointStyle", provider.endpointStyle, allowBlank = false)
                validateBackupShortText("AI provider structuredOutputMode", provider.structuredOutputMode, allowBlank = false)
                validateBackupShortText("AI provider inputMode", provider.inputMode, allowBlank = false)
                provider.availableModels.forEach { validateBackupShortText("AI provider available model", it) }
                validateBackupShortText("AI provider reasoningEffort", provider.reasoningEffort)
            }
        }
        val historyIds = HashSet<String>()
        preferences.aiImportHistory.forEach { history ->
            BackupStableId.requireValid(history.id, BackupStableId.HISTORY_PREFIX)
            if (!historyIds.add(history.id)) invalidBackup("重复 AI history stable ID")
            validateBackupText("AI history title", history.title)
            validateBackupText("AI history prompt", history.prompt)
            validateBackupText("AI history sourceSummary", history.sourceSummary)
            validateBackupText("AI history payload", history.payload)
            history.contextAssetId?.let { assetId ->
                BackupStableId.requireValid(assetId, BackupStableId.ASSET_PREFIX)
                if (assetId !in assetIds) invalidBackup("AI history 引用了未声明的 context asset")
            }
        }
    }

    private fun validateConfig(config: BackupScheduleConfig, assetIds: Set<String>) {
        if (config.periodAlignmentMode !in setOf("INDEX", "TIME")) invalidBackup("课程对齐方式非法")
        if (config.scheduleAdjustmentsJson.length > 512 * 1024) invalidBackup("调休课表数据过长")
        try {
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeScheduleAdjustments(config.scheduleAdjustmentsJson)
        } catch (invalid: Exception) { invalidBackup("调休课表数据无效") }
        if (config.timeSlotCoursesJson.length > 64 * 1024) invalidBackup("时段课程数据过长")
        try {
            com.xiaomanjun.sleepdownschedule.domain.schedule.decodeTimeSlotCourses(config.timeSlotCoursesJson)
        } catch (invalid: Exception) { invalidBackup("时段课程数据无效") }
        if (config.totalWeeks < 0 || config.currentWeek < 0 || config.notificationLeadMinutes < 0) {
            invalidBackup("课表周次/提醒参数非法")
        }
        config.wallpaperAssetId?.let { assetId ->
            BackupStableId.requireValid(assetId, BackupStableId.ASSET_PREFIX)
            if (assetId !in assetIds) invalidBackup("ScheduleConfig 引用了未声明的 wallpaper asset")
        }
        validateBackupShortText("termState", config.termState, allowBlank = false)
        validateBackupShortText("notificationMode", config.notificationMode, allowBlank = false)
        validateBackupShortText("defaultWallpaperStyle", config.defaultWallpaperStyle, allowBlank = false)
        validateBackupShortText("dockAlignment", config.dockAlignment, allowBlank = false)
        validateBackupShortText("defaultHomeMode", config.defaultHomeMode, allowBlank = false)
        validateBackupShortText("liveUpdateChipTextMode", config.liveUpdateChipTextMode, allowBlank = false)
        validateBackupShortText("courseCardColorMode", config.courseCardColorMode, allowBlank = false)
        validateBackupShortText("weekCardTextAlignment", config.weekCardTextAlignment, allowBlank = false)
        validateBackupShortText("weekCardContentLayout", config.weekCardContentLayout, allowBlank = false)
        validateBackupShortText(
            "alternateCourseCardColorMode",
            config.alternateCourseCardColorMode,
            allowBlank = false
        )
        if (config.courseCardPalette.length > 512 || config.alternateCourseCardPalette.length > 512) {
            invalidBackup("课程卡片调色板数据过长")
        }
        if (!config.weekCardHeightScale.isFinite() || config.weekCardHeightScale !in 0.72f..1.45f) {
            invalidBackup("周视图行高比例非法")
        }
        if (!config.weekCardCornerProgress.isFinite() || config.weekCardCornerProgress !in 0f..1f) {
            invalidBackup("周视图卡片圆角非法")
        }
        if (
            !config.homeChromeBlurScale.isFinite() ||
            config.homeChromeBlurScale !in MinHomeChromeBlurScale..MaxHomeChromeBlurScale
        ) {
            invalidBackup("首页玻璃模糊倍率非法")
        }
        if (!config.homeChromeSamplingScale.isFinite() || config.homeChromeSamplingScale !in 0.5f..1f) {
            invalidBackup("首页玻璃采样分辨率非法")
        }
    }

    private fun validateUniqueIds(values: List<String>, prefix: String, label: String) {
        val ids = HashSet<String>()
        values.forEach { value ->
            BackupStableId.requireValid(value, prefix)
            if (!ids.add(value)) invalidBackup("重复 $label stable ID")
        }
    }
}

internal fun validateBackupText(name: String, value: String, allowBlank: Boolean = true) {
    if (!allowBlank && value.isBlank()) invalidBackup("$name 不能为空")
    if (value.any { it == '\u0000' || it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }) {
        invalidBackup("$name 包含非法控制字符")
    }
}

internal fun validateBackupShortText(name: String, value: String, allowBlank: Boolean = true) {
    validateBackupText(name, value, allowBlank)
    if (value.toByteArray(StandardCharsets.UTF_8).size > BackupCodecLimits.MAX_FIELD_LENGTH) {
        invalidBackup("$name 过长")
    }
}

internal fun invalidBackup(message: String): Nothing = throw BackupCodecException(message)
