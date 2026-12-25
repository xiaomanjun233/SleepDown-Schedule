package com.xiaomanjun.sleepdownschedule.ui.scaffold

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsPageScaffold
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalGlassSettingsContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiSettingsContentPadding
import com.itos.coui.layout.CouiPageDefaults
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

private val DetailTopBarHeight = SleepDownDesignTokens.SecondaryPage.CompactTopBarHeight
private val DetailTopOverlayExtra = SleepDownDesignTokens.SecondaryPage.TopOverlayExtra
private val DetailContentTopGap = SleepDownDesignTokens.SecondaryPage.ContentTopGap
@Composable
internal fun detailTopOverlayHeight(): Dp {
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.safeDrawing.only(WindowInsetsSides.Top).getTop(this).toDp() }
    return statusTop + DetailTopBarHeight + DetailTopOverlayExtra
}

@Composable
internal fun detailContentTopPadding(): Dp {
    LocalCouiSettingsContentPadding.current?.let {
        return it.calculateTopPadding()
    }
    LocalGlassSettingsContentTopPadding.current?.let { return it }
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.safeDrawing.only(WindowInsetsSides.Top).getTop(this).toDp() }
    return statusTop + DetailTopBarHeight + DetailContentTopGap
}

/** 普通二级页只预留系统安全区及组间距；悬浮底部操作由所属页面单独避让。 */
@Composable
internal fun detailContentBottomPadding(): Dp = LocalCouiSettingsContentPadding.current?.let {
    it.calculateBottomPadding() + CouiPageDefaults.groupSpacing
} ?: com.xiaomanjun.sleepdownschedule.core.ui.chrome.DockScrollPadding

@Composable
fun DetailActivityScaffold(
    title: String,
    config: ScheduleConfigEntity,
    onBack: () -> Unit,
    showTopGradientBlur: Boolean = true,
    isolateContentFromBackdrop: Boolean = false,
    topBarVisible: Boolean = true,
    avoidIme: Boolean = true,
    preserveStatusBarSpace: Boolean = false,
    topBarBackdropOverride: Backdrop? = null,
    topBarBackgroundColor: androidx.compose.runtime.State<ComposeColor?>? = null,
    topBarActions: @Composable (Backdrop?) -> Unit = {},
    topBarNavigation: (@Composable () -> Unit)? = null,
    centerTopBarTitle: Boolean = false,
    avoidHomeTabBar: Boolean = false,
    content: @Composable (Backdrop?) -> Unit
) {
    CouiSettingsPageScaffold(title, config, showBack = true, onBack = onBack,
        topBarVisible = topBarVisible, showTopGradientBlur = showTopGradientBlur,
        isolateContentFromBackdrop = isolateContentFromBackdrop,
        preserveStatusBarSpace = preserveStatusBarSpace, avoidIme = avoidIme, avoidHomeTabBar = avoidHomeTabBar,
        topBarBackdropOverride = topBarBackdropOverride,
        topBarBackgroundColor = topBarBackgroundColor, topBarActions = topBarActions,
        topBarNavigation = topBarNavigation, centerTopBarTitle = centerTopBarTitle) { _, source ->
        content(source.takeUnless { isolateContentFromBackdrop || android.os.Build.VERSION.SDK_INT < 31 })
    }
}

@Composable
fun settingsPageBackground(config: ScheduleConfigEntity): ComposeColor {
    if (com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiSettingsEnabled.current)
        return com.itos.coui.theme.CouiTheme.colorScheme.background
    return if (appUsesDarkTheme(config)) ComposeColor.Black else SleepDownDesignTokens.LightPageBackground
}

@Composable
fun settingsVisualConfig(config: ScheduleConfigEntity): ScheduleConfigEntity {
    return config.copy(
        wallpaperUri = null,
        wallpaperBrightness = 1f,
        homeTextLight = appUsesDarkTheme(config),
        defaultWallpaperStyle = DefaultWallpaperStyle.NONE
    )
}
