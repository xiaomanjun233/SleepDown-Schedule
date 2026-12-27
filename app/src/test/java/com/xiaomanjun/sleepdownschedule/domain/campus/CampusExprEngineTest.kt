package com.xiaomanjun.sleepdownschedule.domain.campus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.util.Base64
import javax.crypto.Cipher

class CampusExprEngineTest {
    private fun eval(source: String, env: Map<String, Any?> = emptyMap(), defs: Map<String, CampusExpr> = emptyMap()): Any? =
        CampusExprEngine(defs = defs).eval(CampusExpr.parse(source), env)

    @Test fun calendarClockAndSelectBuiltinsPreserveTheWireFormat() {
        assertEquals("2026-2027-2", eval("academicTerm('2027-08-01', -1)['id']"))
        assertEquals(1L, eval("academicTerm('2027-02-28', 0, 3)['number']"))
        assertEquals(-2L, eval("daysBetween('2024-03-01', '2024-02-28')"))
        assertEquals("2024-02-29", eval("addDays('2024-03-01', -1)"))
        assertEquals(listOf("08:30", "08:01", "", ""), eval("map([830,'8:01',2400,null], fn(x) { clockTime(x) })"))
        val html = "<select data-id='x'><option value=9></select><select id=x><option selected value=01><option value=01></select>"
        assertEquals(listOf("01", "01"), eval("htmlOptionValues(body, 'x')", mapOf("body" to html)))
        for (expr in listOf("academicTerm('2026-01-01',101)", "addDays('2025-02-29',0)", "daysBetween('2024-1-1','2024-01-01')")) {
            assertTrue(expr, runCatching { eval(expr) }.exceptionOrNull() is CampusExprException)
        }
    }

    @Test fun matchesCampusExprPyGoldenVectors() {
        assertEquals(7L, eval("1 + 2 * 3"))
        assertEquals(25L, eval("let x = 10; x * 2 + 5"))
        assertEquals(
            "0:1,1:3,2:5",
            eval("join(map(filter(range(1, 7), fn(n) { n % 2 == 1 }), fn(n, i) { str(i) + \":\" + str(n) }), \",\")"),
        )
        assertEquals(listOf(1L, 2L, 3L, 4L, 8L, 10L, 12L, 15L), eval("weekRanges(\"1-4,6单,8-12双,bad,15周\")"))
        assertEquals(listOf(1L, 4L), eval("sections(\"1,2,4\", \"\")"))
        assertNull(eval("sections(\"\", \"3～5\")"))
        assertEquals(listOf(3L, 5L), eval("sections(\"\", \"3~5\")"))
        assertEquals("9b01126aa2fac2400cd89f08db5ceb9b", eval("md5(\"sleepdown\")"))
        assertEquals("043f95c8353910d9e0d58e46a185e30fdd3d873e", eval("sha1(\"sleepdown\")"))
        assertEquals("2e423ec32d71fb0a9c2079d651d638cd694389763ed785488948f68a68c2a895", eval("sha256(\"sleepdown\")"))
        assertEquals("odkXuNWHrpDZ4V3hcdZ83Q==", eval("aesCbcEncrypt(\"hello-world\", \"1234567890abcdef\", \"abcdef1234567890\")"))
        assertEquals("0XO12XJec65qMpn0JXS8XA==", eval("aesEcbEncrypt(\"hello-world\", \"0123456789abcdef\")"))
        assertEquals("8lozrVZrIRg=", eval("desCbcEncrypt(\"abc123\", \"8bytekey\", \"12345678\")"))
        assertEquals("UeJ8qpH43j0=", eval("tripleDesCbcEncrypt(\"3des-ok\", \"0123456789abcdef\", \"abcdefgh\")"))
        assertEquals("%B8%DF%B5%C8%CA%FD%D1%A7%20A", eval("urlEncode(\"高等数学 A\", \"gbk\")"))
        assertEquals("%E9%AB%98%E7%AD%89%E6%95%B0%E5%AD%A6%20A", eval("urlEncode(\"高等数学 A\")"))
        assertEquals("73", eval("base36(255)"))
        assertEquals("007", eval("padStart(\"7\", 3, \"0\")"))
        assertEquals("def", eval("takeLast(\"abcdef\", 3)"))
        assertEquals(listOf("ab", "cd", "e"), eval("chunk(\"abcde\", 2)"))
        assertEquals("cba", eval("reverse(\"abc\")"))
        assertEquals(listOf("", "a", "b", ""), eval("split(\"ab\", \"\")"))
        assertEquals("a[1]b[2]", eval("regexReplace(\"a1b2\", \"(\\\\d)\", \"[$1]\")"))
        assertEquals("42", eval("pick({\"a\": \" \", \"b\": 42}, [\"a\", \"b\"])"))
        assertEquals("你好", eval("base64Decode(base64Encode(\"你好\"))"))
        assertEquals("你好", eval("hexDecode(hexEncode(\"你好\"))"))

        val grid = eval(
            """htmlGrid("<table id=\"kb\"><tr><th rowspan=\"2\">节</th><th colspan=\"2\">周</th></tr><tr><td>一</td><td>二</td></tr></table>", "#kb")"""
        ) as List<*>
        assertEquals(4, grid.size)
        val expectedCells = listOf(
            linkedMapOf<String, Any?>("row" to 0L, "col" to 0L, "text" to "节", "html" to "节"),
            linkedMapOf<String, Any?>("row" to 0L, "col" to 1L, "text" to "周", "html" to "周"),
            linkedMapOf<String, Any?>("row" to 1L, "col" to 1L, "text" to "一", "html" to "一"),
            linkedMapOf<String, Any?>("row" to 1L, "col" to 2L, "text" to "二", "html" to "二"),
        )
        assertEquals(expectedCells, grid)

        val rows = eval("""largestRows({"a": [{"x": 1}], "b": {"rows": [{"x": 1, "y": 2}, {"x": 3, "y": 4}]}})""")
        assertEquals(
            listOf(
                linkedMapOf<String, Any?>("x" to 1L, "y" to 2L),
                linkedMapOf<String, Any?>("x" to 3L, "y" to 4L),
            ),
            rows,
        )
    }

    @Test fun rsaEncryptSupportsBothSpkiAndPkcs1PublicKeys() {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }
        val pair = kpg.generateKeyPair()
        val spki = pair.public.encoded
        val spkiB64 = Base64.getEncoder().encodeToString(spki)
        val cipherFromSpki = eval("rsaEncrypt(\"secret-pw\", pub)", mapOf("pub" to spkiB64)) as String
        val decipher = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply {
            init(Cipher.DECRYPT_MODE, pair.private)
        }
        assertEquals("secret-pw", String(decipher.doFinal(Base64.getDecoder().decode(cipherFromSpki)), Charsets.UTF_8))

        // Strip X.509 SPKI header (24 bytes for standard 1024-bit RSA: seq+algOid+bitString+0x00) to obtain raw PKCS#1.
        val pkcs1 = extractPkcs1FromSpki(spki)
        val pkcs1B64 = Base64.getEncoder().encodeToString(pkcs1)
        val cipherFromPkcs1 = eval("rsaEncrypt(\"pkcs1-ok\", pub)", mapOf("pub" to pkcs1B64)) as String
        assertEquals("pkcs1-ok", String(decipher.doFinal(Base64.getDecoder().decode(cipherFromPkcs1)), Charsets.UTF_8))
    }

    @Test fun recordsAndCreditsHelpersMatchSpecSemantics() {
        val grades = listOf(
            CampusRecord("高等数学", fields = mapOf("score" to "88", "credits" to "4", "type" to "必修课")),
            CampusRecord("大学物理", fields = mapOf("score" to "54", "credits" to "3", "type" to "必修课")),
            CampusRecord("艺术鉴赏", fields = mapOf("score" to "优", "credits" to "2", "category" to "人文")),
        )
        val summary = CampusCreditsCalculator.summarize(grades)
        assertEquals(6.0, summary.earned, 1e-6)
        assertEquals(9.0, summary.total, 1e-6)
        assertEquals(2, summary.passedCount)
        assertEquals(1, summary.failedCount)
        assertTrue(CampusCreditsCalculator.isFailed("不及格"))
        assertFalse(CampusCreditsCalculator.isFailed("良好"))

        val requirements = listOf(
            CampusRecord("必修课", fields = mapOf("required" to "10", "group" to "毕业学分要求")),
            CampusRecord("人文", fields = mapOf("required" to "4", "group" to "公选课学分要求")),
        )
        val progress = CampusCreditsCalculator.requirements(requirements, grades)
        assertEquals(4.0, progress[0].earned, 1e-6)
        assertEquals(6.0, progress[0].remaining, 1e-6)
        assertEquals(2.0, progress[1].earned, 1e-6)
        assertEquals("毕业学分要求", CampusCreditsCalculator.primary(progress).single().group)

        val time = CampusExamParser.parseExamTime("2026年1月10日 09:00-11:00")
        assertNotNull(time)
        assertEquals("2026-01-10", time?.date)
        assertEquals("09:00", time?.start)
        assertEquals("11:00", time?.end)
        assertNull(CampusExamParser.parseExamTime("待通知"))
    }

    private fun extractPkcs1FromSpki(spki: ByteArray): ByteArray {
        var pos = 2
        if ((spki[1].toInt() and 0x80) != 0) pos += (spki[1].toInt() and 0x7F)
        // Skip AlgorithmIdentifier TLV
        val algLen = spki[pos + 1].toInt() and 0xFF
        pos += 2 + algLen
        // Enter BIT STRING
        pos += 1
        var bitLen = spki[pos++].toInt() and 0xFF
        if ((bitLen and 0x80) != 0) {
            val n = bitLen and 0x7F
            bitLen = 0
            repeat(n) { bitLen = (bitLen shl 8) or (spki[pos++].toInt() and 0xFF) }
        }
        // Skip unused-bits byte (0x00)
        return spki.copyOfRange(pos + 1, pos + bitLen)
    }
}
