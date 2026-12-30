package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.captureToImage
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryOption
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusServiceFilters
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.ClassroomFixture
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.classroomKey
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.UtilitiesFixture
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTheme
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w411dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CampusControlCenterTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pullStateTransitionsAndOverDragMathFollowColorOs17Specs() = runBlocking(
        object : MonotonicFrameClock {
            private var frameTimeNanos = 0L
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                frameTimeNanos += 16_000_000L
                return onFrame(frameTimeNanos)
            }
        }
    ) {
        val state = CampusPullState(this)
        assertEquals(CampusControlPhase.Hidden, state.phase)
        assertEquals(0f, CampusControlMotion.rowChainOverDragOffsetPx(0f, 1, 2400f), 0f)
        assertTrue(CampusControlMotion.rowChainOverDragOffsetPx(120f, 3, 2400f) > CampusControlMotion.rowChainOverDragOffsetPx(120f, 1, 2400f))
        assertEquals(1f, CampusControlMotion.responseToStiffness(0.2f) / 986.96f, 0.02f)

        state.beginDrag()
        assertFalse(state.dragBy(60f))
        assertFalse(state.armed)
        assertTrue(state.dragBy(100f))
        assertTrue(state.armed)
        assertFalse(state.dragBy(20f))

        state.finishDrag(released = true)
        assertTrue(state.visible)
    }

    @Test fun dayAssistantReturnsDirectlyAndReleasesItsSourceEvenOnExternalNavigation() {
        lateinit var pull: CampusPullState
        var returns = 0
        var releases = 0
        val origin = CampusAssistantOrigin(
            Rect(30f, 280f, 730f, 500f), 28.dp, {}, { returns++ }, { releases++ }
        ) { _, _ -> }
        compose.setContent {
            val scope = rememberCoroutineScope()
            pull = remember(scope) { CampusPullState(scope) }
            CampusControlCenterOverlay(pull, backdrop = null, aiAssistantPage = { _, _, back ->
                androidx.compose.material3.TextButton(onClick = back) {
                    androidx.compose.material3.Text("返回日视图")
                }
            })
        }
        compose.runOnIdle {
            assertTrue(pull.openAssistantFromDay(origin))
            assertFalse(pull.openAssistantFromDay(origin))
        }
        compose.waitForIdle()
        compose.onNodeWithText("学校账号").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(CampusControlPhase.Detail, pull.phase)
            assertTrue(pull.detailSettled)
            assertTrue(pull.useLightStatusIcons)
            assertEquals(1f, pull.blurFraction, 0.001f)
        }
        compose.onNodeWithText("返回日视图").performClick()
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(CampusControlPhase.Hidden, pull.phase)
            assertEquals(1, returns)
            assertEquals(1, releases)
            assertEquals(null, pull.assistantOrigin)
            assertEquals(0f, pull.clampedExpand, 0.001f)
            assertTrue(pull.openAssistantFromDay(origin))
            pull.resetImmediate()
            assertFalse(pull.visible)
            assertEquals(null, pull.assistantOrigin)
            assertEquals(2, releases)
        }
    }

    @Test fun aSecondPullOnACardOrEmptySpaceReboundsAndAnUpwardFlingDismisses() {
        lateinit var pull: CampusPullState
        compose.setContent {
            val scope = rememberCoroutineScope()
            pull = remember(scope) { CampusPullState(scope) }
            LaunchedEffect(Unit) { pull.expand() }
            MaterialTheme { CampusControlCenterOverlay(pull, backdrop = null) }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        for (target in listOf(compose.onNodeWithText("学校账号"), compose.onRoot())) {
            target.performTouchInput {
                down(center)
                moveBy(Offset(0f, 125f), 32L)
            }
            compose.mainClock.advanceTimeBy(300L)
            compose.runOnIdle {
                assertTrue(pull.useLightStatusIcons)
                assertTrue(pull.rowOffsetPx(0) > 65f)
                assertTrue(pull.rowOffsetPx(2) > pull.rowOffsetPx(0))
            }
            target.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1500L)
            compose.runOnIdle {
                assertEquals(CampusControlPhase.Expanded, pull.phase)
                assertEquals(0f, pull.rowOffsetPx(2), 0.1f)
                assertEquals(null, pull.selectedService)
            }
        }
        compose.onRoot().performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, -45f), 12L) }
            up()
        }
        compose.mainClock.advanceTimeBy(1300L)
        compose.runOnIdle {
            assertEquals(CampusControlPhase.Hidden, pull.phase)
            assertFalse(pull.useLightStatusIcons)
        }
    }

    @Test fun overflowingGridScrollKeepsToolbarInPlaceAndReopensAtTheTop() {
        lateinit var pull: CampusPullState
        compose.setContent {
            val scope = rememberCoroutineScope()
            pull = remember(scope) { CampusPullState(scope) }
            LaunchedEffect(Unit) { pull.expand() }
            MaterialTheme {
                Box(Modifier.height(235.dp)) {
                    CampusControlCenterOverlay(pull, backdrop = null, aiAssistantPage = { _, _, _ -> })
                }
            }
        }
        compose.waitForIdle()
        fun top(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.top
        val initial = top("学校账号")
        val header = top("校园生活")
        compose.onNodeWithText("学校账号").performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(0f, -40f), 30L) }
            up()
        }
        compose.waitForIdle()
        assertEquals(CampusControlPhase.Expanded, pull.phase)
        assertTrue(top("学校账号") < initial)
        assertEquals(header, top("校园生活"), 1f)
        // A separate stroke at the end, not the fling above, dismisses the panel.
        compose.onRoot().performTouchInput {
            down(Offset(center.x, header + 130f))
            repeat(6) { moveBy(Offset(0f, -45f), 16L) }
            up()
        }
        compose.waitForIdle()
        compose.runOnIdle { assertFalse(pull.visible); pull.expand() }
        compose.waitForIdle()
        assertEquals(initial, top("学校账号"), 1f)
    }

    @Test fun gridUsesCapsulesForSingleRowsAndRoundedCornersForTallerCards() {
        for (width in listOf(320, 360, 411, 480, 600)) {
            val available = CampusGridMetrics.contentWidth(width.dp)
            val grid = CampusGridMetrics(available)
            assertEquals(138f / 62f, grid.tileSide / grid.rowHeight, 0.001f)
            assertEquals(grid.rowHeight.value / 2, grid.rowRadius.value, 0.001f)
            assertEquals(CampusGridMetrics.RowCornerRatio, grid.rowRadius / grid.rowHeight, 0.001f)
            assertEquals(CampusGridMetrics.TileCornerRatio, grid.tileRadius / grid.tileSide, 0.001f)
            assertEquals(28f / 138f, CampusGridMetrics.tileRadius(grid.tileSide) / grid.tileSide, 0.001f)
            assertTrue(grid.tileRadius < grid.tileSide / 2f)
        }
        val grid = CampusGridMetrics(CampusGridMetrics.contentWidth(360.dp))
        assertEquals(482f, grid.tileSide.value * 1256f / 360f, 1.5f)
        assertEquals(216f, grid.rowHeight.value * 1256f / 360f, 1.5f)
        assertTrue(CampusGridMetrics.contentWidth(800.dp) <= CampusGridMetrics.MaxGridWidth)
    }

    @Test fun secondaryHorizontalInsetTrimsQuarterPerSideOnLargeScreens() {
        assertEquals(0.dp, campusSecondaryHorizontalInset(411.dp, isLargeScreen = false, embeddedInSettings = false))
        assertEquals(0.dp, campusSecondaryHorizontalInset(1280.dp, isLargeScreen = true, embeddedInSettings = true))
        assertEquals(320.dp, campusSecondaryHorizontalInset(1280.dp, isLargeScreen = true, embeddedInSettings = false))
        assertEquals(200.dp, campusSecondaryHorizontalInset(800.dp, isLargeScreen = true, embeddedInSettings = false))
        assertEquals(120.dp, campusSecondaryHorizontalInset(600.dp, isLargeScreen = true, embeddedInSettings = false))
    }

    @Test fun controlCenterRendersGlowLightPreview() {
        renderPreview(glow = true, darkSystem = false, fileName = "campus-cc-glow-light.png")
    }

    @Test fun controlCenterRendersGlowDarkPreview() {
        renderPreview(glow = true, darkSystem = true, fileName = "campus-cc-glow-dark.png")
    }

    @Test fun controlCenterRendersGlassLightPreview() {
        renderPreview(glow = false, darkSystem = false, fileName = "campus-cc-glass-light.png")
    }

    @Test fun controlCenterRendersGlassDarkPreview() {
        renderPreview(glow = false, darkSystem = true, fileName = "campus-cc-glass-dark.png")
    }

    @Test fun gradeOnlyPackHidesUnavailableServicesAndKeepsAssistantAccessible() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val repo = com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository.shared
        val pack = repo.loadDebugPack(
            """
            {
              "protocol_version": 2,
              "id": "preview_adapted",
              "name": "示例大学",
              "version": "1.0.0",
              "fields": [],
              "capabilities": [
                {
                  "id": "timetable", "kind": "timetable", "once": true,
                  "request": {"url": "'https://jw.example.edu.cn/tt'"},
                  "term": "'2026-1'", "maxSections": "12", "rows": "[]",
                  "row": {"name": "''", "code": "''", "sections": "null", "day": "1", "weeks": "[]"}
                },
                {
                  "id": "grades", "kind": "records",
                  "request": {"url": "'https://jw.example.edu.cn/grades'"},
                  "rows": "[]", "rowTitle": "''", "columns": []
                }
              ]
            }
            """.trimIndent()
        )
        repo.selectPack(context, pack.id)
        try {
            var captured: CampusPullState? = null
            var aiPageRendered = false
            compose.setContent {
                val scope = rememberCoroutineScope()
                val state = remember(scope) { CampusPullState(scope) }
                captured = state
                LaunchedEffect(state) {
                    state.beginDrag()
                    state.dragBy(200f)
                    state.expand()
                }
                MaterialTheme(colorScheme = lightColorScheme()) {
                    CompositionLocalProvider(
                        LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F8CF5), Color(0xFF9C6ADE), Color(0xFF28B5A0))
                                    )
                                )
                        ) {
                            CampusControlCenterOverlay(
                                pull = state,
                                backdrop = null,
                                aiAssistantPage = { _, _, _ ->
                                    aiPageRendered = true
                                },
                            )
                        }
                    }
                }
            }
            compose.mainClock.advanceTimeBy(600L)
            compose.waitForIdle()
            assertEquals(CampusControlPhase.Expanded, captured?.phase)
            compose.onNodeWithText("示例大学").assertExists()
            compose.onNodeWithText("考试安排").assertDoesNotExist()
            compose.onNodeWithText("成绩查询").assertExists()
            compose.onNodeWithText("课表更新").assertExists()
            compose.onNodeWithText("学分进度").assertDoesNotExist()
            compose.onNodeWithText("水电管理").assertDoesNotExist()
            compose.onNodeWithContentDescription("校园拓展").assertDoesNotExist()
            compose.onNodeWithText("AI 助理").assertExists()
            val outDir = System.getenv("SLEEPDOWN_VISUAL_OUTPUT_DIR")?.takeIf { it.isNotBlank() }
            if (outDir != null) {
                val folder = File(outDir).apply { mkdirs() }
                val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
                File(folder, "campus-cc-grades.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            compose.onNodeWithText("AI 助理").performClick()
            compose.mainClock.advanceTimeBy(500L)
            compose.waitForIdle()
            assertEquals(CampusControlPhase.Detail, captured?.phase)
            assertEquals(CampusServiceId.Assistant, captured?.selectedService)
            assertTrue((captured?.activeMorphSourceBounds?.width ?: 0f) > 0f)
            assertTrue(aiPageRendered)
            val pull = requireNotNull(captured)
            assertTrue(pull.detailSettled)
            assertFalse(pull.gridVisible)
            compose.mainClock.autoAdvance = false
            compose.runOnIdle { pull.closeService() }
            compose.mainClock.advanceTimeBy(96L)
            compose.runOnIdle {
                assertFalse(pull.detailSettled)
                assertTrue(pull.morphFraction in 0.001f..0.999f)
                assertEquals(CampusServiceId.Assistant, pull.selectedService)
                pull.closeService()
            }
            compose.mainClock.advanceTimeBy(260L)
            compose.runOnIdle {
                assertEquals(CampusControlPhase.Expanded, pull.phase)
                assertTrue(pull.gridVisible)
                assertFalse(pull.sourceHidden)
                assertEquals(null, pull.selectedService)
            }
        } finally {
            repo.uninstall(context, pack.id)
        }
    }

    @Test fun singleBoardEditsAccountAndAssistantAndOpensClassroomsOnlyOnDemand() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val extension = """
            {"protocol_version":2,"id":"demo_room","version":"1.0.0","authProfiles":{"academic":{"mode":"standard"}},
             "capabilities":[{"id":"classrooms","kind":"records","title":"空教室查询","auth":"academic",
              "parameters":[{"key":"date","widget":"date","label":"日期"}],
              "request":{"url":"baseUrl"},"rows":"body","rowTitle":"row['name']"}]}
        """.trimIndent()
        val repo = CampusPackRepository(listOf("https://example.org")) { url, _ ->
            when {
                url.endsWith("/index.json") -> ClassroomFixture.index("1.0.0")
                url.endsWith("/standard.json") -> ClassroomFixture.standard
                url.endsWith("/extension.json") -> extension
                else -> error("Unexpected path")
            }.toByteArray()
        }
        try {
            runBlocking { repo.downloadPack(context, repo.refreshCatalogue(context).packs.single()) }
            repo.selectPack(context, ClassroomFixture.id)
            compose.setContent {
                val scope = rememberCoroutineScope()
                val state = remember(scope) { CampusPullState(scope) }
                LaunchedEffect(state) {
                    state.beginDrag()
                    state.dragBy(200f)
                    state.expand()
                }
                MaterialTheme(colorScheme = lightColorScheme()) {
                    CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                            listOf(Color(0xFF4F8CF5), Color(0xFF9C6ADE), Color(0xFF28B5A0))
                        ))) {
                            CampusControlCenterOverlay(pull = state, backdrop = null, aiAssistantPage = { _, _, _ -> })
                        }
                    }
                }
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("空教室查询").fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            compose.onNodeWithText("成绩查询").assertExists()
            compose.onNodeWithText("AI 助理").assertExists()
            compose.onNodeWithText("选择时间").assertDoesNotExist()
            compose.onNodeWithText("水电管理").assertDoesNotExist()
            compose.onNodeWithText("查询空教室").assertDoesNotExist()
            savePreview("campus-board.png")
            // A stationary hold is enough to lift. The same pointer continues through
            // the toolbar/gesture change that happens when editing begins.
            val aiTitle = compose.onNodeWithText("AI 助理", useUnmergedTree = true)
            val resting = aiTitle.fetchSemanticsNode().boundsInRoot
            compose.mainClock.autoAdvance = false
            aiTitle.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(870)
            compose.onNodeWithText("完成").assertExists()
            val lifted = aiTitle.fetchSemanticsNode().boundsInRoot
            assertTrue("Held title should lift: $resting -> $lifted", lifted.center.y < resting.center.y && lifted.width > resting.width)
            compose.onRoot().performTouchInput { moveBy(Offset(0f, -110f), 90L) }
            compose.mainClock.advanceTimeBy(160)
            val followed = aiTitle.fetchSemanticsNode().boundsInRoot
            assertTrue("Held title should follow the same finger: $lifted -> $followed", followed.center.y < lifted.center.y - 65f)
            compose.onRoot().performTouchInput { up() }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            compose.onNodeWithContentDescription("取消").performClick()
            compose.waitForIdle()
            compose.onRoot().performTouchInput { longClick(Offset(center.x, height * 0.88f)) }
            compose.onNodeWithText("完成").assertExists()
            compose.onNodeWithContentDescription("收起示例大学").assertDoesNotExist()
            compose.onNodeWithContentDescription("调整示例大学的大小").performTouchInput {
                down(center)
                moveBy(Offset(-320f, 0f), 32L)
                up()
            }
            compose.waitForIdle()
            savePreview("campus-board-edit.png")
            compose.onNodeWithContentDescription("收起AI 助理").performClick()
            compose.onNodeWithText("完成").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("AI 助理").assertDoesNotExist()
            val editor = CampusCardEditor(context, "pack:${ClassroomFixture.id}")
            val ids = listOf(CampusServiceId.Login, CampusServiceId.Assistant)
            assertEquals(CampusCardSize.Compact, editor.items(ids).first { it.id == CampusServiceId.Login }.size)
            assertTrue(editor.items(ids).first { it.id == CampusServiceId.Assistant }.hidden)
            compose.onNodeWithContentDescription("编辑布局").performClick()
            compose.onNodeWithContentDescription("添加卡片").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("添加AI 助理").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("关闭添加面板").performSemanticsAction(SemanticsActions.OnClick)
            // The dialog exits using COUI's Android spring, outside the Compose test clock.
            compose.waitForIdle()
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            compose.waitForIdle()
            compose.onNodeWithContentDescription("添加AI 助理").assertDoesNotExist()
            val school = compose.onNodeWithText("示例大学").fetchSemanticsNode().boundsInRoot.center
            val assistant = compose.onNodeWithText("AI 助理").fetchSemanticsNode().boundsInRoot.center
            compose.onNodeWithText("AI 助理").performTouchInput {
                down(center)
                moveBy(school - assistant, 100L)
                up()
            }
            compose.waitForIdle()
            assertEquals(assistant.y, compose.onNodeWithText("AI 助理").fetchSemanticsNode().boundsInRoot.center.y, 1f)
            compose.onNodeWithText("AI 助理").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(850)
            compose.onRoot().performTouchInput {
                moveBy(school - assistant, 100L)
                up()
            }
            compose.waitForIdle()
            assertTrue(compose.onNodeWithText("AI 助理").fetchSemanticsNode().boundsInRoot.top <
                compose.onNodeWithText("示例大学").fetchSemanticsNode().boundsInRoot.top)
            compose.onNodeWithText("完成").performClick()
            compose.onNodeWithText("AI 助理").assertExists()
            compose.onNodeWithText("空教室查询").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("查询空教室").assertExists()
            compose.onNodeWithText("选择时间").assertExists()
            savePreview("campus-room-lookup.png")
            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("空教室查询").assertExists()
            compose.onNodeWithText("查询空教室").assertDoesNotExist()
        } finally {
            repo.uninstall(context, ClassroomFixture.id)
        }
    }

    @Test fun buildingOnlySelectsUntilQueryOpensTimeFiltersAndKeepsTheSelectorScrolled() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val server = okhttp3.mockwebserver.MockWebServer()
        server.start()
        val base = server.url("").toString().trimEnd('/')
        val standard = ClassroomFixture.standard.replace("https://campus.example", base)
            .replace("baseUrl + '/prepare'", "'$base/prepare'")
        val choices = (1..36).joinToString(",") { """{"value":"b$it","label":"第${it}教学楼"}""" }
        val extension = """
            {"protocol_version":2,"id":"demo_room","version":"1.0.0","authProfiles":{"academic":{"mode":"standard"}},
             "capabilities":[{"id":"classrooms","kind":"records","title":"空教室查询","auth":"academic",
              "parameters":[{"key":"date","widget":"date","label":"日期"},
                {"key":"building","widget":"dropdown","label":"教学楼","required":false,
                 "options":[{"value":"","label":"全部教学楼"},$choices]}],
              "request":{"url":"'$base/rooms'","method":"POST","contentType":"application/json",
                "bodyJson":"{date: query['date'], building: query['building']}"},
              "rows":"body","rowTitle":"row['name']","columns":[{"key":"floor","label":"楼层","expr":"row['floor']"}]}]}
        """.trimIndent()
        val repo = CampusPackRepository(listOf("https://example.org")) { url, _ ->
            when {
                url.endsWith("/index.json") -> ClassroomFixture.index("1.0.0")
                url.endsWith("/standard.json") -> standard
                url.endsWith("/extension.json") -> extension
                else -> error("Unexpected path")
            }.toByteArray()
        }
        try {
            val pack = runBlocking { repo.downloadPack(context, repo.refreshCatalogue(context).packs.single()) }
            repo.selectPack(context, pack.id)
            val service = CampusPackParser.parseExtension(extension, pack).query("classrooms")
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("[]"))
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""[{"name":"A304","floor":"3"}]"""))
            compose.setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF222635))) {
                        CampusServiceQueryPage(pack, service, emptyMap(), null, null, {}, null, {})
                    }
                }
            }
            compose.waitForIdle()
            val dock = compose.onNodeWithText("查询空教室")
            compose.onNodeWithText("选择时间").assertDoesNotExist()
            val y = dock.fetchSemanticsNode().boundsInRoot.center.y
            assertTrue(y > compose.onRoot().fetchSemanticsNode().boundsInRoot.height * 0.80f)
            val building = compose.onNodeWithText("第35教学楼")
            building.performScrollTo()
            compose.waitForIdle()
            val originalTop = building.fetchSemanticsNode().boundsInRoot.top
            assertEquals(y, dock.fetchSemanticsNode().boundsInRoot.center.y, 1f)
            assertEquals(0, server.requestCount)
            building.performClick()
            compose.waitForIdle()
            building.assertIsSelected()
            compose.onNodeWithText("选择教学楼").assertExists()
            compose.onNodeWithText("选择时间").assertDoesNotExist()
            assertEquals(0, server.requestCount)
            dock.performClick()
            compose.waitUntil(8_000) { compose.onAllNodesWithText("A304").fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            assertEquals("/prepare", server.takeRequest().path)
            assertTrue(server.takeRequest().body.readUtf8().contains("\"building\":\"b35\""))
            compose.onNodeWithText("选择教学楼").assertDoesNotExist()
            compose.onNodeWithText("选择时间").assertExists()
            compose.onNodeWithText("第35教学楼").assertExists()
            savePreview("campus-room-building.png")
            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("A304").assertDoesNotExist()
            building.assertIsSelected()
            assertEquals(originalTop, building.fetchSemanticsNode().boundsInRoot.top, 1f)
            assertEquals(y, dock.fetchSemanticsNode().boundsInRoot.center.y, 1f)
        } finally {
            repo.uninstall(context, ClassroomFixture.id)
            server.shutdown()
        }
    }

    @Test fun classroomFiltersUseSchoolPeriodsAndKeepRoomDetailsWhenGroupedByFloor() {
        val pack = CampusPackParser.parsePack(ClassroomFixture.standard, downloaded = true)
        val service = CampusPackParser.parseExtension(ClassroomFixture.extension, pack).query("classrooms")
        val today = LocalDate.of(2026, 12, 28)
        val days = List(14) { today.plusDays(it.toLong()) }
        val periods = listOf("08", "09", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21")
            .mapIndexed { i, hour -> CampusTimeSlot(i + 1, "$hour:00", "$hour:45") }
        val filters = CampusServiceFilters(
            periods = periods,
            options = mapOf(
                "building" to (1..5).map { CampusQueryOption("b$it", "0${it}教") },
                "floor" to (1..4).map { CampusQueryOption(it.toString(), "${it}楼") },
            ),
        )
        val values = mutableStateOf(service.defaults(today))
        val rooms = (1..7).map { index ->
            CampusRecord("A10$index", listOf("教学楼: 第一教学楼", "楼层: 1", "容量: ${index * 10}"),
                mapOf("campus" to "北校区", "building" to "第一教学楼", "floor" to "1", "capacity" to "${index * 10}"))
        }
        val day = ClassroomDayState()
        var queries = 0
        val ticks = mutableListOf<HapticFeedbackType>()
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks.add(hapticFeedbackType)
            }
        }
        compose.setContent {
            MaterialTheme {
                CouiSettingsTheme(defaultConfig()) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                        listOf(Color(0xFF213E66), Color(0xFF423257), Color(0xFF1F474C))
                    ))) {
                        CampusRecordsScaffold(
                            title = service.title.resolve(), onBack = {}, backdrop = null, panelBackdrop = null, actions = {},
                        ) {
                            item {
                                CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                                    ClassroomFilters(service.parameters, days, today, values.value, filters, emptySet(), null) { name, value ->
                                        values.value = service.edit(values.value, name, value)
                                    }
                                }
                            }
                            classroomResults(rooms, null, mapOf("building" to "教学楼", "floor" to "楼层", "capacity" to "容量"),
                                service.parameters, values.value, periods, today, day::open)
                        }
                        if (day.room != null) ClassroomDayDialog(
                            day, service.parameters.single { it.key == "period" }, values.value, filters,
                        ) { _, numbers ->
                            queries++
                            numbers.filterNot { it == 14 }.associateWith { number ->
                                if (number in 2..4) setOf(rooms.first().classroomKey()) else emptySet()
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("29").performClick()
        compose.onNodeWithText("02教").performClick()
        compose.onNodeWithContentDescription("第4节 11:00–11:45").performClick()
        compose.onNodeWithContentDescription("第2节 09:00–09:45").performClick()
        compose.runOnIdle {
            assertEquals("2026-12-29", values.value["date"])
            assertEquals("b2", values.value["building"])
            assertEquals("2-4", values.value["period"])
        }
        compose.onNodeWithText("第一教学楼 · 1楼").assertExists()
        compose.onNodeWithText("A107").assertExists()
        compose.onNodeWithText("70座").assertExists()
        savePreview("campus-room-results.png")
        compose.onNodeWithText("第一教学楼 · 1楼").performClick()
        compose.onNodeWithText("A107").assertDoesNotExist()
        compose.onNodeWithText("第一教学楼 · 1楼").performClick()
        compose.onNodeWithText("A107").assertExists()
        compose.onNodeWithText("全天").performClick()
        compose.runOnIdle { assertEquals("", values.value["period"]) }
        val start = compose.onNodeWithContentDescription("第5节 12:00–12:45")
        val middle = compose.onNodeWithContentDescription("第3节 10:00–10:45")
        val end = compose.onNodeWithContentDescription("第2节 09:00–09:45")
        val firstLeg = middle.fetchSemanticsNode().boundsInRoot.center - start.fetchSemanticsNode().boundsInRoot.center
        val lastLeg = end.fetchSemanticsNode().boundsInRoot.center - middle.fetchSemanticsNode().boundsInRoot.center
        start.performTouchInput {
            down(center)
            moveBy(firstLeg, 90L)
            moveBy(Offset(2f, 0f), 16L)
            moveBy(lastLeg - Offset(2f, 0f), 40L)
            moveBy(-lastLeg, 40L)
            moveBy(lastLeg, 40L)
            up()
        }
        compose.runOnIdle {
            assertEquals("2-5", values.value["period"])
            assertEquals(List(4) { HapticFeedbackType.TextHandleMove }, ticks)
        }
        compose.onNodeWithText("全天").performClick()
        compose.onNodeWithText("全天").assertIsSelected()
        val time = service.parameters.single { it.key == "period" }
        assertEquals("", time.classroomPeriodValue("", periods))
        assertEquals("1-14", time.copy(required = true).classroomPeriodValue("", periods))
        assertEquals("2-5", time.copy(required = true).classroomPeriodValue("2-5", periods))
        compose.onNodeWithContentDescription("第2节 09:00–09:45").performClick()
        compose.onNodeWithContentDescription("第4节 11:00–11:45").performClick()
        assertEquals(0, queries)
        compose.onNodeWithText("A101").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("未知").assertExists()
        compose.onNodeWithContentDescription("第2节 09:00–09:45 · 空闲 · 所选").assertExists()
        compose.onNodeWithContentDescription("第1节 08:00–08:45 · 不可用").assertExists()
        compose.onNodeWithContentDescription("第14节 21:00–21:45 · 未知").assertExists()
        assertEquals(1, queries)
        System.getenv("SLEEPDOWN_VISUAL_OUTPUT_DIR")?.let { output ->
            val dialog = compose.onAllNodes(isDialog()).fetchSemanticsNodes()
            if (dialog.size == 1) {
                val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
                File(output, "campus-room-day.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        compose.onNodeWithText("关闭").performClick()
        compose.runOnIdle { assertFalse(day.visible) }
    }

    @Test fun roomDayCachesOnlyCompleteAnswersAndSeparatesBuildingsAndFloors() = runBlocking {
        val day = ClassroomDayState()
        val room = CampusRecord("101", fields = mapOf("floor" to "1", "building" to "A"))
        val other = room.copy(fields = room.fields + ("building" to "B"))
        val slots = listOf(CampusTimeSlot(1, "08:00", "08:45"), CampusTimeSlot(2, "09:00", "09:45"))
        val input = mapOf("date" to "2026-12-28")
        day.open(room)
        assertEquals(mapOf(1 to true), day.load(room, input, slots) { mapOf(1 to setOf(room.classroomKey())) })
        day.close()
        day.finished()
        day.open(other)
        assertEquals(mapOf(1 to false, 2 to true), day.load(other, input, slots) { missing ->
            assertEquals(listOf(2), missing)
            mapOf(2 to setOf(other.classroomKey()))
        })
        assertEquals(mapOf(1 to false, 2 to true), day.load(other, input, slots) { error("Should reuse this query") })
        assertTrue(day.load(other, input + ("date" to "2026-12-29"), slots) { missing ->
            assertEquals(listOf(1, 2), missing)
            emptyMap()
        }.isEmpty())
    }

    @Test fun splitBillsUseOneTileAndOnlySubmitFromTheSelectedService() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val server = okhttp3.mockwebserver.MockWebServer()
        server.start()
        val extension = UtilitiesFixture.services(
            server.url("").toString().trimEnd('/'), UtilitiesFixture.water + "," + UtilitiesFixture.electricity,
        )
        val repo = CampusPackRepository(listOf("https://example.org")) { url, _ ->
            when {
                url.endsWith("/index.json") -> ClassroomFixture.index("1.0.0").replace("\"classrooms\"", "\"water\",\"electricity\"")
                url.endsWith("/standard.json") -> ClassroomFixture.standard
                url.endsWith("/extension.json") -> extension
                else -> error("Unexpected path")
            }.toByteArray()
        }
        try {
            runBlocking { repo.downloadPack(context, repo.refreshCatalogue(context).packs.single()) }
            repo.selectPack(context, ClassroomFixture.id)
            compose.setContent {
                val scope = rememberCoroutineScope()
                val state = remember(scope) { CampusPullState(scope) }
                LaunchedEffect(state) {
                    state.beginDrag()
                    state.dragBy(200f)
                    state.expand()
                }
                MaterialTheme(colorScheme = darkColorScheme()) {
                    CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                            listOf(Color(0xFF334768), Color(0xFF55426C), Color(0xFF266056))
                        ))) {
                            CampusControlCenterOverlay(pull = state, backdrop = null, aiAssistantPage = { _, _, _ -> })
                        }
                    }
                }
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("水电管理").fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            compose.onNodeWithText("空教室查询").assertDoesNotExist()
            compose.onNodeWithText("电费查询").assertDoesNotExist()
            compose.onNodeWithText("水电管理").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("水费查询").assertExists()
            savePreview("campus-utilities.png")
            compose.onNodeWithText("电费查询").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("生活服务凭证").assertExists()
            compose.onAllNodes(hasSetTextAction())[0].performTextInput("demo")
            compose.onNodeWithText("继续").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("房间号").assertExists()
            compose.onNode(hasSetTextAction()).performTextInput("A101")
            assertEquals(0, server.requestCount)
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"ok":true}"""))
            server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"ok":true,"items":[{"balance":"-0.50","usage":"2.00"}]}"""))
            compose.onNodeWithText("查询账单").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("-0.50").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("2.00").assertExists()
            assertEquals(2, server.requestCount)
            savePreview("campus-electricity.png")
            compose.onNodeWithText("修改服务账号").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("-0.50").assertDoesNotExist()
            compose.onNodeWithText("请输入生活服务凭证").assertExists()
        } finally {
            repo.uninstall(context, ClassroomFixture.id)
            server.shutdown()
        }
    }

    @Test fun controlCenterRendersPopulatedDashboardPreview() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val repo = com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository.shared
        val pack = repo.loadDebugPack(
            """
            {
              "protocol_version": 2,
              "id": "preview_populated",
              "name": "示例大学",
              "version": "1.0.0",
              "fields": [],
              "capabilities": [
                {"id":"exams","kind":"records","request":{"url":"'https://jw.example.edu.cn/exams'"},"rows":"[]","rowTitle":"''"},
                {"id":"credits","kind":"records","request":{"url":"'https://jw.example.edu.cn/credits'"},"rows":"[]","rowTitle":"''"},
                {
                  "id": "timetable", "kind": "timetable", "once": true,
                  "request": {"url": "'https://jw.example.edu.cn/tt'"},
                  "term": "'2026-1'", "maxSections": "12", "rows": "[]",
                  "row": {"name": "''", "code": "''", "sections": "null", "day": "1", "weeks": "[]"}
                },
                {
                  "id": "grades", "kind": "records",
                  "request": {"url": "'https://jw.example.edu.cn/grades'"},
                  "rows": "[]", "rowTitle": "''", "columns": []
                }
              ]
            }
            """.trimIndent()
        )
        repo.selectPack(context, pack.id)
        val now = System.currentTimeMillis()
        val inTwoDays = java.time.LocalDate.now().plusDays(2).toString()
        val inFiveDays = java.time.LocalDate.now().plusDays(5).toString()
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveExams(
            context, pack.id,
            listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry(
                    id = "ex1", title = "高等数学（下）", date = inTwoDays, startTime = "09:00", endTime = "11:00",
                    location = "32-201", seat = "15", note = "期末考试",
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry(
                    id = "ex2", title = "大学物理", date = inFiveDays, startTime = "14:30", endTime = "16:30",
                    location = "25-108", seat = "08", note = "期末考试",
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry(
                    id = "past", title = "普通化学", date = "2024-01-03", startTime = "08:00", endTime = "10:00",
                    location = "理学楼 A-208", seat = "", note = "", term = "2023-2024-1",
                ),
            ),
            now,
        )
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveGrades(
            context, pack.id,
            listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "数据结构",
                    fields = mapOf("score" to "94", "gpa" to "4.0", "credits" to "4.0", "type" to "专业必修"),
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "线性代数",
                    fields = mapOf("score" to "88", "gpa" to "3.7", "credits" to "3.0", "type" to "专业必修"),
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "音乐鉴赏",
                    fields = mapOf("score" to "92", "gpa" to "3.9", "credits" to "2.0", "category" to "艺术审美"),
                ),
            ),
            now,
        )
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveCredits(
            context, pack.id,
            listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "专业必修",
                    fields = mapOf("required" to "12", "group" to "毕业学分要求"),
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "艺术审美",
                    fields = mapOf("required" to "6", "group" to "公选课学分要求"),
                ),
            ),
            now,
        )
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.updateMeta(context) { meta ->
            meta.copy(
                capabilitySyncedAt = mapOf("exams" to now, "grades" to now),
                update = meta.update.copy(lastUpdatedAt = now, lastTotal = 14),
            )
        }
        try {
            compose.setContent {
                val scope = rememberCoroutineScope()
                val state = remember(scope) { CampusPullState(scope) }
                LaunchedEffect(state) {
                    state.beginDrag()
                    state.dragBy(200f)
                    state.expand()
                }
                MaterialTheme(colorScheme = lightColorScheme()) {
                    CompositionLocalProvider(
                        LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F8CF5), Color(0xFF9C6ADE), Color(0xFF28B5A0))
                                    )
                                )
                        ) {
                            CampusControlCenterOverlay(
                                pull = state,
                                backdrop = null,
                                aiAssistantPage = { _, _, _ -> },
                            )
                        }
                    }
                }
            }
            compose.mainClock.advanceTimeBy(600L)
            compose.waitForIdle()
            compose.onNodeWithText("示例大学").assertExists()
            savePreview("campus-dashboard-default.png")
            compose.onNodeWithText("高等数学（下）").assertExists()
            compose.onNodeWithText("共 2 场待考").assertExists()
            compose.onNodeWithContentDescription("编辑布局").performClick()
            compose.onNodeWithContentDescription("调整学分进度的大小").performTouchInput {
                down(center)
                moveBy(Offset(0f, 200f), 32L)
                up()
            }
            compose.onNodeWithText("完成").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("毕业学分").assertExists()
            compose.onNodeWithText("公选课 2 / 6").assertExists()
            compose.onNodeWithText("14 门课").assertExists()
            compose.onNodeWithText("AI 助理").assertExists()
            savePreview("campus-cc-adapted-data.png")
            compose.onNodeWithText("考试安排").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("09:00 – 11:00", useUnmergedTree = true).assertExists()
            compose.onNodeWithText("座位 15", useUnmergedTree = true).assertExists()
            compose.onNodeWithText("2023–2024 学年 · 第一学期").assertExists()
            savePreview("campus-exam-agenda.png")
        } finally {
            repo.uninstall(context, pack.id)
            com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveExams(context, "", emptyList(), 0L)
            com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveGrades(context, "", emptyList(), 0L)
            com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveCredits(context, "", emptyList(), 0L)
        }
    }

    @Test fun controlCenterRendersGradeOnlyCreditsPreviewAndCalculatorBreakdown() {
        val records = listOf(
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                title = "数据结构",
                details = listOf("教务原始说明"),
                fields = mapOf("score" to "94", "gpa" to "4.0", "credits" to "4.0", "type" to "专业必修", "term" to "2025-2026-1"),
            ),
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                title = "线性代数",
                fields = mapOf("score" to "88", "gpa" to "3.7", "credits" to "3.0", "type" to "通识必修", "term" to "2025-2026-1"),
            ),
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                title = "概率论",
                fields = mapOf("score" to "52", "gpa" to "0.0", "credits" to "3.0", "type" to "专业必修", "term" to "2025-2026-2"),
            ),
        )
        val breakdown = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator.breakdownByType(records)
        assertEquals(2, breakdown.size)
        assertEquals("专业必修", breakdown[0].label)
        assertEquals(4.0, breakdown[0].earned, 0.001)
        assertEquals(7.0, breakdown[0].total, 0.001)
        val terms = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator.groupByTerm(records)
        assertEquals(listOf("2025-2026-1", "2025-2026-2"), terms.map { it.first })
        val xisuFallback = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator.requirements(
            listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "专业核心",
                    details = listOf("实修学分：18.5"),
                    fields = mapOf("required" to "24", "group" to "毕业学分要求"),
                ),
            ),
            emptyList(),
        )
        assertEquals(18.5, xisuFallback.single().earned, 0.001)

        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val repo = com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository.shared
        val pack = repo.loadDebugPack(
            """
            {
              "protocol_version": 2,
              "id": "preview_swu_grades_only",
              "name": "西南大学融合门户",
              "version": "1.0.6",
              "fields": [],
              "capabilities": [
                {
                  "id": "timetable", "kind": "timetable", "once": true,
                  "request": {"url": "'https://ywtb.swu.edu.cn/tt'"},
                  "term": "'2026-1'", "maxSections": "14", "rows": "[]",
                  "row": {"name": "''", "code": "''", "sections": "null", "day": "1", "weeks": "[]"}
                },
                {
                  "id": "grades", "kind": "records",
                  "request": {"url": "'https://ywtb.swu.edu.cn/grades'"},
                  "rows": "[]", "rowTitle": "''", "columns": [{"key":"credits","label":"学分","expr":"row['credits']"}]
                }
              ]
            }
            """.trimIndent()
        )
        repo.selectPack(context, pack.id)
        val now = System.currentTimeMillis()
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveGrades(context, pack.id, records, now)
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveCredits(context, pack.id, emptyList(), 0L)
        com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveExams(context, pack.id, emptyList(), 0L)
        try {
            compose.setContent {
                val scope = rememberCoroutineScope()
                val state = remember(scope) { CampusPullState(scope) }
                LaunchedEffect(state) {
                    state.beginDrag()
                    state.dragBy(200f)
                    state.expand()
                }
                MaterialTheme(colorScheme = lightColorScheme()) {
                    CompositionLocalProvider(
                        LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.Glow)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F8CF5), Color(0xFF9C6ADE), Color(0xFF28B5A0))
                                    )
                                )
                        ) {
                            CampusControlCenterOverlay(
                                pull = state,
                                backdrop = null,
                                aiAssistantPage = { _, _, _ -> },
                            )
                        }
                    }
                }
            }
            compose.mainClock.advanceTimeBy(600L)
            compose.waitForIdle()
            compose.onNodeWithContentDescription("编辑布局").performClick()
            compose.onNodeWithContentDescription("调整学分进度的大小").performClick()
            compose.onNodeWithContentDescription("调整学分进度的大小").performClick()
            compose.onNodeWithText("完成").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("共修 10 学分").assertExists()
            compose.onNodeWithText("共 3 门 · 未通过 1 门").assertExists()
            savePreview("campus-cc-adapted-grades-only.png")
            compose.onNodeWithText("学分进度").performClick()
            compose.waitForIdle()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(records.first().title))
            compose.onNodeWithText(records.first().title).assertExists()
            compose.onNodeWithText("教务原始说明", substring = true, useUnmergedTree = true).assertDoesNotExist()
            savePreview("campus-compact-credits.png")
        } finally {
            repo.uninstall(context, pack.id)
            com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore.saveGrades(context, "", emptyList(), 0L)
        }
    }

    @Test fun settingsBetaBadgeIsCenteredWithItsLabel() {
        compose.setContent {
            MaterialTheme {
                CouiSettingsTheme(defaultConfig()) {
                    SettingsNavigationRow("校园生活", badgeText = "Beta", badgeOutlined = true,
                        minHeight = 52.dp, onClick = {})
                }
            }
        }
        fun center(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.center.y
        assertEquals(center("校园生活"), center("Beta"), 1.5f)
    }

    @Test fun embeddedLoginUsesTheSettingsBackActionAndRestoresTheDashboard() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val repo = CampusPackRepository.shared
        val pack = repo.loadDebugPack(
            """{"id":"login_preview","name":"示例大学","version":"1","fields":[],"capabilities":[
                {"id":"grades","kind":"records","request":{"url":"'https://example.invalid'"},
                 "rows":"[]","rowTitle":"''","columns":[]}
            ]}"""
        )
        repo.selectPack(context, pack.id)
        CampusPackRepository.catalogueFile(context).writeText("""{"packs":[]}""")
        val now = System.currentTimeMillis()
        CampusCacheStore.updateMeta(context) { it.copy(catalogueUpdatedAt = now, packCheckedAt = now) }
        val navigation = CampusSettingsNavigation()
        try {
            compose.setContent {
                MaterialTheme {
                    CouiSettingsTheme(defaultConfig()) {
                        CampusSchoolAccountPage(backdrop = null, onDataChanged = {}, onBack = {},
                            embeddedInSettings = true, settingsNavigation = navigation)
                    }
                }
            }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("账号与登录").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("账号与登录").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("返回").assertDoesNotExist()
            compose.runOnIdle {
                assertEquals("示例大学", navigation.title)
                requireNotNull(navigation.onBack).invoke()
            }
            compose.onNodeWithText("账号与登录").assertExists()
            compose.runOnIdle {
                assertEquals(null, navigation.title)
                assertEquals(null, navigation.onBack)
            }
        } finally {
            repo.uninstall(context, pack.id)
        }
    }

    private fun savePreview(name: String) {
        val outDir = System.getenv("SLEEPDOWN_VISUAL_OUTPUT_DIR")?.takeIf { it.isNotBlank() } ?: return
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(File(outDir).apply { mkdirs() }, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun renderPreview(glow: Boolean, darkSystem: Boolean, fileName: String) {
        var captured: CampusPullState? = null
        compose.setContent {
            val scope = rememberCoroutineScope()
            val state = remember(scope) { CampusPullState(scope) }
            captured = state
            LaunchedEffect(state) {
                state.beginDrag()
                state.dragBy(200f)
                state.expand()
            }
            MaterialTheme(colorScheme = if (darkSystem) darkColorScheme() else lightColorScheme()) {
                CompositionLocalProvider(
                    LocalVisualEffects provides VisualEffectsState(
                        effectiveMode = if (glow) VisualEffectMode.Glow else VisualEffectMode.LiquidGlass
                    )
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF4F8CF5), Color(0xFF9C6ADE), Color(0xFF28B5A0))
                                )
                            )
                    ) {
                        CampusControlCenterOverlay(
                            pull = state,
                            backdrop = null,
                            aiAssistantPage = { _, _, _ -> },
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600L)
        compose.waitForIdle()
        assertEquals(CampusControlPhase.Expanded, captured?.phase)
        compose.onNodeWithText("校园生活").assertExists()
        compose.onNodeWithText("学校账号").assertExists()
        compose.onNodeWithText("课表更新").assertExists()
        compose.onNodeWithText("AI 助理").assertExists()
        // Without an adapted campus-service pack, Control Center falls back to auto-refresh only.
        compose.onNodeWithText("考试安排").assertDoesNotExist()
        compose.onNodeWithText("成绩查询").assertDoesNotExist()
        compose.onNodeWithText("学分进度").assertDoesNotExist()
        val outDir = System.getenv("SLEEPDOWN_VISUAL_OUTPUT_DIR")?.takeIf { it.isNotBlank() } ?: return
        val folder = File(outDir).apply { mkdirs() }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(folder, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
