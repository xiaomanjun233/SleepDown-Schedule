package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.xiaomanjun.sleepdownschedule.R
import kotlin.math.sin

/**
 * Card 3: Authentic Fluid Cloud / Super Island Live Pill + SleepDown `TodayTomorrowWidget` card
 * (left colored course indicator bars + period times) + Auto-DND badge.
 */
@Composable
internal fun ReminderStageIllustration(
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
