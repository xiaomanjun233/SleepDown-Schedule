package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExtension
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.core.ui.settings.PreferenceBadge
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditRequirementProgress
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamAgenda
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamParser
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.autoSyncCampusExamsToSchedule
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.syncCampusExamsToSchedule
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessDestinationAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessPageTravel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

// ColorOS 17 `PressFeedbackHelper.java`: 1.0 -> 0.92 (200ms down, 340ms up).
private val TilePressDownEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
private val TilePressResumeEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
private val OutgoingCardFadeEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

// Loaded together with the dashboard on IO. Only the open panel retains the records.
// Account secrets are read at the time of a manual sync, never stored in this model.
internal class CampusRecordsSnapshot(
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
    val autoRefreshOnly: Boolean = false,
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
) {
    val hasCampusServices get() = academic.any { it != CampusServiceId.Update } || records?.extension != null
}

private data class CampusExamMiniPreview(
    val title: String,
    val countdown: String,
    val urgent: Boolean,
    val timeLine: String,
    val locationLine: String,
    val moreCount: Int,
)

private data class CampusCardSnapshot(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val highlighted: Boolean,
    val isFullRow: Boolean,
    val ambientGlowColor: Color = accent,
    val avatarBitmap: Bitmap? = null,
    val heroValue: String? = null,
    val heroUnit: String? = null,
    val heroAccent: Color = CampusControlTokens.TextPrimary,
    val headline: String? = null,
    val progressFraction: Float? = null,
    val examPreview: CampusExamMiniPreview? = null,
)

@Composable
private fun rememberCampusControlPreview(visible: Boolean, version: Int): CampusControlPreview {
    val context = LocalContext.current
    var preview by remember(context) { mutableStateOf<CampusControlPreview?>(null) }
    LaunchedEffect(context, visible, version) {
        if (visible || preview == null) {
            preview = withContext(Dispatchers.IO) { loadCampusPreview(context.applicationContext, visible) }
        } else if (preview?.records != null) {
            preview = preview?.copy(records = null)
        }
    }
    return preview ?: CampusControlPreview()
}

private fun loadCampusPreview(context: Context, includeRecords: Boolean): CampusControlPreview {
    val pack = CampusPackRepository.shared.activePack(context)
    val packConfigured = pack?.let { CampusCredentialStore.isConfigured(context, it) } == true
    val autoRefresh = AutoRefreshScheduleStore.load(context)
    val extension = if (includeRecords && pack != null && packConfigured) {
        CampusPackRepository.shared.availableServices(context, pack)
    } else null
    val academic = if (packConfigured) academicServices(pack) else emptyList()
    val autoRefreshOnly = pack == null && autoRefresh != null
    val exams = CampusCacheStore.loadExams(context).takeIf { it.packId == pack?.id }?.exams.orEmpty()
    val grades = CampusCacheStore.loadGrades(context).takeIf { it.packId == pack?.id }?.records.orEmpty()
    val credits = CampusCacheStore.loadCredits(context).takeIf { it.packId == pack?.id }?.records.orEmpty()
    val meta = CampusCacheStore.loadMeta(context)
    val examAgenda = CampusExamAgenda(exams, LocalDate.now())
    val nextUpcoming = examAgenda.upcoming.firstOrNull { it.date != null }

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
        autoRefreshOnly = autoRefreshOnly,
        autoRefreshStatus = autoRefresh?.lastResult.orEmpty(),
        latestCapabilitySyncMs = latestCapSync,
        examCount = exams.size,
        upcomingExamCount = examAgenda.upcoming.count { it.date != null },
        nextExam = nextUpcoming?.entry,
        nextExamDaysLeft = nextUpcoming?.daysLeft,
        gradeCount = grades.size,
        passedGradeCount = gradeSummary.passedCount,
        failedGradeCount = gradeSummary.failedCount,
        weightedGpa = weightedGpa,
        averageScore = averageScore,
        latestGradeLabel = latestGradeLabel,
        lastSyncTimeMs = if (pack != null) meta.update.lastUpdatedAt else (autoRefresh?.lastRefreshAt ?: 0L),
        lastRemoteCourseCount = meta.update.lastTotal,
        earnedCredits = earned,
        requiredCredits = required,
        hasRequirementTarget = hasReq,
        creditPrimaryGroup = primaryGroup,
        publicElectiveEarned = if (hasPublicReq) publicProgress.sumOf { it.earned } else 0.0,
        publicElectiveRequired = if (hasPublicReq) publicProgress.sumOf { it.required } else 0.0,
        hasPublicElectiveTarget = hasPublicReq,
    )
}

// Separate QS CellCalculatorManager uses 62dp content on a 76dp pitch (14dp gap) and
// 138x138 square tiles. Every homepage card shares the exact same proportional continuous
// rounded corner (`28dp` on the 290dp/360dp reference, weight = 3f — matching ColorOS 17
// unified 28dp smooth Bento card corner radius).
internal class CampusGridMetrics(width: Dp, val hasServices: Boolean = true) {
    val gap = width * (14f / 290f)
    val rowHeight = width * (62f / 290f)
    val tileSide = (width - gap) / 2f
    val cardRadius = width * (28f / 290f)
    val rowRadius = cardRadius
    val tileRadius = cardRadius

    companion object {
        val MaxGridWidth: Dp = 420.dp
        const val RowCornerRatio: Float = 28f / 62f
        const val TileCornerRatio: Float = 28f / 138f

        fun tileRadius(side: Dp) = side * TileCornerRatio
        fun playerRadius(side: Dp) = tileRadius(side)
        fun contentWidth(safeWidth: Dp): Dp {
            val limit = (safeWidth - CampusControlTokens.PanelHorizontalMargin * 2).coerceAtLeast(1.dp)
            return minOf(limit, MaxGridWidth, (safeWidth * (290f / 360f)).coerceAtLeast(290.dp))
        }
    }
}

@Composable
internal fun CampusControlCenterOverlay(
    pull: CampusPullState,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    panelBackdrop: Backdrop? = null,
    cardBackdrop: Backdrop? = null,
    appState: AppState? = null,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)? = null,
    onImportDraft: ((ImportDraft) -> Unit)? = null,
) {
    var previewVersion by remember { mutableIntStateOf(0) }
    val preview = rememberCampusControlPreview(pull.visible, previewVersion)
    if (!pull.visible) return

    BackHandler(enabled = pull.visible) {
        if (pull.phase == CampusControlPhase.Detail) pull.closeService()
        else pull.collapse()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshingAll by remember { mutableStateOf(false) }
    LaunchedEffect(preview.packId, preview.records?.exams, appState?.config?.id) {
        val packId = preview.packId ?: return@LaunchedEffect
        val exams = preview.records?.exams ?: return@LaunchedEffect
        if (exams.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching { autoSyncCampusExamsToSchedule(context, packId, exams, appState) }
        }
    }
    val pendingReview by AutoRefreshReviewStore.observe(context).collectAsState()
    val pendingCount = pendingReview?.takeIf {
        if (preview.packId == null) !it.isCampusPackReview
        else it.isCampusPackReview && it.adapterId == preview.packId
    }?.count ?: 0
    val cardBounds = remember { mutableMapOf<CampusServiceId, Rect>() }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val usesRealPanelMix = Build.VERSION.SDK_INT >= 31 &&
        !AppMaterialPreferences.effectiveSuperPerformance &&
        backdrop != null

    fun refreshAllCampusData() {
        if (refreshingAll) return
        val pack = CampusPackRepository.shared.activePack(context) ?: return
        val creds = CampusCredentialStore.load(context, pack.id)
        if (!CampusCredentialStore.isConfigured(pack, creds)) return
        refreshingAll = true
        scope.launch {
            val runtime = CampusPackRuntime()
            val now = System.currentTimeMillis()
            pack.recordsCapability(CampusCacheStore.CapabilityExams)?.let { spec ->
                runCatching {
                    val records = runtime.fetchRecords(pack, creds, spec)
                    val entries = CampusExamParser.toEntries(pack.id, records)
                        .sortedWith(compareBy({ it.date }, { it.startTime }))
                    CampusCacheStore.saveExams(context, pack.id, entries, now)
                    CampusCacheStore.updateMeta(context) { m ->
                        m.copy(capabilitySyncedAt = m.capabilitySyncedAt + (CampusCacheStore.CapabilityExams to now))
                    }
                    runCatching { syncCampusExamsToSchedule(context, pack.id, entries, appState) }
                }
            }
            pack.recordsCapability(CampusCacheStore.CapabilityGrades)?.let { spec ->
                runCatching {
                    val records = runtime.fetchRecords(pack, creds, spec)
                    CampusCacheStore.saveGrades(context, pack.id, records, now)
                    CampusCacheStore.updateMeta(context) { m ->
                        m.copy(capabilitySyncedAt = m.capabilitySyncedAt + (CampusCacheStore.CapabilityGrades to now))
                    }
                }
            }
            pack.recordsCapability(CampusCacheStore.CapabilityCredits)?.let { spec ->
                runCatching {
                    val records = runtime.fetchRecords(pack, creds, spec)
                    CampusCacheStore.saveCredits(context, pack.id, records, now)
                    CampusCacheStore.updateMeta(context) { m ->
                        m.copy(capabilitySyncedAt = m.capabilitySyncedAt + (CampusCacheStore.CapabilityCredits to now))
                    }
                }
            }
            previewVersion++
            refreshingAll = false
        }
    }

    val latestCapSyncLabel = remember(preview.latestCapabilitySyncMs) {
        campusFormatTimestamp(preview.latestCapabilitySyncMs)
    }
    val signedIn = preview.schoolConfigured || (preview.autoRefreshOnly && preview.schoolName.isNotBlank())
    var userAvatarBitmap by remember(signedIn, preview.userAvatarPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(signedIn, preview.userAvatarPath) {
        val path = if (signedIn) preview.userAvatarPath else null
        userAvatarBitmap = path?.let { filePath ->
            withContext(Dispatchers.IO) {
                loadWallpaperSource(context.applicationContext, Uri.fromFile(File(filePath)), 256).bitmap
            }
        }
    }
    val hasCustomNickname = signedIn && preview.userNickname.isNotBlank()
    val schoolTitle = when {
        hasCustomNickname -> preview.userNickname
        preview.schoolName.isNotBlank() -> preview.schoolName
        else -> stringResource(R.string.campus_service_school)
    }
    val schoolSubtitle = when {
        hasCustomNickname -> preview.schoolName.ifBlank { stringResource(R.string.campus_account_signed_in) }
        preview.schoolName.isBlank() -> stringResource(R.string.campus_service_school_empty)
        preview.autoRefreshOnly -> stringResource(R.string.campus_account_fallback_hint)
        !preview.schoolConfigured -> stringResource(R.string.campus_service_school_unconfigured)
        latestCapSyncLabel.isNotEmpty() -> stringResource(R.string.campus_account_signed_in)
        else -> stringResource(R.string.campus_service_school_configured)
    }
    val lastSyncLabel = remember(preview.lastSyncTimeMs) { campusFormatTimestamp(preview.lastSyncTimeMs) }

    val examsTitle = stringResource(R.string.campus_service_exams)
    val gradesTitle = stringResource(R.string.campus_service_grades)
    val updateTitle = stringResource(R.string.campus_service_update)
    val creditsTitle = stringResource(R.string.campus_service_credits)

    val examsSubtitle = when {
        preview.nextExam != null -> listOfNotNull(
            preview.nextExam.date.takeLast(5).takeIf { it.isNotBlank() },
            preview.nextExam.startTime.takeIf { it.isNotBlank() },
            preview.nextExam.location.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { preview.nextExam.title }
        preview.examCount > 0 -> stringResource(R.string.campus_home_exam_all_done)
        else -> stringResource(R.string.campus_service_exams_empty)
    }
    val gradesSubtitle = when {
        preview.latestGradeLabel.isNotBlank() -> preview.latestGradeLabel
        preview.gradeCount > 0 -> stringResource(R.string.campus_service_grades_summary, preview.gradeCount)
        else -> stringResource(R.string.campus_service_grades_empty)
    }
    val updateSubtitle = when {
        pendingCount > 0 -> stringResource(R.string.campus_home_update_pending_hint)
        lastSyncLabel.isNotEmpty() -> stringResource(R.string.campus_service_update_last, lastSyncLabel)
        preview.autoRefreshStatus.isNotBlank() -> preview.autoRefreshStatus
        else -> stringResource(R.string.campus_service_update_never)
    }
    val hasCreditReq = preview.hasRequirementTarget && preview.requiredCredits > 0.0
    val hasGradeCredits = !hasCreditReq && (preview.gradeCount > 0 || preview.earnedCredits > 0.0 || preview.requiredCredits > 0.0)
    val creditGroupLabel = when (preview.creditPrimaryGroup) {
        "毕业学分要求" -> stringResource(R.string.campus_credits_group_graduation)
        "公选课学分要求" -> stringResource(R.string.campus_credits_group_public)
        else -> preview.creditPrimaryGroup
    }
    val creditsSubtitle = when {
        hasCreditReq && preview.hasPublicElectiveTarget -> stringResource(
            R.string.campus_credits_public_pair,
            CampusCreditsCalculator.formatCredit(preview.publicElectiveEarned),
            CampusCreditsCalculator.formatCredit(preview.publicElectiveRequired),
        )
        hasCreditReq -> {
            val remaining = (preview.requiredCredits - preview.earnedCredits).coerceAtLeast(0.0)
            if (remaining <= 0.01) stringResource(R.string.campus_credits_done)
            else stringResource(R.string.campus_credits_remaining, CampusCreditsCalculator.formatCredit(remaining))
        }
        hasGradeCredits && preview.failedGradeCount > 0 -> stringResource(
            R.string.campus_credits_courses_and_failed,
            preview.gradeCount,
            preview.failedGradeCount,
        )
        hasGradeCredits && preview.gradeCount > 0 -> stringResource(
            R.string.campus_home_grade_count,
            preview.gradeCount,
        )
        hasGradeCredits -> stringResource(
            R.string.campus_home_credits_earned_only,
            CampusCreditsCalculator.formatCredit(preview.earnedCredits),
        )
        else -> stringResource(R.string.campus_service_credits_empty)
    }

    val examHeroPrimary = when (val days = preview.nextExamDaysLeft) {
        null -> null
        0 -> stringResource(R.string.campus_home_exam_today)
        1 -> stringResource(R.string.campus_home_exam_tomorrow)
        else -> stringResource(R.string.campus_home_exam_in_days, days)
    }
    val examMiniPreview = preview.nextExam?.let { next ->
        val timeRange = listOf(next.startTime, next.endTime).filter { it.isNotBlank() }.joinToString("-")
        val timeLine = listOfNotNull(
            next.date.takeLast(5).takeIf { it.isNotBlank() },
            timeRange.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        val locationLine = listOfNotNull(
            next.location.trim().takeIf { it.isNotEmpty() },
            next.seat.trim().takeIf { it.isNotEmpty() }?.let { if (it.contains("座")) it else "${it}座" },
        ).joinToString(" · ")
        CampusExamMiniPreview(
            title = next.title,
            countdown = examHeroPrimary.orEmpty(),
            urgent = (preview.nextExamDaysLeft ?: Int.MAX_VALUE) <= 3,
            timeLine = timeLine,
            locationLine = locationLine,
            moreCount = preview.upcomingExamCount,
        )
    }
    val (gradeHero, gradeUnit) = when {
        preview.weightedGpa != null -> String.format(Locale.US, "%.2f", preview.weightedGpa) to stringResource(R.string.campus_home_gpa_unit)
        preview.averageScore != null -> String.format(Locale.US, "%.1f", preview.averageScore) to stringResource(R.string.campus_home_avg_unit)
        preview.gradeCount > 0 -> preview.gradeCount.toString() to stringResource(R.string.campus_home_grade_count, preview.gradeCount).removePrefix(preview.gradeCount.toString()).trim()
        else -> null to null
    }
    val gradeHeadline = if (preview.gradeCount > 0 && (preview.weightedGpa != null || preview.averageScore != null)) {
        stringResource(R.string.campus_home_grade_count, preview.gradeCount)
    } else null
    val updateHero = when {
        pendingCount > 0 -> stringResource(R.string.campus_home_update_pending, pendingCount)
        preview.lastRemoteCourseCount > 0 -> stringResource(R.string.campus_home_update_courses, preview.lastRemoteCourseCount)
        preview.lastSyncTimeMs > 0L -> stringResource(R.string.campus_home_update_up_to_date)
        else -> null
    }
    val creditRatio = if (hasCreditReq) {
        (preview.earnedCredits / preview.requiredCredits).toFloat().coerceIn(0f, 1f)
    } else null
    val creditHero = when {
        hasCreditReq || hasGradeCredits -> CampusCreditsCalculator.formatCredit(preview.earnedCredits)
        else -> null
    }
    val creditUnit = when {
        hasCreditReq -> "/ ${CampusCreditsCalculator.formatCredit(preview.requiredCredits)}"
        hasGradeCredits -> stringResource(R.string.campus_credits_unit)
        else -> null
    }
    val creditHeadline = when {
        hasCreditReq -> creditGroupLabel.takeIf { it.isNotBlank() }
        hasGradeCredits && preview.requiredCredits > 0.0 -> stringResource(
            R.string.campus_credits_earned_of_total,
            CampusCreditsCalculator.formatCredit(preview.earnedCredits),
            CampusCreditsCalculator.formatCredit(preview.requiredCredits),
        )
        else -> null
    }

    val schoolIcon = ImageVector.vectorResource(R.drawable.ic_settings_campus_life)

    val schoolCard = CampusCardSnapshot(
        schoolTitle, schoolSubtitle, schoolIcon,
        CampusControlTokens.AccentSchool, signedIn, isFullRow = true,
        avatarBitmap = userAvatarBitmap,
    )
    val examCard = CampusCardSnapshot(
        examsTitle, examsSubtitle, Icons.Rounded.EventNote,
        CampusControlTokens.AccentExams, false, isFullRow = false,
        examPreview = examMiniPreview,
    )
    val gradeCard = CampusCardSnapshot(
        gradesTitle, gradesSubtitle, Icons.Rounded.Grade,
        CampusControlTokens.AccentGrades, false, isFullRow = false,
        heroValue = gradeHero,
        heroUnit = gradeUnit?.takeIf { it.isNotBlank() },
        headline = gradeHeadline,
    )
    val wideUpdate = preview.academic.size % 2 == 1 || !preview.hasCampusServices
    val updateCard = CampusCardSnapshot(
        if (wideUpdate && pendingCount > 0) {
            "$updateTitle · ${stringResource(R.string.campus_home_update_pending, pendingCount)}"
        } else updateTitle,
        updateSubtitle, Icons.Rounded.Sync, CampusControlTokens.AccentUpdate,
        highlighted = wideUpdate && pendingCount > 0,
        isFullRow = wideUpdate,
        heroValue = updateHero,
        heroAccent = if (pendingCount > 0) CampusControlTokens.AccentUpdate else CampusControlTokens.TextPrimary,
    )
    val creditCard = CampusCardSnapshot(
        creditsTitle, creditsSubtitle, Icons.Rounded.WorkspacePremium,
        CampusControlTokens.AccentCredits, false, isFullRow = false,
        heroValue = creditHero,
        heroUnit = creditUnit,
        headline = creditHeadline,
        progressFraction = creditRatio,
    )
    val extension = preview.records?.extension
    val hasUtilities = !extension?.utilities.isNullOrEmpty()
    val classroomCard = CampusCardSnapshot(
        stringResource(R.string.campus_classrooms_title),
        stringResource(R.string.campus_classrooms_hint),
        Icons.Rounded.MeetingRoom, CampusControlTokens.AccentGrades, false, isFullRow = !hasUtilities,
    )
    val utilitiesCard = CampusCardSnapshot(
        stringResource(R.string.campus_utilities_title),
        stringResource(R.string.campus_utilities_hint),
        Icons.Rounded.Bolt, CampusControlTokens.AccentUpdate, false, isFullRow = extension?.classrooms == null,
    )
    val aiAssistantCard = CampusCardSnapshot(
        stringResource(R.string.campus_service_ai_assistant),
        stringResource(R.string.campus_service_ai_assistant_hint),
        CouiIcons.Filled.AI,
        Color.Unspecified,
        false,
        isFullRow = true,
        ambientGlowColor = CampusControlTokens.AccentAssistant,
    )

    fun triggerReviewOnHome() {
        AutoRefreshReviewStore.reopenReview()
        pull.collapse()
    }

    val scroll = rememberScrollState()
    val direction = LocalLayoutDirection.current
    val contourCache = rememberCampusContourCache()
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val homeBakedBackdrop = if (usesGlow && couiMaterialEnabled && !superPerformance &&
        cardBackdrop != null && Build.VERSION.SDK_INT >= 33
    ) {
        rememberCouiGlassBackdrop(cardBackdrop).also { it.RetainWhileComposed() }
    } else null
    val lightUnderlay = LocalAdaptiveGlass.current.lightGlass
    CompositionLocalProvider(
        LocalCampusContourCache provides contourCache,
        LocalCampusBakedBackdrop provides homeBakedBackdrop,
        LocalCampusLightUnderlay provides lightUnderlay,
    ) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                pull.updateViewportHeight(it.height.toFloat())
            }
            .campusControlCenterPull(
                state = pull, enabled = true, onPanel = true,
                canDrag = { dy -> if (dy > 0f) !scroll.canScrollBackward else !scroll.canScrollForward },
            ),
    ) {
        val startMargin = safeInsets.calculateStartPadding(direction)
        val endMargin = safeInsets.calculateEndPadding(direction)
        val safeWidth = (maxWidth - startMargin - endMargin).coerceAtLeast(1.dp)
        val available = CampusGridMetrics.contentWidth(safeWidth)
        val contentHeight = maxHeight - safeInsets.calculateTopPadding() - safeInsets.calculateBottomPadding()
        val hasAiCapsule = aiAssistantPage != null
        val refHeight = when {
            preview.hasCampusServices && hasAiCapsule -> 456f
            preview.hasCampusServices -> 380f
            hasAiCapsule -> 228f
            else -> 152f
        }
        val indicatorHeight = if (extension != null) 22.dp else 0.dp
        val heightLimit = (contentHeight - 102.dp - indicatorHeight) * (290f / refHeight)
        val gridWidth = minOf(available, CampusGridMetrics.MaxGridWidth, heightLimit.coerceAtLeast(290.dp))
        val grid = remember(gridWidth, preview.hasCampusServices) { CampusGridMetrics(gridWidth, preview.hasCampusServices) }
        val gridBackdrop = cardBackdrop ?: backdrop
        // Scrim gesture layer. When real API 31+ panel mix runs on HomeSceneLayers (LUMINOSITY #6E000000
        // + OVERLAY #1C808080), keep this transparent so the wallpaper is not double-darkened.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (usesRealPanelMix) Modifier
                    else Modifier
                        .graphicsLayer { alpha = pull.clampedExpand }
                        .background(Color(0x6E000000))
                        .background(Color(0x14808080))
                ),
        )

        val activeService = pull.selectedService
        val hiddenCard = activeService?.takeIf { pull.sourceHidden }
        val dashboardOffscreen = activeService != null && !pull.detailSettled
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = pull.morphFraction
                    scaleX = lerp(1f, CampusControlMotion.BackgroundRestScale, progress)
                    scaleY = scaleX
                    alpha = (1f - progress * 1.45f).coerceIn(0f, 1f)
                    compositingStrategy = if (dashboardOffscreen) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                .drawWithContent { if (pull.gridVisible) drawContent() }
                .then(if (activeService != null) Modifier.clearAndSetSemantics {} else Modifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = pull.phase == CampusControlPhase.Expanded,
                ) { pull.collapse() }
                .verticalScroll(scroll, overscrollEffect = null)
                .padding(
                    top = safeInsets.calculateTopPadding() + 22.dp,
                    bottom = safeInsets.calculateBottomPadding() + 24.dp,
                    start = startMargin,
                    end = endMargin,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(grid.gap),
        ) {
            // Keep the badge on the title’s optical centre, including when a refresh action is present.
            Row(
                modifier = Modifier
                    .widthIn(max = gridWidth)
                    .fillMaxWidth()
                    .onSizeChanged { pull.updateHeaderHeight(it.height.toFloat()) }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .graphicsLayer {
                        alpha = pull.rowRevealProgress(0)
                        scaleX = pull.rowScale(0)
                        scaleY = scaleX
                        translationY = pull.rowOffsetPx(0)
                    }
                    .drawWithContent { if (pull.rowRevealProgress(0) > 0.001f) drawContent() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.campus_title),
                        modifier = Modifier.weight(1f, fill = false),
                        color = CampusControlTokens.TextPrimary,
                        fontSize = 27.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Lift the capsule bottom edge up onto the CJK glyph bottom stroke
                    // (Text lineHeight 34sp vs 27sp adds ~5.5sp below the visible strokes).
                    val betaBottomLift = with(LocalDensity.current) { 5.5.sp.toDp() }
                    PreferenceBadge(
                        text = stringResource(R.string.campus_beta_badge),
                        color = CampusControlTokens.TextPrimary,
                        outlined = true,
                        modifier = Modifier.padding(bottom = betaBottomLift),
                    )
                }
                if (preview.academic.any { it != CampusServiceId.Update }) {
                    CampusControlCardSurface(
                        backdrop = gridBackdrop,
                        preblurred = cardBackdrop != null,
                        highlighted = false,
                        cornerRadius = 999.dp,
                        cornerWeight = 2f,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !refreshingAll,
                                role = Role.Button,
                                onClick = ::refreshAllCampusData,
                            ),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (refreshingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = CampusControlTokens.TextPrimary,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_refresh),
                                    contentDescription = stringResource(R.string.campus_home_refresh_all),
                                    tint = CampusControlTokens.TextPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Row 1: Full-width school capsule.
            CampusControlRowCard(
                backdrop = gridBackdrop,
                preblurred = cardBackdrop != null,
                highlighted = signedIn,
                title = schoolTitle,
                subtitle = schoolSubtitle,
                accent = CampusControlTokens.AccentSchool,
                icon = schoolIcon,
                avatarBitmap = userAvatarBitmap,
                rowIndex = 1,
                pull = pull,
                grid = grid,
                hidden = hiddenCard == CampusServiceId.Login,
                modifier = Modifier
                    .widthIn(max = gridWidth)
                    .fillMaxWidth()
                    .onGloballyPositioned { cardBounds[CampusServiceId.Login] = it.boundsInRoot() },
                onClick = { pull.openService(CampusServiceId.Login, cardBounds[CampusServiceId.Login]) },
            )

            if (preview.hasCampusServices) {
                // The school, assistant and last sync stay in the outer column.
                key(preview.packId) {
                    val services = listOfNotNull(
                        CampusServiceId.Classrooms.takeIf { extension?.classrooms != null },
                        CampusServiceId.Utilities.takeIf { hasUtilities },
                    )
                    val cards = mapOf(
                        CampusServiceId.Exams to examCard, CampusServiceId.Grades to gradeCard,
                        CampusServiceId.Update to updateCard, CampusServiceId.Credits to creditCard,
                        CampusServiceId.Classrooms to classroomCard, CampusServiceId.Utilities to utilitiesCard,
                    )
                    CampusServicePager(
                        academicCount = preview.academic.size,
                        extensionCount = services.size,
                        modifier = Modifier.widthIn(max = gridWidth).fillMaxWidth(),
                        grid = grid,
                        pull = pull,
                    ) { page ->
                        val tiles = if (page == 0) preview.academic else services
                        for ((index, row) in tiles.chunked(2).withIndex()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(grid.gap)) {
                                for (id in row) {
                                    val card = cards.getValue(id)
                                    val modifier = Modifier.weight(1f).onGloballyPositioned { cardBounds[id] = it.boundsInRoot() }
                                    val open: () -> Unit = {
                                        if (id == CampusServiceId.Update && pendingCount > 0) triggerReviewOnHome()
                                        else pull.openService(id, cardBounds[id])
                                    }
                                    if (card.isFullRow) {
                                        CampusControlRowCard(
                                            backdrop = gridBackdrop, preblurred = cardBackdrop != null,
                                            title = card.title, subtitle = card.subtitle, accent = card.accent,
                                            icon = card.icon, highlighted = card.highlighted, rowIndex = index + 2,
                                            pull = pull, grid = grid, hidden = hiddenCard == id, modifier = modifier, onClick = open,
                                        )
                                    } else {
                                        CampusControlGridTile(
                                            backdrop = gridBackdrop, preblurred = cardBackdrop != null,
                                            card = card, rowIndex = index + 2, pull = pull, grid = grid,
                                            hidden = hiddenCard == id, modifier = modifier, onClick = open,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Unadapted school / auto-refresh fallback: single Timetable Sync feature card only.
                CampusControlRowCard(
                    backdrop = gridBackdrop,
                    preblurred = cardBackdrop != null,
                    highlighted = updateCard.highlighted,
                    title = updateCard.title,
                    subtitle = updateCard.subtitle,
                    accent = CampusControlTokens.AccentUpdate,
                    icon = Icons.Rounded.Sync,
                    rowIndex = 2,
                    pull = pull,
                    grid = grid,
                    hidden = hiddenCard == CampusServiceId.Update,
                    modifier = Modifier
                        .widthIn(max = gridWidth)
                        .fillMaxWidth()
                        .onGloballyPositioned { cardBounds[CampusServiceId.Update] = it.boundsInRoot() },
                    onClick = {
                        if (pendingCount > 0) triggerReviewOnHome()
                        else pull.openService(CampusServiceId.Update, cardBounds[CampusServiceId.Update])
                    },
                )
            }

            if (aiAssistantPage != null) {
                // Bottom independent rounded-rectangle card expanding into full-screen AI Assistant
                // through the exact same CampusCardMorphContainer transition as every other card.
                CampusControlRowCard(
                    backdrop = gridBackdrop,
                    preblurred = cardBackdrop != null,
                    highlighted = false,
                    title = aiAssistantCard.title,
                    subtitle = aiAssistantCard.subtitle,
                    accent = Color.Unspecified,
                    glowColor = CampusControlTokens.AccentAssistant,
                    icon = CouiIcons.Filled.AI,
                    rowIndex = if (preview.hasCampusServices) 4 else 3,
                    pull = pull,
                    grid = grid,
                    hidden = hiddenCard == CampusServiceId.Assistant,
                    modifier = Modifier
                        .widthIn(max = gridWidth)
                        .fillMaxWidth()
                        .onGloballyPositioned { cardBounds[CampusServiceId.Assistant] = it.boundsInRoot() },
                    onClick = {
                        pull.openService(CampusServiceId.Assistant, cardBounds[CampusServiceId.Assistant])
                    },
                )
            }

            if (signedIn && latestCapSyncLabel.isNotEmpty()) {
                val footerRowIndex = when {
                    preview.hasCampusServices && aiAssistantPage != null -> 5
                    preview.hasCampusServices || aiAssistantPage != null -> 4
                    else -> 3
                }
                Text(
                    text = stringResource(R.string.campus_home_last_sync, latestCapSyncLabel),
                    color = CampusControlTokens.TextSecondary.copy(alpha = 0.72f),
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = gridWidth)
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .graphicsLayer {
                            alpha = pull.rowRevealProgress(footerRowIndex)
                            scaleX = pull.rowScale(footerRowIndex)
                            scaleY = scaleX
                            translationY = pull.rowOffsetPx(footerRowIndex)
                        }
                        .drawWithContent { if (pull.rowRevealProgress(footerRowIndex) > 0.001f) drawContent() },
                )
            }
        }

        // Seamless card-to-page morph aligned with AnchoredDetailActivityMorph + SharedViewFallbackMotion.
        if (activeService != null) {
            CampusCardMorphContainer(
                service = activeService,
                snapshot = when (activeService) {
                    CampusServiceId.Login -> schoolCard
                    CampusServiceId.Exams -> examCard
                    CampusServiceId.Grades -> gradeCard
                    CampusServiceId.Update -> updateCard
                    CampusServiceId.Credits -> creditCard
                    CampusServiceId.Classrooms -> classroomCard
                    CampusServiceId.Utilities -> utilitiesCard
                    CampusServiceId.Assistant -> aiAssistantCard
                },
                sourceBounds = pull.activeMorphSourceBounds,
                grid = grid,
                pull = pull,
                records = preview.records,
                backdrop = backdrop,
                cardBackdrop = cardBackdrop,
                panelBackdrop = panelBackdrop,
                appState = appState,
                aiAssistantPage = aiAssistantPage,
                onDataChanged = { previewVersion++ },
                onOpenService = { next ->
                    pull.openService(next, cardBounds[next] ?: pull.activeMorphSourceBounds)
                },
                onReviewStaged = ::triggerReviewOnHome,
                onImportDraft = onImportDraft?.let { callback ->
                    { draft ->
                        pull.resetImmediate()
                        callback(draft)
                    }
                },
                onBack = { pull.closeService() },
            )
        }
    }
    }
}

@Composable
private fun CampusControlRowCard(
    backdrop: Backdrop?,
    highlighted: Boolean,
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    rowIndex: Int,
    pull: CampusPullState,
    grid: CampusGridMetrics,
    preblurred: Boolean,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    glowColor: Color = accent,
    avatarBitmap: Bitmap? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(
            durationMillis = if (pressed) 200 else 340,
            easing = if (pressed) TilePressDownEasing else TilePressResumeEasing,
        ),
        label = "campusRowPress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = if (hidden) 0f else pull.rowRevealProgress(rowIndex)
                scaleX = pull.rowScale(rowIndex) * pressScale
                scaleY = scaleX
                translationY = pull.rowOffsetPx(rowIndex)
            }
            .drawWithContent { if (!hidden && pull.rowRevealProgress(rowIndex) > 0.001f) drawContent() },
    ) {
        CampusControlCardSurface(
            backdrop = backdrop,
            highlighted = highlighted,
            preblurred = preblurred,
            controlOutline = true,
            cornerRadius = grid.rowRadius,
            cornerWeight = CampusControlTokens.CardCornerWeight,
            ambientGlowColor = glowColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(grid.rowHeight)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !hidden,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            CampusRowContent(grid.rowHeight, highlighted, title, subtitle, accent, icon, avatarBitmap)
        }
    }
}

@Composable
private fun CampusRowContent(
    rowHeight: Dp,
    highlighted: Boolean,
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    avatarBitmap: Bitmap?,
) {
    val titleColor = if (highlighted) CampusControlTokens.HighlightTextPrimary else CampusControlTokens.TextPrimary
    val subtitleColor = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val arrowTint = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val horizontalPad = (rowHeight * 0.25f).coerceIn(14.dp, 20.dp)
    val avatarSize = (rowHeight * 0.70f).coerceIn(40.dp, 48.dp)
    val iconSize = (rowHeight * 0.56f).coerceIn(32.dp, 40.dp)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (avatarBitmap != null) {
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .border(
                        width = 1.dp,
                        color = if (highlighted) Color(0x26000000) else Color(0x38FFFFFF),
                        shape = CircleShape,
                    ),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(iconSize),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = CouiIcons.Next,
            contentDescription = null,
            tint = arrowTint,
            modifier = Modifier.size(width = 12.dp, height = 24.dp),
        )
    }
}

@Composable
private fun CampusControlGridTile(
    backdrop: Backdrop?,
    card: CampusCardSnapshot,
    rowIndex: Int,
    pull: CampusPullState,
    grid: CampusGridMetrics,
    preblurred: Boolean,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(
            durationMillis = if (pressed) 200 else 340,
            easing = if (pressed) TilePressDownEasing else TilePressResumeEasing,
        ),
        label = "campusTilePress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = if (hidden) 0f else pull.rowRevealProgress(rowIndex)
                scaleX = pull.rowScale(rowIndex) * pressScale
                scaleY = scaleX
                translationY = pull.rowOffsetPx(rowIndex)
            }
            .drawWithContent { if (!hidden && pull.rowRevealProgress(rowIndex) > 0.001f) drawContent() },
    ) {
        CampusControlCardSurface(
            backdrop = backdrop,
            highlighted = false,
            preblurred = preblurred,
            controlOutline = true,
            cornerRadius = grid.tileRadius,
            ambientGlowColor = card.ambientGlowColor,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !hidden,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            CampusTileContent(card, grid.tileSide)
        }
    }
}

// Use the same content for the stationary card and the moving source of the detail transition.
@Composable
private fun CampusTileContent(card: CampusCardSnapshot, side: Dp) {
    val compact = side < 148.dp || LocalDensity.current.fontScale > 1.15f
    val inset = minOf(21.dp, side * 0.10f)
    val primary = CampusControlTokens.TextPrimary
    val secondary = CampusControlTokens.TextSecondary
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = inset, end = inset, top = inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            Icon(card.icon, null, tint = card.accent, modifier = Modifier.size(if (compact) 19.dp else 21.dp))
            Text(
                card.title, modifier = Modifier.weight(1f), color = primary,
                fontSize = if (compact) 13.sp else 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(CouiIcons.Next, null, tint = secondary, modifier = Modifier.size(10.dp, 20.dp))
        }
        val exam = card.examPreview
        if (exam != null) {
            // Simplified todo-style mini card showing only this exam's relevant info.
            val miniInset = (inset * 0.85f).coerceAtLeast(10.dp)
            val cardShape = CouiShape(14.dp, 2.5f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = miniInset, end = miniInset, top = if (compact) 8.dp else 10.dp, bottom = miniInset),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(Color(0x1EFFFFFF))
                        .border(0.75.dp, Color(0x24FFFFFF), cardShape)
                        .padding(horizontal = 9.dp, vertical = if (compact) 7.dp else 9.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(if (exam.locationLine.isNotBlank()) 40.dp else 28.dp)
                                .clip(CouiCapsuleShape)
                                .background(CampusControlTokens.AccentExams),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = exam.title,
                                color = primary,
                                fontSize = if (compact) 12.sp else 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (exam.timeLine.isNotBlank()) {
                                Text(
                                    text = exam.timeLine,
                                    color = secondary,
                                    fontSize = if (compact) 10.5.sp else 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (exam.locationLine.isNotBlank()) {
                                Text(
                                    text = exam.locationLine,
                                    color = secondary,
                                    fontSize = if (compact) 10.5.sp else 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (exam.countdown.isNotBlank() || exam.moreCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (exam.countdown.isNotBlank()) {
                            Text(
                                text = exam.countdown,
                                color = if (exam.urgent) CampusControlTokens.AccentExams else secondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(CouiCapsuleShape)
                                    .background(
                                        if (exam.urgent) CampusControlTokens.AccentExams.copy(alpha = 0.20f)
                                        else Color(0x1EFFFFFF),
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                            )
                        }
                        if (exam.moreCount > 1) {
                            Text(
                                text = stringResource(R.string.campus_home_exam_more, exam.moreCount),
                                color = secondary,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (card.heroValue == null) {
            // Center strictly within the remaining area below the title header.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = inset),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    card.subtitle,
                    color = secondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            // A shared middle band keeps adjacent metrics aligned even when only one has a unit.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = inset),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val shortValue = card.heroValue.length <= 5
                    val metricSize = when {
                        !shortValue -> if (compact) 16.sp else 18.sp
                        compact -> 22.sp
                        else -> 26.sp
                    }
                    Text(
                        card.heroValue, modifier = Modifier.alignByBaseline(),
                        color = card.heroAccent, fontSize = metricSize, lineHeight = metricSize * 1.16f,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!card.heroUnit.isNullOrBlank()) {
                        Text(
                            card.heroUnit, modifier = Modifier.alignByBaseline(), color = secondary,
                            fontSize = if (compact) 11.sp else 12.sp, lineHeight = 15.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = inset, end = inset, bottom = inset)
                    .height(if (card.progressFraction != null && !card.headline.isNullOrBlank()) {
                        if (compact) 40.dp else 44.dp
                    } else if (compact) 33.dp else 39.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom),
            ) {
                if (card.progressFraction != null) {
                    if (!card.headline.isNullOrBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                card.headline, modifier = Modifier.weight(1f), color = primary,
                                fontSize = if (compact) 11.sp else 12.sp, lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${(card.progressFraction * 100f).roundToInt()}%", color = card.accent,
                                fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).height(5.dp)
                            .clip(CouiCapsuleShape).background(Color(0x2EFFFFFF)),
                    ) {
                        Box(Modifier.fillMaxWidth(card.progressFraction).fillMaxHeight()
                            .clip(CouiCapsuleShape).background(card.accent))
                    }
                } else if (!card.headline.isNullOrBlank()) {
                    Text(
                        card.headline, color = primary, fontSize = 13.sp, lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.subtitle, modifier = Modifier.weight(1f), color = secondary,
                        fontSize = if (compact) 11.sp else 12.sp, lineHeight = 15.sp,
                        maxLines = if (card.headline == null && card.progressFraction == null) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.progressFraction != null && card.headline.isNullOrBlank()) {
                        Text(
                            "${(card.progressFraction * 100f).roundToInt()}%", color = card.accent,
                            fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

// Use the shared opening/closing clock in both directions. The real page is laid out once
// at the viewport size. Only the short-lived source material needs changing constraints.
@Composable
private fun CampusCardMorphContainer(
    service: CampusServiceId,
    snapshot: CampusCardSnapshot,
    sourceBounds: Rect?,
    grid: CampusGridMetrics,
    pull: CampusPullState,
    records: CampusRecordsSnapshot?,
    backdrop: Backdrop?,
    cardBackdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    appState: AppState?,
    aiAssistantPage: (@Composable (backdrop: Backdrop?, panelBackdrop: Backdrop?, onBack: () -> Unit) -> Unit)?,
    onDataChanged: () -> Unit,
    onOpenService: (CampusServiceId) -> Unit,
    onReviewStaged: () -> Unit,
    onImportDraft: ((ImportDraft) -> Unit)?,
    onBack: () -> Unit,
) {
    val targetRadius = deviceScreenCornerRadiusPx()
    val settled = pull.detailSettled
    val frozen = remember(pull) { { !pull.detailSettled } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val start = sourceBounds?.takeUnless { it.isEmpty } ?: Rect(
            full.width * 0.1f, full.height * 0.25f, full.width * 0.9f, full.height * 0.45f,
        )
        val sourceRadius = if (snapshot.isFullRow) start.height * CampusGridMetrics.RowCornerRatio
            else start.width * CampusGridMetrics.TileCornerRatio
        val geometry = remember(pull, start, full, sourceRadius, targetRadius) {
            derivedStateOf {
                val t = pull.morphFraction
                sharedViewGeometry(start, full, sourceRadius, targetRadius, t, seamlessPageTravel(start, full, t))
            }
        }
        val pageAlpha = remember(pull) { derivedStateOf { campusPageAlpha(pull.morphFraction) } }
        val showSurface by remember(pull) {
            derivedStateOf { pull.sourceHidden && campusSurfaceAlpha(pull.morphFraction) > 0.001f }
        }
        if (showSurface) {
            CampusMovingCard(
                snapshot = snapshot,
                grid = grid,
                frame = { geometry.value },
                backdrop = cardBackdrop ?: backdrop,
                preblurred = cardBackdrop != null,
            )
        }

        val clip = remember { Path() }
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (settled) {
                        drawContent()
                        return@drawWithContent
                    }
                    if (pageAlpha.value <= 0f) return@drawWithContent
                    val frame = geometry.value
                    val rect = frame.rect
                    val shape = CouiShape(frame.cornerRadiusPx.toDp(), CampusControlTokens.CardCornerWeight)
                    clip.rewind()
                    clip.addOutline(shape.createOutline(rect.size, layoutDirection, this))
                    // Keep the title at the top of the expanding card. Drawing the transform outside
                    // the page layer leaves its scrolling content and backdrop in window coordinates.
                    val factor = maxOf(rect.width / full.width, rect.height / full.height)
                    withTransform({ translate(rect.left, rect.top) }) {
                        clipPath(clip) {
                            withTransform({
                                translate((rect.width - full.width * factor) / 2f, 0f)
                                scale(factor, factor, Offset.Zero)
                            }) { this@drawWithContent.drawContent() }
                        }
                    }
                }
                .then(if (settled) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            // Keep the settled-size secondary page in one temporary Offscreen texture while the
            // morph container transforms/clips it so live TopAppBar/bottom gradient blurs and card
            // shaders are not re-rasterized every frame. Auto releases the buffer on settle.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (settled) 1f else pageAlpha.value
                        compositingStrategy = if (settled) CompositingStrategy.Auto else CompositingStrategy.Offscreen
                    },
            ) {
                CompositionLocalProvider(
                    LocalGlassCoordinatesFrozen provides frozen,
                    LocalCampusMorphing provides !settled,
                    LocalCampusBakedBackdrop provides null,
                ) {
                    CampusSecondaryShell(
                        service = service,
                        records = records,
                        backdrop = backdrop,
                        cardBackdrop = cardBackdrop,
                        panelBackdrop = panelBackdrop,
                        appState = appState,
                        onDataChanged = onDataChanged,
                        onOpenService = onOpenService,
                        onReviewStaged = onReviewStaged,
                        onImportDraft = onImportDraft,
                        aiAssistantPage = aiAssistantPage,
                        onBack = onBack,
                    )
                }
            }
        }
        if (!settled) {
            // While the draw transform differs from layout coordinates, block taps through the mask.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

// Extend the shared handoff over the first half of the flight so a tile's title clears
// before the toolbar takes over. The last frame has no residual card tint to pop away.
internal fun campusPageAlpha(progress: Float): Float = seamlessDestinationAlpha(progress * 0.5f)

// Keep the expanding frosted card surface slightly behind the incoming page fade so the
// shared container never dips in translucency midway through the handoff.
internal fun campusSurfaceAlpha(progress: Float): Float =
    1f - OutgoingCardFadeEasing.transform(((progress - 0.12f) / 0.42f).coerceIn(0f, 1f))

@Composable
private fun CampusMovingCard(
    snapshot: CampusCardSnapshot,
    grid: CampusGridMetrics,
    frame: () -> HomeAnchoredMorphGeometry,
    backdrop: Backdrop?,
    preblurred: Boolean,
) {
    val usesGlow = LocalVisualEffects.current.usesGlowMaterials
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val contour = LocalCouiContourGlowEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val height = if (snapshot.isFullRow) grid.rowHeight else grid.tileSide
    val width = if (snapshot.isFullRow) grid.tileSide * 2 + grid.gap else grid.tileSide
    val useGlowLightLayer = usesGlow && couiMaterialEnabled && !superPerformance &&
        preblurred && Build.VERSION.SDK_INT >= 33
    val useFastDrawPath = useGlowLightLayer || superPerformance || backdrop == null || (usesGlow && !couiMaterialEnabled)
    if (useFastDrawPath) {
        val lightUnderlay = LocalCampusLightUnderlay.current
        val fill = when {
            useGlowLightLayer && snapshot.highlighted -> CampusControlTokens.TranslucentHighlightedFill
            useGlowLightLayer -> CampusControlTokens.translucentCardFill(lightUnderlay)
            snapshot.highlighted -> Color(0xDCE6E8EC)
            else -> Color(0xD4494C54)
        }
        val morphPath = remember { Path() }
        val morphContour = remember(useGlowLightLayer) {
            if (useGlowLightLayer && Build.VERSION.SDK_INT >= 33) CouiContour(style = CouiContourStyle.Panel) else null
        }
        val morphContourPaint = remember(morphContour) {
            morphContour?.let { Paint(Paint.ANTI_ALIAS_FLAG) }
        }
        val bakedBackdrop = if (useGlowLightLayer && !snapshot.highlighted) LocalCampusBakedBackdrop.current else null
        val hostCoordsRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
        Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (bakedBackdrop != null) {
                            Modifier.onGloballyPositioned { hostCoordsRef[0] = it }
                        } else Modifier
                    )
                    .graphicsLayer { alpha = campusSurfaceAlpha(frame().expansionProgress) }
                    .drawBehind {
                        val current = frame()
                        val rect = current.rect
                        if (rect.width <= 1f || rect.height <= 1f) return@drawBehind
                        val shape = CouiShape(current.cornerRadiusPx.toDp(), CampusControlTokens.CardCornerWeight)
                        morphPath.rewind()
                        morphPath.addOutline(shape.createOutline(rect.size, layoutDirection, this))
                        withTransform({ translate(rect.left, rect.top) }) {
                            clipPath(morphPath) {
                                val hostCoords = hostCoordsRef[0]?.takeIf { it.isAttached }
                                if (bakedBackdrop != null && hostCoords != null) {
                                    withTransform({ translate(-rect.left, -rect.top) }) {
                                        bakedBackdrop.draw(this@drawBehind, hostCoords)
                                    }
                                } else {
                                    drawRect(fill, size = rect.size)
                                }
                                if (useGlowLightLayer && contour && morphContour != null &&
                                    morphContourPaint != null && Build.VERSION.SDK_INT >= 33
                                ) {
                                    drawCampusAuthenticContour(
                                        contour = morphContour,
                                        paint = morphContourPaint,
                                        virtualSize = rect.size,
                                        cornerRadiusPx = current.cornerRadiusPx,
                                        cornerWeight = CampusControlTokens.CardCornerWeight,
                                        highlighted = snapshot.highlighted,
                                        dark = true,
                                    )
                                }
                            }
                        }
                    },
            )
            Box(
                Modifier
                    .requiredSize(width, height)
                    .graphicsLayer {
                        val current = frame()
                        val rect = current.rect
                        val t = current.expansionProgress
                        val sourceAlpha = 1f - OutgoingCardFadeEasing.transform((t / 0.28f).coerceIn(0f, 1f))
                        alpha = sourceAlpha * campusSurfaceAlpha(t)
                        translationX = rect.left + (rect.width - size.width) * 0.5f
                        translationY = rect.top
                    },
            ) {
                if (snapshot.isFullRow) {
                    CampusRowContent(
                        grid.rowHeight, snapshot.highlighted, snapshot.title, snapshot.subtitle,
                        snapshot.accent, snapshot.icon, snapshot.avatarBitmap,
                    )
                } else {
                    CampusTileContent(snapshot, grid.tileSide)
                }
            }
        }
        return
    }

    val density = LocalDensity.current
    val current = frame()
    val rect = current.rect
    val t = current.expansionProgress
    val sourceAlpha = 1f - OutgoingCardFadeEasing.transform((t / 0.28f).coerceIn(0f, 1f))
    CampusControlCardSurface(
        backdrop = backdrop,
        preblurred = preblurred,
        highlighted = snapshot.highlighted,
        cornerRadius = with(density) { current.cornerRadiusPx.toDp() },
        controlOutline = true,
        ambientGlowColor = snapshot.ambientGlowColor,
        interactiveSpotlight = false,
        modifier = Modifier
            .absoluteOffset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .graphicsLayer { alpha = campusSurfaceAlpha(t) }
            .clearAndSetSemantics {},
    ) {
        if (sourceAlpha > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .requiredSize(width, height)
                    .graphicsLayer { alpha = sourceAlpha },
            ) {
                if (snapshot.isFullRow) {
                    CampusRowContent(
                        grid.rowHeight, snapshot.highlighted, snapshot.title, snapshot.subtitle,
                        snapshot.accent, snapshot.icon, snapshot.avatarBitmap,
                    )
                } else {
                    CampusTileContent(snapshot, grid.tileSide)
                }
            }
        }
    }
}
