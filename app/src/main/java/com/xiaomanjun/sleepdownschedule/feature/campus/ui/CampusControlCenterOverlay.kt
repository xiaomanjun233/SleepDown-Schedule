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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import androidx.compose.ui.res.vectorResource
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
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.ui.settings.PreferenceBadge
import com.xiaomanjun.sleepdownschedule.ui.time.rememberCurrentMinute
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
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.autoSyncCampusExamsToSchedule
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.sharedViewGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessDestinationAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.seamlessPageTravel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

// ColorOS 17 `PressFeedbackHelper.java`: 1.0 -> 0.92 (200ms down, 340ms up).
private val TilePressDownEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
private val TilePressResumeEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
private val OutgoingCardFadeEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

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

@Composable
private fun rememberCampusControlPreview(visible: Boolean, version: Int): CampusControlPreview {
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
            val boundary = androidx.compose.runtime.snapshotFlow { minute.value }
                .first { !records.examAgenda.isCurrentAt(it) }
            val updated = withContext(Dispatchers.Default) {
                loaded.withExamAgenda(CampusExamAgenda(records.exams, boundary))
            }
            if (preview === loaded) preview = updated
        }
    }
    return loaded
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
    val direct = pull.assistantOrigin
    if (direct != null) {
        // Do not load the dashboard, sync exams, or render the grid behind a Day view chat.
        LaunchedEffect(direct) {
            // Keep the original card visible until the root overlay has its first layout.
            androidx.compose.runtime.withFrameNanos { }
            pull.assistantLaidOut(direct)
        }
        Box(modifier.fillMaxSize()) {
            CampusPanelScrim(pull, backdrop)
            CampusPageMorph(
                sourceBounds = direct.bounds,
                cardSize = CampusCardSize.Panel,
                sourceCornerRadius = direct.cornerRadius,
                progress = { pull.morphFraction },
                settled = pull.detailSettled,
                surface = { frame ->
                    direct.movingCard(frame) { if (pull.assistantReady) campusSurfaceAlpha(pull.morphFraction) else 0f }
                },
            ) {
                aiAssistantPage?.invoke(cardBackdrop ?: backdrop, panelBackdrop, pull::closeService)
            }
        }
        return
    }
    var previewVersion by remember { mutableIntStateOf(0) }
    val refresh by CampusDashboardRefresh.status.collectAsState()
    LaunchedEffect(refresh) { if (!refresh.running && refresh.schoolKey != null) previewVersion++ }
    val preview = rememberCampusControlPreview(pull.visible, previewVersion)
    val context = LocalContext.current
    var hideGpaOverride by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(hideGpaOverride) {
        val target = hideGpaOverride ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            CampusCacheStore.updateMeta(context.applicationContext) { it.copy(hideGpaOnHome = target) }
        }
        previewVersion++
    }
    LaunchedEffect(preview.hideGpaOnHome) {
        if (hideGpaOverride == preview.hideGpaOnHome) hideGpaOverride = null
    }
    if (!pull.visible) return

    val layoutKey = preview.layoutKey
    val editor = remember(layoutKey) { CampusCardEditor(context, layoutKey) }
    BackHandler(enabled = pull.visible) {
        when {
            editor.galleryVisible.value -> editor.showGallery(false)
            editor.editing -> editor.close(false)
            pull.phase == CampusControlPhase.Detail -> pull.closeService()
            else -> pull.collapse()
        }
    }
    val refreshingAll = refresh.running && refresh.schoolKey == layoutKey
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
    val hideGpa = hideGpaOverride ?: preview.hideGpaOnHome
    val (gradeHero, gradeUnit) = when {
        preview.weightedGpa != null -> {
            val gpaText = if (hideGpa) "••••" else String.format(Locale.US, "%.2f", preview.weightedGpa)
            gpaText to stringResource(R.string.campus_home_gpa_unit)
        }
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
        CampusControlTokens.AccentSchool, signedIn,
        avatarBitmap = userAvatarBitmap,
        centered = true,
        compactSubtitle = if (signedIn) stringResource(R.string.campus_account_signed_in) else "",
    )
    val examCard = CampusCardSnapshot(
        examsTitle, examsSubtitle, Icons.Rounded.EventNote,
        CampusControlTokens.AccentExams, false,
        examPreview = examMiniPreview,
    )
    val hasGpaHero = preview.weightedGpa != null
    val gradeCard = CampusCardSnapshot(
        gradesTitle, gradesSubtitle, Icons.Rounded.Grade,
        CampusControlTokens.AccentGrades, false,
        heroValue = gradeHero,
        heroUnit = gradeUnit?.takeIf { it.isNotBlank() },
        heroActionIcon = if (hasGpaHero) {
            if (hideGpa) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
        } else null,
        heroActionContentDescription = if (hasGpaHero) {
            stringResource(if (hideGpa) R.string.campus_home_show_gpa else R.string.campus_home_hide_gpa)
        } else null,
        onHeroActionClick = if (hasGpaHero) {
            { hideGpaOverride = !hideGpa }
        } else null,
        headline = gradeHeadline,
    )
    val updateCard = CampusCardSnapshot(
        updateTitle, updateSubtitle, Icons.Rounded.Sync, CampusControlTokens.AccentUpdate,
        highlighted = pendingCount > 0,
        heroValue = updateHero,
        heroAccent = if (pendingCount > 0) CampusControlTokens.AccentUpdate else CampusControlTokens.TextPrimary,
    )
    val creditCard = CampusCardSnapshot(
        creditsTitle, creditsSubtitle, Icons.Rounded.WorkspacePremium,
        CampusControlTokens.AccentCredits, false,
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
        Icons.Rounded.MeetingRoom, CampusControlTokens.AccentGrades, false, compactSubtitle = "",
    )
    val utilitiesCard = CampusCardSnapshot(
        stringResource(R.string.campus_utilities_title),
        stringResource(R.string.campus_utilities_hint),
        Icons.Rounded.Bolt, CampusControlTokens.AccentUpdate, false, compactSubtitle = "",
    )
    val aiAssistantCard = CampusCardSnapshot(
        stringResource(R.string.campus_service_ai_assistant),
        stringResource(
            if (!preview.records?.exams.isNullOrEmpty()) R.string.campus_service_ai_assistant_exams_hint
            else R.string.campus_service_ai_assistant_hint
        ),
        CouiIcons.Filled.AI,
        Color.Unspecified,
        false,
        ambientGlowColor = CampusControlTokens.AccentAssistant,
        centered = true, compactSubtitle = "",
    )

    fun triggerReviewOnHome() {
        AutoRefreshReviewStore.reopenReview()
        pull.collapse()
    }

    val available = buildList {
        add(CampusServiceId.Login)
        addAll(preview.academic)
        if (preview.academic.isEmpty() && !preview.hasCampusServices && !preview.schoolConfigured) add(CampusServiceId.Update)
        if (preview.autoRefreshOnly && CampusServiceId.Update !in this) add(CampusServiceId.Update)
        if (extension?.classrooms != null) add(CampusServiceId.Classrooms)
        if (hasUtilities) add(CampusServiceId.Utilities)
        if (aiAssistantPage != null) add(CampusServiceId.Assistant)
    }
    val items = editor.items(available)
    val cards = mapOf(
        CampusServiceId.Login to schoolCard, CampusServiceId.Exams to examCard,
        CampusServiceId.Grades to gradeCard, CampusServiceId.Update to updateCard,
        CampusServiceId.Credits to creditCard, CampusServiceId.Classrooms to classroomCard,
        CampusServiceId.Utilities to utilitiesCard, CampusServiceId.Assistant to aiAssistantCard,
    ).mapValues { (id, card) ->
        val size = items.firstOrNull { it.id == id }?.size ?: card.size
        card.copy(size = size, highlighted = card.highlighted && (!size.tall || id == CampusServiceId.Login))
    }
    // Keep position while visiting a detail, and start every new pull at the top.
    val scroll = remember(layoutKey) { ScrollState(0) }
    val boardTop = safeInsets.calculateTopPadding() + 22.dp
    val headerEdge = with(LocalDensity.current) { (boardTop + 48.dp).toPx() }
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
                state = pull, enabled = !editor.editing, onPanel = true,
                // Eligibility is sampled at DOWN. A fling that merely reaches the end
                // belongs to the list. Only a new upward stroke can close the panel.
                canStart = { point -> point.y < headerEdge || !scroll.canScrollForward },
                canDrag = { dy -> dy < 0f || !scroll.canScrollBackward },
            ),
    ) {
        val startMargin = safeInsets.calculateStartPadding(direction)
        val endMargin = safeInsets.calculateEndPadding(direction)
        val safeWidth = (maxWidth - startMargin - endMargin).coerceAtLeast(1.dp)
        val gridWidth = CampusGridMetrics.contentWidth(safeWidth)
        val grid = remember(gridWidth) { CampusGridMetrics(gridWidth) }
        val gridBackdrop = cardBackdrop ?: backdrop
        CampusPanelScrim(pull, backdrop)

        val activeService = pull.selectedService
        val hiddenCard = activeService?.takeIf { pull.sourceHidden }
        val dashboardOffscreen = activeService != null && !pull.detailSettled
        CampusBoardScaffold(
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
                .padding(start = startMargin, end = endMargin),
            pull = pull, editor = editor, items = items, grid = grid, scroll = scroll,
            panel = panelBackdrop ?: backdrop,
            material = !superPerformance && (!usesGlow || couiMaterialEnabled) && Build.VERSION.SDK_INT >= 31,
            preblurred = cardBackdrop != null,
            top = boardTop, bottom = safeInsets.calculateBottomPadding(),
            onEdit = { editor.begin(available) },
            header = { editing ->
                if (editing) {
                    CampusAddButton(editor, gridBackdrop)
                } else Row(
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
                CampusLayoutActions(
                    editing = editing, editor = editor, available = available, backdrop = gridBackdrop,
                    refreshable = preview.schoolConfigured && (preview.academic.isNotEmpty() || preview.autoRefreshOnly),
                    refreshing = refreshingAll,
                    onRefresh = {
                        if (preview.packId != null) CampusDashboardRefresh.request(context, preview.packId)
                        else preview.scheduleSchoolId?.let { CampusDashboardRefresh.requestSchedule(context, it) }
                    },
                )
            },
        ) { footerRow ->
            Box(Modifier.width(gridWidth)) {
                val config = appState?.config ?: remember { com.xiaomanjun.sleepdownschedule.model.defaultConfig() }
                CampusCardGrid(editor, items, grid, scroll, cards, config, gridBackdrop) { slot, tileModifier, foreground ->
                    val id = slot.item.id
                    CampusControlGridTile(
                        backdrop = gridBackdrop, preblurred = cardBackdrop != null,
                        card = cards.getValue(id), rowIndex = slot.row + 1, pull = pull, grid = grid,
                        editing = editor.editing, hidden = hiddenCard == id,
                        foreground = foreground,
                        modifier = tileModifier.onGloballyPositioned { cardBounds[id] = it.boundsInRoot() },
                        onClick = {
                            if (id == CampusServiceId.Update && pendingCount > 0) triggerReviewOnHome()
                            else pull.openService(id, cardBounds[id])
                        },
                    )
                }
            }
            val footer = when {
                editor.editing -> null
                refresh.failed && refresh.schoolKey == layoutKey -> stringResource(R.string.campus_layout_failure)
                signedIn && latestCapSyncLabel.isNotEmpty() -> stringResource(R.string.campus_home_last_sync, latestCapSyncLabel)
                else -> null
            }
            if (footer != null) {
                Text(
                    text = footer, color = CampusControlTokens.TextSecondary, fontSize = 12.sp,
                    lineHeight = 17.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.width(gridWidth).campusChain(pull, footerRow),
                )
            }
        }

        CampusCardGallery(
            editor = editor,
            items = items,
            cards = cards,
            backdrop = gridBackdrop,
            preblurred = cardBackdrop != null,
            bottomInset = safeInsets.calculateBottomPadding(),
            maxSheetHeight = (maxHeight - boardTop).coerceAtLeast(160.dp),
            observeSampleMotion = { pull.observeSampleMotion(0) },
        )

        // Seamless card-to-page morph aligned with AnchoredDetailActivityMorph + SharedViewFallbackMotion.
        if (activeService != null) {
            CampusCardMorphContainer(
                service = activeService,
                snapshot = cards.getValue(activeService),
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
private fun CampusRowContent(
    rowHeight: Dp,
    highlighted: Boolean,
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    avatarBitmap: Bitmap?,
    compact: Boolean,
    editing: Boolean,
) {
    val titleColor = if (highlighted) CampusControlTokens.HighlightTextPrimary else CampusControlTokens.TextPrimary
    val subtitleColor = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val arrowTint = if (highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
    val horizontalPad = if (compact) (rowHeight * 0.16f).coerceIn(9.dp, 13.dp) else (rowHeight * 0.19f).coerceIn(12.dp, 18.dp)
    val avatarSize = (rowHeight * (if (compact) 0.60f else 0.70f)).coerceIn(31.dp, 48.dp)
    val iconSize = (avatarSize * 0.58f).coerceIn(19.dp, 28.dp)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp),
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
            Box(
                Modifier.size(avatarSize).background(titleColor.copy(alpha = 0.105f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(iconSize))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = if (compact) 14.sp else 17.sp,
                lineHeight = if (compact) 18.sp else 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = if (compact) 11.sp else 13.sp,
                lineHeight = if (compact) 14.sp else 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!compact && !editing) Icon(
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
    editing: Boolean,
    hidden: Boolean,
    foreground: Modifier,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !editing) 0.965f else 1f,
        animationSpec = if (editing) LauncherDragMotion.pickup else tween(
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
            highlighted = card.highlighted,
            preblurred = preblurred,
            interactiveSpotlight = !editing,
            observeSampleMotion = {
                pull.observeSampleMotion(rowIndex)
                pressScale
            },
            controlOutline = true,
            cornerRadius = if (card.size.tall) grid.tileRadius else grid.rowRadius,
            cornerWeight = card.size.cornerWeight,
            ambientGlowColor = card.ambientGlowColor,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !hidden && !editing,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            Box(Modifier.fillMaxSize().then(foreground)) { CampusCardContent(card, grid, editing) }
        }
    }
}

// Use the same content for the stationary card and the moving source of the detail transition.
@Composable
private fun CampusCardContent(card: CampusCardSnapshot, grid: CampusGridMetrics, editing: Boolean = false) {
    if (!card.size.tall) {
        val compact = !card.size.wide
        val metric = listOfNotNull(card.heroValue, card.heroUnit).joinToString(" ")
        val detail = when {
            compact && card.compactSubtitle != null -> card.compactSubtitle
            card.examPreview != null -> if (compact) card.examPreview.countdown.ifBlank { card.examPreview.title }
                else listOf(card.examPreview.title, card.examPreview.timeLine).filter(String::isNotBlank).joinToString(" · ")
            metric.isNotBlank() -> if (compact || card.subtitle.isBlank()) metric else "$metric · ${card.subtitle}"
            else -> card.subtitle
        }
        CampusRowContent(grid.rowHeight, card.highlighted, card.title, detail, card.accent,
            card.icon, card.avatarBitmap, compact = compact, editing = editing)
        return
    }
    if (card.centered) {
        val primary = if (card.highlighted) CampusControlTokens.HighlightTextPrimary else CampusControlTokens.TextPrimary
        val secondary = if (card.highlighted) CampusControlTokens.HighlightTextSecondary else CampusControlTokens.TextSecondary
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            val iconSize = (grid.tileSide * 0.32f).coerceAtMost(56.dp)
            if (card.avatarBitmap != null) {
                Image(card.avatarBitmap.asImageBitmap(), null, Modifier.size(iconSize).clip(CircleShape), contentScale = ContentScale.Crop)
            } else {
                Icon(card.icon, null, tint = card.accent, modifier = Modifier.size(iconSize))
            }
            Text(card.title, color = primary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(top = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(card.subtitle, color = secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2,
                textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    CampusTileContent(card, grid.tileSide, editing)
}

@Composable
private fun CampusTileContent(card: CampusCardSnapshot, side: Dp, editing: Boolean) {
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
            if (!editing) Icon(CouiIcons.Next, null, tint = secondary, modifier = Modifier.size(10.dp, 20.dp))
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
                        .drawWithCache {
                            val clipOutline = Path().apply {
                                addOutline(cardShape.createOutline(size, layoutDirection, this@drawWithCache))
                            }
                            onDrawWithContent {
                                clipPath(clipOutline) { this@onDrawWithContent.drawContent() }
                            }
                        }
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
            val showHeroAction = !editing && card.onHeroActionClick != null && card.heroActionIcon != null
            val eyeBaselinePx = with(LocalDensity.current) { 18.dp.roundToPx() }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        start = inset,
                        end = if (showHeroAction) (inset - 7.dp).coerceAtLeast(0.dp) else inset,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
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
                    if (showHeroAction) {
                        Spacer(Modifier.weight(1f))
                        val eyeInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(width = 30.dp, height = 26.dp)
                                .alignBy { eyeBaselinePx }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = eyeInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = card.onHeroActionClick!!,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = card.heroActionIcon!!,
                                contentDescription = card.heroActionContentDescription,
                                tint = secondary.copy(alpha = 0.78f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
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
    CampusPageMorph(
        sourceBounds = sourceBounds, cardSize = snapshot.size,
        progress = { pull.morphFraction }, settled = pull.detailSettled,
        surface = { frame ->
            CampusMovingCard(
                snapshot = snapshot, grid = grid, frame = frame,
                backdrop = cardBackdrop ?: backdrop, preblurred = cardBackdrop != null,
            )
        },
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

@Composable
private fun CampusPanelScrim(pull: CampusPullState, backdrop: Backdrop?) {
    // HomeSceneLayers already applies the panel tint on devices with the live material.
    val tinted = Build.VERSION.SDK_INT >= 31 && !AppMaterialPreferences.effectiveSuperPerformance && backdrop != null
    Box(
        Modifier.fillMaxSize()
            .then(
                if (tinted) Modifier else Modifier
                    .graphicsLayer { alpha = pull.clampedExpand }
                    .background(Color(0x6E000000))
                    .background(Color(0x14808080))
            )
    )
}

/** Dashboard, building picker and Day view share the same source-to-viewport handoff. */
@Composable
internal fun CampusPageMorph(
    sourceBounds: Rect?,
    cardSize: CampusCardSize,
    sourceCornerRadius: Dp? = null,
    progress: () -> Float,
    settled: Boolean,
    surface: @Composable (() -> HomeAnchoredMorphGeometry) -> Unit,
    content: @Composable () -> Unit,
) {
    val targetRadius = deviceScreenCornerRadiusPx()
    val currentProgress by androidx.compose.runtime.rememberUpdatedState(progress)
    val frozen = remember(settled) { { !settled } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val start = sourceBounds?.takeUnless { it.isEmpty } ?: Rect(
            full.width * 0.1f, full.height * 0.25f, full.width * 0.9f, full.height * 0.45f,
        )
        val sourceRadius = sourceCornerRadius?.let { with(LocalDensity.current) { it.toPx() } }
            ?: start.height * if (cardSize.tall) CampusGridMetrics.TileCornerRatio else CampusGridMetrics.RowCornerRatio
        val geometry = remember(start, full, sourceRadius, targetRadius) {
            derivedStateOf {
                val t = currentProgress()
                sharedViewGeometry(start, full, sourceRadius, targetRadius, t, seamlessPageTravel(start, full, t))
            }
        }
        val pageAlpha = remember { derivedStateOf { campusPageAlpha(currentProgress()) } }
        val showSurface by remember(sourceCornerRadius) {
            derivedStateOf {
                (sourceCornerRadius != null || currentProgress() > 0.001f) && campusSurfaceAlpha(currentProgress()) > 0.001f
            }
        }
        if (showSurface) surface { geometry.value }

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
                    val shape = CouiShape(frame.cornerRadiusPx.toDp(), cardSize.pageCornerWeight(frame.expansionProgress))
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
                    content()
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
    val effects = LocalVisualEffects.current
    val couiMaterialEnabled = LocalCouiMaterialEnabled.current
    val contour = LocalCouiContourGlowEnabled.current
    val superPerformance = AppMaterialPreferences.effectiveSuperPerformance
    val height = if (snapshot.size.tall) grid.tileSide else grid.rowHeight
    val width = if (snapshot.size.wide) grid.width else grid.tileSide
    // A moving glass card otherwise resizes its sampler and remeasures its content on every
    // frame. Both modes can update a draw-only contour over the already blurred panel.
    val useContourLayer = effects.couiKitAvailable && couiMaterialEnabled && !superPerformance &&
        preblurred && Build.VERSION.SDK_INT >= 34
    val useFastDrawPath = useContourLayer || superPerformance || backdrop == null ||
        (effects.usesGlowMaterials && !couiMaterialEnabled)
    if (useFastDrawPath) {
        val lightUnderlay = LocalCampusLightUnderlay.current
        val fill = when {
            useContourLayer && snapshot.highlighted -> CampusControlTokens.TranslucentHighlightedFill
            useContourLayer -> CampusControlTokens.translucentCardFill(lightUnderlay)
            snapshot.highlighted -> Color(0xDCE6E8EC)
            else -> Color(0xD4494C54)
        }
        val morphPath = remember { Path() }
        val morphContour = remember(useContourLayer) {
            if (useContourLayer && Build.VERSION.SDK_INT >= 33) CouiContour(style = CouiContourStyle.Panel) else null
        }
        val morphContourPaint = remember(morphContour) {
            morphContour?.let { Paint(Paint.ANTI_ALIAS_FLAG) }
        }
        val bakedBackdrop = if (useContourLayer && !snapshot.highlighted) LocalCampusBakedBackdrop.current else null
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
                        val shape = CouiShape(current.cornerRadiusPx.toDp(), snapshot.size.pageCornerWeight(current.expansionProgress))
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
                                if (useContourLayer && contour && morphContour != null &&
                                    morphContourPaint != null && Build.VERSION.SDK_INT >= 33
                                ) {
                                    drawCampusAuthenticContour(
                                        contour = morphContour,
                                        paint = morphContourPaint,
                                        virtualSize = rect.size,
                                        cornerRadiusPx = current.cornerRadiusPx,
                                        cornerWeight = shape.cornerWeight,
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
                CampusCardContent(snapshot, grid)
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
        cornerWeight = snapshot.size.pageCornerWeight(t),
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
                CampusCardContent(snapshot, grid)
            }
        }
    }
}
