package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveCurrentWeek

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiCoveredWindowShaderWarmup
import com.itos.coui.effect.CouiIdleWindowShaderWarmup
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeMode
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeScreen
import com.xiaomanjun.sleepdownschedule.feature.onboarding.createOnboardingBloomWarpWarmupEffect
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdateNotificationRenderer
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateSegment
import com.xiaomanjun.sleepdownschedule.feature.update.UpdateDownloadForegroundService
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection
import com.xiaomanjun.sleepdownschedule.glass.ui.platformMotionBlurRenderEffect
import com.xiaomanjun.sleepdownschedule.glass.ui.progressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26], application = Application::class)
class LowAndroidCompatibilityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(sdk = [26])
    fun onboardingAndWarmupRenderCleanlyOnApi26() {
        var coveredFinished = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CouiTheme(darkTheme = false) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .progressiveBackdropBlur(
                            backdrop = null,
                            tintColor = Color.White,
                            blurRadius = 12.dp,
                            direction = ProgressiveBlurDirection.TopToBottom,
                            fallbackTintStops = listOf(0f to Color.White, 1f to Color.Transparent),
                        )
                ) {
                    CouiIdleWindowShaderWarmup(ready = true, occludedByHost = true, darkTheme = false)
                    CouiCoveredWindowShaderWarmup(darkTheme = false) { coveredFinished = true }
                    VersionWelcomeScreen(
                        opening = false,
                        onLightBackground = {},
                        onContinue = {},
                        mode = VersionWelcomeMode.ColorOsOnboarding,
                        prepareFirstLaunch = true,
                        initialConfig = defaultConfig(),
                    )
                }
            }
        }
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        compose.runOnIdle { assertTrue(coveredFinished) }
    }

    @Test
    @Config(sdk = [30])
    fun searchBarAndMotionBlurRemainSafeOnApi30() {
        assertNull(platformMotionBlurRenderEffect(8f))
        val query = mutableStateOf("")
        compose.setContent {
            val state = rememberCouiSearchBarState(expanded = false)
            val backdrop = rememberCouiBackdrop()
            CouiTheme(darkTheme = false) {
                SearchBar(
                    state = state,
                    query = query.value,
                    onQueryChange = { query.value = it },
                    onExpandedChange = {},
                    placeholder = "搜索设置",
                    cancelText = "取消",
                    clearDescription = "清空",
                    backdrop = backdrop,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    @Config(sdk = [26])
    fun effectiveCurrentWeekHandlesAutoCalculationOnApi26() {
        val config = defaultConfig().copy(
            autoCurrentWeek = true,
            termStartDate = "2026-09-07",
            totalWeeks = 20,
            currentWeek = 1,
        )
        assertEquals(1, effectiveCurrentWeek(config, LocalDate.of(2026, 9, 7)))
        assertEquals(2, effectiveCurrentWeek(config, LocalDate.of(2026, 9, 14)))
    }

    @Test
    fun apiGatedHelpersDoNotExposeHigherApiTypesInPublicServiceOrLambdaSignatures() {
        assertNull(createOnboardingBloomWarpWarmupEffect())

        val backdropMethods = Class.forName(
            "com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeBackdropKt"
        ).declaredMethods
        val unguardedWarpLambdaWithRuntimeShader = backdropMethods.any { method ->
            method.name.startsWith("onboardingBloomWarp$") &&
                !method.name.startsWith("onboardingBloomWarpApi33") &&
                method.parameterTypes.any { it.name == "android.graphics.RuntimeShader" }
        }
        assertTrue(
            "Non-API33 onboardingBloomWarp lambda must not capture android.graphics.RuntimeShader",
            !unguardedWarpLambdaWithRuntimeShader,
        )

        val progressStyleMethods = UpdateDownloadForegroundService::class.java.declaredMethods
            .filter { it.returnType.name == "android.app.Notification\$ProgressStyle" }
        assertTrue(
            "Service methods must not expose API 36 Notification.ProgressStyle directly",
            progressStyleMethods.isEmpty(),
        )

        val now = System.currentTimeMillis()
        val payload = LiveUpdatePayload(
            kind = LiveUpdateKind.COURSE,
            name = "高等数学",
            timeText = "08:00-09:40",
            location = "A101",
            showActions = true,
            muteKey = "k",
            muteUntil = "2026-12-07",
            chipTextMode = LiveUpdateChipTextMode.NORMAL,
            segments = listOf(LiveUpdateSegment(now - 60_000L, now + 1_800_000L)),
            duringClassEnabled = true,
            expiresAtMillis = now + 3_600_000L,
        )
        val notification = LiveUpdateNotificationRenderer.build(
            RuntimeEnvironment.getApplication(),
            payload,
            isDndEnabled = { false },
        )
        assertNotNull(notification)
        assertNull(LiveUpdateNotificationRenderer.canPostPromotedLiveUpdates(RuntimeEnvironment.getApplication()))
    }
}
