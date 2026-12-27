package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceLink
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal object UtilitiesFixture {
    const val water = """{"id":"water","kind":"web","title":"水费查询","url":"https://example.invalid/water"}"""
    const val electricity = """{"id":"electricity","kind":"records","title":"电费查询","auth":"living",
        "parameters":[{"key":"room","label":"房间号"}],
        "request":{"url":"baseUrl + '/electricity'","headers":{"Authorization":"'Bearer ' + access"},
        "body":[["room","query['room']"]]},
        "check":"body['ok'] == true && body['items'] != null && len(filter(body['items'], fn(x) { pick(x, ['balance']) == '' })) == 0",
        "rows":"body['items']","rowTitle":"query['room']",
        "columns":[{"key":"balance","label":"余额（元）","expr":"str(row['balance'])"},
        {"key":"usage","label":"用电量（kWh）","expr":"str(row['usage'])"}]}"""
    fun services(url: String, capabilities: String = electricity) = """
        {"protocol_version":2,"id":"demo_room","version":"1.0.0",
         "authProfiles":{"living":{"mode":"independent","label":"生活服务账号",
          "fields":[{"key":"access","kind":"secret","label":"生活服务凭证"},
                    {"key":"baseUrl","kind":"url","label":"服务地址","default":"$url"}],
          "prepare":[{"request":{"url":"baseUrl + '/profile'","headers":{"Authorization":"'Bearer ' + access"}},
                      "check":"body['ok'] == true"}]}},
         "capabilities":[$capabilities]}
    """.trimIndent()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusUtilitiesTest {
    private val pack = CampusPackParser.parsePack(ClassroomFixture.standard, downloaded = true)

    @Test fun separateAndCombinedBillsUseOneEntryAndNoUntrustedIntents() {
        val url = "https://example.invalid"
        val split = UtilitiesFixture.services(url, UtilitiesFixture.water + "," + UtilitiesFixture.electricity)
        val extension = CampusPackParser.parseExtension(split, pack)
        assertNull(extension.classrooms)
        assertEquals(listOf("water", "electricity"), extension.utilities.map { it.id })
        val bill = UtilitiesFixture.services(url).replace("\"electricity\"", "\"utilities\"")
        assertEquals("utilities", CampusPackParser.parseExtension(bill, pack).utilities.single().id)
        val app = """{"id":"utilities","kind":"app","title":"账单","packageName":"org.example.app",
            "guide":"查看宿舍账单","appName":"校园","webTitle":"官网","webAlternative":"https://example.invalid/app"}"""
        val link = """{"protocol_version":2,"id":"demo_room","version":"1.0.0","capabilities":[$app]}"""
        val entry = CampusPackParser.parseExtension(link, pack).utilities.single() as CampusServiceLink
        assertEquals("org.example.app", entry.packageName)
        for (bad in listOf(
            split.replace("\"electricity\"", "\"utilities\""),
            split.replace("\"auth\":\"living\"", "\"auth\":\"missing\""),
            split.replace("https://example.invalid/water", "http://example.invalid/water"),
            split.replace("\"kind\":\"web\"", "\"kind\":\"web\",\"auth\":\"living\""),
            link.replace("/app\"", "/app?data=x\""),
            link.replace("\"guide\"", "\"intent\":\"X\",\"guide\""),
            link.replace("org.example.app", "org.example;action"),
        )) assertTrue(runCatching { CampusPackParser.parseExtension(bad, pack) }.isFailure)
    }

    @Test fun serviceIdentityIsIsolatedAndBalancePrecisionSurvives() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val url = server.url("").toString().trimEnd('/')
            val service = CampusPackParser.parseExtension(UtilitiesFixture.services(url), pack).query("electricity")
            val school = mapOf("baseUrl" to "https://school.invalid", "access" to "academic-only", "cookie" to "school-cookie")
            val fields = mapOf("access" to "living-only")
            val runtime = CampusPackRuntime()
            val query = mapOf("room" to " A101 ")
            assertTrue(runCatching { runtime.fetchServiceRecords(pack, school, service, query) }.isFailure)
            assertTrue(runCatching { runtime.fetchServiceRecords(pack, school, service, mapOf("room" to "  "), fields) }.isFailure)
            assertEquals(0, server.requestCount)
            suspend fun bill(items: String) = run {
                server.enqueue(MockResponse().setBody("""{"ok":true}"""))
                server.enqueue(MockResponse().setBody("""{"ok":true,"items":$items}"""))
                runtime.fetchServiceRecords(pack, school, service, query, fields)
            }
            val rows = bill("""[{"balance":0},{"balance":"8.20","usage":"2.00"},{"balance":"-0.50"}]""")
            assertEquals(listOf("0", "8.20", "-0.50"), rows.map { it.fields["balance"] })
            assertEquals("2.00", rows[1].fields["usage"])
            assertTrue(rows.all { it.title == "A101" })
            for (path in listOf("/profile", "/electricity?room=A101")) {
                val request = server.takeRequest()
                assertEquals(path, request.path)
                assertEquals("Bearer living-only", request.getHeader("Authorization"))
                assertNull(request.getHeader("Cookie"))
            }
            assertTrue(bill("[]").isEmpty())
            assertTrue(runCatching { bill("[{}]") }.isFailure)
        }
    }

    @Test fun rangeAndConditionalChoicesFollowTheDeclaredDependencies() {
        val source = UtilitiesFixture.services("https://example.invalid").replace(
            """{"key":"room","label":"房间号"}""",
            """{"key":"room","label":"房间号","widget":"dropdown","required":false,
             "options":[{"value":"A","label":"A","when":{"area":"1"}}]},
             {"key":"area","label":"校区","default":"1"},
             {"key":"months","widget":"range","label":"账期","min":-3,"max":5,"default":"-2--1"}""",
        )
        val service = CampusPackParser.parseExtension(source, pack).query("electricity")
        val before = service.defaults(java.time.LocalDate.of(2026, 9, 7)) + ("room" to "A")
        assertEquals("-2--1", service.query(before)["months"])
        val after = service.edit(before, "area", "2")
        assertEquals("", after["room"])
        assertTrue(runCatching { service.query(after + ("room" to "A")) }.isFailure)
        for (bad in listOf("-4-2", "3-1", "-1-6")) {
            assertTrue(runCatching { service.query(after + ("months" to bad)) }.isFailure)
        }
        assertTrue(runCatching { CampusPackParser.parseExtension(source.replace("\"max\":5", "\"max\":205"), pack) }.isFailure)
    }
}
