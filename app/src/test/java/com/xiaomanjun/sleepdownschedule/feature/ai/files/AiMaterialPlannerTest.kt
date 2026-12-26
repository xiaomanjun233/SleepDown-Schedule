package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class AiMaterialPlannerTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val visionConfig
        get() = AiImportSettings(AiProviderPresets.openAI, "sk-test").toProviderConfig().normalizedForRequest()
    private val textOnlyConfig
        get() = visionConfig.copy(supportsVision = false, supportsFileUpload = false, supportsPdfDirect = false)

    @Test
    fun externalIcsDigestComputesDurationSharesAdjacentGapsAndInferenceGuidance() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//ThirdParty//CampusCalendar//EN
            BEGIN:VEVENT
            SUMMARY:高等数学
            LOCATION:一教101
            DTSTART:20260907T080000
            DTEND:20260907T094000
            RRULE:FREQ=WEEKLY;COUNT=16
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:大学物理
            LOCATION:二教202
            DTSTART:20260907T100000
            DTEND:20260907T114000
            RRULE:FREQ=WEEKLY;COUNT=16
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:程序设计实验
            LOCATION:实验楼303
            DTSTART:20260908T140000
            DTEND:20260908T163500
            RRULE:FREQ=WEEKLY;COUNT=8
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:国庆放假
            DTSTART;VALUE=DATE:20261001
            DTEND;VALUE=DATE:20261002
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:高等数学
            RECURRENCE-ID:20260914T080000
            DTSTART:20260919T080000
            DTEND:20260919T094000
            LOCATION:一教105
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val digest = buildIcsAiDigest(ics.toByteArray())

        assertFalse(digest.hasSleepDownPeriods)
        assertEquals(41, digest.occurrenceCount)
        assertTrue(digest.text.contains("推理要求"))
        assertTrue(digest.text.contains("timeSlots"))
        assertTrue(digest.text.contains("100分钟：33次"))
        assertTrue(digest.text.contains("155分钟：8次"))
        assertTrue(digest.text.contains("08:00-09:40 (100分钟，17次"))
        assertTrue(digest.text.contains("距下一时段开始 20分钟"))
        assertTrue(digest.text.contains("14:00-16:35 (155分钟，8次"))
        assertTrue(digest.text.contains("国庆放假"))
        assertTrue(digest.text.contains("调课/例外覆盖"))

        val file = AiImportFile(Uri.EMPTY, "school.ics", "text/calendar", ics.toByteArray())
        val planned = AiMaterialPlanner.plan(context, listOf(file), visionConfig)
        assertTrue(planned.initialInput is AiScheduleInput.ExtractedText)
        assertFalse(planned.requiresVision)
        assertTrue(planned.confirmationMessage.contains("推算单节作息与课间"))
    }

    @Test
    fun icsExceptionsReplaceOnlyTheMatchingSeriesAndRespectSchoolTimeZone() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:math
            RECURRENCE-ID:20260914T000000Z
            STATUS:CANCELLED
            END:VEVENT
            BEGIN:VEVENT
            UID:math
            SUMMARY:高数
            DTSTART;TZID=Asia/Shanghai:20260907T080000
            DTEND;TZID=Asia/Shanghai:20260907T094000
            RRULE:FREQ=WEEKLY;COUNT=3
            END:VEVENT
            BEGIN:VEVENT
            UID:math
            RECURRENCE-ID;TZID=Asia/Shanghai:20260921T080000
            SUMMARY:调课后
            DTSTART:20260922T100000
            DTEND:20260922T114000
            END:VEVENT
            BEGIN:VEVENT
            UID:chemistry
            SUMMARY:化学
            DTSTART:20260914T080000
            DTEND:20260914T094000
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val digest = buildIcsAiDigest(ics.toByteArray())
        assertEquals(3, digest.occurrenceCount)
        assertTrue(digest.text.lineSequence().first { "高数" in it }.contains("周次:[1]"))
        assertTrue(digest.text.contains("调课后"))
        assertTrue(digest.text.contains("化学"))
    }

    @Test
    fun unmatchedCalendarNeverFallsBackToRawMetadataOrAttachments() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:国庆放假
            DTSTART;VALUE=DATE:20261001
            ATTACH:private-attachment
            ORGANIZER:private-address
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val digest = buildIcsAiDigest(ics.toByteArray())
        assertTrue(digest.text.contains("国庆放假"))
        assertFalse(digest.text.contains("private-"))
        assertThrows(IllegalArgumentException::class.java) {
            buildIcsAiDigest(ics.replace("SUMMARY:国庆放假", "STATUS:CANCELLED").toByteArray())
        }
    }

    @Test
    fun largeImageBatchDefersOverflowAndKeepsOriginalFileNumbers() {
        val image = encodePng(280, 160)
        val files = List(8) { AiImportFile(Uri.EMPTY, "$it.png", "image/png", image) }
        val plan = AiMaterialPlanner.plan(context, files, visionConfig)
        val attachments = plan.initialInput as AiScheduleInput.Attachments
        assertEquals(6, attachments.images.size)
        assertTrue(attachments.text.contains("VIEW_IMPORT_DETAIL(file=8, page=1)"))
        assertTrue(plan.confirmationMessage.contains("未预览"))
        AiMaterialWorkspace.fromFiles(context, files).use { workspace ->
            val reply = workspace.execute(ViewImportDetailTool, buildJsonObject { put("file", 8); put("page", 1) })
            assertNotNull(reply.image)
        }
    }

    @Test
    fun detailRequestsUseTheSameOrientationAsTheUprightPreview() {
        val region = MaterialRegion(100, 200, 350, 600)
        assertEquals(region, region.encodedRegion(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(MaterialRegion(650, 200, 900, 600), region.encodedRegion(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(MaterialRegion(650, 400, 900, 800), region.encodedRegion(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(MaterialRegion(100, 400, 350, 800), region.encodedRegion(ExifInterface.ORIENTATION_FLIP_VERTICAL))
        assertEquals(MaterialRegion(200, 100, 600, 350), region.encodedRegion(ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals(MaterialRegion(200, 650, 600, 900), region.encodedRegion(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(MaterialRegion(400, 650, 800, 900), region.encodedRegion(ExifInterface.ORIENTATION_TRANSVERSE))
        assertEquals(MaterialRegion(400, 100, 800, 350), region.encodedRegion(ExifInterface.ORIENTATION_ROTATE_270))
    }

    @Test
    fun smartImagePackKeepsStandardImageSingleAndSlicesUltraLongScreenshot() {
        val normalBytes = encodePng(600, 800)
        val normalPack = renderSmartImagePack(normalBytes, startIndex = 0, maxImages = 5)
        assertEquals(1, normalPack.images.size)
        assertTrue(normalPack.note.isEmpty())

        val longBytes = encodePng(800, 3600)
        val longPack = renderSmartImagePack(longBytes, startIndex = 0, maxImages = 5)
        assertTrue("Expected overview + overlapping slices, got ${longPack.images.size}", longPack.images.size in 3..5)
        assertTrue(longPack.note.contains("超长竖图"))
        assertTrue(longPack.note.contains("10% 重叠"))
    }

    @Test
    fun plannerAttachesMeaningfulEmbeddedImagesAndFiltersTinyIcons() {
        val realSchedulePng = encodePng(160, 160)
        val tinyIconPng = encodePng(16, 16)
        val xlsxWithRealImage = AiImportFile(
            Uri.EMPTY,
            "hybrid.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            zipBytes(
                "xl/workbook.xml" to "<workbook><sheets><sheet name=\"课表\" sheetId=\"1\"/></sheets></workbook>".toByteArray(),
                "xl/sharedStrings.xml" to "<sst><si><t>周一</t></si><si><t>高数</t></si></sst>".toByteArray(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet><mergeCells count="1"><mergeCell ref="B1:B2"/></mergeCells><sheetData>
                      <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                    </sheetData></worksheet>
                """.trimIndent().toByteArray(),
                "xl/media/image1.png" to tinyIconPng,
                "xl/media/image2.png" to realSchedulePng
            )
        )

        val visionPlan = AiMaterialPlanner.plan(context, listOf(xlsxWithRealImage), visionConfig)
        assertTrue(visionPlan.requiresVision)
        assertEquals(1, visionPlan.previewImages.size)
        val attachments = visionPlan.initialInput as AiScheduleInput.Attachments
        assertEquals(1, attachments.images.size)
        assertTrue(attachments.text.contains("高数"))
        assertTrue(visionPlan.confirmationMessage.contains("真实内嵌图片"))
        assertTrue(AiMaterialPlanner.probeRequiresVision(xlsxWithRealImage, visionConfig))

        // Text-only model gracefully keeps structured text when doc has readable cells.
        val textOnlyPlan = AiMaterialPlanner.plan(context, listOf(xlsxWithRealImage), textOnlyConfig)
        assertFalse(textOnlyPlan.requiresVision)
        assertTrue(textOnlyPlan.initialInput is AiScheduleInput.ExtractedText)
        assertFalse(AiMaterialPlanner.probeRequiresVision(xlsxWithRealImage, textOnlyConfig))

        // Image-only XLSX fails clearly on text-only model.
        val imageOnlyXlsx = AiImportFile(
            Uri.EMPTY,
            "pic_only.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            zipBytes(
                "xl/workbook.xml" to "<workbook><sheets><sheet name=\"Sheet1\" sheetId=\"1\"/></sheets></workbook>".toByteArray(),
                "xl/worksheets/sheet1.xml" to "<worksheet><sheetData/></worksheet>".toByteArray(),
                "xl/media/image1.png" to realSchedulePng
            )
        )
        assertTrue(AiMaterialPlanner.probeRequiresVision(imageOnlyXlsx, textOnlyConfig))
        assertThrows(IllegalArgumentException::class.java) {
            AiMaterialPlanner.plan(context, listOf(imageOnlyXlsx), textOnlyConfig)
        }

        // Tiny icon alone should never trigger vision.
        val tinyIconXlsx = AiImportFile(
            Uri.EMPTY,
            "logo_only.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            zipBytes(
                "xl/workbook.xml" to "<workbook><sheets><sheet name=\"课表\" sheetId=\"1\"/></sheets></workbook>".toByteArray(),
                "xl/sharedStrings.xml" to "<sst><si><t>数据结构</t></si></sst>".toByteArray(),
                "xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c></row></sheetData></worksheet>".toByteArray(),
                "xl/media/image1.png" to tinyIconPng
            )
        )
        val tinyPlan = AiMaterialPlanner.plan(context, listOf(tinyIconXlsx), visionConfig)
        assertFalse(tinyPlan.requiresVision)
        assertTrue(tinyPlan.previewImages.isEmpty())
        assertFalse(AiMaterialPlanner.probeRequiresVision(tinyIconXlsx, visionConfig))
    }

    @Test
    fun workspaceSupportsStructuredOverviewSearchRegionAndEmbeddedImageCrop() {
        val embeddedPng = encodePng(160, 160)
        val xlsx = AiImportFile(
            Uri.EMPTY,
            "term.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            zipBytes(
                "xl/workbook.xml" to "<workbook><sheets><sheet name=\"秋季课表\" sheetId=\"1\"/></sheets></workbook>".toByteArray(),
                "xl/sharedStrings.xml" to """
                    <sst><si><t>节次</t></si><si><t>周一</t></si><si><t>1-2</t></si><si><t>编译原理</t></si><si><t>3-4</t></si></sst>
                """.trimIndent().toByteArray(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet><mergeCells count="1"><mergeCell ref="B2:B3"/></mergeCells><sheetData>
                      <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                      <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2" t="s"><v>3</v></c></row>
                      <row r="3"><c r="A3" t="s"><v>4</v></c></row>
                    </sheetData></worksheet>
                """.trimIndent().toByteArray(),
                "xl/media/image1.png" to embeddedPng
            )
        )

        AiMaterialWorkspace.fromFile(context, xlsx).use { workspace ->
            assertTrue(workspace.canView)
            assertEquals(1, workspace.pageCount)

            val overview = workspace.execute(
                ReadImportMaterialTool,
                buildJsonObject { put("file", 0); put("mode", "overview") }
            ).text
            assertTrue("Overview should list sheet metadata: $overview", overview.contains("秋季课表"))
            assertTrue("Overview should include merge count: $overview", overview.contains("合并=1"))

            val search = workspace.execute(
                ReadImportMaterialTool,
                buildJsonObject { put("file", 0); put("mode", "search"); put("query", "编译原理") }
            ).text
            assertTrue("Search should identify the source cell: $search", search.contains("秋季课表!B2"))

            val region = workspace.execute(
                ReadImportMaterialTool,
                buildJsonObject { put("file", 0); put("mode", "region"); put("sheet", "秋季课表"); put("range", "A1:B3") }
            ).text
            assertTrue("Region should include merged span: $region", region.contains("""rowspan="2""""))
            assertTrue("Region should include 编译原理: $region", region.contains("编译原理"))

            val detail = workspace.execute(
                ViewImportDetailTool,
                buildJsonObject {
                    put("file", 0)
                    put("page", 1)
                    put("left", 100)
                    put("top", 100)
                    put("right", 800)
                    put("bottom", 800)
                }
            )
            assertNotNull(detail.image)
            assertEquals("image/jpeg", detail.image?.mimeType)
            assertTrue(detail.image?.base64.orEmpty().isNotBlank())
        }
    }

    private fun encodePng(width: Int, height: Int): ByteArray = ByteArrayOutputStream().use { out ->
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        out.toByteArray()
    }

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().use { out ->
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        out.toByteArray()
    }
}
