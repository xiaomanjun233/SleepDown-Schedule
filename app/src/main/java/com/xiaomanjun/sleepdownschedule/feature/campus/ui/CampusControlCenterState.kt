package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditRequirementProgress
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamAgenda
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExtension
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.autoSyncCampusExamsToSchedule
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.PendingScheduleRefresh
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.ui.time.rememberCurrentMinute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

// Loaded together with the dashboard on IO. Only the open panel retains the records.
// Account secrets are read at the time of a manual sync, never stored in this model.
internal data class CampusRecordsSnapshot(
    val pack: CampusPack?,
    val configured: Boolean,
    val exams: List<CampusExamEntry>,
    val grades: List<CampusRecord>,
    val gradeSummary: CampusCreditSummary,
    val requirements: List<CampusCreditRequirementProgress>,
    val averageScore: Double?,
    val weightedGpa: Double?,
    val examAgenda: CampusExamAgenda,
    val extension: CampusExtension?,
) {
    val byTerm = CampusCreditsCalculator.groupByTerm(grades)
    val byType = if (requirements.isEmpty()) CampusCreditsCalculator.breakdownByType(grades) else emptyList()
}

internal data class CampusControlPreview(
    val records: CampusRecordsSnapshot? = null,
    val packId: String? = null,
    val schoolName: String = "",
    val userNickname: String = "",
    val userAvatarPath: String? = null,
    val schoolConfigured: Boolean = false,
    val academic: List<CampusServiceId> = emptyList(),
    val scheduleSchoolId: String? = null,
    val autoRefreshStatus: String = "",
    val latestCapabilitySyncMs: Long = 0L,
    val examCount: Int = 0,
    val upcomingExamCount: Int = 0,
    val nextExam: CampusExamEntry? = null,
    val nextExamDaysLeft: Int? = null,
    val gradeCount: Int = 0,
    val passedGradeCount: Int = 0,
    val failedGradeCount: Int = 0,
    val weightedGpa: Double? = null,
    val averageScore: Double? = null,
    val latestGradeLabel: String = "",
    val lastSyncTimeMs: Long = 0L,
    val lastRemoteCourseCount: Int = 0,
    val earnedCredits: Double = 0.0,
    val requiredCredits: Double = 0.0,
    val hasRequirementTarget: Boolean = false,
    val creditPrimaryGroup: String = "",
    val publicElectiveEarned: Double = 0.0,
    val publicElectiveRequired: Double = 0.0,
    val hasPublicElectiveTarget: Boolean = false,
    val hideGpaOnHome: Boolean = false,
) {
    val autoRefreshOnly get() = scheduleSchoolId != null
    val layoutKey get() = packId?.let { "pack:$it" } ?: scheduleSchoolId?.let { "schedule:$it" } ?: "guest"
    val hasCampusServices get() = academic.any { it != CampusServiceId.Update } || records?.extension != null

    fun withExamAgenda(agenda: CampusExamAgenda): CampusControlPreview {
        val next = agenda.upcoming.firstOrNull { it.date != null }
        return copy(
            records = records?.let { if (it.examAgenda === agenda) it else it.copy(examAgenda = agenda) },
            upcomingExamCount = agenda.upcoming.count { it.date != null },
            nextExam = next?.entry,
            nextExamDaysLeft = next?.daysLeft,
        )
    }
}

internal data class CampusExamMiniPreview(
    val title: String,
    val countdown: String,
    val urgent: Boolean,
    val timeLine: String,
    val locationLine: String,
    val moreCount: Int,
)

internal data class CampusCardSnapshot(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val highlighted: Boolean,
    val size: CampusCardSize = CampusCardSize.Row,
    val centered: Boolean = false,
    val compactSubtitle: String? = null,
    val ambientGlowColor: Color = accent,
    val avatarBitmap: Bitmap? = null,
    val heroValue: String? = null,
    val heroUnit: String? = null,
    val heroAccent: Color = CampusControlTokens.TextPrimary,
    val heroActionIcon: ImageVector? = null,
    val heroActionContentDescription: String? = null,
    val onHeroActionClick: (() -> Unit)? = null,
    val headline: String? = null,
    val progressFraction: Float? = null,
    val examPreview: CampusExamMiniPreview? = null,
)

internal fun pendingCampusReviewCount(
    review: PendingScheduleRefresh?,
    packId: String?,
): Int = review?.takeIf {
    if (packId == null) !it.isCampusPackReview
    else it.isCampusPackReview && it.adapterId == packId
}?.count ?: 0

internal fun availableCampusServices(
    preview: CampusControlPreview,
    hasAssistantPage: Boolean,
): List<CampusServiceId> {
    val extension = preview.records?.extension
    return buildList {
        add(CampusServiceId.Login)
        addAll(preview.academic)
        if (preview.academic.isEmpty() && !preview.hasCampusServices && !preview.schoolConfigured) {
            add(CampusServiceId.Update)
        }
        if (preview.autoRefreshOnly && CampusServiceId.Update !in this) {
            add(CampusServiceId.Update)
        }
        if (extension?.classrooms != null) add(CampusServiceId.Classrooms)
        if (!extension?.utilities.isNullOrEmpty()) add(CampusServiceId.Utilities)
        if (hasAssistantPage) add(CampusServiceId.Assistant)
    }
}

@Composable
internal fun rememberCampusControlPreview(visible: Boolean, version: Int): CampusControlPreview {
    val context = LocalContext.current
    val bindingVersion by CampusCredentialStore.bindingChanges.collectAsState()
    var preview by remember(context, bindingVersion) { mutableStateOf<CampusControlPreview?>(null) }
    LaunchedEffect(context, visible, version, bindingVersion) {
        if (visible || preview == null) {
            preview = withContext(Dispatchers.IO) { loadCampusPreview(context.applicationContext, visible) }
        } else if (preview?.records != null) {
            preview = preview?.copy(records = null)
        }
    }
    val loaded = preview ?: return CampusControlPreview()
    val records = loaded.records
    if (visible && records != null && records.exams.isNotEmpty()) {
        val minute = rememberCurrentMinute()
        // Update the tile and the open detail list together without another sync or cache read.
        LaunchedEffect(loaded, minute) {
            val boundary = snapshotFlow { minute.value }
                .first { !records.examAgenda.isCurrentAt(it) }
            val updated = withContext(Dispatchers.Default) {
                loaded.withExamAgenda(CampusExamAgenda(records.exams, boundary))
            }
            if (preview === loaded) preview = updated
        }
    }
    return loaded
}

@Composable
internal fun rememberCampusAvatarBitmap(signedIn: Boolean, avatarPath: String?): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(signedIn, avatarPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(signedIn, avatarPath) {
        val path = if (signedIn) avatarPath else null
        bitmap = path?.let { filePath ->
            withContext(Dispatchers.IO) {
                loadWallpaperSource(context.applicationContext, Uri.fromFile(File(filePath)), 256).bitmap
            }
        }
    }
    return bitmap
}

@Composable
internal fun CampusExamAutoSyncEffect(
    packId: String?,
    exams: List<CampusExamEntry>?,
    appState: AppState?,
) {
    val context = LocalContext.current
    LaunchedEffect(packId, exams, appState?.config?.id) {
        if (packId == null || exams.isNullOrEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching { autoSyncCampusExamsToSchedule(context, packId, exams, appState) }
        }
    }
}

private fun loadCampusPreview(context: Context, includeRecords: Boolean): CampusControlPreview {
    val pack = CampusPackRepository.shared.activePack(context)
    val packConfigured = pack?.let { CampusCredentialStore.isConfigured(context, it) } == true
    val autoRefresh = AutoRefreshScheduleStore.load(context)
    val extension = if (includeRecords && pack != null && packConfigured) {
        CampusPackRepository.shared.availableServices(context, pack)
    } else null
    val academic = if (packConfigured) academicServices(pack) else emptyList()
    val exams = CampusCacheStore.loadExams(context).takeIf { it.packId == pack?.id }?.exams.orEmpty()
    val grades = CampusCacheStore.loadGrades(context).takeIf { it.packId == pack?.id }?.records.orEmpty()
    val credits = CampusCacheStore.loadCredits(context).takeIf { it.packId == pack?.id }?.records.orEmpty()
    val meta = CampusCacheStore.loadMeta(context)
    val examAgenda = CampusExamAgenda(exams, LocalDateTime.now())

    val gradeSummary = CampusCreditsCalculator.summarize(grades)
    val weightedGpa = CampusCreditsCalculator.weightedGpa(grades)
    val averageScore = CampusCreditsCalculator.averageScore(grades)
    val latestGradeLabel = grades.firstOrNull()?.let { record ->
        val score = CampusCreditsCalculator.scoreOf(record)
        if (score.isNotBlank()) "${record.title} · $score" else record.title
    }.orEmpty()

    val allProgress = CampusCreditsCalculator.requirements(credits, grades)
    val progress = CampusCreditsCalculator.primary(allProgress)
    val hasReq = progress.isNotEmpty()
    val primaryGroup = progress.firstOrNull()?.group.orEmpty()
    val publicProgress = allProgress.filter { it.group == "公选课学分要求" }
    val hasPublicReq = primaryGroup == "毕业学分要求" && publicProgress.isNotEmpty()
    val earned = if (hasReq) progress.sumOf { it.earned } else gradeSummary.earned
    val required = if (hasReq) progress.sumOf { it.required } else gradeSummary.total
    val latestCapSync = (meta.capabilitySyncedAt.values + meta.update.lastUpdatedAt)
        .filter { it > 0L }.maxOrNull() ?: 0L

    return CampusControlPreview(
        records = if (includeRecords) CampusRecordsSnapshot(
            pack, packConfigured, exams, grades, gradeSummary, allProgress, averageScore, weightedGpa, examAgenda,
            extension,
        ) else null,
        packId = pack?.id,
        schoolName = pack?.name?.resolve().orEmpty().ifBlank { autoRefresh?.schoolName.orEmpty() },
        userNickname = meta.userNickname.trim(),
        userAvatarPath = CampusCacheStore.resolveUserAvatarPath(context, autoRefresh?.avatarPath),
        schoolConfigured = if (pack != null) packConfigured else autoRefresh?.canCheckInBackground == true,
        academic = academic,
        scheduleSchoolId = if (pack == null) autoRefresh?.schoolId else null,
        autoRefreshStatus = autoRefresh?.lastResult.orEmpty(),
        latestCapabilitySyncMs = if (pack != null) latestCapSync else autoRefresh?.lastRefreshAt ?: 0L,
        examCount = exams.size,
        gradeCount = grades.size,
        passedGradeCount = gradeSummary.passedCount,
        failedGradeCount = gradeSummary.failedCount,
        weightedGpa = weightedGpa,
        averageScore = averageScore,
        latestGradeLabel = latestGradeLabel,
        lastSyncTimeMs = if (pack != null) meta.update.lastUpdatedAt else (autoRefresh?.lastRefreshAt ?: 0L),
        lastRemoteCourseCount = if (pack != null) meta.update.lastTotal else 0,
        earnedCredits = earned,
        requiredCredits = required,
        hasRequirementTarget = hasReq,
        creditPrimaryGroup = primaryGroup,
        publicElectiveEarned = if (hasPublicReq) publicProgress.sumOf { it.earned } else 0.0,
        publicElectiveRequired = if (hasPublicReq) publicProgress.sumOf { it.required } else 0.0,
        hasPublicElectiveTarget = hasPublicReq,
        hideGpaOnHome = meta.hideGpaOnHome,
    ).withExamAgenda(examAgenda)
}

// At 290dp the cell is 62dp on a 76dp pitch. Single rows use a capsule,
// taller tiles use a continuous 28dp corner at the same scale.
internal class CampusGridMetrics(val width: Dp) {
    val gap = width * (14f / 290f)
    val rowHeight = width * (62f / 290f)
    val tileSide = (width - gap) / 2f
    val cardRadius = width * (28f / 290f)
    val rowRadius = rowHeight / 2f
    val tileRadius = cardRadius

    companion object {
        val MaxGridWidth: Dp = 420.dp
        const val RowCornerRatio: Float = 0.5f
        const val TileCornerRatio: Float = 28f / 138f

        fun tileRadius(side: Dp) = side * TileCornerRatio
        fun playerRadius(side: Dp) = tileRadius(side)
        fun contentWidth(safeWidth: Dp): Dp {
            val limit = (safeWidth - CampusControlTokens.PanelHorizontalMargin * 2).coerceAtLeast(1.dp)
            return minOf(limit, MaxGridWidth, (safeWidth * (290f / 360f)).coerceAtLeast(290.dp))
        }
    }
}
