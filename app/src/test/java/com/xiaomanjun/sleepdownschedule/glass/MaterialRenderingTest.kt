package com.xiaomanjun.sleepdownschedule.glass

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.unit.IntSize
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import com.xiaomanjun.sleepdownschedule.backdrop.MaterialSamplingDiagnostics
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.CampusControlCardSurface
import com.xiaomanjun.sleepdownschedule.feature.campus.ui.LocalCampusBakedBackdrop
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberScreenScaledBackdrop
import com.xiaomanjun.sleepdownschedule.model.*
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.effects.blur
import com.xiaomanjun.sleepdownschedule.core.performance.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Counts real modifier drawing, not merely the policy's booleans. No personal device data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialRenderingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = RuntimeEnvironment.getApplication()

    private val previousMode = AppMaterialPreferences.activeVisualEffectMode

    @Before fun useLiquidGlass() {
        AppMaterialPreferences.syncVisualEffectMode(VisualEffectMode.LiquidGlass)
    }

    @After fun cleanup() {
        AppMaterialPreferences.syncVisualEffectMode(previousMode)
        MaterialSamplingDiagnostics.enabled = false
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY)
    }

    @Test fun independentCardAlignmentFitsShortAndWideCardsWithLongNamesAndLargeFonts() {
        data class Preview(val vertical: WeekCardContentLayout, val horizontal: WeekCardTextAlignment,
            val wide: Boolean, val dark: Boolean)
        val preview = mutableStateOf(Preview(WeekCardContentLayout.TOP, WeekCardTextAlignment.START, false, false))
        val name = "一门很长很长的课程名称用于检查顶部和中部组合对齐"
        compose.setContent {
            val value = preview.value
            MaterialTheme(colorScheme = if (value.dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(1f, 1.8f)) {
                    Box(Modifier.size(if (value.wide) 180.dp else 48.dp, if (value.wide) 110.dp else 40.dp).testTag("card")) {
                        com.xiaomanjun.sleepdownschedule.feature.course.card.WeekCourseOverlayCardContent(
                            CourseEntity(1, name, if (value.wide) "教师" else null, if (value.wide) "很长的教学地点" else null,
                                1, listOf(1), listOf(1), WeekParity.ALL, null),
                            defaultConfig().copy(weekCardContentLayout = value.vertical, weekCardTextAlignment = value.horizontal,
                                followSystemDarkMode = false, darkMode = value.dark))
                    }
                }
            }
        }
        for (vertical in listOf(WeekCardContentLayout.TOP, WeekCardContentLayout.MIDDLE))
            for (horizontal in listOf(WeekCardTextAlignment.START, WeekCardTextAlignment.CENTER))
                for (wide in listOf(false, true)) for (dark in listOf(false, true)) {
                    compose.runOnIdle { preview.value = Preview(vertical, horizontal, wide, dark) }
                    compose.waitForIdle()
                    val bounds = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
                    val names = compose.onAllNodesWithText(name).fetchSemanticsNodes()
                    assertEquals(1, names.size)
                    val text = names.single().boundsInRoot
                    assertTrue("${preview.value}: $text outside $bounds", text.top >= bounds.top - 1 && text.bottom <= bounds.bottom + 1)
                }
    }

    @Test fun campusDetailRowsShareThePanelWhileBoardCardsKeepTheirGlass() {
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY)
        val mode = mutableStateOf(VisualEffectMode.Glow)
        val board = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                LocalVisualEffects provides VisualEffectsState(effectiveMode = mode.value, couiKitAvailable = true),
                LocalCouiMaterialEnabled provides true,
            ) {
                val backdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "campus-test")
                Box(Modifier.size(170.dp, 224.dp)) {
                    Box(Modifier.matchParentSize().glassBackdropProducer(backdrop).background(Color.Blue))
                    Column {
                        repeat(4) {
                            CampusControlCardSurface(
                                backdrop = backdrop, preblurred = true, controlOutline = board.value,
                                modifier = Modifier.size(170.dp, 56.dp), cornerRadius = 28.dp,
                                cornerWeight = if (board.value) 1f else 3f, interactiveSpotlight = false,
                            ) {}
                        }
                    }
                }
            }
        }
        fun sampleCount() = compose.runOnIdle {
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            try {
                MaterialSamplingDiagnostics.reset()
                MaterialSamplingDiagnostics.enabled = true
                root.draw(android.graphics.Canvas(bitmap))
                MaterialSamplingDiagnostics.denseDraws
            } finally {
                MaterialSamplingDiagnostics.enabled = false
                bitmap.recycle()
            }
        }
        val glowRows = sampleCount()
        compose.runOnIdle { mode.value = VisualEffectMode.LiquidGlass }
        val glassRows = sampleCount()
        compose.runOnIdle { board.value = true }
        val glassBoard = sampleCount()
        assertTrue("Board sampling must remain active, observed $glassBoard", glassBoard > 0L)
        assertEquals(0L, glowRows)
        assertEquals("Separate backdrop samples in detail rows", glowRows, glassRows)
    }

    @Test fun campusSampleStaysAlignedWithTheScreenDuringRowScaleAndRebound() {
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY)
        val mode = mutableStateOf(VisualEffectMode.Glow)
        val moving = mutableStateOf(false)
        compose.setContent {
            val root = remember { mutableStateOf<LayoutCoordinates?>(null) }
            val source = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "campus-sample-test")
            val backdrop = checkNotNull(rememberScreenScaledBackdrop(
                source, scale = { 0.94f },
                rootPositionOnScreen = { root.value?.positionOnScreen() ?: Offset.Zero },
                rootSize = { root.value?.size ?: IntSize.Zero },
                compensateConsumerTransform = true,
            ))
            val baked = rememberCouiGlassBackdrop(backdrop)
            CompositionLocalProvider(
                LocalVisualEffects provides VisualEffectsState(effectiveMode = mode.value, couiKitAvailable = true),
                LocalCouiMaterialEnabled provides true,
                LocalCampusBakedBackdrop provides baked,
            ) {
                Box(Modifier.size(200.dp).testTag("sample").onGloballyPositioned { root.value = it }) {
                    Box(Modifier.matchParentSize().glassBackdropProducer(source).drawBehind {
                        drawRect(Color.Blue)
                        drawRect(Color.Red, size = Size(size.width, size.height / 2f))
                    })
                    // Occlude the actual source so a transparent card cannot pass.
                    Box(Modifier.matchParentSize().background(Color.Black))
                    Box(Modifier.matchParentSize().graphicsLayer {
                        scaleX = if (moving.value) 0.72f else 1f
                        scaleY = scaleX
                        translationY = if (moving.value) size.height * 0.08f else 0f
                    }) {
                        CampusControlCardSurface(
                            backdrop, Modifier.matchParentSize(), preblurred = true, controlOutline = true,
                            interactiveSpotlight = false, observeSampleMotion = { moving.value },
                        ) {}
                    }
                }
            }
        }
        for (effect in listOf(VisualEffectMode.Glow, VisualEffectMode.LiquidGlass)) {
            compose.runOnIdle { mode.value = effect }
            for (displaced in listOf(false, true, false)) {
                compose.runOnIdle { moving.value = displaced }
                val image = compose.onNodeWithTag("sample").captureToImage()
                val pixels = image.toPixelMap()
                val above = pixels[image.width / 2, image.height * 44 / 100]
                val below = pixels[image.width / 2, image.height * 56 / 100]
                assertTrue("$effect displaced=$displaced above=$above", above.red > above.blue)
                assertTrue("$effect displaced=$displaced below=$below", below.blue > below.red)
            }
        }
    }

    @Test fun weekMotionNeverSchedulesMaterialWarmupFrames() {
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.SUPER_PERFORMANCE)
        MaterialSamplingDiagnostics.reset()
        MaterialSamplingDiagnostics.enabled = true
        compose.setContent {
            val pager = androidx.compose.foundation.pager.rememberPagerState { 1 }
            val motion = com.xiaomanjun.sleepdownschedule.feature.home.week.rememberWeekPageTailMotion(pager)
            com.xiaomanjun.sleepdownschedule.feature.home.week.WeekPageSamplingScope(
                motion, 0, androidx.compose.runtime.remember { mutableStateOf(false) }) { Box(Modifier.size(50.dp)) }
        }
        compose.waitForIdle()
        compose.runOnIdle { AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY) }
        compose.waitForIdle()
        assertEquals(0L, MaterialSamplingDiagnostics.dedicatedRefreshes)
    }

    @Test fun superStopsDenseAndProducerDrawsSceneExceptionReleasesThenQualityRecovers() {
        AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY)
        val scene = mutableStateOf(false)
        val pulse = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                val backdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "material-test")
                val material = GlassMaterialSpec.courseCard(8f)
                val descriptor = rememberGlassSurfaceDescriptor("test-card", GlassBackdropDomain.Content, material.role)
                Box(Modifier.size(180.dp)) {
                    Box(Modifier.size(180.dp).glassBackdropProducer(backdrop)
                        .background(if (pulse.value) Color.Red else Color.Blue))
                    Box(Modifier.size(100.dp).sleepDownPlainGlassSurface(backdrop, descriptor, material,
                        { RoundedCornerShape(16.dp) }) { blur((if (pulse.value) 8.dp else 9.dp).toPx()) })
                    if (scene.value) Box(Modifier.size(170.dp).sleepDownPlainGlassSurface(backdrop, descriptor, material,
                        { RoundedCornerShape(8.dp) }, usage = MaterialUsage.SCENE_BLUR) { blur((if (pulse.value) 8.dp else 9.dp).toPx()) })
                }
            }
        }
        fun drawCounts(): Triple<Long, Long, Long> {
            compose.waitForIdle()
            compose.runOnIdle { MaterialSamplingDiagnostics.reset(); MaterialSamplingDiagnostics.enabled = true; pulse.value = !pulse.value }
            compose.runOnIdle {
                val root = compose.activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
                root.draw(android.graphics.Canvas(bitmap))
                bitmap.recycle()
            }
            compose.waitForIdle()
            return Triple(MaterialSamplingDiagnostics.denseDraws, MaterialSamplingDiagnostics.sceneDraws, MaterialSamplingDiagnostics.producerDraws)
        }
        val quality = drawCounts()
        assertTrue("quality: $quality", quality.first > 0 && quality.third > 0)
        compose.runOnIdle { AppMaterialPreferences.setLevel(context, AppMaterialLevel.SUPER_PERFORMANCE) }
        assertEquals(Triple(0L, 0L, 0L), drawCounts())
        repeat(3) {
            compose.runOnIdle { scene.value = true }
            val popup = drawCounts()
            assertEquals(0L, popup.first)
            assertTrue("scene: $popup", popup.second > 0 && popup.third > 0)
            compose.runOnIdle { scene.value = false }
            assertEquals(Triple(0L, 0L, 0L), drawCounts())
        }
        compose.runOnIdle { AppMaterialPreferences.setLevel(context, AppMaterialLevel.QUALITY) }
        val recovered = drawCounts()
        assertTrue("recovered: $recovered", recovered.first > 0 && recovered.third > 0)
    }
}
