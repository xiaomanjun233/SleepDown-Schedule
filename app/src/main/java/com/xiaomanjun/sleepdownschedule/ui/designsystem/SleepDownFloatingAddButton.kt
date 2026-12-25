package com.xiaomanjun.sleepdownschedule.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.SpotlightPreset
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.glass.components.InteractiveHighlight
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidChrome

@Composable
internal fun SleepDownFloatingAddButton(
    backdrop: Backdrop?,
    contentDescription: String,
    onClick: () -> Unit,
    surfaceColor: Color,
    blurRadius: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    sharedInteractiveHighlight: InteractiveHighlight? = null,
    buttonSize: Dp = 54.dp,
    spotlightIntensity: Float? = null,
) {
    val haptic = LocalHapticFeedback.current
    val click = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription, Modifier.size(24.dp), tint = Color.White)
        }
    }
    if (backdrop != null) {
        LiquidButton(
            onClick = click,
            backdrop = backdrop,
            modifier = modifier.size(buttonSize),
            isInteractive = enabled,
            clickTargetEnabled = enabled,
            enabled = enabled,
            height = buttonSize,
            contentPadding = PaddingValues(0.dp),
            surfaceColor = surfaceColor,
            sharedInteractiveHighlight = sharedInteractiveHighlight,
            blurRadius = blurRadius,
            lensHeight = LiquidChrome.lensHeight,
            lensAmount = LiquidChrome.lensAmount,
            shadowStyle = LiquidChrome.buttonShadow,
            spotlightPreset = SpotlightPreset.OpaqueSmall1,
            spotlightIntensity = spotlightIntensity,
        ) { content() }
    } else {
        Surface(
            onClick = click,
            enabled = enabled,
            modifier = modifier.size(buttonSize),
            shape = Capsule(),
            color = surfaceColor
        ) { content() }
    }
}
