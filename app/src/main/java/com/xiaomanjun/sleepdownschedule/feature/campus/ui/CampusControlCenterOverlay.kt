package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.PreferenceBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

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
            withFrameNanos { }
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
    CampusExamAutoSyncEffect(preview.packId, preview.records?.exams, appState)

    val pendingReview by AutoRefreshReviewStore.observe(context).collectAsState()
    val pendingCount = pendingCampusReviewCount(pendingReview, preview.packId)
    val cardBounds = remember { mutableMapOf<CampusServiceId, Rect>() }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()

    val latestCapSyncLabel = remember(preview.latestCapabilitySyncMs) {
        campusFormatTimestamp(preview.latestCapabilitySyncMs)
    }
    val signedIn = preview.schoolConfigured || (preview.autoRefreshOnly && preview.schoolName.isNotBlank())
    val userAvatarBitmap = rememberCampusAvatarBitmap(signedIn, preview.userAvatarPath)
    val hideGpa = hideGpaOverride ?: preview.hideGpaOnHome
    val available = availableCampusServices(preview, hasAssistantPage = aiAssistantPage != null)
    val items = editor.items(available)
    val cards = buildCampusCardSnapshots(
        preview = preview,
        signedIn = signedIn,
        userAvatarBitmap = userAvatarBitmap,
        latestCapSyncLabel = latestCapSyncLabel,
        pendingCount = pendingCount,
        hideGpa = hideGpa,
        onToggleHideGpa = { hideGpaOverride = !hideGpa },
        items = items,
    )

    fun triggerReviewOnHome() {
        AutoRefreshReviewStore.reopenReview()
        pull.collapse()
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
                    val config = appState?.config ?: remember { defaultConfig() }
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
private fun buildCampusCardSnapshots(
    preview: CampusControlPreview,
    signedIn: Boolean,
    userAvatarBitmap: android.graphics.Bitmap?,
    latestCapSyncLabel: String,
    pendingCount: Int,
    hideGpa: Boolean,
    onToggleHideGpa: () -> Unit,
    items: List<CampusItem>,
): Map<CampusServiceId, CampusCardSnapshot> {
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
        onHeroActionClick = if (hasGpaHero) onToggleHideGpa else null,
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
            else R.string.campus_service_ai_assistant_hint,
        ),
        CouiIcons.Filled.AI,
        Color.Unspecified,
        false,
        ambientGlowColor = CampusControlTokens.AccentAssistant,
        centered = true,
        compactSubtitle = "",
    )

    return mapOf(
        CampusServiceId.Login to schoolCard,
        CampusServiceId.Exams to examCard,
        CampusServiceId.Grades to gradeCard,
        CampusServiceId.Update to updateCard,
        CampusServiceId.Credits to creditCard,
        CampusServiceId.Classrooms to classroomCard,
        CampusServiceId.Utilities to utilitiesCard,
        CampusServiceId.Assistant to aiAssistantCard,
    ).mapValues { (id, card) ->
        val size = items.firstOrNull { it.id == id }?.size ?: card.size
        card.copy(size = size, highlighted = card.highlighted && (!size.tall || id == CampusServiceId.Login))
    }
}
