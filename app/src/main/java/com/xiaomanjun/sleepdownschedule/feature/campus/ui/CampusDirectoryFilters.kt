package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabDefaults
import com.itos.coui.chip.CouiChipTabItem
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects

@Composable
internal fun CampusDirectoryFilters(
    adaptedFilter: AdaptedFilterMode,
    onFilter: (AdaptedFilterMode) -> Unit,
    embeddedInSettings: Boolean,
    extraCouiBackdrop: CouiBackdrop,
) {
    val context = LocalContext.current
    val isDark = if (embeddedInSettings) CouiTheme.isDark else true
    val accent = MaterialTheme.colorScheme.primary
    val filterItems = remember(context) {
        listOf(
            CouiChipTabItem(AdaptedFilterMode.Schools, context.getString(R.string.campus_tab_adapted_schools)),
            CouiChipTabItem(AdaptedFilterMode.Tools, context.getString(R.string.campus_tab_general_tools)),
            CouiChipTabItem(AdaptedFilterMode.All, context.getString(R.string.campus_tab_all)),
        )
    }
    val usesGlowChips = LocalVisualEffects.current.usesGlowMaterials
    val chipMaterialEnabled = LocalCouiMaterialEnabled.current && !AppMaterialPreferences.effectiveSuperPerformance
    Box(
        modifier = Modifier
            .then(if (embeddedInSettings) Modifier.widthIn(max = CampusControlTokens.MaxContentWidth) else Modifier)
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        if (usesGlowChips && chipMaterialEnabled && Build.VERSION.SDK_INT >= 33) {
            val contourEnabled = LocalCouiContourGlowEnabled.current
            val lightUnderlay = LocalCampusLightUnderlay.current
            val baseFill = if (isDark) CampusControlTokens.translucentChromeFill(lightUnderlay)
            else Color(0x14000000)
            val unselectedText = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant
            else Color(0xB8FFFFFF)
            val selectedOverlay = accent.copy(alpha = if (isDark) 0.28f else 0.16f)
            val chipTextStyle = CouiChipTabDefaults.textStyle.copy(
                fontFamily = CouiTheme.typography.chipLabelFontFamily
                    ?: CouiChipTabDefaults.textStyle.fontFamily,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 6.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filterItems.forEach { item ->
                    val mode = item.key as AdaptedFilterMode
                    val isSelected = adaptedFilter == mode
                    val press = rememberCouiPressMotion()
                    val source = remember { MutableInteractionSource() }
                    val (lightInput, drawLight) = rememberCouiSpotlight(
                        interactive = true,
                        preset = SpotlightPreset.ChipTab,
                        dark = isDark,
                        cancelOnConsumedMove = true,
                    )
                    val overlayColor by animateColorAsState(
                        targetValue = if (isSelected) selectedOverlay else Color.Transparent,
                        animationSpec = spring(stiffness = 650f, dampingRatio = 1f),
                        label = "campus-glow-chip-bg",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) accent else unselectedText,
                        animationSpec = spring(stiffness = 650f, dampingRatio = 1f),
                        label = "campus-glow-chip-text",
                    )
                    val chipModifier = rememberCampusGlowLightSurfaceModifier(
                        shape = CouiCapsuleShape,
                        surfaceColor = baseFill,
                        contourStyle = CouiContourStyle.MaterialCapsule,
                        contourEnabled = contourEnabled,
                        lineAlpha = if (isSelected) 0.50f else 0.34f,
                        innerGlowAlpha = if (isSelected) 0.10f else 0.06f,
                        edgeWidthDp = 1.6f,
                        cornerWeight = 1f,
                        overlayColor = overlayColor,
                        drawLight = drawLight,
                    )
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .widthIn(min = 52.dp)
                            .couiPressMotion(press, enabled = true, cancelOnConsumedMove = true)
                            .then(lightInput)
                            .selectable(
                                selected = isSelected,
                                interactionSource = source,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onFilter(mode) },
                            )
                            .graphicsLayer {
                                scaleX = press.scale.value
                                scaleY = press.scale.value
                            }
                            .then(chipModifier)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = item.label,
                            style = chipTextStyle.copy(color = labelColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else if (!usesGlowChips && chipMaterialEnabled && Build.VERSION.SDK_INT >= 34) {
            ChipTabRow(
                modifier = Modifier.fillMaxWidth(),
                items = filterItems,
                selectedKey = adaptedFilter,
                onSelectedKeyChange = { onFilter(it as AdaptedFilterMode) },
                backdrop = extraCouiBackdrop,
                dark = isDark,
                contentColor = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant else Color(0xB8FFFFFF),
                selectedContentColor = accent,
                selectedColor = accent.copy(alpha = if (isDark) 0.24f else 0.13f),
                themeTint = if (embeddedInSettings) CouiTheme.materialTintFor(isDark) else Color.Transparent,
                blurRadiusOverride = 0f,
            )
        } else {
            val chipColors = FilterChipDefaults.filterChipColors(
                containerColor = if (isDark) Color(0x28FFFFFF) else Color(0x12000000),
                selectedContainerColor = accent.copy(alpha = if (isDark) 0.28f else 0.16f),
                selectedLabelColor = accent,
                labelColor = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant else Color(0xD9FFFFFF),
            )
            val chipBorder = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = false,
                borderColor = if (isDark) Color(0x38FFFFFF) else Color(0x1F000000),
                selectedBorderColor = Color.Transparent,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filterItems.forEach { item ->
                    val mode = item.key as AdaptedFilterMode
                    val selected = adaptedFilter == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onFilter(mode) },
                        label = { Text(item.label) },
                        colors = chipColors,
                        border = if (selected) null else chipBorder,
                    )
                }
            }
        }
    }
}
