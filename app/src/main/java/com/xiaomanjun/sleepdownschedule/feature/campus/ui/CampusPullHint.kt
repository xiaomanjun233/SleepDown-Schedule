package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.xiaomanjun.sleepdownschedule.R

/**
 * First-entry breathing pull-down discovery cue positioned centered directly beneath the home
 * week header. Uses inverse foreground ink (white pill on dark surfaces/wallpapers, dark pill
 * on light surfaces/wallpapers), breathes gently downward with subtle scale-up purely in
 * graphicsLayer, and disappears permanently once the user pulls down or taps it.
 */
@Composable
internal fun CampusPullEntryHint(
    visible: Boolean,
    inkColor: Color,
    expandProgress: () -> Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(420)),
        exit = fadeOut(tween(240)),
        modifier = modifier,
    ) {
        val density = LocalDensity.current
        val travelPx = with(density) { 5.5.dp.toPx() }
        val infinite = rememberInfiniteTransition(label = "campus-pull-entry-hint")
        val breath by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1450, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "campus-pull-breath",
        )
        val isLightInk = inkColor.luminance() > 0.5f
        val barColor = if (isLightInk) Color.White.copy(alpha = 0.88f) else Color(0xFF1A1A1E).copy(alpha = 0.82f)
        val textColor = if (isLightInk) Color.White.copy(alpha = 0.84f) else Color(0xFF1A1A1E).copy(alpha = 0.78f)
        val shadowColor = if (isLightInk) Color.Black.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.45f)

        Column(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTap,
                )
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .graphicsLayer {
                    val pullFade = (1f - expandProgress() * 3.5f).coerceIn(0f, 1f)
                    val s = lerp(0.96f, 1.05f, breath)
                    translationY = lerp(0f, travelPx, breath)
                    scaleX = s
                    scaleY = s
                    alpha = lerp(0.68f, 1f, breath) * pullFade
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .shadow(
                        elevation = 2.dp,
                        shape = CircleShape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                    .clip(CircleShape)
                    .background(barColor),
            )
            Text(
                text = stringResource(R.string.campus_pull_hint_label),
                color = textColor,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = Shadow(
                        color = shadowColor,
                        offset = Offset(0f, 1f),
                        blurRadius = 3f,
                    ),
                ),
                maxLines = 1,
            )
        }
    }
}
