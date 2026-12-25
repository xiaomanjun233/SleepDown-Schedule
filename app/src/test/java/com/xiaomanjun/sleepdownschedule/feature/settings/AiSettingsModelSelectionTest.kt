package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiModelOption
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import org.junit.Assert.*
import org.junit.Test

class AiSettingsModelSelectionTest {
    @Test fun selectedOfficialModelControlsVisionAndReasoningAfterRefresh() {
        val model = AiModelOption("Vision", "custom-vision", supportsImageInput = true, supportsResponses = true)
        fun select(option: AiModelOption) = aiSettingsModelSelection(
            AiProviderPresets.openAI, "  CUSTOM-vision  ", "custom-vision，other\nOTHER", false, listOf(option)
        )
        val first = select(model)
        assertEquals(listOf("custom-vision", "other"), first.profile.availableModels)
        assertEquals(0, first.index)
        assertTrue(first.supportsVision)
        assertTrue(first.supportsResponses)
        assertEquals(AiProviderPresets.reasoningEfforts(first.profile), first.reasoningOptions)
        val changed = select(model.copy(supportsImageInput = false, supportsResponses = false))
        assertFalse(changed.supportsVision)
        assertFalse(changed.supportsResponses)
        assertTrue(changed.reasoningOptions.isEmpty())
    }

    @Test fun missingOptionStillUsesTheProfileFallback() {
        val selection = aiSettingsModelSelection(AiProviderPresets.deepSeek, "", "", true, emptyList())
        assertEquals(selection.options.size, selection.index)
        assertTrue(selection.supportsVision)
        assertEquals(AiProviderPresets.supportsResponses(selection.profile), selection.supportsResponses)
        assertEquals(AiProviderPresets.reasoningEfforts(selection.profile), selection.reasoningOptions)
    }

    @Test fun customProviderNamePreviewTransformsSavedListInMemoryWithoutMutatingOthers() {
        val customId = "${AiProviderPresets.custom.id}:1"
        val unsavedId = "${AiProviderPresets.custom.id}:new"
        val customPreset = AiProviderPresets.custom.copy(
            id = customId,
            displayName = "旧名称"
        )
        val saved = listOf(AiProviderPresets.openAI, customPreset)
        val renamed = applyCustomProviderNamePreview(saved, customId, customPreset, " 新名称 ")
        assertEquals("新名称", renamed.first { it.id == customId }.displayName)
        assertEquals(AiProviderPresets.openAI, renamed.first { it.id == AiProviderPresets.openAI.id })

        val unsavedCustom = AiProviderPresets.custom.copy(id = unsavedId, displayName = "自定义接口")
        val appended = applyCustomProviderNamePreview(saved, unsavedId, unsavedCustom, "")
        assertEquals("未命名自定义接口", appended.last().displayName)
        assertEquals(unsavedId, appended.last().id)

        // Built-in provider returns the exact saved list instance unchanged.
        val builtIn = applyCustomProviderNamePreview(saved, AiProviderPresets.openAI.id, AiProviderPresets.openAI, "ignored")
        assertSame(saved, builtIn)
    }
}
