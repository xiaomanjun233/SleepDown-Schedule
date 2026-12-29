package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.DefaultWallpaperStyle
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ControlMaterialRenderers
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCourseCardMode
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeCourseCardRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ProvideControlMaterials
import com.xiaomanjun.sleepdownschedule.core.ui.material.HomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalHomeMaterialStyle
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsPageScaffold
import com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.model.toGeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import androidx.compose.ui.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlowMaterialsSettingsTest {
    @get:Rule val compose = createComposeRule()

    @After
    fun tearDown() {
        val context = RuntimeEnvironment.getApplication()
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY)
        AppMaterialPreferences.syncVisualEffectMode(VisualEffectMode.LiquidGlass)
        context.getSharedPreferences("glow_material_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        GlowMaterialPreferences.load(context)
        VisualEffectsPreferences.get(context).select(VisualEffectMode.Glow)
    }

    @Test
    fun liquidGlassMaterialTierDoesNotAffectGlow() {
        val context = RuntimeEnvironment.getApplication()
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.SUPER_PERFORMANCE)
        VisualEffectsPreferences.get(context).select(VisualEffectMode.Glow)

        assertTrue(AppMaterialPreferences.glowModeActive)
        assertTrue(AppMaterialPreferences.isSuperPerformance)
        assertFalse(AppMaterialPreferences.effectiveSuperPerformance)
        assertFalse(AppMaterialPreferences.effectivePerformance)
        assertEquals(AppMaterialLevel.QUALITY, AppMaterialPreferences.effectivePolicy.level)
        assertTrue(AppMaterialPreferences.effectivePolicy.denseMaterials)

        AppMaterialPreferences.setLevel(context, AppMaterialLevel.PERFORMANCE)
        assertFalse(AppMaterialPreferences.effectivePerformance)
        assertEquals(AppMaterialLevel.QUALITY, AppMaterialPreferences.effectivePolicy.level)

        VisualEffectsPreferences.get(context).select(VisualEffectMode.LiquidGlass)
        assertFalse(AppMaterialPreferences.glowModeActive)
        assertTrue(AppMaterialPreferences.effectivePerformance)
        assertEquals(AppMaterialLevel.PERFORMANCE, AppMaterialPreferences.effectivePolicy.level)

        AppMaterialPreferences.setLevel(context, AppMaterialLevel.SUPER_PERFORMANCE)
        assertTrue(AppMaterialPreferences.effectiveSuperPerformance)
        assertFalse(AppMaterialPreferences.effectivePolicy.denseMaterials)
    }

    @Test
    fun glowMaterialsScreenPersistsAndTogglesVisualAndContourBlur() {
        val context = RuntimeEnvironment.getApplication()
        val config = defaultConfig().copy(darkMode = false, followSystemDarkMode = false)
        GlowMaterialPreferences.load(context)
        assertTrue(GlowMaterialPreferences.visualBlurEnabled)
        assertTrue(GlowMaterialPreferences.contourGlowEnabled)

        compose.setContent {
            CompositionLocalProvider(
                LocalVisualEffects provides VisualEffectsState(
                    selectedMode = VisualEffectMode.Glow,
                    effectiveMode = VisualEffectMode.Glow,
                    couiKitAvailable = true
                )
            ) {
                CompositionLocalProvider(LocalCouiMaterialEnabled provides true) {
                    CouiSettingsPageScaffold(title = "质感视效", config = config, showBack = true) { _, backdrop ->
                        GlowMaterialsSettingsScreen(theme = config.toThemeSlice(), backdrop = backdrop)
                    }
                }
            }
        }

        compose.onNodeWithText("视觉模糊").assertIsDisplayed()
        compose.onNodeWithText("流光轮廓").assertIsDisplayed()
        compose.onAllNodesWithText("动画模糊").assertCountEquals(0)
        compose.onNodeWithContentDescription("质感视效控件实时预览").assertIsDisplayed()

        val toggles = compose.onAllNodes(isToggleable())
        toggles.assertCountEquals(2)
        toggles[0].assertIsOn().performClick()
        toggles[1].assertIsOn().performClick()

        compose.runOnIdle {
            assertFalse(GlowMaterialPreferences.visualBlurEnabled)
            assertFalse(GlowMaterialPreferences.contourGlowEnabled)
        }
        toggles[0].assertIsOff()
        toggles[1].assertIsOff()

        GlowMaterialPreferences.load(context)
        assertFalse(GlowMaterialPreferences.visualBlurEnabled)
        assertFalse(GlowMaterialPreferences.contourGlowEnabled)
    }

    @Test
    fun generalSettingsShowsGlowMaterialsEntryInGlowModeAndHidesLiquidTier() {
        val config = defaultConfig().copy(darkMode = false, followSystemDarkMode = false)
        var openedGlow = false

        compose.setContent {
            CompositionLocalProvider(
                LocalVisualEffects provides VisualEffectsState(
                    selectedMode = VisualEffectMode.Glow,
                    effectiveMode = VisualEffectMode.Glow,
                    couiKitAvailable = true
                )
            ) {
                CompositionLocalProvider(LocalCouiMaterialEnabled provides true) {
                    CouiSettingsPageScaffold(title = "通用设置", config = config, showBack = true) { _, backdrop ->
                        GeneralSettingsScreen(
                            slice = config.toGeneralSettingsSlice(),
                            backdrop = backdrop,
                            onUpdateSlice = {},
                            onOpenGlowMaterials = { openedGlow = true }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("质感视效").performScrollTo().assertIsDisplayed().performClick()
        compose.onAllNodesWithText("视效档位").assertCountEquals(0)
        assertTrue(openedGlow)
    }

    @Test
    fun opaqueCourseCardFollowsBrightWallpaperInsteadOfBlackScrimWhenVisualBlurOff() {
        val config = defaultConfig().copy(
            darkMode = true,
            followSystemDarkMode = false,
            wallpaperUri = "file:///tmp/bright-wallpaper.png",
        )
        val course = CourseEntity(
            name = "固体物理",
            teacher = "惠群",
            location = "31-0404",
            weekday = 1,
            periods = listOf(7, 8, 9),
            weeks = (1..16).toList(),
            weekParity = WeekParity.ALL,
            note = null,
            customColorArgb = 0xFFD6C2B5,
        )
        var capturedRequest: NativeCourseCardRequest? = null
        val renderers = ControlMaterialRenderers.LiquidGlass.copy(
            courseCard = { req, inner ->
                capturedRequest = req
                inner()
                true
            }
        )

        compose.setContent {
            CompositionLocalProvider(
                LocalVisualEffects provides VisualEffectsState(
                    selectedMode = VisualEffectMode.Glow,
                    effectiveMode = VisualEffectMode.Glow,
                    couiKitAvailable = true
                ),
                LocalCouiMaterialEnabled provides false,
                LocalHomeMaterialStyle provides HomeMaterialStyle(
                    dark = false,
                    weatherMaterial = false,
                    foreground = null
                ),
            ) {
                ProvideControlMaterials(
                    renderers = renderers,
                    courseCardMode = NativeCourseCardMode(
                        enabledState = mutableStateOf(true),
                        onEnabledChange = {},
                        tintState = mutableStateOf(0.8f),
                        blurScaleState = mutableStateOf(1f),
                        defaultBlurRadiusPx = 25f,
                        onTintStrengthChange = { _, _ -> },
                        onBlurRadiusScaleChange = { _, _ -> },
                        onPreviewFinished = {},
                    )
                ) {
                    CourseGlassCard(
                        backdrop = null,
                        config = config,
                        course = course,
                    ) {
                        androidx.compose.material3.Text(course.name)
                    }
                }
            }
        }

        compose.waitForIdle()
        assertEquals(false, capturedRequest?.dark)
        assertEquals(Color.White, capturedRequest?.flatBackdropColor)
    }
}
