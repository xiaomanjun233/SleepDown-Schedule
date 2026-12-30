package com.xiaomanjun.sleepdownschedule.ui.material

import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
internal fun personalizedAccentColorOrNull(): Color? =
    MaterialTheme.colorScheme.primary.takeIf {
        LocalPersonalizedAccentEnabled.current && it != Color(DefaultThemeAccent)
    }

@Composable
internal fun controlAccentColor(liquidGlassColor: Color): Color =
    if (LocalVisualEffects.current.glowEnabled ||
        (LocalPersonalizedAccentEnabled.current && MaterialTheme.colorScheme.primary != Color(DefaultThemeAccent))
    ) {
        MaterialTheme.colorScheme.primary
    } else {
        liquidGlassColor
    }
