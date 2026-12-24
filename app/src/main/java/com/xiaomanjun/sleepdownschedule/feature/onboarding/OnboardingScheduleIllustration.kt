package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.xiaomanjun.sleepdownschedule.R

/**
 * Card 1: Authentic SleepDown WeekSchedule grid (`HomeDateTitle` + period rail + `WeekCourseBlock` + `补` badge)
 * paired with real Day view `DayTimelineCourse` (floating time capsule pill + rounded `CourseCard` + overlap stack).
 */
@Composable
internal fun ScheduleStageIllustration(
    reveal: () -> Float,
    bob: () -> Float,
    sweep: () -> Float,
    reducedMotion: Boolean,
) {
    val strings = LocalContext.current.resources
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
                        text = strings.getString(R.string.guide_date),
                        style = TextStyle(color = OnboardingTokens.SecondaryText, fontSize = 8.sp, fontWeight = FontWeight.Medium),
                    )
                    BasicText(
                        text = strings.getString(R.string.guide_dec),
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
                listOf(strings.getString(R.string.calendar_mon) to "11/30", strings.getString(R.string.calendar_tue) to "12/1", strings.getString(R.string.calendar_wed) to "12/2", strings.getString(R.string.calendar_thu) to "12/3", strings.getString(R.string.calendar_fri) to "12/4").forEachIndexed { idx, (day, date) ->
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
                    label = strings.getString(R.string.guide_sample_calc),
                    topColor = Color(0xFFFDF0F6),
                    bottomColor = Color(0xFFF5C6DF),
                    fg = Color(0xFF622040),
                    badge = null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    MiniWeekBlock(
                        label = strings.getString(R.string.guide_sample_eng),
                        topColor = Color(0xFFEEF1FD),
                        bottomColor = Color(0xFFC5CFFA),
                        fg = Color(0xFF283A6E),
                        badge = null,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                    )
                }
                MiniWeekBlock(
                    label = strings.getString(R.string.guide_sample_lit),
                    topColor = Color(0xFFEAF3FB),
                    bottomColor = Color(0xFFBEDBF6),
                    fg = Color(0xFF1D436B),
                    badge = strings.getString(R.string.guide_makeup),
                    modifier = Modifier.weight(1f).height(50.dp),
                )
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    MiniWeekBlock(
                        label = strings.getString(R.string.guide_sample_theory),
                        topColor = Color(0xFFF3EEFD),
                        bottomColor = Color(0xFFD5C4FA),
                        fg = Color(0xFF452C7A),
                        badge = null,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    )
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    MiniWeekBlock(
                        label = strings.getString(R.string.guide_sample_culture),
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
                    text = strings.getString(R.string.guide_afternoon),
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
                                text = strings.getString(R.string.guide_calculus),
                                style = TextStyle(color = Color(0xFF1E1B3A), fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                            )
                            MiniTagChip(strings.getString(R.string.guide_overlap), Color(0x22FFFFFF), Color(0xFF4338CA))
                        }
                        BasicText(
                            text = strings.getString(R.string.guide_place),
                            style = TextStyle(color = Color(0xFF332E54), fontSize = 11.sp),
                        )
                        BasicText(
                            text = strings.getString(R.string.guide_teacher),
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
