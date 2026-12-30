package com.xiaomanjun.sleepdownschedule.feature.schedule.picker

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w411dp-h891dp-port")
class SchedulePickerBackAndRenameTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun systemBackDuringRenameMatchesCancelButtonAndNeverCommitsOrSwitchesSchedule() {
        val pickerState = readyPickerState()
        val keyboard = RecordingKeyboardController()
        var parentBackCount = 0
        var closeCount = 0
        var backScheduleIds = mutableListOf<Int>()
        var appliedIds = mutableListOf<Int>()
        var renamedPairs = mutableListOf<Pair<Int, String>>()

        setPickerContent(
            pickerState = pickerState,
            keyboard = keyboard,
            onParentBack = { parentBackCount++ },
            onClose = { closeCount++ },
            onBack = { backScheduleIds += it },
            onApply = { appliedIds += it },
            onRename = { id, name -> renamedPairs += id to name },
        )

        // Start renaming schedule 1 via its title, then modify the draft.
        compose.onNodeWithText("主课表").performClick()
        compose.onNodeWithText("完成").assertExists()
        compose.onNodeWithText("主课表").performTextReplacement("未提交名称")

        // First system Back cancels rename and hides the keyboard without closing the picker.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("应用").assertExists()
        compose.onNodeWithText("主课表").assertExists()
        assertEquals(0, closeCount)
        assertTrue(backScheduleIds.isEmpty())
        assertTrue(appliedIds.isEmpty())
        assertTrue(renamedPairs.isEmpty())
        assertEquals(0, parentBackCount)
        assertTrue(keyboard.hideCalls > 0)

        // Second system Back exits the manager through onBack without applying or renaming.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf(1), backScheduleIds)
        assertEquals(0, closeCount)
        assertTrue(appliedIds.isEmpty())
        assertTrue(renamedPairs.isEmpty())
        assertEquals(0, parentBackCount)

        // Verify visible Cancel button follows the exact same two-step behavior.
        compose.onNodeWithText("主课表").performClick()
        compose.onNodeWithText("完成").assertExists()
        compose.onNodeWithText("主课表").performTextReplacement("取消按钮草稿")
        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("应用").assertExists()
        compose.onNodeWithText("主课表").assertExists()
        assertEquals(0, closeCount)
        assertTrue(renamedPairs.isEmpty())

        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()
        assertEquals(1, closeCount)
        assertTrue(appliedIds.isEmpty())
        assertTrue(renamedPairs.isEmpty())
    }

    @Test
    fun capturingSnapshotsWithEmptySelectionInterceptsSystemBackInGlowMode() =
        verifyCapturingSnapshotsBackInterception(VisualEffectMode.Glow)

    @Test
    fun capturingSnapshotsWithEmptySelectionInterceptsSystemBackInLiquidGlassMode() =
        verifyCapturingSnapshotsBackInterception(VisualEffectMode.LiquidGlass)

    private fun verifyCapturingSnapshotsBackInterception(mode: VisualEffectMode) {
        val pickerState = SchedulePickerState().apply {
            phase = CustomizeUiState.CapturingSnapshots
            selectedScheduleId = null
        }
        val keyboard = RecordingKeyboardController()
        var parentBackCount = 0
        var closeCount = 0
        val backIds = mutableListOf<Int>()
        var appliedCount = 0

        setPickerContent(
            pickerState = pickerState,
            keyboard = keyboard,
            visualMode = mode,
            onParentBack = { parentBackCount++ },
            onClose = { closeCount++ },
            onBack = { backIds += it },
            onApply = { appliedCount++ },
            onRename = { _, _ -> },
        )

        // Back during initial CapturingSnapshots (before selectedScheduleId / orderIds arrive)
        // must be consumed by the overlay rather than leaking to the parent BackHandler.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals("Mode $mode leaked Back to parent during CapturingSnapshots", 0, parentBackCount)
        assertEquals(1, closeCount)
        assertTrue(backIds.isEmpty())
        assertEquals(0, appliedCount)

        // Once schedule data arrives and Picker is ready, Back exits via onBack without parent leak.
        compose.runOnIdle {
            pickerState.selectedScheduleId = 1
            pickerState.orderIds += listOf(1, 2)
            pickerState.phase = CustomizeUiState.Picker
        }
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(0, parentBackCount)
        assertEquals(listOf(1), backIds)
    }

    @Test
    fun backCanReverseEntryButCannotInterruptAnExitOrACommittedAction() {
        val pickerState = readyPickerState()
        val keyboard = RecordingKeyboardController()
        var parentBackCount = 0
        var closeCount = 0
        var backCount = 0
        var appliedCount = 0

        setPickerContent(
            pickerState = pickerState,
            keyboard = keyboard,
            onParentBack = { parentBackCount++ },
            onClose = { closeCount++ },
            onBack = { backCount++ },
            onApply = { appliedCount++ },
            onRename = { _, _ -> },
        )

        // Both controls can cancel entry without applying the highlighted schedule.
        compose.runOnIdle { pickerState.phase = CustomizeUiState.EnteringPicker }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(0, parentBackCount)
        assertEquals(1, backCount)
        assertEquals(0, closeCount)
        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()
        assertEquals(1, closeCount)
        assertEquals(0, appliedCount)

        // Unlock into Picker with an active delete reveal: first Back collapses reveal, second exits.
        compose.runOnIdle {
            pickerState.phase = CustomizeUiState.Picker
            pickerState.startDeleteReveal(1)
        }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertNull(pickerState.deletingScheduleId)
        assertEquals(1, backCount)

        for (phase in listOf(CustomizeUiState.Applying, CustomizeUiState.CreatingCombination,
            CustomizeUiState.DeletingCombination, CustomizeUiState.ExitingPicker)) {
            compose.runOnIdle { pickerState.phase = phase }
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        assertEquals(0, parentBackCount)
        assertEquals(1, backCount)
        assertEquals(1, closeCount)

        compose.runOnIdle { pickerState.phase = CustomizeUiState.Picker }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(2, backCount)
        assertEquals(0, appliedCount)
        assertEquals(0, parentBackCount)
    }

    @Test
    fun dismissPriorityClosesDialogsBeforeRenameDeleteRevealAndManagerExit() {
        val pickerState = readyPickerState()
        val renameSession = SchedulePickerRenameSession().apply {
            start(ScheduleProfileEntity(id = 1, name = "主课表", isActive = true))
            updateDraft("新名字")
        }
        pickerState.startDeleteReveal(1)

        var hasDeleteDialog = true
        var hasShareDialog = true
        var keyboardHidden = false
        var exited = false

        fun step(locked: Boolean = false) {
            handleSchedulePickerDismiss(
                interactionsLocked = locked,
                hasDeleteConfirmDialog = hasDeleteDialog,
                hasShareOptionsDialog = hasShareDialog,
                renameSession = renameSession,
                pickerState = pickerState,
                onDismissDeleteDialog = { hasDeleteDialog = false },
                onDismissShareDialog = { hasShareDialog = false },
                onHideKeyboard = { keyboardHidden = true },
                onExitManager = { exited = true },
            )
        }

        // Animation lock blocks everything.
        step(locked = true)
        assertTrue(hasDeleteDialog && hasShareDialog && renameSession.active)
        assertEquals(1, pickerState.deletingScheduleId)
        assertFalse(exited)

        // Step 1: delete confirmation dialog.
        step()
        assertFalse(hasDeleteDialog)
        assertTrue(hasShareDialog && renameSession.active)
        assertFalse(exited)

        // Step 2: share options dialog.
        step()
        assertFalse(hasShareDialog)
        assertTrue(renameSession.active)
        assertFalse(exited)

        // Step 3: rename editing cancels and hides keyboard without committing.
        step()
        assertFalse(renameSession.active)
        assertTrue(keyboardHidden)
        assertEquals(1, pickerState.deletingScheduleId)
        assertFalse(exited)

        // Step 4: delete reveal collapses.
        step()
        assertNull(pickerState.deletingScheduleId)
        assertFalse(exited)

        // Step 5: exits manager.
        step()
        assertTrue(exited)
    }

    private fun setPickerContent(
        pickerState: SchedulePickerState,
        keyboard: RecordingKeyboardController,
        visualMode: VisualEffectMode = VisualEffectMode.LiquidGlass,
        onParentBack: () -> Unit,
        onClose: () -> Unit,
        onBack: (Int) -> Unit,
        onApply: (Int) -> Unit,
        onRename: (Int, String) -> Unit,
    ) {
        val schedules = listOf(
            ScheduleProfileEntity(id = 1, name = "主课表", isActive = true),
            ScheduleProfileEntity(id = 2, name = "副课表", isActive = false),
        )
        val appState = AppState(
            schedules = schedules,
            allConfigs = listOf(defaultConfig(1), defaultConfig(2)),
            allPeriods = defaultPeriods(1) + defaultPeriods(2),
            config = defaultConfig(1),
            loaded = true,
        )
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalVisualEffects provides VisualEffectsState(effectiveMode = visualMode),
                    LocalSoftwareKeyboardController provides keyboard,
                ) {
                    BackHandler(enabled = true, onBack = onParentBack)
                    SchedulePickerOverlay(
                        pickerState = pickerState,
                        allState = appState,
                        backdrop = null,
                        onPageSelected = { pickerState.selectedScheduleId = it },
                        onApply = onApply,
                        onClose = onClose,
                        onBack = onBack,
                        onCreate = {},
                        onShare = { _, _, _ -> },
                        onCustomize = {},
                        onRename = onRename,
                        onDeleteRequest = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun readyPickerState(): SchedulePickerState = SchedulePickerState().apply {
        phase = CustomizeUiState.Picker
        selectedScheduleId = 1
        orderIds += listOf(1, 2)
        snapshots[1] = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        snapshots[2] = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private class RecordingKeyboardController : SoftwareKeyboardController {
        var showCalls by mutableIntStateOf(0)
        var hideCalls by mutableIntStateOf(0)
        var visible by mutableStateOf(false)

        override fun show() {
            showCalls++
            visible = true
        }

        override fun hide() {
            hideCalls++
            visible = false
        }
    }
}
