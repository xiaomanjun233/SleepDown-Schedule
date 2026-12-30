package com.xiaomanjun.sleepdownschedule.ui.theme

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownContinuousShapes
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.material.DefaultThemeAccent
import com.xiaomanjun.sleepdownschedule.ui.material.rememberWallpaperThemeAccent

/**
 * Application-layer hooks installed once in Application.onCreate so shared UI theme rendering
 * never depends upward on app, platform, or transition layers.
 */
object CourseScheduleThemeHooks {
    @Volatile
    var visualEffectsHost: @Composable (@Composable () -> Unit) -> Unit = { content -> content() }

    @Volatile
    var statusBarScrollToTop: @Composable () -> Unit = {}

    @Volatile
    var usesLegacyMorphWindow: (ComponentActivity) -> Boolean = { false }

    @Volatile
    var hasAnchoredMorphSession: (ComponentActivity) -> Boolean = { false }

    @Volatile
    var isHomeActivity: (Context) -> Boolean = {
        it.javaClass.name == AppComponentNames.MainActivity
    }
}

@Composable
fun CourseScheduleTheme(
    config: ScheduleConfigEntity = defaultConfig(),
    content: @Composable () -> Unit
) {
    CourseScheduleTheme(theme = config.toThemeSlice(), content = content)
}

@Composable
fun CourseScheduleTheme(
    theme: AppThemeSlice,
    content: @Composable () -> Unit
) {
    CourseScheduleThemeHooks.statusBarScrollToTop()
    CourseScheduleThemeHooks.visualEffectsHost {
        CourseScheduleThemeContent(theme, content)
    }
}

@Composable
private fun CourseScheduleThemeContent(
    theme: AppThemeSlice,
    content: @Composable () -> Unit
) {
    val darkTheme = appUsesDarkTheme(theme)
    val view = LocalView.current
    LaunchedEffect(theme.followSystemDarkMode, darkTheme, view.context) {
        // Changing launcher aliases during the settings-to-home handoff can make ColorOS/Oplus
        // remove the visible task. Record the desired appearance here; CourseScheduleApp applies
        // the alias only after the whole process enters the background.
        if (CourseScheduleThemeHooks.isHomeActivity(view.context)) {
            AppIconManager.syncAppearance(
                context = view.context.applicationContext,
                followsSystemDarkMode = theme.followSystemDarkMode,
                darkTheme = darkTheme
            )
        }
    }
    LaunchedEffect(darkTheme, view) {
        val activity = view.context as? ComponentActivity ?: return@LaunchedEffect
        val window = activity.window
        if (!CourseScheduleThemeHooks.usesLegacyMorphWindow(activity)) {
            window.applyAppThemeSurface(darkTheme)
        }
        window.makeSystemBarsTransparent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                if (darkTheme) 0 else {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                },
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                if (darkTheme) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
    val glow = LocalVisualEffects.current.usesCouiControls
    val wallpaperAccentInt = rememberWallpaperThemeAccent(theme.wallpaperUri)
    val useWallpaperAccent = glow || (
        LocalPersonalizedAccentEnabled.current &&
            wallpaperAccentInt != DefaultThemeAccent
        )
    val blue = if (useWallpaperAccent) Color(wallpaperAccentInt) else Color(0xFF007AFF)
    val blueContainer = if (useWallpaperAccent) lerp(blue, Color.White, 0.84f) else Color(0xFFD6E9FF)
    val darkBlueContainer = if (useWallpaperAccent) lerp(blue, Color.Black, 0.55f) else Color(0xFF003A66)
    MaterialTheme(
        shapes = SleepDownContinuousShapes,
        colorScheme = if (darkTheme) {
            darkColorScheme(
                primary = blue,
                onPrimary = Color.White,
                primaryContainer = darkBlueContainer,
                onPrimaryContainer = blueContainer,
                secondary = blue,
                secondaryContainer = darkBlueContainer,
                tertiary = blue,
                tertiaryContainer = darkBlueContainer,
                background = Color.Black,
                surface = Color(0xFF111111),
                surfaceVariant = Color(0xFF1C1C1E),
                surfaceContainerHigh = Color(0xFF1C1C1E)
            )
        } else {
            lightColorScheme(
                primary = blue,
                onPrimary = Color.White,
                primaryContainer = blueContainer,
                onPrimaryContainer = darkBlueContainer,
                secondary = blue,
                secondaryContainer = blueContainer,
                tertiary = blue,
                tertiaryContainer = blueContainer,
                background = SleepDownDesignTokens.LightPageBackground,
                surface = Color.White,
                surfaceVariant = Color(0xFFF2F2F7),
                surfaceContainerHigh = Color.White
            )
        }
    ) {
        val morphWindow = (view.context as? ComponentActivity)?.let(CourseScheduleThemeHooks.hasAnchoredMorphSession) == true
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (morphWindow) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}

@Suppress("DEPRECATION")
private fun Window.makeSystemBarsTransparent() {
    statusBarColor = AndroidColor.TRANSPARENT
    navigationBarColor = AndroidColor.TRANSPARENT
}

fun Window.applyAppThemeSurface(darkTheme: Boolean) {
    val backgroundColor = if (darkTheme) {
        AndroidColor.BLACK
    } else {
        SleepDownDesignTokens.LightPageBackground.toArgb()
    }
    setBackgroundDrawable(ColorDrawable(backgroundColor))
    decorView.setBackgroundColor(backgroundColor)
}
