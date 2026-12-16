package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.flow.first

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

@Composable
internal fun MiniTagChip(text: String, bg: Color, fg: Color) {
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
