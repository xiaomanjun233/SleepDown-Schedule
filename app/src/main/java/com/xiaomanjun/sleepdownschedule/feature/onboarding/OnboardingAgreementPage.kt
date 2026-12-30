package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.legal.SleepDownPrivacyPolicy
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.ui.designsystem.rememberCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalCouiSettingsEnabled
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalSettingsPopupBackdrop
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsEditorSheetToolbar

@Composable
internal fun OnboardingAgreementPage(
    title: String,
    reportInstallation: Boolean,
    onReportingChanged: (Boolean) -> Unit,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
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
                        text = strings.getString(R.string.guide_privacy),
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = strings.getString(R.string.guide_privacy_summary),
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                trailing = {
                    Icon(
                        imageVector = CouiIcons.Next,
                        contentDescription = strings.getString(R.string.guide_privacy_view),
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
                        text = strings.getString(R.string.guide_storage),
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = strings.getString(R.string.guide_storage_summary),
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
                        text = strings.getString(R.string.guide_network),
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = strings.getString(R.string.guide_network_summary),
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                dark = false,
                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
            )
        }

        CouiGroup(
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 16.dp,
            footer = strings.getString(R.string.guide_agree_notice),
        ) {
            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.privacy_usage_stats),
                summary = strings.getString(R.string.privacy_usage_stats_summary),
                checked = reportInstallation,
                onCheckedChange = onReportingChanged,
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
    val strings = LocalContext.current.resources
    val privacySections = remember(strings) { SleepDownPrivacyPolicy.sections(strings) }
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
            dismissDescription = strings.getString(R.string.guide_privacy_close),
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
                                            text = SleepDownPrivacyPolicy.title(strings),
                                            kind = CouiTextKind.ItemTitle,
                                            color = sheetColors.title,
                                        )
                                    },
                                    summary = {
                                        CouiText(
                                            text = SleepDownPrivacyPolicy.metaHeader(strings),
                                            kind = CouiTextKind.ItemSummary,
                                            color = sheetColors.summary,
                                        )
                                    },
                                    dark = false,
                                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                                )
                            }
                        }
                        items(privacySections, key = { it.title }) { section ->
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
                        title = SleepDownPrivacyPolicy.shortTitle(strings),
                        dark = false,
                        backdrop = scrollBackdrop ?: sheetScene,
                        enabled = visible,
                        onCancel = onDismiss,
                        cancelLabel = strings.getString(R.string.guide_close),
                    )
                }
            }
        }
    }
}
