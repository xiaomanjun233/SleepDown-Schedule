package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.cos
import kotlin.math.sin

/**
 * Card 4: Live Home Wallpaper scene with authentic SleepDown 3+1 `ParallelHomeDock`
 * (`今日 / 课程表 / 设置` + circular `+` FAB) + luminous contour course card + `PersonalizePanel` swatches & blur slider.
 */
@Composable
internal fun GlowStyleStageIllustration(
    reveal: () -> Float,
    drift: () -> Float,
    reducedMotion: Boolean,
) {
    val strings = LocalContext.current.resources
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
                            text = strings.getString(R.string.guide_sample_date),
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
                                    text = strings.getString(R.string.guide_glow_glass),
                                    style = TextStyle(color = OnboardingTokens.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                )
                                BasicText(
                                    text = strings.getString(R.string.guide_colors),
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
                        // Active tab pill (strings.getString(R.string.home_today))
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
                                text = strings.getString(R.string.home_today),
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
