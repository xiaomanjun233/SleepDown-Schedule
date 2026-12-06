package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.core.ui.settings.CouiSettingsPageScaffold
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.importing.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.importing.OwnApiEduScriptSaveDialog
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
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
@Config(sdk = [35], qualifiers = "w360dp-h800dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiAutoUploadSettingUiTest {
    @get:Rule val compose = createComposeRule()

    @After
    fun tearDown() {
        val context = RuntimeEnvironment.getApplication()
        AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
        AiImportSettingsStore.save(context, AiImportSettings(AiProviderPresets.none))
    }

    @Test
    fun disablingAutoUploadShowsFreeQuotaWarningDialogAndBlocksFreeAiSelection() {
        val context = RuntimeEnvironment.getApplication()
        val config = defaultConfig().copy(darkMode = false, followSystemDarkMode = false)
        AiImportSettingsStore.setAutoUploadEduAdapterEnabled(context, true)
        AiImportSettingsStore.save(context, AiImportSettings(AiProviderPresets.dailyFree))

        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.ColorOsGlow)) {
                CompositionLocalProvider(LocalCouiMaterialEnabled provides true) {
                    CouiSettingsPageScaffold(title = "AI 设置", config = config, showBack = true) { _, backdrop ->
                        AiImportSettingsScreen(state = AppState(config = config), backdrop = backdrop)
                    }
                }
            }
        }

        compose.onNodeWithText("自动共享学校导课适配").assertIsDisplayed()
        compose.onNode(isToggleable()).assertIsOn().performClick()

        compose.onNode(hasText("关闭后无法使用免费 AI") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNode(hasText("保持开启") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle {
            assertTrue(AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context))
        }
        compose.onNode(isToggleable()).assertIsOn()

        compose.onNode(isToggleable()).performClick()
        compose.onNode(hasText("确认关闭") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle {
            assertFalse(AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context))
            assertFalse(AiProviderPresets.isManagedFreeId(AiImportSettingsStore.load(context).profile.id))
        }
        compose.onNode(isToggleable()).assertIsOff()

        // Selecting 每日免费 AI while auto-upload is disabled must show the warning dialog.
        compose.onNode(hasText("服务商") and hasClickAction()).performClick()
        compose.onNodeWithText("每日免费 AI").performClick()
        compose.onNode(hasText("需要先开启共享学校适配") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNode(hasText("开启并启用免费 AI") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle {
            assertTrue(AiImportSettingsStore.isAutoUploadEduAdapterEnabled(context))
            assertTrue(AiProviderPresets.isManagedFreeId(AiImportSettingsStore.load(context).profile.id))
        }
        compose.onNode(isToggleable()).assertIsOn()
    }

    @Test
    fun ownApiScriptSaveDialogOffersSaveLocallySaveAndUploadAndDismiss() {
        val config = defaultConfig().copy(darkMode = false, followSystemDarkMode = false)
        val open = mutableStateOf(true)
        val generation = mutableIntStateOf(0)
        var action: String? = null

        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides VisualEffectsState(effectiveMode = VisualEffectMode.ColorOsGlow)) {
                if (open.value) {
                    key(generation.intValue) {
                        OwnApiEduScriptSaveDialog(
                            schoolName = "自有接口测试大学",
                            config = config,
                            onSaveLocally = { action = "local"; open.value = false },
                            onSaveAndUpload = { action = "upload"; open.value = false },
                            onDismiss = { action = "dismiss"; open.value = false }
                        )
                    }
                }
            }
        }

        val cases = listOf(
            "仅存本机" to "local",
            "保存并共享" to "upload",
            "暂不保存" to "dismiss"
        )
        cases.forEachIndexed { index, (label, expected) ->
            action = null
            generation.intValue = index
            open.value = true
            compose.waitForIdle()
            compose.onNode(hasText("保存学校导课适配？") and hasAnyAncestor(isDialog())).assertIsDisplayed()
            compose.onNode(hasText(label) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(5_000) { action == expected }
            compose.waitForIdle()
        }
    }
}
