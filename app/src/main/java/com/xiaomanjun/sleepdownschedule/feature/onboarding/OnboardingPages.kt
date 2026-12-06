package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.legal.SleepDownPrivacyPolicy
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownSecondaryPageStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.rememberCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.settings.LocalCouiSettingsEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsEditorSheetToolbar
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
internal fun OnboardingAgreementPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showFullPrivacySheet = remember { mutableStateOf(false) }
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.Agreement,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 8.dp,
            footer = "继续使用即表示你已阅读并了解上述数据与权限说明",
        ) {
            CouiItem(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_material_verified_user),
                        contentDescription = null,
                        tint = OnboardingTokens.AccentBlue,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = {
                    CouiText(
                        text = "SleepDown 隐私政策",
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = "课表、作息与偏好设置默认只留在你的手机里，点击查看完整条款",
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                trailing = {
                    Icon(
                        imageVector = CouiIcons.Next,
                        contentDescription = "查看隐私政策详情",
                        tint = pageColors.summary.copy(alpha = 0.60f),
                        modifier = Modifier.size(width = 11.dp, height = 20.dp),
                    )
                },
                onClick = { showFullPrivacySheet.value = true },
                dark = false,
                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
            )

            CouiDivider(color = pageColors.divider)

            CouiItem(
                icon = {
                    Icon(
                        imageVector = CouiIcons.Filled.Lock,
                        contentDescription = null,
                        tint = Color(0xFF0EA5E9),
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = {
                    CouiText(
                        text = "本地优先存储与备份",
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = "日常看课、改课和壁纸设置均在本地完成，不上传课程内容；WebDAV 备份直连你自己的网盘",
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                dark = false,
                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
            )

            CouiDivider(color = pageColors.divider)

            CouiItem(
                icon = {
                    Icon(
                        imageVector = CouiIcons.Network,
                        contentDescription = null,
                        tint = Color(0xFF7C3AED),
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = {
                    CouiText(
                        text = "按需联网与匿名统计",
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = "仅在使用 AI、天气、教务导入或检查更新时按需联网；统计安装量仅使用随机编号，不涉及硬件标识",
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                dark = false,
                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
            )
        }
    }

    PrivacyPolicyCouiSheet(
        visible = showFullPrivacySheet.value,
        onDismiss = { showFullPrivacySheet.value = false },
    )
}

/**
 * Canonical COUI-Kit sheet matching `ExperimentalNotificationHelpSheet`:
 * `scrollableContent = false` inside `BottomSheet` with a full-height `SleepDownSecondaryPageList`,
 * `ProgressiveBackdropBlur`, and floating `SettingsEditorSheetToolbar`.
 */
@Composable
private fun PrivacyPolicyCouiSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val pageColor = OnboardingTokens.PageBackground
    val windowBackdrop = rememberCouiWindowBackdrop()
    val material = if (Build.VERSION.SDK_INT >= 33 && windowBackdrop != null && LocalCouiMaterialEnabled.current) {
        CouiSheetDefaults.material(dark = false)
    } else null
    val viewport = if (LocalConfiguration.current.smallestScreenWidthDp >= 600) Modifier.fillMaxWidth()
    else Modifier.fillMaxSize()
    val sheetVisibleState = remember { mutableStateOf(visible) }
    SideEffect { if (sheetVisibleState.value != visible) sheetVisibleState.value = visible }

    CouiTheme(darkTheme = false) {
        BottomSheet(
            visible = sheetVisibleState,
            onDismissRequest = onDismiss,
            dismissDescription = "关闭隐私政策",
            dark = false,
            showDragHandle = false,
            scrollableContent = false,
            contentDrawsBehindNavigationBar = true,
            colors = CouiSheetDefaults.colors(dark = false).copy(surface = pageColor),
            material = material,
            backdrop = windowBackdrop,
            themeTint = Color.Transparent,
            isolateContent = false,
        ) {
            val density = LocalDensity.current
            val navigationBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val sheetColors = onboardingCouiPageColors()
            val sheetScene = rememberCenteredDialogSceneBackdrop("onboarding-privacy-sheet")
            val scrollBackdrop = if (Build.VERSION.SDK_INT >= 33 &&
                LocalCouiMaterialEnabled.current &&
                !AppMaterialPreferences.effectiveSuperPerformance
            ) {
                rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "onboarding-privacy-sheet-scroll") {
                    drawRect(pageColor)
                    drawContent()
                }
            } else null
            val scrollProducer = if (scrollBackdrop != null) Modifier.glassBackdropProducer(scrollBackdrop) else Modifier
            var toolbarHeightPx by remember { mutableIntStateOf(0) }
            val toolbarHeight = if (toolbarHeightPx > 0) {
                with(density) { toolbarHeightPx.toDp() }
            } else {
                CouiSheetDefaults.toolbarTopSpacing + CouiSheetDefaults.toolbarHeight
            }

            Box(viewport.centeredDialogSceneProducer(sheetScene)) {
                CompositionLocalProvider(
                    LocalCouiSettingsEnabled provides true,
                    LocalCenteredDialogSceneBackdrop provides sheetScene,
                    LocalSettingsPopupBackdrop provides sheetScene,
                ) {
                    SleepDownSecondaryPageList(
                        modifier = viewport.then(scrollProducer),
                        contentTopPadding = toolbarHeight + 4.dp,
                        contentBottomPadding = 16.dp + navigationBarPadding,
                        style = SleepDownSecondaryPageStyle.Settings,
                        sectionSpacing = 12.dp,
                    ) {
                        item(key = "privacy-meta") {
                            CouiGroup(
                                colors = sheetColors,
                                shape = OnboardingTokens.CardShape,
                                horizontalMargin = 0.dp,
                                topSpacing = 0.dp,
                            ) {
                                CouiItem(
                                    title = {
                                        CouiText(
                                            text = SleepDownPrivacyPolicy.Title,
                                            kind = CouiTextKind.ItemTitle,
                                            color = sheetColors.title,
                                        )
                                    },
                                    summary = {
                                        CouiText(
                                            text = SleepDownPrivacyPolicy.MetaHeader,
                                            kind = CouiTextKind.ItemSummary,
                                            color = sheetColors.summary,
                                        )
                                    },
                                    dark = false,
                                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                                )
                            }
                        }
                        items(SleepDownPrivacyPolicy.Sections, key = { it.title }) { section ->
                            CouiGroup(
                                colors = sheetColors,
                                shape = OnboardingTokens.CardShape,
                                horizontalMargin = 0.dp,
                                topSpacing = 0.dp,
                            ) {
                                CouiItem(
                                    title = {
                                        CouiText(
                                            text = section.title,
                                            kind = CouiTextKind.ItemTitle,
                                            color = sheetColors.title,
                                        )
                                    },
                                    summary = {
                                        CouiText(
                                            text = section.body,
                                            kind = CouiTextKind.ItemSummary,
                                            color = sheetColors.summary,
                                        )
                                    },
                                    dark = false,
                                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                                )
                            }
                        }
                    }
                }
                ProgressiveBackdropBlur(
                    backdrop = scrollBackdrop,
                    modifier = Modifier.align(Alignment.TopCenter),
                    tintColor = pageColor,
                    height = toolbarHeight + 11.dp,
                    fallbackTintStops = listOf(
                        0f to pageColor.copy(alpha = .42f),
                        .68f to pageColor.copy(alpha = .18f),
                        1f to Color.Transparent,
                    ),
                )
                Box(Modifier.fillMaxWidth().onSizeChanged { toolbarHeightPx = it.height }) {
                    SettingsEditorSheetToolbar(
                        title = SleepDownPrivacyPolicy.ShortTitle,
                        dark = false,
                        backdrop = scrollBackdrop ?: sheetScene,
                        enabled = visible,
                        onCancel = onDismiss,
                        cancelLabel = "关闭",
                    )
                }
            }
        }
    }
}

internal data class OnboardingFeatureCard(
    val title: String,
    val description: String,
)

internal val OnboardingFeatureCards = listOf(
    OnboardingFeatureCard(
        title = "日周视图，一屏掌控",
        description = "今日倒计时与本周整表跟手切换，自动折叠重叠课程、标注调休与单双周。",
    ),
    OnboardingFeatureCard(
        title = "今日 AI 与多渠道导入",
        description = "支持教务导入、截图 / PDF / Excel 与口令导入，随时问助理查课调课。",
    ),
    OnboardingFeatureCard(
        title = "课前实况，抬眼即见",
        description = "支持流体云、超级岛与实况通知提醒，上课自动开启勿扰，桌面小组件同步今日课表。",
    ),
    OnboardingFeatureCard(
        title = "凝光质感，自由定制",
        description = "提供 ColorOS 凝光轮廓与液态玻璃双引擎，支持壁纸智能取色、圆角与模糊度微调。",
    ),
)

@Composable
internal fun OnboardingFeaturesPage(
    title: String,
    pagerState: PagerState,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onIllustrationSettled: ((Int) -> Unit)? = null,
) {
    LaunchedEffect(Unit) { onHeaderCollapseChanged(0f) }
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val bottomBarHeightDp = with(density) { LocalOnboardingBottomBarHeightPx.current.toDp() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = statusBarTop + CouiPageDefaults.toolbarHeight, bottom = bottomBarHeightDp + 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OnboardingStepHeader(
            step = OnboardingStep.Features,
            title = title,
            reducedMotion = reducedMotion,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 396.dp, max = 516.dp)
                    .clip(OnboardingTokens.FeatureCardShape)
                    .background(OnboardingTokens.CardSurface)
                    .padding(top = 14.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { page ->
                    val isCurrent = pagerState.currentPage == page
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (!reducedMotion) {
                                    val pageOffset = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                        .coerceIn(0f, 1f)
                                    val s = lerp(1f, 0.94f, pageOffset)
                                    scaleX = s
                                    scaleY = s
                                    alpha = lerp(1f, 0.65f, pageOffset)
                                }
                            }
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        FeatureVisualStage(
                            page = page,
                            active = isCurrent,
                            reducedMotion = reducedMotion,
                            onPrepared = onIllustrationSettled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                        Spacer(Modifier.height(12.dp))
                        BasicText(
                            text = OnboardingFeatureCards[page].title,
                            style = TextStyle(
                                color = OnboardingTokens.PrimaryText,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            ),
                        )
                        Spacer(Modifier.height(8.dp))
                        BasicText(
                            text = OnboardingFeatureCards[page].description,
                            style = TextStyle(
                                color = OnboardingTokens.SecondaryText,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center,
                            ),
                            modifier = Modifier
                                .widthIn(max = 288.dp)
                                .padding(horizontal = 4.dp),
                            maxLines = 3,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                ColorOsPagerIndicator(
                    pagerState = pagerState,
                    pageCount = OnboardingFeatureCards.size,
                )
            }
        }
    }
}

@Composable
private fun FeatureVisualStage(
    page: Int,
    active: Boolean,
    reducedMotion: Boolean,
    onPrepared: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "feature-stage-$page")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "feature-drift-$page",
    )
    val sweep by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "feature-sweep-$page",
    )
    val bobOffset = { if (reducedMotion) 0f else sin(drift) * 3.5f }

    val entrance = remember(page) { Animatable(if (reducedMotion) 1f else 0f) }
    val reportPrepared by rememberUpdatedState(onPrepared)
    var detailsPrepared by remember(page, active) { mutableStateOf(page != 1) }
    LaunchedEffect(active, reducedMotion) {
        if (reducedMotion) {
            entrance.snapTo(1f)
        } else if (active) {
            entrance.snapTo(0f)
            entrance.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
        }
        if (active && reportPrepared != null) {
            snapshotFlow { detailsPrepared }.first { it }
            reportPrepared?.invoke(page)
        }
    }

    val auraColorA = when (page) {
        0 -> Color(0xFFD6EAFF)
        1 -> Color(0xFFE7E0FF)
        2 -> Color(0xFFD5F5E5)
        else -> Color(0xFFDBE7FF)
    }
    val auraColorB = when (page) {
        0 -> Color(0xFFEDE6FF)
        1 -> Color(0xFFFDE6DB)
        2 -> Color(0xFFDDF1FE)
        else -> Color(0xFFF9E0F4)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to auraColorA.copy(alpha = 0.78f),
                    0.56f to auraColorB.copy(alpha = 0.38f),
                    1f to Color.Transparent,
                    center = center,
                    radius = size.minDimension * 0.58f,
                ),
                radius = size.minDimension * 0.58f,
                center = center,
            )
        }
        when (page) {
            0 -> ScheduleStageIllustration({ entrance.value }, bobOffset, { sweep }, reducedMotion)
            1 -> AiAssistantStageIllustration({ entrance.value }, bobOffset, { drift }, reducedMotion) {
                if (active) detailsPrepared = true
            }
            2 -> ReminderStageIllustration({ entrance.value }, bobOffset, { drift }, reducedMotion)
            else -> GlowStyleStageIllustration({ entrance.value }, { drift }, reducedMotion)
        }
    }
}

/**
 * Card 1: Authentic SleepDown WeekSchedule grid (`HomeDateTitle` + period rail + `WeekCourseBlock` + `补` badge)
 * paired with real Day view `DayTimelineCourse` (floating time capsule pill + rounded `CourseCard` + overlap stack).
 */
@Composable
private fun ScheduleStageIllustration(
    reveal: () -> Float,
    bob: () -> Float,
    sweep: () -> Float,
    reducedMotion: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Back layer: Authentic miniature WeekSchedule screen matching real light-mode UI
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 2.dp, end = 2.dp)
                .width(214.dp)
                .graphicsLayer {
                    rotationZ = 2.2f
                    alpha = reveal() * 0.98f
                    translationY = (1f - reveal()) * -14f - bob() * 0.25f
                }
                .shadow(12.dp, CouiShape(20.dp, 2f), ambientColor = Color(0x16000000), spotColor = Color(0x16000000))
                .clip(CouiShape(20.dp, 2f))
                .background(Color(0xFFF3F5FA))
                .border(0.8.dp, Color.White, CouiShape(20.dp, 2f))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Authentic "第14周 18° / 12月3日 周四" + two floating circular icon buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    BasicText(
                        text = "第14周 · 18°",
                        style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 8.sp, fontWeight = FontWeight.Medium),
                    )
                    BasicText(
                        text = "12月3日 周四",
                        style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(R.drawable.ic_coloros_home_edit, R.drawable.ic_coloros_home_more).forEach { iconRes ->
                        Box(
                            modifier = Modifier
                                .size(19.dp)
                                .shadow(2.dp, CircleShape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = OnboardingTokens.PrimaryText.copy(alpha = 0.78f),
                                modifier = Modifier.size(9.dp),
                            )
                        }
                    }
                }
            }

            // Weekday + date row matching real Week header (`#B9D5FF` rounded pill for active day)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(12.dp))
                listOf("周一" to "11/30", "周二" to "12/1", "周三" to "12/2", "周四" to "12/3", "周五" to "12/4").forEachIndexed { idx, (day, date) ->
                    val today = idx == 3
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CouiCapsuleShape)
                            .background(if (today) Color(0xFFB9D5FF) else Color.Transparent)
                            .padding(vertical = 2.5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BasicText(
                            text = day,
                            style = TextStyle(
                                color = if (today) Color(0xFF143A6B) else OnboardingTokens.PrimaryText.copy(alpha = 0.78f),
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = date,
                            style = TextStyle(
                                color = if (today) Color(0xFF1E4C88) else OnboardingTokens.SecondaryText,
                                fontSize = 6.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }

            // Left period rail (`1..8` with highlighted blue `8` badge) + vertical-gradient course blocks
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Column(
                    modifier = Modifier.width(12.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    listOf("1", "3", "5").forEach { n ->
                        BasicText(
                            text = n,
                            style = TextStyle(color = OnboardingTokens.PrimaryText.copy(alpha = 0.75f), fontSize = 7.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CouiShape(4.dp, 2f))
                            .background(OnboardingTokens.AccentBlue),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "8",
                            style = TextStyle(color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
                MiniWeekBlock(
                    label = "高等数学\n@S204",
                    topColor = Color(0xFFFDF0F6),
                    bottomColor = Color(0xFFF5C6DF),
                    fg = Color(0xFF622040),
                    badge = null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    MiniWeekBlock(
                        label = "大学英语\n@S310",
                        topColor = Color(0xFFEEF1FD),
                        bottomColor = Color(0xFFC5CFFA),
                        fg = Color(0xFF283A6E),
                        badge = null,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                    )
                }
                MiniWeekBlock(
                    label = "现代文学\n@S410",
                    topColor = Color(0xFFEAF3FB),
                    bottomColor = Color(0xFFBEDBF6),
                    fg = Color(0xFF1D436B),
                    badge = "补",
                    modifier = Modifier.weight(1f).height(50.dp),
                )
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    MiniWeekBlock(
                        label = "思想概论\n@W102",
                        topColor = Color(0xFFF3EEFD),
                        bottomColor = Color(0xFFD5C4FA),
                        fg = Color(0xFF452C7A),
                        badge = null,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    )
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    MiniWeekBlock(
                        label = "文化概论\n@S406",
                        topColor = Color(0xFFEAF7FA),
                        bottomColor = Color(0xFFBBE4EE),
                        fg = Color(0xFF1B4A56),
                        badge = null,
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                    )
                }
            }
        }

        // Front layer: Authentic DayTimelineCourse (section divider + lavender capsule pill + gradient lavender CourseCard)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 2.dp, bottom = 4.dp)
                .width(230.dp)
                .graphicsLayer {
                    alpha = reveal()
                    val s = 0.89f + 0.11f * reveal()
                    scaleX = s
                    scaleY = s
                    translationY = (1f - reveal()) * 18f + bob() * 0.45f
                },
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Section header `下午 ——————— 16:45–18:25`
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = "下午",
                    style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 9.5.sp, fontWeight = FontWeight.Medium),
                )
                Box(Modifier.weight(1f).height(1.dp).background(Color(0x18000000)))
                BasicText(
                    text = "16:45–18:25",
                    style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 9.sp),
                )
            }

            // Signature Day view floating lavender time capsule (`16:45 - 18:25`)
            Box(
                modifier = Modifier
                    .shadow(8.dp, CouiCapsuleShape, ambientColor = Color(0x1E8B7CFF), spotColor = Color(0x1E8B7CFF))
                    .clip(CouiCapsuleShape)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFFEEE8FE), Color(0xFFD0BEF7))),
                    )
                    .border(0.8.dp, Color.White.copy(alpha = 0.9f), CouiCapsuleShape)
                    .padding(horizontal = 11.dp, vertical = 4.5.dp),
            ) {
                BasicText(
                    text = "16:45 - 18:25",
                    style = TextStyle(color = Color(0xFF2B2246), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }

            // Overlapping stack peek behind main DayCourseCard
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.92f)
                        .height(20.dp)
                        .graphicsLayer { translationY = 6.dp.toPx() }
                        .clip(CouiShape(18.dp, 2f))
                        .background(Color(0xFFE7EEFF))
                        .border(0.8.dp, Color.White, CouiShape(18.dp, 2f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(14.dp, CouiShape(20.dp, 2f), ambientColor = Color(0x227C6AEF), spotColor = Color(0x227C6AEF))
                        .clip(CouiShape(20.dp, 2f))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFF3F0FC), Color(0xFFD5C7FA)),
                            ),
                        )
                        .border(0.9.dp, Color.White.copy(alpha = 0.9f), CouiShape(20.dp, 2f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = "高等数学",
                                style = TextStyle(color = Color(0xFF1E1B3A), fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                            )
                            MiniTagChip("同时 2 门", Color(0x22FFFFFF), Color(0xFF4338CA))
                        }
                        BasicText(
                            text = "地点：教学楼 W102",
                            style = TextStyle(color = Color(0xFF332E54), fontSize = 11.sp),
                        )
                        BasicText(
                            text = "教师：林教授",
                            style = TextStyle(color = Color(0xFF4B456B), fontSize = 10.5.sp),
                        )
                    }
                    if (!reducedMotion) {
                        Canvas(Modifier.matchParentSize()) {
                            val x = size.width * sweep()
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f), Color.Transparent),
                                    start = Offset(x - 65f, 0f),
                                    end = Offset(x + 65f, size.height),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWeekBlock(
    label: String,
    topColor: Color,
    bottomColor: Color,
    fg: Color,
    badge: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CouiShape(7.dp, 2f))
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .border(0.6.dp, Color.White.copy(alpha = 0.85f), CouiShape(7.dp, 2f))
            .padding(2.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = fg,
                fontSize = 7.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier.align(Alignment.Center),
            maxLines = 2,
            overflow = TextOverflow.Clip,
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(Color(0xFFF97316))
                    .padding(horizontal = 3.dp, vertical = 0.5.dp),
            ) {
                BasicText(
                    text = badge,
                    style = TextStyle(color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

/**
 * Card 2: Authentic SleepDown `TodayAgentCard` (activity status + course + countdown + weather)
 * + floating AI dialogue pills + real `HomeAddMenuPanel` import sources with real app icons.
 */
@Composable
private fun AiAssistantStageIllustration(
    reveal: () -> Float,
    bob: () -> Float,
    drift: () -> Float,
    reducedMotion: Boolean,
    onEntranceSettled: (() -> Unit)?,
) {
    val chatReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val importReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val showDetails by remember(reveal) { derivedStateOf { reveal() > 0.25f } }
    val reportSettled by rememberUpdatedState(onEntranceSettled)
    LaunchedEffect(showDetails, reducedMotion) {
        if (reducedMotion) {
            chatReveal.snapTo(1f)
            importReveal.snapTo(1f)
            reportSettled?.invoke()
        } else if (showDetails) {
            delay(85)
            chatReveal.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow))
            delay(85)
            importReveal.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow))
            reportSettled?.invoke()
        } else {
            chatReveal.snapTo(0f)
            importReveal.snapTo(0f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1) Authentic TodayAgentCard with centered `第8节` pill & realistic phone aspect ratio (not squashed)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer { alpha = reveal() }
                    .shadow(6.dp, CouiCapsuleShape, ambientColor = Color(0x2060A5FA), spotColor = Color(0x2060A5FA))
                    .clip(CouiCapsuleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFC1DCFF), Color(0xFF93BFF9))))
                    .border(0.8.dp, Color.White.copy(alpha = 0.9f), CouiCapsuleShape)
                    .padding(horizontal = 12.dp, vertical = 3.5.dp),
            ) {
                BasicText(
                    text = "第8节",
                    style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = reveal()
                        val s = 0.90f + 0.10f * reveal()
                        scaleX = s
                        scaleY = s
                        translationY = (1f - reveal()) * -10f + bob() * 0.30f
                    }
                    .shadow(14.dp, CouiShape(22.dp, 2f), ambientColor = Color(0x1E000000), spotColor = Color(0x1E000000))
                    .clip(CouiShape(22.dp, 2f))
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White,
                            0.62f to Color(0xFFFCFDFE),
                            1f to Color(0xFFFBEEF0),
                        ),
                    )
                    .border(0.9.dp, Color.White, CouiShape(22.dp, 2f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = "距上课",
                            style = TextStyle(color = Color(0xFFD93832), fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                        )
                        Spacer(Modifier.width(5.dp))
                        BasicText(
                            text = "高等数学",
                            style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            text = "04:50",
                            style = TextStyle(color = Color(0xFFD93832), fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BasicText(
                            text = "教学楼 W102 | 李教授",
                            style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.5.sp),
                        )
                        BasicText(
                            text = "17:40 - 18:25",
                            style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.5.sp),
                        )
                    }
                    // Signature glowing red countdown track + thumb dot
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CouiCapsuleShape)
                                .background(Color(0x16000000)),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.52f)
                                .height(4.dp)
                                .clip(CouiCapsuleShape)
                                .background(Brush.horizontalGradient(listOf(Color(0xFFC62828), Color(0xFFFF6B6B)))),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = "18°C · 今日 2 节课",
                            style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.5.sp),
                        )
                        BasicText(
                            text = "点击卡片与 AI 助理对话",
                            style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
        }

        // 2) Concise AI Assistant reply pill (keeps TodayAgentCard tall and proportional)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = chatReveal.value
                    translationY = (1f - chatReveal.value) * 10f - bob() * 0.25f
                }
                .shadow(8.dp, CouiShape(16.dp, 2f), ambientColor = Color(0x16000000), spotColor = Color(0x16000000))
                .clip(CouiShape(16.dp, 2f))
                .background(Color.White)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = CouiIcons.Filled.AI,
                contentDescription = null,
                tint = OnboardingTokens.AccentBlue,
                modifier = Modifier
                    .size(17.dp)
                    .graphicsLayer {
                        val pulse = if (reducedMotion) 1f else 1f + 0.06f * sin(drift())
                        scaleX = pulse
                        scaleY = pulse
                    },
            )
            BasicText(
                text = "明天早上有 2 节课，已为你调整好实验时段",
                style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 3) Authentic Import Channels row (generic "教务导入")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = importReveal.value
                    translationY = (1f - importReveal.value) * 12f
                },
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MiniImportChannelChip(
                iconRes = R.drawable.ic_school_import,
                label = "教务导入",
                tint = Color(0xFF10B981),
                modifier = Modifier.weight(1f),
            )
            MiniImportChannelChip(
                iconRes = R.drawable.ic_ai_import,
                label = "AI 识图/PDF",
                tint = Color(0xFF7C3AED),
                modifier = Modifier.weight(1f),
            )
            MiniImportChannelChip(
                iconRes = R.drawable.ic_share_schedule,
                label = "口令导入",
                tint = Color(0xFFF97316),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MiniImportChannelChip(
    iconRes: Int,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .shadow(6.dp, CouiShape(14.dp, 2f), ambientColor = Color(0x12000000), spotColor = Color(0x12000000))
            .clip(CouiShape(14.dp, 2f))
            .background(Color.White)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        BasicText(
            text = label,
            style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Card 3: Authentic Fluid Cloud / Super Island Live Pill + SleepDown `TodayTomorrowWidget` card
 * (left colored course indicator bars + period times) + Auto-DND badge.
 */
@Composable
private fun ReminderStageIllustration(
    reveal: () -> Float,
    bob: () -> Float,
    drift: () -> Float,
    reducedMotion: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ColorOS Fluid Cloud / Xiaomi Super Island Live Capsule Pill
        Row(
            modifier = Modifier
                .graphicsLayer {
                    alpha = reveal()
                    val s = 0.88f + 0.12f * reveal()
                    scaleX = s
                    scaleY = s
                    translationY = bob() * 0.45f
                }
                .shadow(14.dp, CouiCapsuleShape, ambientColor = Color(0x28000000), spotColor = Color(0x28000000))
                .clip(CouiCapsuleShape)
                .background(Color(0xFF15161A))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), CouiCapsuleShape)
                .padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = CouiIcons.Filled.Bell,
                contentDescription = null,
                tint = Color(0xFF34D399),
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = if (reducedMotion) 0f else sin(drift() * 2f) * 6f },
            )
            BasicText(
                text = "10 分钟后 · 材料化学",
                style = TextStyle(color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
            )
            Box(
                Modifier
                    .clip(CouiCapsuleShape)
                    .background(Color(0x3334D399))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = "北区 J8",
                    style = TextStyle(color = Color(0xFF6EE7B7), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }

        // Authentic SleepDown Desktop Today Widget card (`widget_course_indicator` left bars)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal()
                    translationY = (1f - reveal()) * 16f
                }
                .shadow(12.dp, CouiShape(20.dp, 2f), ambientColor = Color(0x16000000), spotColor = Color(0x16000000))
                .clip(CouiShape(20.dp, 2f))
                .background(Color.White)
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(CouiIcons.Calendar, null, tint = OnboardingTokens.AccentBlue, modifier = Modifier.size(13.dp))
                    BasicText(
                        text = "今日 · 12月3日 周四",
                        style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
                MiniTagChip("第14周", Color(0x140080FF), OnboardingTokens.AccentBlue)
            }

            MiniWidgetCourseRow(
                accent = Color(0xFF2B7FFF),
                course = "高等数学",
                detail = "教学楼 W102 · 第 1–2 节",
                start = "08:00",
                end = "09:40",
            )
            MiniWidgetCourseRow(
                accent = Color(0xFF8B5CF6),
                course = "现代文学",
                detail = "教学楼 S410 · 第 8 节",
                start = "16:45",
                end = "18:25",
            )
        }

        // Auto-DND floating status chip
        Row(
            modifier = Modifier
                .graphicsLayer {
                    alpha = reveal()
                    translationY = (1f - reveal()) * 12f - bob() * 0.25f
                }
                .clip(CouiCapsuleShape)
                .background(Color(0xFFEAFBF0))
                .border(0.8.dp, Color(0x3300BD13), CouiCapsuleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_moon_light),
                contentDescription = null,
                tint = Color(0xFF059669),
                modifier = Modifier.size(13.dp),
            )
            BasicText(
                text = "上课自动勿扰已就绪",
                style = TextStyle(color = Color(0xFF047857), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun MiniWidgetCourseRow(
    accent: Color,
    course: String,
    detail: String,
    start: String,
    end: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CouiShape(12.dp, 2f))
            .background(Color(0xFFF6F7FA))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier
                .width(3.5.dp)
                .height(26.dp)
                .clip(CouiCapsuleShape)
                .background(accent),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            BasicText(
                text = course,
                style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            )
            BasicText(
                text = detail,
                style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.5.sp),
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                text = start,
                style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            )
            BasicText(
                text = end,
                style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.sp),
            )
        }
    }
}

/**
 * Card 4: Live Home Wallpaper scene with authentic SleepDown 3+1 `ParallelHomeDock`
 * (`今日 / 课程表 / 设置` + circular `+` FAB) + luminous contour course card + `PersonalizePanel` swatches & blur slider.
 */
@Composable
private fun GlowStyleStageIllustration(
    reveal: () -> Float,
    drift: () -> Float,
    reducedMotion: Boolean,
) {
    val swatches = remember {
        listOf(
            Color(0xFF3B82F6),
            Color(0xFF8B5CF6),
            Color(0xFFF472B6),
            Color(0xFF10B981),
            Color(0xFFF59E0B),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Mini Home canvas with wallpaper, contour-glow card, and authentic 3+1 Dock
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .graphicsLayer {
                    alpha = reveal()
                    val s = 0.89f + 0.11f * reveal()
                    scaleX = s
                    scaleY = s
                }
                .shadow(14.dp, CouiShape(22.dp, 2f), ambientColor = Color(0x225B8DEF), spotColor = Color(0x225B8DEF))
                .clip(CouiShape(22.dp, 2f))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFCDE2FF), Color(0xFFEAD9FC), Color(0xFFFFE1CF)),
                    ),
                ),
        ) {
            // Soft wallpaper bokeh clouds behind cards
            Canvas(Modifier.matchParentSize()) {
                drawCircle(
                    color = Color(0x6660A5FA),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.16f, size.height * 0.25f),
                )
                drawCircle(
                    color = Color(0x55C084FC),
                    radius = size.height * 0.48f,
                    center = Offset(size.width * 0.84f, size.height * 0.65f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Authentic Day view mini header + soft vertical-gradient lavender course card
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = "第14周 · 12月3日 周四",
                            style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CouiCapsuleShape)
                                .background(Color.White.copy(alpha = 0.85f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            BasicText(
                                text = "16:45 - 18:25",
                                style = TextStyle(color = Color(0xFF4338CA), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CouiShape(16.dp, 2f))
                            .background(
                                Brush.verticalGradient(listOf(Color(0xFFFAF9FE), Color(0xFFDFD5FC))),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.94f), CouiShape(16.dp, 2f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                                BasicText(
                                    text = "凝光流光 · 液态玻璃",
                                    style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                )
                                BasicText(
                                    text = "壁纸智能取色 · 圆角与模糊度实时微调",
                                    style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.sp),
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_color_eyedropper),
                                contentDescription = null,
                                tint = OnboardingTokens.AccentBlue,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Authentic SleepDown 3+1 ParallelHomeDock (`[今日 | 课程表 | 设置]` + circular `#68AEF8` `+`)
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .shadow(8.dp, CouiCapsuleShape, ambientColor = Color(0x1E000000), spotColor = Color(0x1E000000))
                            .clip(CouiCapsuleShape)
                            .background(Color.White.copy(alpha = 0.88f))
                            .border(1.dp, Color.White, CouiCapsuleShape)
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Active tab pill ("今日")
                        Row(
                            modifier = Modifier
                                .clip(CouiCapsuleShape)
                                .background(OnboardingTokens.AccentBlue.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_coloros_dock_today),
                                contentDescription = null,
                                tint = OnboardingTokens.AccentBlue,
                                modifier = Modifier.size(12.dp),
                            )
                            BasicText(
                                text = "今日",
                                style = TextStyle(color = OnboardingTokens.AccentBlue, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                            )
                        }
                        Box(Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_coloros_dock_week),
                                contentDescription = null,
                                tint = OnboardingTokens.PrimaryText.copy(alpha = 0.58f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Box(Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) {
                            Icon(
                                imageVector = CouiIcons.Filled.Setting,
                                contentDescription = null,
                                tint = OnboardingTokens.PrimaryText.copy(alpha = 0.58f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                    // Separated circular sky-blue `+` FAB matching real UI
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .shadow(8.dp, CircleShape, ambientColor = Color(0x303399FF), spotColor = Color(0x303399FF))
                            .clip(CircleShape)
                            .background(Color(0xFF6BB2FA)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CouiIcons.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }

            // Animated contour glow sweep around the preview frame
            Canvas(Modifier.matchParentSize()) {
                val angle = if (reducedMotion) 0f else drift()
                val lightCenter = Offset(
                    size.width * (0.5f + 0.38f * cos(angle)),
                    size.height * (0.5f + 0.38f * sin(angle)),
                )
                drawRoundRect(
                    brush = Brush.radialGradient(
                        0f to Color.White,
                        0.45f to Color(0xFF60A5FA).copy(alpha = 0.85f),
                        0.85f to Color(0xFFC084FC).copy(alpha = 0.35f),
                        1f to Color.Transparent,
                        center = lightCenter,
                        radius = size.maxDimension * 0.55f,
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(width = 2.4.dp.toPx()),
                )
            }
        }

        // Authentic PersonalizePanel bottom bar: palette swatches + mini blur slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CouiShape(16.dp, 2f))
                .background(Color(0xFFF6F7FA))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                swatches.forEachIndexed { idx, color ->
                    val isSelected = idx == 0
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 18.dp else 15.dp)
                            .graphicsLayer {
                                alpha = reveal()
                                val pulse = if (reducedMotion) 1f else 1f + 0.08f * sin(drift() + idx * 0.9f)
                                scaleX = pulse
                                scaleY = pulse
                            }
                            .clip(CircleShape)
                            .background(color)
                            .border(if (isSelected) 2.dp else 1.dp, Color.White, CircleShape),
                    )
                }
            }
            // Mini capsule blur slider
            fun sliderProgress() = if (reducedMotion) 0.65f else 0.50f + 0.28f * sin(drift() * 0.8f)
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val trackHeight = 5.dp.toPx()
                    val trackTop = Offset(0f, (size.height - trackHeight) / 2f)
                    val radius = CornerRadius(trackHeight / 2f)
                    drawRoundRect(Color(0x20000000), trackTop, Size(size.width, trackHeight), radius)
                    val filledWidth = size.width * sliderProgress().coerceIn(0.2f, 0.9f)
                    drawRoundRect(OnboardingTokens.AccentBlue, trackTop, Size(filledWidth, trackHeight), radius)
                }
                Box(
                    Modifier
                        .graphicsLayer {
                            translationX = (72.dp.toPx() - 14.dp.toPx()) * sliderProgress().coerceIn(0.2f, 0.9f)
                        }
                        .size(13.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

@Composable
private fun MiniTagChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(CouiCapsuleShape)
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = fg, fontSize = 10.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/**
 * Modeled after ColorOS 17 visual preference card with highly distinct miniature SleepDown UI previews
 * for `凝光视效` (ColorOS satin-frost + live animated luminous contour rim reacting to the `流光轮廓` toggle)
 * vs `液态玻璃` (vivid high-contrast wallpaper refracting through crystal lens cards & chromatic specular dock).
 */
@Composable
internal fun OnboardingStyleSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visualPrefs = remember(context) { VisualEffectsPreferences.get(context) }
    var selectedMode by remember { mutableStateOf(visualPrefs.mode.value) }
    var contourEnabled by remember { mutableStateOf(GlowMaterialPreferences.contourGlowEnabled) }
    val contourInteractive = selectedMode == VisualEffectMode.ColorOsGlow
    val pageColors = onboardingCouiPageColors()

    val selectMode: (VisualEffectMode) -> Unit = { mode ->
        selectedMode = mode
        visualPrefs.select(mode)
    }

    OnboardingScrollableStepPage(
        step = OnboardingStep.StyleSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "视觉风格",
            footer = "可在「设置 → 通用 → 视觉风格」随时切换与微调",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VisualModePhoneChoice(
                    title = VisualEffectMode.ColorOsGlow.label,
                    subtitle = "柔雾通透 · 边缘流光",
                    isGlow = true,
                    contourActive = contourEnabled,
                    selected = selectedMode == VisualEffectMode.ColorOsGlow,
                    reducedMotion = reducedMotion,
                    onClick = { selectMode(VisualEffectMode.ColorOsGlow) },
                    modifier = Modifier.weight(1f),
                )
                VisualModePhoneChoice(
                    title = VisualEffectMode.LiquidGlass.label,
                    subtitle = "晶莹折射 · 镜面高光",
                    isGlow = false,
                    contourActive = false,
                    selected = selectedMode == VisualEffectMode.LiquidGlass,
                    reducedMotion = reducedMotion,
                    onClick = { selectMode(VisualEffectMode.LiquidGlass) },
                    modifier = Modifier.weight(1f),
                )
            }

            CouiDivider(color = pageColors.divider)

            OnboardingCouiSwitchItem(
                title = "流光轮廓",
                summary = if (contourInteractive) "为课程卡片、菜单与浮层边缘点亮凝光边界"
                else "仅在凝光视效下生效",
                checked = contourEnabled,
                enabled = contourInteractive,
                onCheckedChange = { checked ->
                    contourEnabled = checked
                    GlowMaterialPreferences.setContourGlowEnabled(context, checked)
                },
            )
        }
    }
}

@Composable
private fun VisualModePhoneChoice(
    title: String,
    subtitle: String,
    isGlow: Boolean,
    contourActive: Boolean,
    selected: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CouiTheme.colorSchemeFor(false)
    val titleColor by animateColorAsState(
        targetValue = if (selected) scheme.accent else scheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "phone-title-$title",
    )
    val contourAlpha by animateFloatAsState(
        targetValue = if (isGlow && contourActive) 1f else 0f,
        animationSpec = tween(260),
        label = "phone-contour-$title",
    )
    val infinite = rememberInfiniteTransition(label = "mini-phone-$title")
    val shimmer by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)),
        label = "mini-phone-shimmer-$title",
    )

    val choiceInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = choiceInteraction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = title },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Matches SettingsThemeModeUi's slender 180:392 flat schematic phone proportion & style
        SchematicVisualModePhonePreview(
            isGlow = isGlow,
            contourAlpha = contourAlpha,
            shimmer = if (reducedMotion) 0.55f else shimmer,
            modifier = Modifier
                .widthIn(max = 78.dp)
                .fillMaxWidth()
                .aspectRatio(180f / 392f),
        )

        Spacer(Modifier.height(20.dp))

        BasicText(
            text = title,
            style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                fontWeight = FontWeight.Medium,
                color = titleColor,
            ),
        )

        Spacer(Modifier.height(2.dp))

        CouiText(
            text = subtitle,
            kind = CouiTextKind.ItemSummary,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(10.dp))

        RadioButton(
            selected = selected,
            colors = CouiRadioButtonDefaults.colors(scheme.accent, dark = false),
        )
    }
}

/**
 * Flat schematic phone preview aligned with `theme_preview_day_light.xml` (180x392 coordinate space)
 * used in `SettingsThemeModeUi`:
 * - `凝光视效` (isGlow = true): clean `#F0F2F6` canvas, satin white cards/dock, pastel `#A5CDFA`/`#A4DCCB`
 *   course blocks, and an animated directional luminous contour stroke (`流光轮廓`) responding live to `contourAlpha`.
 * - `液态玻璃` (isGlow = false): clean flat geometric pastel wallpaper waves visibly refracting through
 *   translucent crystal cards & 3+1 Dock with white specular highlights and subtle cyan/pink glass rim edges.
 */
@Composable
private fun SchematicVisualModePhonePreview(
    isGlow: Boolean,
    contourAlpha: Float,
    shimmer: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 180f
        val sy = size.height / 392f
        val u = (sx + sy) * 0.5f

        fun rRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Color) {
            drawRoundRect(
                color = color,
                topLeft = Offset(left * sx, top * sy),
                size = Size((right - left) * sx, (bottom - top) * sy),
                cornerRadius = CornerRadius(radius * sx, radius * sy),
            )
        }

        fun rRectStroke(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            radius: Float,
            brush: Brush,
            strokeWidth: Float,
            alpha: Float = 1f,
        ) {
            drawRoundRect(
                brush = brush,
                topLeft = Offset(left * sx, top * sy),
                size = Size((right - left) * sx, (bottom - top) * sy),
                cornerRadius = CornerRadius(radius * sx, radius * sy),
                alpha = alpha,
                style = Stroke(width = strokeWidth * u),
            )
        }

        fun drawGlowContour(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            radius: Float,
            phaseOffset: Float = 0f,
            darkSurface: Boolean = false,
        ) {
            // Real ColorOS 凝光 uses crisp white/tinted hairline rims with gentle specular sweep when contour is active
            val w = (right - left) * sx
            val h = (bottom - top) * sy
            val baseRim = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f)
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.verticalGradient(listOf(baseRim, baseRim.copy(alpha = baseRim.alpha * 0.35f))),
                strokeWidth = 1.0f,
            )
            if (contourAlpha <= 0.01f) return
            val cx = left * sx + w * (0.5f + 0.42f * cos(shimmer + phaseOffset))
            val cy = top * sy + h * (0.5f + 0.42f * sin(shimmer + phaseOffset))
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = if (darkSurface) 0.72f else 0.96f),
                    0.50f to Color(if (darkSurface) 0xFF7CB7FF else 0xFF8CC5FF).copy(alpha = 0.65f),
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = maxOf(w, h) * 0.68f,
                ),
                strokeWidth = 1.55f,
                alpha = contourAlpha,
            )
        }

        fun drawGlassCardDecor(left: Float, top: Float, right: Float, bottom: Float, radius: Float, phaseOffset: Float = 0f) {
            val l = left * sx
            val t = top * sy
            val r = right * sx
            val b = bottom * sy
            val cardClip = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(l, t, r, b),
                        cornerRadius = CornerRadius(radius * sx, radius * sy),
                    ),
                )
            }
            // Subtle gliding specular glass sheen inside the card
            clipPath(cardClip) {
                val glintX = l + (r - l) * (0.5f + 0.42f * sin(shimmer + phaseOffset))
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f), Color.Transparent),
                        start = Offset(glintX - 24f * sx, t),
                        end = Offset(glintX + 24f * sx, b),
                    ),
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                )
            }
            // Crisp chromatic specular glass bevel rim
            rRectStroke(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                radius = radius,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f),
                        Color(0xBB67E8F9),
                        Color(0xAAF472B6),
                        Color.White.copy(alpha = 0.85f),
                    ),
                    start = Offset(l, t),
                    end = Offset(r, b),
                ),
                strokeWidth = 2.0f,
            )
            // Top curved glass highlight glint
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.88f), Color.Transparent),
                    startX = l + (r - l) * 0.14f,
                    endX = l + (r - l) * 0.86f,
                ),
                start = Offset(l + (r - l) * 0.14f, t + 2.2f * sy),
                end = Offset(l + (r - l) * 0.86f, t + 2.2f * sy),
                strokeWidth = 1.6f * u,
                cap = StrokeCap.Round,
            )
        }

        // 1. Outer flat bezel matching theme_preview_day_light.xml (#707B8B, r=25)
        rRect(0f, 0f, 180f, 392f, 25f, Color(0xFF707B8B))

        // 2. Inner screen clipped to (2..178, 2..390, r=23)
        val innerScreenPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(2f * sx, 2f * sy, 178f * sx, 390f * sy),
                    cornerRadius = CornerRadius(23f * sx, 23f * sy),
                ),
            )
        }
        clipPath(innerScreenPath) {
            if (isGlow) {
                // Authentic ColorOS Light + Dark 凝光 split preview matching real Today View screenshots
                fun drawGlowScene(darkSurface: Boolean) {
                    val canvasBg = if (darkSurface) Color(0xFF15171D) else Color(0xFFF0F2F7)
                    val cardBg = if (darkSurface) Color(0xFF20222A) else Color(0xFFFFFFFF)
                    val primaryInk = if (darkSurface) Color(0xFFE7EAF0) else Color(0xFF1C2029)
                    val mutedInk = if (darkSurface) Color(0xFF8E95A4) else Color(0xFF98A2B3)
                    val pillBg = if (darkSurface) Color(0xFF37547C) else Color(0xFFA2C8FB)
                    val redAccent = if (darkSurface) Color(0xFFEF5350) else Color(0xFFD93832)

                    drawRect(color = canvasBg)

                    // 1) Status bar & Header (`第14周 / 12月3日 周四` + 2 circular edit/more buttons)
                    rRect(16f, 17f, 36f, 20f, 1.5f, primaryInk)
                    rRect(129f, 16f, 132f, 20f, 1f, mutedInk)
                    rRect(135f, 14f, 138f, 20f, 1f, mutedInk)
                    rRect(141f, 12f, 144f, 20f, 1f, mutedInk)
                    rRect(151f, 14f, 163f, 20f, 2f, primaryInk)

                    rRect(16f, 40f, 51f, 43.5f, 1.5f, mutedInk)
                    rRect(16f, 50f, 90f, 57.5f, 2.5f, primaryInk)

                    listOf(128f, 155f).forEachIndexed { idx, cx ->
                        drawCircle(color = cardBg, radius = 11f * u, center = Offset(cx * sx, 49f * sy))
                        drawCircle(
                            color = Color.White.copy(alpha = if (darkSurface) 0.14f else 0.90f),
                            radius = 11f * u,
                            center = Offset(cx * sx, 49f * sy),
                            style = Stroke(width = (1.1f + 0.5f * contourAlpha) * u),
                        )
                        if (idx == 0) {
                            val editPath = Path().apply {
                                moveTo(131.5f * sx, 46.5f * sy)
                                lineTo(131.5f * sx, 53f * sy)
                                lineTo(124.5f * sx, 53f * sy)
                                lineTo(124.5f * sx, 46.5f * sy)
                                lineTo(128f * sx, 46.5f * sy)
                                moveTo(127.5f * sx, 50.5f * sy)
                                lineTo(132.5f * sx, 45f * sy)
                            }
                            drawPath(
                                path = editPath,
                                color = primaryInk,
                                style = Stroke(width = 1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        } else {
                            listOf(45f, 49f, 53f).forEach { dy ->
                                drawCircle(color = primaryInk, radius = 1.15f * u, center = Offset(155f * sx, dy * sy))
                            }
                        }
                    }

                    // 2) Centered `第8节` sky-blue pill
                    rRect(69f, 70f, 111f, 83f, 6.5f, pillBg)
                    rRect(81f, 75f, 99f, 78f, 1.5f, Color.White.copy(alpha = 0.92f))

                    // 3) Real TodayAgentCard (countdown header + glowing red progress bar + soft bottom ember + AI line)
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to cardBg,
                            0.62f to cardBg,
                            1f to if (darkSurface) Color(0xFF332125) else Color(0xFFFAEDEF),
                        ),
                        topLeft = Offset(14f * sx, 92f * sy),
                        size = Size(152f * sx, 68f * sy),
                        cornerRadius = CornerRadius(14f * sx, 14f * sy),
                    )
                    drawGlowContour(14f, 92f, 166f, 160f, 14f, phaseOffset = 0f, darkSurface = darkSurface)
                    rRect(24f, 102f, 50f, 106.5f, 2f, redAccent)
                    rRect(55f, 102f, 126f, 106.5f, 2f, primaryInk)
                    rRect(138f, 102f, 156f, 106.5f, 2f, redAccent)
                    rRect(24f, 114f, 94f, 117.5f, 1.5f, mutedInk)
                    rRect(116f, 114f, 156f, 117.5f, 1.5f, mutedInk)
                    // Progress bar track + glowing red fill
                    rRect(24f, 126f, 156f, 130f, 2f, if (darkSurface) Color(0x28FFFFFF) else Color(0x16000000))
                    rRect(24f, 126f, 92f, 130f, 2f, redAccent)
                    drawCircle(color = Color.White, radius = 2.6f * u, center = Offset(92f * sx, 128f * sy))
                    // AI assistant footer line
                    rRect(24f, 138f, 64f, 141.5f, 1.5f, primaryInk)
                    rRect(24f, 148f, 58f, 151f, 1.2f, mutedInk)
                    rRect(102f, 148f, 156f, 151f, 1.2f, mutedInk)

                    // 4) Timeline `下午 ——` + `16:45 - 18:25` capsule pill
                    rRect(16f, 174f, 34f, 177.5f, 1.5f, primaryInk)
                    rRect(42f, 175.5f, 122f, 176.5f, 0.5f, mutedInk.copy(alpha = 0.45f))
                    rRect(130f, 174f, 164f, 177.5f, 1.5f, mutedInk)

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (darkSurface) listOf(Color(0xFF565268), Color(0xFF676178))
                            else listOf(Color(0xFFEEEAFC), Color(0xFFD0BEF7)),
                        ),
                        topLeft = Offset(14f * sx, 187f * sy),
                        size = Size(68f * sx, 16f * sy),
                        cornerRadius = CornerRadius(8f * sx, 8f * sy),
                    )
                    drawGlowContour(14f, 187f, 82f, 203f, 8f, phaseOffset = 0.8f, darkSurface = darkSurface)
                    rRect(25f, 193.5f, 71f, 196.5f, 1.5f, if (darkSurface) primaryInk else Color(0xFF282040))

                    // 5) Real lavender Course Card with top-to-bottom sheen
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            if (darkSurface) listOf(Color(0xFF474957), Color(0xFF69637A))
                            else listOf(Color(0xFFF3F0FC), Color(0xFFD3C5FA)),
                        ),
                        topLeft = Offset(14f * sx, 211f * sy),
                        size = Size(152f * sx, 58f * sy),
                        cornerRadius = CornerRadius(14f * sx, 14f * sy),
                    )
                    drawGlowContour(14f, 211f, 166f, 269f, 14f, phaseOffset = 1.6f, darkSurface = darkSurface)
                    rRect(24f, 223f, 124f, 228f, 2f, if (darkSurface) Color(0xFFE7EAF0) else Color(0xFF1F1A38))
                    rRect(24f, 237f, 92f, 240.5f, 1.5f, if (darkSurface) Color(0xFFB8BDCB) else Color(0xFF3E3859))
                    rRect(24f, 247f, 66f, 250.5f, 1.5f, if (darkSurface) Color(0xFFB8BDCB) else Color(0xFF3E3859))

                    // 6) Real 3+1 COUI Bottom Dock (`今日 / 课程表 / 设置` + circular sky-blue `+`)
                    rRect(14f, 340f, 128f, 372f, 16f, cardBg)
                    drawGlowContour(14f, 340f, 128f, 372f, 16f, phaseOffset = 2.6f, darkSurface = darkSurface)
                    rRect(18f, 343f, 50f, 369f, 13f, if (darkSurface) Color(0xFF2D3340) else Color(0xFFEAF2FF))

                    drawRoundRect(
                        color = Color(0xFF4B9EFF),
                        topLeft = Offset(29f * sx, 347f * sy),
                        size = Size(10f * sx, 9f * sy),
                        cornerRadius = CornerRadius(2f * sx, 2f * sy),
                        style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    rRect(29f, 361f, 39f, 363f, 1f, Color(0xFF4B9EFF))

                    drawRoundRect(
                        color = mutedInk,
                        topLeft = Offset(67f * sx, 347f * sy),
                        size = Size(10f * sx, 9f * sy),
                        cornerRadius = CornerRadius(2f * sx, 2f * sy),
                        style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    rRect(67f, 361f, 77f, 363f, 1f, mutedInk)

                    drawCircle(color = mutedInk, radius = 4.6f * u, center = Offset(110f * sx, 351.5f * sy))
                    drawCircle(color = cardBg, radius = 1.8f * u, center = Offset(110f * sx, 351.5f * sy))
                    rRect(105f, 361f, 115f, 363f, 1f, mutedInk)

                    drawCircle(
                        color = Color(if (darkSurface) 0xFF5694DF else 0xFF69AEFA),
                        radius = 16f * u,
                        center = Offset(149f * sx, 356f * sy),
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(149f * sx, 349f * sy),
                        end = Offset(149f * sx, 363f * sy),
                        strokeWidth = 2.4f * u,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(142f * sx, 356f * sy),
                        end = Offset(156f * sx, 356f * sy),
                        strokeWidth = 2.4f * u,
                        cap = StrokeCap.Round,
                    )
                    rRect(65f, 381f, 115f, 383.5f, 1.25f, mutedInk)
                }

                // Draw Light 凝光 base, then diagonally clip Dark 凝光 across lower-right half ("结合真正的深浅色凝光画")
                drawGlowScene(darkSurface = false)
                val darkSplit = Path().apply {
                    moveTo(size.width * 1.05f, size.height * 0.28f)
                    lineTo(size.width * 1.05f, size.height * 1.02f)
                    lineTo(-size.width * 0.05f, size.height * 1.02f)
                    lineTo(-size.width * 0.05f, size.height * 0.64f)
                    close()
                }
                clipPath(darkSplit) {
                    drawGlowScene(darkSurface = true)
                }
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.72f), Color(0xFF93C5FD).copy(alpha = 0.52f)),
                        start = Offset(0f, size.height * 0.64f),
                        end = Offset(size.width, size.height * 0.28f),
                    ),
                    start = Offset(-size.width * 0.02f, size.height * 0.635f),
                    end = Offset(size.width * 1.02f, size.height * 0.285f),
                    strokeWidth = 1.4f * u,
                )
            } else {
                // Liquid Glass preview below
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFDFEEFF), Color(0xFFEDE8FF), Color(0xFFFFE8F3)),
                ),
            )
            drawCircle(
                color = Color(0xFF60B5FF).copy(alpha = 0.56f),
                radius = 74f * u,
                center = Offset(34f * sx, 98f * sy),
            )
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.44f),
                radius = 78f * u,
                center = Offset(152f * sx, 204f * sy),
            )
            drawCircle(
                color = Color(0xFF818CF8).copy(alpha = 0.46f),
                radius = 76f * u,
                center = Offset(42f * sx, 336f * sy),
            )
            val wavePath = Path().apply {
                moveTo(-12f * sx, 162f * sy)
                cubicTo(
                    52f * sx, 124f * sy,
                    126f * sx, 256f * sy,
                    192f * sx, 214f * sy,
                )
            }
            drawPath(
                path = wavePath,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xAA38BDF8), Color(0xCCFFFFFF), Color(0xAAF472B6)),
                ),
                style = Stroke(width = 24f * u, cap = StrokeCap.Round),
            )

            val darkInk = Color(0xFF2B3442)
            val mutedInk = Color(0xFF64748B)
            val cardInk = Color(0xFF234264)
            val surfaceFill = Color.White.copy(alpha = 0.48f)

            // 3. Status bar
            rRect(16f, 17f, 36f, 20f, 1.5f, darkInk)
            rRect(129f, 16f, 132f, 20f, 1f, mutedInk)
            rRect(135f, 14f, 138f, 20f, 1f, mutedInk)
            rRect(141f, 12f, 144f, 20f, 1f, mutedInk)
            rRect(151f, 14f, 163f, 20f, 2f, darkInk)

            // 4. Header skeleton + 2 circular action buttons
            rRect(16f, 40f, 51f, 43f, 1.5f, mutedInk)
            rRect(57f, 40f, 73f, 43f, 1.5f, mutedInk)
            rRect(16f, 50f, 77f, 57f, 2.5f, darkInk)
            rRect(82f, 50f, 102f, 57f, 2.5f, darkInk)

            // Action button 1 (edit) & 2 (more)
            listOf(126f, 155f).forEachIndexed { idx, cx ->
                drawCircle(color = surfaceFill, radius = 12f * u, center = Offset(cx * sx, 49f * sy))
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White, Color(0xAA67E8F9), Color(0x99F472B6)),
                        start = Offset((cx - 12f) * sx, 37f * sy),
                        end = Offset((cx + 12f) * sx, 61f * sy),
                    ),
                    radius = 12f * u,
                    center = Offset(cx * sx, 49f * sy),
                    style = Stroke(width = 1.8f * u),
                )
                if (idx == 0) {
                    val editPath = Path().apply {
                        moveTo(130f * sx, 46f * sy)
                        lineTo(130f * sx, 54f * sy)
                        lineTo(122f * sx, 54f * sy)
                        lineTo(122f * sx, 46f * sy)
                        lineTo(126f * sx, 46f * sy)
                        moveTo(125f * sx, 51f * sy)
                        lineTo(131f * sx, 44f * sy)
                    }
                    drawPath(
                        path = editPath,
                        color = darkInk,
                        style = Stroke(width = 1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                } else {
                    listOf(44.5f, 49f, 53.5f).forEach { dy ->
                        drawCircle(color = darkInk, radius = 1.2f * u, center = Offset(155f * sx, dy * sy))
                    }
                }
            }

            // 5. Today AI Card (14..166, 78..114, r=12)
            rRect(14f, 78f, 166f, 114f, 12f, surfaceFill)
            drawGlassCardDecor(14f, 78f, 166f, 114f, 12f, phaseOffset = 0f)
            val starPath = Path().apply {
                moveTo(28f * sx, 86f * sy)
                lineTo(30.5f * sx, 92.5f * sy)
                lineTo(37f * sx, 95f * sy)
                lineTo(30.5f * sx, 97.5f * sy)
                lineTo(28f * sx, 104f * sy)
                lineTo(25.5f * sx, 97.5f * sy)
                lineTo(19f * sx, 95f * sy)
                lineTo(25.5f * sx, 92.5f * sy)
                close()
            }
            drawPath(starPath, color = Color(0xFF2787F5))
            rRect(44f, 88f, 117f, 91.5f, 1.75f, darkInk)
            rRect(44f, 98f, 146f, 100.5f, 1.25f, mutedInk)

            // 6. Section label
            rRect(16f, 130f, 36f, 133f, 1.5f, mutedInk)

            // 7. Course 1 time pill & card
            rRect(14f, 142f, 73f, 154f, 6f, Color.White.copy(alpha = 0.56f))
            rRectStroke(
                14f, 142f, 73f, 154f, 6f,
                Brush.linearGradient(listOf(Color.White, Color(0xAA67E8F9))),
                strokeWidth = 1.4f,
            )
            rRect(22f, 147f, 35f, 149f, 1f, mutedInk)
            rRect(40f, 147f, 63f, 149f, 1f, mutedInk)

            rRect(14f, 159f, 166f, 212f, 12f, Color(0xFF7CC0FF).copy(alpha = 0.44f))
            drawGlassCardDecor(14f, 159f, 166f, 212f, 12f, phaseOffset = 1.1f)
            rRect(26f, 171f, 103f, 176f, 2f, cardInk)
            rRect(26f, 183f, 79f, 185.5f, 1.25f, cardInk)
            rRect(26f, 191f, 64f, 193.5f, 1.25f, cardInk)

            // 8. Course 2 time pill & card
            rRect(14f, 220f, 73f, 232f, 6f, Color.White.copy(alpha = 0.56f))
            rRectStroke(
                14f, 220f, 73f, 232f, 6f,
                Brush.linearGradient(listOf(Color.White, Color(0xAAF472B6))),
                strokeWidth = 1.4f,
            )
            rRect(22f, 225f, 35f, 227f, 1f, mutedInk)
            rRect(40f, 225f, 63f, 227f, 1f, mutedInk)

            rRect(14f, 237f, 166f, 290f, 12f, Color(0xFF76D9BE).copy(alpha = 0.44f))
            drawGlassCardDecor(14f, 237f, 166f, 290f, 12f, phaseOffset = 2.2f)
            rRect(26f, 249f, 86f, 254f, 2f, cardInk)
            rRect(26f, 261f, 79f, 263.5f, 1.25f, cardInk)
            rRect(26f, 269f, 64f, 271.5f, 1.25f, cardInk)

            // 9. Bottom 3+1 Dock — Liquid Glass features a convex refractive glass LENS active pill (vs solid COUI fill)
            rRect(14f, 340f, 128f, 372f, 16f, Color.White.copy(alpha = 0.42f))
            drawGlassCardDecor(14f, 340f, 128f, 372f, 16f, phaseOffset = 2.8f)

            // Magnifying convex droplet lens pill (`透镜`) on Tab 1
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FFFFFF), Color(0x3838BDF8), Color.Transparent),
                    center = Offset(34f * sx, 357f * sy),
                    radius = 22f * u,
                ),
                topLeft = Offset(16f * sx, 341f * sy),
                size = Size(36f * sx, 30f * sy),
                cornerRadius = CornerRadius(15f * sx, 15f * sy),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.94f),
                    0.46f to Color.White.copy(alpha = 0.44f),
                    0.82f to Color(0xFFBAE6FD).copy(alpha = 0.36f),
                    1f to Color.White.copy(alpha = 0.78f),
                ),
                topLeft = Offset(18f * sx, 343f * sy),
                size = Size(32f * sx, 26f * sy),
                cornerRadius = CornerRadius(13f * sx, 13f * sy),
            )
            // Specular curved dome highlight inside the top of the glass lens
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Transparent)),
                topLeft = Offset(22f * sx, 344.2f * sy),
                size = Size(24f * sx, 7.5f * sy),
                cornerRadius = CornerRadius(4f * sx, 4f * sy),
            )
            rRectStroke(
                18f, 343f, 50f, 369f, 13f,
                Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xCC67E8F9), Color(0xCCF472B6), Color.White),
                    start = Offset(18f * sx, 343f * sy),
                    end = Offset(50f * sx, 369f * sy),
                ),
                strokeWidth = 1.6f,
            )

            // Tab 1 (Day)
            drawRoundRect(
                color = Color(0xFF2787F5),
                topLeft = Offset(29f * sx, 347f * sy),
                size = Size(10f * sx, 9f * sy),
                cornerRadius = CornerRadius(2f * sx, 2f * sy),
                style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val clockHand = Path().apply {
                moveTo(34f * sx, 349f * sy)
                lineTo(34f * sx, 352f * sy)
                lineTo(37f * sx, 352f * sy)
            }
            drawPath(
                clockHand,
                color = Color(0xFF2787F5),
                style = Stroke(width = 1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            rRect(29f, 361f, 39f, 363f, 1f, Color(0xFF2787F5))

            // Tab 2 (Week)
            drawRoundRect(
                color = mutedInk,
                topLeft = Offset(67f * sx, 347f * sy),
                size = Size(10f * sx, 9f * sy),
                cornerRadius = CornerRadius(2f * sx, 2f * sy),
                style = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawLine(
                color = mutedInk,
                start = Offset(70f * sx, 350f * sy),
                end = Offset(74f * sx, 350f * sy),
                strokeWidth = 1.5f * u,
                cap = StrokeCap.Round,
            )
            rRect(67f, 361f, 77f, 363f, 1f, mutedInk)

            // Tab 3 (Settings)
            drawCircle(color = mutedInk, radius = 5f * u, center = Offset(110f * sx, 351.5f * sy))
            drawCircle(color = Color.White, radius = 2f * u, center = Offset(110f * sx, 351.5f * sy))
            rRect(105f, 361f, 115f, 363f, 1f, mutedInk)

            // Right circular `+` button
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xDD38BDF8), Color(0xCC2563EB)),
                    center = Offset(145f * sx, 350f * sy),
                    radius = 20f * u,
                ),
                radius = 16f * u,
                center = Offset(149f * sx, 356f * sy),
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, Color(0xAA67E8F9), Color(0x99F472B6)),
                    start = Offset(133f * sx, 340f * sy),
                    end = Offset(165f * sx, 372f * sy),
                ),
                radius = 16f * u,
                center = Offset(149f * sx, 356f * sy),
                style = Stroke(width = 2.0f * u),
            )
            drawLine(
                color = Color.White,
                start = Offset(149f * sx, 349f * sy),
                end = Offset(149f * sx, 363f * sy),
                strokeWidth = 2.4f * u,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = Offset(142f * sx, 356f * sy),
                end = Offset(156f * sx, 356f * sy),
                strokeWidth = 2.4f * u,
                cap = StrokeCap.Round,
            )

                // 10. Home indicator pill
                rRect(65f, 381f, 115f, 383.5f, 1.25f, mutedInk)
            }
        }
    }
}
