package com.xiaomanjun.sleepdownschedule.feature.ai.files

import com.xiaomanjun.sleepdownschedule.core.ai.AiImportDocumentKind
import com.xiaomanjun.sleepdownschedule.core.ai.classifyAiImportDocument
import com.xiaomanjun.sleepdownschedule.core.ai.normalizeAiImportMimeType
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiImportDocumentTextTest {
    @Test
    fun csvIsDecodedLocallyIncludingGb18030Files() {
        val bytes = "星期,节次,课程\n周一,1-2,高等数学".toByteArray(Charset.forName("GB18030"))

        val result = extractLocalAiDocumentText("课表.csv", "application/octet-stream", bytes)

        assertEquals("文本", result?.formatLabel)
        assertTrue(result?.text.orEmpty().contains("周一,1-2,高等数学"))
    }

    @Test
    fun xlsxSharedStringsAndCellColumnsBecomeReadableRows() {
        val bytes = zip(
            "xl/workbook.xml" to """
                <workbook><sheets><sheet name="秋季课表" sheetId="1"/></sheets></workbook>
            """.trimIndent(),
            "xl/sharedStrings.xml" to """
                <sst><si><t>星期</t></si><si><t>节次</t></si><si><t>课程</t></si><si><t>周一</t></si><si><t>高等数学</t></si></sst>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to """
                <worksheet><sheetData>
                  <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c></row>
                  <row r="2"><c r="A2" t="s"><v>3</v></c><c r="B2"><v>1</v></c><c r="C2" t="s"><v>4</v></c></row>
                </sheetData></worksheet>
            """.trimIndent()
        )

        val result = extractLocalAiDocumentText(
            "schedule.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            bytes
        )

        assertEquals("XLSX 工作簿", result?.formatLabel)
        assertTrue(result?.text.orEmpty().contains("【秋季课表】"))
        assertTrue(result?.text.orEmpty().contains("星期\t节次\t课程"))
        assertTrue(result?.text.orEmpty().contains("周一\t1\t高等数学"))
    }

    @Test
    fun styledOrMergedXlsxPreservesSpansFormatsDatesTimesAndSkipsHiddenRowsAndCols() {
        val bytes = zip(
            "xl/workbook.xml" to """
                <workbook><sheets><sheet name="课表" sheetId="1"/></sheets></workbook>
            """.trimIndent(),
            "xl/styles.xml" to """
                <styleSheet>
                  <numFmts count="1"><numFmt numFmtId="164" formatCode="hh:mm"/></numFmts>
                  <cellXfs count="3">
                    <xf numFmtId="0"/>
                    <xf numFmtId="14"/>
                    <xf numFmtId="164"/>
                  </cellXfs>
                </styleSheet>
            """.trimIndent(),
            "xl/sharedStrings.xml" to """
                <sst><si><t>周一</t></si><si><t>高等数学</t></si><si><t>隐藏列</t></si><si><t>隐藏行</t></si></sst>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to """
                <worksheet>
                  <cols><col min="4" max="4" hidden="1"/></cols>
                  <mergeCells count="1"><mergeCell ref="B1:B2"/></mergeCells>
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="B1" t="s"><v>1</v></c>
                      <c r="C1" s="2"><v>0.3333333333</v></c>
                      <c r="D1" t="s"><v>2</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" s="1"><v>46266</v></c>
                    </row>
                    <row r="3" hidden="1">
                      <c r="A3" t="s"><v>3</v></c>
                    </row>
                  </sheetData>
                </worksheet>
            """.trimIndent()
        )
        val result = extractLocalAiDocumentText("课表.xlsx", "application/octet-stream", bytes)
        assertEquals("XLSX 工作簿", result?.formatLabel)
        val text = result?.text.orEmpty()
        assertTrue("Expected semantic table: $text", text.contains("<table>"))
        assertTrue("Expected rowspan=2 with data-ref: $text", text.contains("""rowspan="2" data-ref="B1:B2""""))
        assertTrue("Expected formatted time 08:00: $text", text.contains("08:00"))
        assertTrue("Expected formatted date 2026-09-01: $text", text.contains("2026-09-01"))
        assertTrue("Expected hidden row skipped: $text", !text.contains("隐藏行"))
        assertTrue("Expected hidden col skipped: $text", !text.contains("隐藏列"))
        assertEquals(1, result?.sheets?.size)
        assertEquals(1, result?.sheets?.first()?.mergeCount)
    }

    @Test
    fun xlsxHonorsTabRelationshipsHiddenContentAndOriginalCoordinates() {
        val bytes = zip(
            "xl/workbook.xml" to """
                <workbook><sheets>
                  <sheet name="隐藏页" state="veryHidden" r:id="r2"/>
                  <sheet name="课程" r:id="r1"/>
                </sheets></workbook>
            """.trimIndent(),
            "xl/_rels/workbook.xml.rels" to """
                <Relationships>
                  <Relationship Id="r1" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="r2" Target="/xl/worksheets/sheet2.xml"/>
                </Relationships>
            """.trimIndent(),
            "xl/worksheets/sheet2.xml" to """<worksheet><row r="1"><c r="A1"><v>私人数据</v></c></row></worksheet>""",
            "xl/media/hidden.png" to "private",
            "xl/worksheets/sheet1.xml" to """
                <worksheet><mergeCells><mergeCell ref="B6:C8"/></mergeCells><sheetData>
                  <row r="2"/>
                  <row r="4" hidden="1"><c r="B4"><v>私人数据</v></c></row>
                  <row r="6"><c r="A6"/><c r="B6" t="inlineStr"><is><t>高数</t></is></c></row>
                  <row r="10"><c r="B10"><v>物理</v></c></row>
                  <row r="1048576"><c r="C1048576"><v>尾行</v></c></row>
                </sheetData></worksheet>
            """.trimIndent()
        )
        val result = requireNotNull(extractLocalAiDocumentText("课程.xlsx", "application/octet-stream", bytes))
        assertTrue(result.embeddedImages.isEmpty())
        assertEquals("课程", result.sheets.single().name)
        assertTrue(!result.text.contains("私人数据"))
        AiMaterialWorkspace("课程", result.text.take(50), 0, sheets = result.sheets).use { workspace ->
            fun read(range: String) = workspace.execute(ReadImportMaterialTool, buildJsonObject {
                put("range", range)
            }).text
            fun search(query: String) = workspace.execute(ReadImportMaterialTool, buildJsonObject {
                put("mode", "search")
                put("query", query)
            }).text
            assertTrue(read("C7:C8").contains("""rowspan="2" data-ref="B6:C8">高数"""))
            assertTrue(read("B10").contains("""data-ref="B10">物理"""))
            assertTrue(read("C1048576").contains("尾行"))
            assertTrue(!read("B4").contains("高数"))
            assertTrue(search("尾行").contains("课程!C1048576"))
            assertTrue(search("私人").contains("未找到"))
        }
    }

    @Test
    fun odsOmitsHiddenSheetsAndColumnsEvenAfterRepeatedAndEmptyCells() {
        val bytes = zip("content.xml" to """
            <office:spreadsheet>
              <table:table table:display="false"><table:table-row>
                <table:table-cell><text:p>私人数据</text:p></table:table-cell>
              </table:table-row></table:table>
              <table:table table:name="课表">
                <table:table-column table:number-columns-repeated="2"/>
                <table:table-column table:visibility="collapse"/>
                <table:table-row/>
                <table:table-row>
                  <table:table-cell table:number-columns-repeated="2"/>
                  <table:table-cell><text:p>私人数据</text:p></table:table-cell>
                  <table:table-cell><text:p>周四数学</text:p></table:table-cell>
                </table:table-row>
              </table:table>
            </office:spreadsheet>
        """.trimIndent())
        val doc = requireNotNull(extractLocalAiDocumentText("学校.ods", "application/octet-stream", bytes))
        assertTrue(doc.text.contains("周四数学"))
        assertTrue(!doc.text.contains("私人数据"))
    }

    @Test
    fun xlsxImageOnlyExtractsRealEmbeddedMediaWithoutFailing() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        val bytes = zipBytes(
            "xl/workbook.xml" to "<workbook><sheets><sheet name=\"Sheet1\" sheetId=\"1\"/></sheets></workbook>".toByteArray(),
            "xl/worksheets/sheet1.xml" to "<worksheet><sheetData/></worksheet>".toByteArray(),
            "xl/media/image1.png" to fakePng
        )

        val result = extractLocalAiDocumentText("截图课表.xlsx", "application/octet-stream", bytes)

        assertEquals("XLSX 工作簿", result?.formatLabel)
        assertEquals(1, result?.embeddedImages?.size)
        assertEquals("image/png", result?.embeddedImages?.first()?.mimeType)
        assertTrue(result?.text.orEmpty().contains("真实内嵌图片"))
    }

    @Test
    fun docxTablePreservesGridSpanAndVerticalMergeInSemanticTable() {
        val bytes = zip(
            "word/document.xml" to """
                <w:document xmlns:w="urn:w"><w:body><w:tbl>
                  <w:tr>
                    <w:tc><w:tcPr><w:gridSpan w:val="2"/></w:tcPr><w:p><w:r><w:t>课程总表</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:tcPr><w:vMerge w:val="restart"/></w:tcPr><w:p><w:r><w:t>大学英语</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>1-2节</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:tcPr><w:vMerge/></w:tcPr><w:p/></w:tc>
                    <w:tc><w:p><w:r><w:t>3-4节</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl></w:body></w:document>
            """.trimIndent()
        )

        val result = extractLocalAiDocumentText("schedule.docx", "application/octet-stream", bytes)

        assertEquals("DOCX 文档", result?.formatLabel)
        val text = result?.text.orEmpty()
        assertTrue("Expected colspan=2: $text", text.contains("""<td colspan="2">课程总表</td>"""))
        assertTrue("Expected rowspan=2: $text", text.contains("""<td rowspan="2">大学英语</td>"""))
        assertTrue(text.contains("3-4节"))
    }

    @Test
    fun htmlTablePreservesRowspanColspanAndStripsScripts() {
        val html = """
            <html><head><style>.x{color:red}</style><script>alert(1)</script></head>
            <body><table>
              <tr><th>节次</th><th>周一</th></tr>
              <tr><td>1-2</td><td rowspan="2" colspan="1">线性代数<br/>教101</td></tr>
              <tr><td>3-4</td></tr>
            </table></body></html>
        """.trimIndent()

        val result = extractLocalAiDocumentText("课表.html", "text/html", html.toByteArray())

        val text = result?.text.orEmpty()
        assertTrue("Expected preserved semantic table: $text", text.contains("""<td rowspan="2">线性代数 / 教101</td>"""))
        assertTrue("Expected script removed: $text", !text.contains("alert(1)"))
    }

    @Test
    fun odsPreservesSpansAndSkipsCollapsedRows() {
        val bytes = zip(
            "content.xml" to """
                <office:document-content xmlns:office="urn:o" xmlns:table="urn:t" xmlns:text="urn:x">
                  <table:table table:name="课表">
                    <table:table-row>
                      <table:table-cell table:number-rows-spanned="2"><text:p>数据结构</text:p></table:table-cell>
                      <table:table-cell><text:p>周一</text:p></table:table-cell>
                    </table:table-row>
                    <table:table-row table:visibility="collapse">
                      <table:table-cell><text:p>已隐藏课程</text:p></table:table-cell>
                    </table:table-row>
                  </table:table>
                </office:document-content>
            """.trimIndent()
        )

        val result = extractLocalAiDocumentText("schedule.ods", "application/octet-stream", bytes)

        assertEquals("ODS 工作簿", result?.formatLabel)
        val text = result?.text.orEmpty()
        assertTrue("Expected rowspan=2: $text", text.contains("""rowspan="2""""))
        assertTrue("Expected collapsed row skipped: $text", !text.contains("已隐藏课程"))
    }

    @Test
    fun mimeTypeIsRecoveredFromExtensionWhenDocumentProviderReportsOctetStream() {
        assertEquals(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            normalizeAiImportMimeType("schedule.xlsx", "application/octet-stream")
        )
        assertEquals(
            AiImportDocumentKind.PDF,
            classifyAiImportDocument("SCHEDULE.PDF", "application/octet-stream")
        )
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray =
        zipBytes(*entries.map { (k, v) -> k to v.toByteArray(Charsets.UTF_8) }.toTypedArray())

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray =
        ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                entries.forEach { (name, content) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content)
                    zip.closeEntry()
                }
            }
            output.toByteArray()
        }
}
