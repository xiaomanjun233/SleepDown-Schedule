package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.importing.filePart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class AiPdfInputTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val config get() = AiImportSettings(AiProviderPresets.openAI, "").toProviderConfig().normalizedForRequest()
    // Contains calendar and text markers but intentionally cannot be opened by a local PDF decoder.
    private val pdf = AiImportFile(Uri.EMPTY, "课表.pdf", "application/octet-stream",
        "%PDF-1.7\nBEGIN:VCALENDAR\nBT (private text) Tj ET".toByteArray())

    @Test fun directInputKeepsBytesAndDoesNotReadTheDocumentLocally() = runBlocking {
        assertNull(extractAiImportTextPreview(pdf))
        assertNull(extractAiImportTextPreview(pdf.copy(mimeType = "text/calendar")))
        val processed = DefaultScheduleFilePreprocessor(context).preprocess(pdf, config)
        val raw = processed.toScheduleInput(pdf) as AiScheduleInput.RawFile
        val responses = raw.filePart(responses = true)
        val chat = raw.filePart(responses = false)
        assertEquals("input_file", responses.getValue("type").jsonPrimitive.content)
        assertEquals("file", chat.getValue("type").jsonPrimitive.content)
        for (part in listOf(responses, chat.getValue("file").jsonObject)) {
            assertEquals(pdf.displayName, part.getValue("filename").jsonPrimitive.content)
            val url = part.getValue("file_data").jsonPrimitive.content
            assertTrue(url.startsWith("data:application/pdf;base64,"))
            assertArrayEquals(pdf.bytes, Base64.decode(url.substringAfter(','), Base64.DEFAULT))
        }
    }

    @Test fun mixedInputPreservesFileIndexesAndKeepsPdfTextOutOfTools(): Unit = runBlocking {
        val note = AiImportFile(Uri.EMPTY, "说明.txt", "text/plain", "共 18 周".toByteArray())
        val files = listOf(pdf, note, pdf.copy(displayName = "第二份.pdf"))
        val preview = prepareAiImportBatch(context, files, directPdf = true)
        val input = preview.input() as AiScheduleInput.Attachments
        assertEquals(listOf("课表.pdf", "第二份.pdf"), input.pdfs.map { it.fileName })
        assertTrue(input.images.isEmpty())
        assertTrue(input.text.contains("共 18 周"))
        assertFalse(input.text.contains("private text"))
        AiMaterialWorkspace.fromFiles(context, files, directPdf = true).use { workspace ->
            assertFalse(workspace.canView)
            assertTrue(workspace.overview().contains("PDF 原件"))
            assertFalse(workspace.overview().contains("0 页"))
            val reply = workspace.execute(ReadImportMaterialTool, buildJsonObject { put("file", 1) })
            assertFalse(reply.text.contains("private text"))
            assertTrue(workspace.execute(ReadImportMaterialTool, buildJsonObject { put("file", 2) }).text.contains("共 18 周"))
        }
    }

    @Test fun imageOnlyAndTextOnlyProvidersNeverReceiveThePdf() {
        assertTrue(canSendNativePdf(config))
        val compatible = config.copy(providerId = "custom:1", baseUrl = "https://example.test/v1")
        assertTrue(canSendNativePdf(compatible.normalizedForRequest()))
        assertFalse(canSendNativePdf(compatible.copy(supportsPdfDirect = false).normalizedForRequest()))
        assertFalse(canSendNativePdf(config.copy(inputMode = AiInputMode.TEXT_ONLY)))
        assertFalse(canSendNativePdf(config.copy(inputMode = AiInputMode.IMAGE_URL_BASE64)))
        assertFalse(canSendNativePdf(config.copy(supportsFileUpload = false)))
        assertFalse(canSendNativePdf(config.copy(supportsVision = false)))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { DefaultScheduleFilePreprocessor(context).preprocess(pdf, config.copy(supportsVision = false)) }
        }
    }
}
