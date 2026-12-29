package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExpr
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExprEngine
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecordsSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Replay the upstream synthetic responses with the real pack expressions, without school requests. */
class CampusPackCasesTest {
    @Test fun replaySharedCases() {
        val path = System.getenv("CAMPUS_PACKS_DIR") ?: System.getenv("CAMPUS_PACK_FIXTURES")
        val root = File(path ?: "../tmp/campus-packs-fixture")
        val cases = root.resolve("cases")
        assumeTrue("No campus pack cases configured", path != null || cases.isDirectory)
        val files = cases.walkTopDown().filter { it.isFile && it.extension == "json" }.toList()
        assertTrue("Missing campus-packs/cases fixtures", files.isNotEmpty())
        val packs = CampusPackParser.parseCatalogue(root.resolve("index.json").readText(), downloaded = true)
            .packs.associateBy { it.id }
        val expressions = root.resolve("examples/expressions.json")
        if (expressions.isFile || packs.values.any { it.extension != null }) {
            val vectors = readObject(expressions)["cases"] as List<*>
            assertTrue(vectors.isNotEmpty())
            for (vector in vectors) {
                val item = vector as Map<*, *>
                val expr = item["expr"] as String
                @Suppress("UNCHECKED_CAST")
                val input = (item["input"] as? Map<String, Any?>).orEmpty()
                assertEquals(expr, item["expect"], CampusExprEngine().eval(CampusExpr.parse(expr), input))
            }
        }
        for (file in files) {
            val case = readObject(file)
            assertEquals(1L, case["format"])
            assertEquals(file.nameWithoutExtension, case["id"])
            val owner = file.parentFile.name
            val targets = if (owner == "_shared") case["packs"] as List<*> else listOf(owner)
            assertTrue(targets.isNotEmpty())
            for (id in targets) {
                require(id is String && CampusPackParser.isValidId(id))
                val label = "$id/${file.name}"
                try {
                    replay(root, packs.getValue(id), case, label)
                } catch (error: Exception) {
                    throw AssertionError(label, error)
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun readObject(file: File) =
        CampusHttpClient.decodeBodyAsValue(file.readBytes(), raw = false, Charsets.UTF_8) as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun replay(root: File, summary: CampusPackSummary, case: Map<String, Any?>, label: String) {
        val pack = CampusPackParser.parsePack(root.resolve(summary.path).readText(), downloaded = true)
        val id = case["capability"] as String
        val cap = when (case["package"]) {
            null, "standard" -> requireNotNull(pack.capability(id))
            "extension" -> {
                val ext = requireNotNull(summary.extension)
                CampusPackParser.parseExtension(root.resolve(ext.path).readText(), pack, ext).query(id).records
            }
            else -> error("Unknown fixture package")
        }
        val engine = CampusExprEngine(defs = pack.defs, captchaModels = pack.captchaModels.keys)
        val env = (case["input"] as Map<String, Any?>) + (case["context"] as? Map<String, Any?>).orEmpty()
        if (case["stage"] == "check") {
            val check = when (cap) {
                is CampusTimetableSpec -> cap.check
                is CampusRecordsSpec -> cap.check
            }
            assertEquals(label, case["expect"], engine.eval(requireNotNull(check), env))
            return
        }
        assertEquals(label, "rows", case["stage"])
        val rows = when {
            cap is CampusTimetableSpec && cap.days.isNotEmpty() -> {
                val body = env["body"] as Map<*, *>
                cap.days.flatMapIndexed { index, key ->
                    if (key !in body) emptyList() else (body[key] as List<*>).map { index + 1L to it }
                }
            }
            else -> {
                val expr = when (cap) {
                    is CampusTimetableSpec -> requireNotNull(cap.rows)
                    is CampusRecordsSpec -> cap.rows
                }
                val raw = engine.eval(expr, env)
                if (cap is CampusTimetableSpec && !cap.once && env["body"] == null && raw == null) {
                    emptyList()
                } else (raw as List<*>).map { null to it }
            }
        }
        val expected = case["expect"] as Map<*, *>
        val items = expected["items"] as List<*>
        assertEquals(label, expected["count"], rows.size.toLong())
        assertEquals(label, items.size, rows.size)
        rows.forEachIndexed { index, (day, row) ->
            val base = if (cap is CampusTimetableSpec && cap.once) env - "week" else env
            val scope = base + ("row" to row)
            fun eval(expr: CampusExpr) = engine.eval(expr, scope)
            val actual = when (cap) {
                is CampusTimetableSpec -> with(cap.row) {
                    mapOf(
                        "name" to eval(name), "code" to eval(code), "group" to eval(group),
                        "teacher" to eval(teacher), "room" to eval(room), "note" to eval(note),
                        "day" to (day ?: this.day?.let(::eval)), "sections" to eval(sections),
                        "weeks" to weeks?.let(::eval), "startTime" to startTime?.let(::eval),
                        "endTime" to endTime?.let(::eval),
                    )
                }
                is CampusRecordsSpec -> {
                    val fields = cap.columns.mapNotNull {
                        val value = CampusExprEngine.toText(eval(it.expr)).trim()
                        if (it.key.isNotEmpty() && value.isNotEmpty()) it.key to value else null
                    }.toMap()
                    mapOf("title" to CampusExprEngine.toText(eval(cap.rowTitle)).trim(), "fields" to fields)
                }
            }
            assertFields("$label[$index]", items[index] as Map<*, *>, actual)
        }
    }

    private fun assertFields(label: String, expected: Map<*, *>, actual: Map<*, *>) {
        for ((key, value) in expected) {
            assertTrue("$label lacks $key", key in actual)
            if (value is Map<*, *>) assertFields("$label.$key", value, actual[key] as Map<*, *>)
            else assertEquals("$label.$key", value, actual[key])
        }
    }
}
