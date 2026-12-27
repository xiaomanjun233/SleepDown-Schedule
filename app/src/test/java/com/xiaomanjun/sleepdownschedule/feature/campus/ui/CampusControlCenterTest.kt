package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.captureToImage
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.ClassroomFixture
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.UtilitiesFixture
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTheme
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.defaultConfig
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

    @Test fun gridTracksReferenceAndUsesUnifiedRoundedRectCornersAcrossResolutions() {
        for (width in listOf(320, 360, 411, 480, 600)) {
            val available = CampusGridMetrics.contentWidth(width.dp)
            val grid = CampusGridMetrics(available, hasServices = true)
            assertEquals(138f / 62f, grid.tileSide / grid.rowHeight, 0.001f)
            assertEquals(grid.tileRadius.value, grid.rowRadius.value, 0.001f)
            assertEquals(CampusGridMetrics.RowCornerRatio, grid.rowRadius / grid.rowHeight, 0.001f)
            assertEquals(CampusGridMetrics.TileCornerRatio, grid.tileRadius / grid.tileSide, 0.001f)
            assertEquals(28f / 138f, CampusGridMetrics.tileRadius(grid.tileSide) / grid.tileSide, 0.001f)
            assertTrue(grid.rowRadius < grid.rowHeight / 2f)
            val plain = CampusGridMetrics(available, hasServices = false)
            assertEquals(grid.rowHeight, plain.rowHeight)
            assertEquals(grid.rowRadius.value, plain.rowRadius.value, 0.001f)
        }
        val grid = CampusGridMetrics(CampusGridMetrics.contentWidth(360.dp), true)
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

    @Test fun onlyServiceTilesPageWhileSchoolAndAssistantStayAnchored() {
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
            compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("校园拓展").fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            fun bounds(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            val school = bounds("示例大学")
            val assistant = bounds("AI 助理")
            compose.onNodeWithText("AI 助理").performTouchInput { swipeLeft() }
            compose.onNodeWithContentDescription("教务服务").assertIsSelected()
            compose.onNodeWithText("空教室查询").assertDoesNotExist()
            savePreview("campus-pager-academic.png")
            compose.onNodeWithText("成绩查询").performTouchInput { swipeLeft() }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("校园拓展").assertIsSelected()
            assertEquals(school, bounds("示例大学"))
            assertEquals(assistant, bounds("AI 助理"))
            compose.onNodeWithText("日期").assertDoesNotExist()
            compose.onNodeWithText("水电管理").assertDoesNotExist()
            compose.onNodeWithText("查询空教室").assertDoesNotExist()
            savePreview("campus-pager-rooms.png")
            compose.onNodeWithText("空教室查询").performTouchInput { swipeRight() }
            compose.onNodeWithContentDescription("教务服务").assertIsSelected()
            compose.onNodeWithContentDescription("校园拓展").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("空教室查询").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("查询空教室").assertExists()
            compose.onNodeWithText("日期").assertExists()
            savePreview("campus-room-lookup.png")
            compose.onNodeWithContentDescription("返回").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("校园拓展").assertIsSelected()
            compose.onNodeWithText("空教室查询").assertExists()
            compose.onNodeWithText("查询空教室").assertDoesNotExist()
        } finally {
            repo.uninstall(context, ClassroomFixture.id)
        }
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
            compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("校园拓展").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("校园拓展").performClick()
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
            compose.onNodeWithText("高等数学（下）").assertExists()
            compose.onNodeWithText("共 2 场待考").assertExists()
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
