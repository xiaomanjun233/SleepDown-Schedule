package com.xiaomanjun.sleepdownschedule.feature.course.editor

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativePagerIndicatorRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativePagerIndicatorRequest
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.CourseColorDialogStage
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.CourseColorEditorDialog
import com.xiaomanjun.sleepdownschedule.ui.layout.rememberHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.app.ui.ProvideVisualMaterials
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoursePickerLayoutTest {
    @get:Rule val compose = createComposeRule()
    private var pixelsPerDp = 1f

    private fun show(mode: VisualEffectMode = VisualEffectMode.Glow, content: @Composable () -> Unit) {
        compose.setContent {
            pixelsPerDp = LocalDensity.current.density
            MaterialTheme {
                CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(
                    effectiveMode = mode, couiKitAvailable = true)) {
                    ProvideVisualMaterials(glowEnabled = mode == VisualEffectMode.Glow) {
                        ProvideCouiMenuBackdrop(isolateContent = false, recordWhenIdle = false) { source ->
                            Box(Modifier.fillMaxSize().then(source).background(Color(0xFF85B6D0))) { content() }
                        }
                    }
                }
            }
        }
    }

    @Test fun animatedEditorSuppliesItsShellBackdropToThePagerIndicator() {
        val first = CourseEntity(id = 1, name = "分页课程", teacher = null, location = "A", weekday = 1,
            periods = listOf(1), weeks = listOf(1), weekParity = WeekParity.ALL, note = null)
        val second = first.copy(id = 2, location = "B", weekday = 2)
        val state = AppState(courses = listOf(first, second))
        val request = CourseEditorOverlayRequest(first, 1, Rect(30f, 70f, 150f, 210f))
        var indicator: NativePagerIndicatorRequest? = null
        var renderedByKit = false
        show {
            val renderPager = checkNotNull(LocalNativePagerIndicatorRenderer.current)
            CompositionLocalProvider(LocalNativePagerIndicatorRenderer provides { pager ->
                val rendered = renderPager(pager)
                SideEffect {
                    indicator = pager
                    renderedByKit = rendered
                }
                rendered
            }) {
                CourseEditorContainerOverlayHost(request, state, null, state.config, rememberHomeAdaptiveMetrics(),
                    onDismissRequest = {}, onSave = { _, _, _ -> }, onCopy = { _, _ -> },
                    onCreate = { _, finish -> finish(false) },
                    onDelete = { _, _ -> }, motionState = rememberCourseEditorMotionState())
            }
        }
        compose.runOnIdle {
            assertEquals(2, indicator?.pageCount)
            assertNotNull(indicator?.backdrop)
            assertTrue(renderedByKit)
            assertEquals(0, indicator?.selectedPage?.invoke())
            indicator?.onSelect?.invoke(1)
        }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1, indicator?.selectedPage?.invoke()) }
    }

    @Test fun weekdayGridUsesTheContentInsetWithoutWrappingTheLastDay() {
        val labels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        show {
            CourseEditorPickerOverlay(true, CourseEditorPickerRequest.Grid("选择星期", labels, setOf(0, 2), 7) {},
                null, defaultConfig(), {}, {})
        }
        val first = compose.onNode(hasText("周一") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val last = compose.onNode(hasText("周日") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val cancel = compose.onNode(hasText("取消") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, last.top, 1f)
        assertEquals(8 * pixelsPerDp, first.left - cancel.left, 2f)
        assertEquals(44 * pixelsPerDp, first.height, 2f)
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "coui-course-weekday-picker.png", compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
    }

    @Test fun paletteKeepsTheCompactAutomaticActionAndTheStandardFooter() {
        show { CourseColorPicker(true, null, 0xFF6699FFL, null, defaultConfig(), {}, {}, {}) }
        val auto = compose.onNode(hasText("自动") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val grid = compose.onNodeWithContentDescription("调色盘").fetchSemanticsNode().boundsInRoot
        val cancel = compose.onNode(hasText("取消") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val confirm = compose.onNode(hasText("确定") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertEquals(grid.right, auto.right, 2f)
        assertEquals(8 * pixelsPerDp, grid.left - cancel.left, 2f)
        assertEquals(8 * pixelsPerDp, confirm.right - grid.right, 2f)
        assertEquals(44 * pixelsPerDp, confirm.height, 2f)
        assertTrue(auto.height < confirm.height)
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "coui-course-color-picker.png", compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
    }

    @Test fun wallpaperSamplingHasAFixedFooterAndReturnsToThePalette() {
        show {
            var stage by remember { mutableStateOf(CourseColorDialogStage.Picker) }
            CourseColorEditorDialog(show = true, stage = stage, mode = CourseCardColorMode.SOLID,
                colors = listOf(0xFF6699FF), selectedIndex = 0, backdrop = null, config = defaultConfig(),
                onDismiss = {}, onStageChange = { stage = it }, onSelectedIndexChange = {},
                onColorChange = { _, _ -> }, onConfirm = {})
        }
        compose.onNodeWithContentDescription("从壁纸吸色").performClick()
        compose.onNodeWithText("从壁纸取色").assertIsDisplayed()
        compose.onNodeWithText("返回").assertIsDisplayed()
        compose.onNodeWithText("确认").assertIsNotEnabled()
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "coui-wallpaper-color-picker.png", compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithContentDescription("调色盘").assertIsDisplayed()
    }

    @Composable
    private fun BoxWithConstraintsScope.editorSize(editing: Boolean): Modifier {
        val density = LocalDensity.current
        val rect = courseEditorDialogRect(IntSize(constraints.maxWidth, constraints.maxHeight), density,
            rememberHomeAdaptiveMetrics(), PaddingValues(0.dp), LocalLayoutDirection.current, editing)
        return with(density) { Modifier.size(rect.width.toDp(), rect.height.toDp()) }
    }

    @Test fun newClassHasOneFullWidthNotesCardWhenColorIsAutomatic() {
        val periods = (1..12).toList()
        show {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(editorSize(editing = false).background(Color(0xFFF0F1F2), RoundedRectangle(32.dp))) {
                    CourseEditorFormPage(null, "添加单节课", emptyList(), null,
                        courseEditorDraft(emptyList(), periods, 20), {}, periods, defaultPeriods(1),
                        20, defaultConfig().copy(courseCardColorMode = CourseCardColorMode.SOLID), null, null,
                        onCancel = {}, onSave = {}, onDelete = null, onOpenPicker = {},
                        onOpenColorPicker = {}, pageCount = 1)
                }
            }
        }
        compose.onNodeWithText("课程颜色").assertDoesNotExist()
        val notes = compose.onNodeWithText("备注").fetchSemanticsNode().boundsInRoot
        val teacher = compose.onNodeWithText("教师").fetchSemanticsNode().boundsInRoot
        assertEquals(teacher.right, notes.right, 1f)
        compose.onNodeWithText("第1节").assertIsDisplayed()
        compose.onNodeWithText("单双周").assertIsDisplayed()
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "course-editor-empty.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }

    @Test fun glassEditorKeepsTwoColumnsOnTheCourseShell() {
        showEditor(VisualEffectMode.LiquidGlass)
    }

    private fun showEditor(mode: VisualEffectMode): State<CourseEditorDraft> {
        val periodValues = (1..12).toList()
        val draft = mutableStateOf(courseEditorDraft(emptyList(), periodValues, 20).copy(
            name = "高等数学", teacher = "李老师", location = "教学楼 A203", credit = "3.5",
            periodEnd = 2, note = "带上习题册"
        ))
        val config = defaultConfig().copy(courseCardColorMode = CourseCardColorMode.COLORFUL)
        val course = CourseEntity(id = 1, name = draft.value.name, teacher = draft.value.teacher,
            location = draft.value.location, weekday = 1, periods = listOf(1, 2), weeks = (1..20).toList(),
            weekParity = WeekParity.ALL, note = draft.value.note)
        show(mode) {
            var picker by remember { mutableStateOf<CourseEditorPickerRequest?>(null) }
            val scene = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "editor-test-scene")
            val shell = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "editor-test-shell")
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().glassBackdropProducer(scene)
                    .background(Brush.linearGradient(listOf(Color(0xFFB2CDE5), Color(0xFFB8B5DB)))))
                CourseEditorAnimatedContainer(
                    scene, config, course, muted = false, expandedOutlineLight = false,
                    shape = RoundedRectangle(32.dp), progressProvider = { 1f }, alpha = 1f,
                    surfaceAlpha = { 1f }, surfaceBackdrop = shell, modifier = editorSize(editing = true)
                ) {
                    CourseEditorFormPage(course, "编辑单节课", listOf(course), null, draft.value, { draft.value = it },
                        periodValues, defaultPeriods(1), 20, config, shell, null,
                        onCancel = {}, onSave = {}, onDelete = {}, onOpenPicker = { picker = it },
                        onOpenColorPicker = {}, pageCount = 1)
                }
            }
            picker?.let {
                CourseEditorPickerOverlay(true, it, null, defaultConfig(), { picker = null }, {})
            }
        }
        compose.onNodeWithText("编辑单节课").assertIsDisplayed()
        compose.onNodeWithText("删除课程").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        val name = compose.onNodeWithText("课程名称").fetchSemanticsNode().boundsInRoot
        val teacher = compose.onNodeWithText("教师").fetchSemanticsNode().boundsInRoot
        assertEquals(name.top, teacher.top, 1f)
        // Adjacent tap targets meet at a hairline, without a dead strip between columns.
        assertTrue(name.right <= teacher.left)
        assertEquals(name.width, teacher.width, 1f)
        val info = compose.onNodeWithText("课程信息").fetchSemanticsNode().boundsInRoot
        val notes = compose.onNodeWithText("备注").fetchSemanticsNode().boundsInRoot
        val times = compose.onNodeWithText("上课时间").fetchSemanticsNode().boundsInRoot
        val weekday = compose.onNodeWithText("星期").fetchSemanticsNode().boundsInRoot
        assertTrue(info.bottom < name.top)
        assertTrue(notes.bottom + 12 * pixelsPerDp < times.top)
        assertTrue(times.bottom < weekday.top)
        assertEquals(name.left, weekday.left, 1f)
        compose.onNodeWithText("课程颜色").assertIsDisplayed()
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "course-editor-$mode.png", compose.onRoot().captureToImage().asAndroidBitmap())
        return draft
    }

    @Test fun editorFormKeepsItsFixedHeaderAndOpensTheWeekdayPicker() {
        val draft = showEditor(VisualEffectMode.Glow)
        compose.onNodeWithText("教师").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("临时改名")
        compose.onNode(hasText("取消") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals("李老师", draft.value.teacher) }
        compose.onNodeWithText("课程名称").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("线性代数")
        com.xiaomanjun.sleepdownschedule.feature.settings.writeSettingsVisualArtifact(
            "course-name-dialog.png", compose.onNode(isDialog()).captureToImage().asAndroidBitmap())
        compose.onNode(hasText("完成") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("线性代数").assertIsDisplayed()
        compose.onNodeWithText("学分").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("-1")
        compose.onNode(hasText("完成") and hasAnyAncestor(isDialog())).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("2.5")
        compose.onNode(hasText("完成") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle {
            assertEquals("线性代数", draft.value.name)
            assertEquals("2.5", draft.value.credit)
        }
        compose.onNodeWithText("星期").performClick()
        compose.onNodeWithText("选择星期").assertExists()
    }
}
