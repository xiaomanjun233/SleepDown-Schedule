package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeActionIconPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.xiaomanjun.sleepdownschedule.R
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Card 2: Authentic SleepDown `TodayAgentCard` (activity status + course + countdown + weather)
 * + floating AI dialogue pills + real `HomeAddMenuPanel` import sources with real app icons.
 */
@Composable
internal fun AiAssistantStageIllustration(
    reveal: () -> Float,
    bob: () -> Float,
    drift: () -> Float,
    reducedMotion: Boolean,
    onEntranceSettled: (() -> Unit)?,
) {
    val strings = LocalContext.current.resources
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
                    text = strings.getString(R.string.guide_period_eight),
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
                            text = strings.getString(R.string.guide_until_class),
                            style = TextStyle(color = Color(0xFFD93832), fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                        )
                        Spacer(Modifier.width(5.dp))
                        BasicText(
                            text = strings.getString(R.string.guide_calculus),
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
                            text = strings.getString(R.string.guide_classroom),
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
                            text = strings.getString(R.string.guide_temp),
                            style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 10.5.sp),
                        )
                        BasicText(
                            text = strings.getString(R.string.guide_chat_hint),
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
                text = strings.getString(R.string.guide_chat_example),
                style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 3) Authentic Import Channels row (generic strings.getString(R.string.guide_edu))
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
                label = strings.getString(R.string.guide_edu),
                tint = Color(0xFF10B981),
                modifier = Modifier.weight(1f),
            )
            MiniImportChannelChip(
                iconRes = R.drawable.ic_ai_import,
                label = strings.getString(R.string.guide_ai_file),
                tint = Color(0xFF7C3AED),
                modifier = Modifier.weight(1f),
            )
            MiniImportChannelChip(
                iconRes = R.drawable.ic_share_schedule,
                label = strings.getString(R.string.guide_code),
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
            painter = homeActionIconPainter(iconRes),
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
