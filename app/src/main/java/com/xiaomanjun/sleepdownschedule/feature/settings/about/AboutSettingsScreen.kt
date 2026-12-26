package com.xiaomanjun.sleepdownschedule.feature.settings.about

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiCapsuleButton
import com.itos.coui.button.rememberCouiProgressTextStyle
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppDistribution
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.core.ui.settings.*
import com.xiaomanjun.sleepdownschedule.core.web.openSleepDownCustomTab
import com.xiaomanjun.sleepdownschedule.core.web.resolveSleepDownCustomTabsPackage
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.feature.update.GiteeAppUpdater
import com.xiaomanjun.sleepdownschedule.feature.update.AppUpdateDialog
import com.xiaomanjun.sleepdownschedule.feature.update.rememberAppUpdateSession
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glow.couiTransparentButtonMaterial
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsBasicComponent
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsForwardIndicator
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow

/** 关于页保留版本入口，更新和历史日志交给独立的全屏页面。 */
@Composable
internal fun AboutSettingsScreen(
    state: AppState, backdrop: Backdrop?, onDonate: () -> Unit, onPrivacyPolicy: () -> Unit,
    onSoftwareUpdate: () -> Unit,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val dark = CouiTheme.isDark
    val colors = CouiTheme.colorScheme
    val githubIcon = ImageVector.vectorResource(R.drawable.ic_github)
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: BuildConfig.VERSION_NAME
    }
    val available by GiteeAppUpdater.updateAvailable.collectAsStateWithLifecycle()
    var showWithdrawConsentDialog by remember { mutableStateOf(false) }
    var reportInstallation by remember(context) { mutableStateOf(OnboardingConsentStore.reportsInstallation(context)) }
    val updates = rememberAppUpdateSession(version)
    val updateAvailable = updates.dialog is AppUpdateDialog.Available ||
        (updates.dialog !is AppUpdateDialog.UpToDate && available)
    val updateLabel = when {
        updates.dialog is AppUpdateDialog.UpToDate -> stringResource(R.string.about_latest_version)
        updateAvailable -> stringResource(R.string.about_new_version)
        updates.dialog == AppUpdateDialog.Checking -> stringResource(R.string.about_checking_update)
        else -> stringResource(R.string.about_check_update)
    }
    val browser = remember(context) { context.resolveSleepDownCustomTabsPackage() }
    fun open(url: String) = context.openSleepDownCustomTab(url, providerPackage = browser,
        initialWidthPx = with(density) { (configuration.screenWidthDp.dp * .68f).roundToPx() }, darkTheme = dark)
    LaunchedEffect(updates) {
        GiteeAppUpdater.restoreCachedStatus(context, version)
        if (AppDistribution.supportsSelfUpdate) updates.checkForUpdate(markDailyCheck = false)
    }

    SleepDownSecondaryPageList(contentTopPadding = detailContentTopPadding(),
        contentBottomPadding = detailContentBottomPadding(), horizontalPadding = 16.dp) {
        item(key = "about-version-and-update") {
            AboutVersionHeader(version, updateLabel, updateAvailable, expanded = configuration.smallestScreenWidthDp >= 600,
                onCheck = onSoftwareUpdate)
        }
        item(key = "about-github") {
            SettingsGroup(backdrop, state.config) {
                AboutGitHubRow(stringResource(R.string.about_developer), "xiaomanjun233", githubIcon) { open(SleepDownDeveloperUrl) }
                SettingsDivider()
                AboutGitHubRow(stringResource(R.string.about_repository), "SleepDown-Schedule", githubIcon) { open(SleepDownSourceUrl) }
            }
        }
        item(key = "about-links") {
            SettingsGroup(backdrop, state.config) {
                SettingsNavigationRow(stringResource(R.string.about_website), onClick = { open(SleepDownWebsiteUrl) })
                SettingsDivider()
                SettingsNavigationRow(stringResource(R.string.about_privacy), onClick = onPrivacyPolicy)
                SettingsDivider()
                SettingsNavigationRow(stringResource(R.string.about_license), onClick = { open("$SleepDownSourceUrl/blob/main/LICENSE.md") })
                SettingsDivider()
                SettingsNavigationRow(stringResource(R.string.about_support_developer), onClick = onDonate)
            }
        }
        item(key = "about-usage-stats") {
            SettingsGroup(backdrop, state.config) {
                SettingsToggleRow(
                    title = stringResource(R.string.privacy_usage_stats),
                    subtitle = stringResource(R.string.privacy_usage_stats_summary),
                    checked = reportInstallation,
                    backdrop = backdrop,
                    onCheckedChange = {
                        OnboardingConsentStore.setInstallationReporting(context, it)
                        reportInstallation = OnboardingConsentStore.reportsInstallation(context)
                    },
                )
            }
        }
        item(key = "about-open-source") {
            GlassPreferenceSection(stringResource(R.string.about_acknowledgements)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsGroup(backdrop, state.config) {
                        SettingsNavigationRow("AndroidLiquidGlass", stringResource(R.string.about_ack_liquid_glass_summary),
                            leadingIcon = githubIcon, leadingIconTint = Color(0xFF0A84FF), minHeight = 52.dp,
                            onClick = { open(AndroidLiquidGlassUrl) })
                        SettingsDivider(startIndent = 56.dp)
                        SettingsNavigationRow("MIUIX", stringResource(R.string.about_ack_miuix_summary),
                            leadingIcon = githubIcon, leadingIconTint = Color(0xFFFF9500), minHeight = 52.dp,
                            onClick = { open(MiuixUrl) })
                        SettingsDivider(startIndent = 56.dp)
                        SettingsNavigationRow(strings.getString(VisualEffectMode.Glow.labelRes), "COUI-Kit · ItosEO · MPL 2.0",
                            leadingIcon = githubIcon, leadingIconTint = Color(0xFF5856D6), minHeight = 52.dp,
                            onClick = { open(CouiKitUrl) })
                        SettingsDivider(startIndent = 56.dp)
                        SettingsNavigationRow("shiguang_warehouse", stringResource(R.string.about_ack_shiguang_summary),
                            leadingIcon = githubIcon, leadingIconTint = Color(0xFF34C759), minHeight = 52.dp,
                            onClick = { open(ShiguangWarehouseUrl) })
                        SettingsDivider(startIndent = 56.dp)
                        SettingsNavigationRow(stringResource(R.string.about_ack_ai_edu_title), stringResource(R.string.about_ack_ai_edu_summary),
                            leadingIcon = githubIcon, leadingIconTint = colors.accentOnSurface, minHeight = 52.dp,
                            onClick = { open(AiEduWarehouseUrl) })
                    }
                    val footerStyle = rememberCouiTextStyle(CouiTextKind.GroupFooter)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.about_tagline),
                            style = footerStyle,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(R.string.about_withdraw_consent),
                            modifier = Modifier
                                .clip(CouiCapsuleShape)
                                .clickable(onClick = { showWithdrawConsentDialog = true })
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            style = footerStyle,
                            color = colors.accentOnSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
    if (showWithdrawConsentDialog) {
        LiquidAlertDialog(
            title = stringResource(R.string.about_withdraw_title),
            message = stringResource(R.string.about_withdraw_message),
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel) {
                    showWithdrawConsentDialog = false
                },
                LiquidAlertAction(stringResource(R.string.about_withdraw_action), LiquidAlertActionStyle.Destructive) {
                    showWithdrawConsentDialog = false
                    OnboardingConsentStore.withdrawConsentAndRestartOnboarding(context)
                },
            ),
            config = state.config,
            onDismissRequest = { showWithdrawConsentDialog = false },
        )
    }
}

internal const val SleepDownFullName = "SleepDown Schedule"
internal const val SleepDownDeveloperUrl = "https://github.com/xiaomanjun233"

@Composable
internal fun VersionCardArtwork(modifier: Modifier) {
    Box(modifier) {
        Image(
            painterResource(R.drawable.software_update_wallpaper), null, Modifier.matchParentSize(),
            alignment = BiasAlignment(0f, .24f), contentScale = ContentScale.Crop,
        )
        Box(Modifier.matchParentSize().background(Color(0x6612152D)))
    }
}

@Composable
private fun AboutVersionHeader(
    version: String, updateLabel: String, updateAvailable: Boolean, expanded: Boolean, onCheck: () -> Unit
) {
    val foreground = Color.White
    val density = LocalDensity.current
    val artwork = if (Build.VERSION.SDK_INT >= 31 && !AppMaterialPreferences.effectiveSuperPerformance) {
        rememberGlassLayerBackdrop(GlassBackdropDomain.Background, "about-version-artwork")
    } else null
    val artworkProducer = if (artwork != null) Modifier.glassBackdropProducer(artwork) else Modifier
    val buttonMaterial = if (Build.VERSION.SDK_INT >= 31 && artwork != null) {
        couiTransparentButtonMaterial(artwork, CouiCapsuleShape)
    } else Modifier
    val cardHeight = if (expanded) 240.dp else 328.dp
    // Settings 17 将视频卡 XML 的 XX-Large 24dp 映射为 34dp、权重 3 的平滑轮廓。
    val cardShape = CouiShape(34.dp, 3f)
    val titleTop = if (expanded) 66.dp else 104.dp
    val buttonBottom = if (expanded) 20.dp else 40.dp
    val press = rememberCouiPressMotion()
    Box(
        Modifier.padding(top = 12.dp).fillMaxWidth()
            .couiPressMotion(press, cancelOnConsumedMove = true)
            .graphicsLayer {
                scaleX = 1f + (press.scale.value - 1f) * 0.6f
                scaleY = scaleX
            }
            .clip(cardShape).background(CouiTheme.colorScheme.container)
            .clickable(interactionSource = null, indication = null, onClickLabel = stringResource(R.string.about_update_click), onClick = onCheck),
    ) {
        VersionCardArtwork(Modifier.matchParentSize().then(artworkProducer))
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = cardHeight)
                .padding(start = 16.dp, top = titleTop, end = 16.dp, bottom = buttonBottom),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Text(stringResource(R.string.app_product_name), color = foreground, textAlign = TextAlign.Center,
                    style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(fontSize = 26.sp, lineHeight = 32.sp))
                Text(version, color = foreground.copy(alpha = .85f), textAlign = TextAlign.Center,
                    style = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                        fontSize = with(density) { 16.dp.toSp() }, lineHeight = with(density) { 22.dp.toSp() }))
            }
            CouiCapsuleButton(
                onClick = onCheck,
                dark = true,
                colors = CouiButtonDefaults.secondaryColors(dark = true, material = true).copy(
                    surface = if (artwork != null) Color.Transparent else Color.White.copy(alpha = .20f),
                ),
                height = 40.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                shape = CouiCapsuleShape,
                backgroundModifier = buttonMaterial,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(updateLabel, color = foreground, textAlign = TextAlign.Center,
                        style = rememberCouiProgressTextStyle().copy(
                            fontSize = with(density) { 14.dp.toSp() }, lineHeight = with(density) { 20.dp.toSp() }))
                    if (updateAvailable) {
                        Icon(Icons.Rounded.NorthEast, null, Modifier.size(12.dp), tint = foreground)
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutGitHubRow(
    title: String, subtitle: String, githubIcon: ImageVector, onClick: () -> Unit,
) {
    val colors = CouiTheme.colorScheme
    SettingsBasicComponent(
        onClick = onClick,
        endActions = { SettingsForwardIndicator(Modifier.padding(start = 4.dp)) },
    ) {
        Text(title, style = rememberCouiTextStyle(CouiTextKind.ItemTitle),
            color = colors.onSurface.copy(alpha = .9f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(subtitle, Modifier.weight(1f, fill = false),
                style = rememberCouiTextStyle(CouiTextKind.ItemSummary), color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(githubIcon, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
        }
    }
}
