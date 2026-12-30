package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

internal object ClassroomFixture {
    const val id = "demo_room"
    val standard = """
        {"protocol_version":2,"id":"demo_room","name":"示例大学","version":"1.0.0",
         "fields":[{"key":"baseUrl","kind":"url","required":false,"default":"https://campus.example"}],
         "prepare":[{"request":{"url":"baseUrl + '/prepare'"},"outputs":[["slots","body"]]}],
         "capabilities":[
         {"id":"timetable","kind":"timetable","once":true,"request":{"url":"baseUrl + '/t'"},
          "term":"'2026-1'","maxSections":"12","rows":"[]","timeSlots":"slots",
          "row":{"name":"''","code":"''","sections":"null","day":"1","weeks":"[]"}},
         {"id":"grades","kind":"records","request":{"url":"baseUrl + '/g'"},"rows":"[]","rowTitle":"''"}]}
    """.trimIndent()
    fun index(version: String?) = """
        {"protocol_version":2,"packs":[{"id":"demo_room","version":"1.0.0","path":"packs/demo_room/standard.json",
         "extension":${if (version == null) "null" else """{"version":"$version","path":"packs/demo_room/extension.json","capabilities":["classrooms"]}"""}}]}
    """.trimIndent()
    val extension = """
        {"protocol_version":2,"id":"demo_room","version":"1.0.0",
         "authProfiles":{"academic":{"mode":"standard"}},
         "capabilities":[{"id":"classrooms","kind":"records","auth":"academic","title":"空教室查询",
          "parameters":[{"key":"date","widget":"date","label":"日期"},
            {"key":"campus","label":"校区","widget":"dropdown","default":"1",
             "options":[{"value":"1","label":"北校区"},{"value":"2","label":"南校区"}]},
            {"key":"building","label":"教学楼","widget":"dropdown","required":false,
             "options":[{"value":"","label":"全部"}],"optionsSource":{"dependsOn":["campus"],
              "url":"baseUrl + '/buildings'","body":{"campus":"query['campus']"},"rows":"body"}},
            {"key":"floor","label":"楼层","widget":"dropdown","required":false,
             "options":[{"value":"","label":"全部"}],"optionsSource":{"dependsOn":["building"],
              "url":"baseUrl + '/floors'","body":{"building":"query['building']"},"rows":"body"}},
            {"key":"period","label":"时间","widget":"time","required":false}],
          "request":{"url":"baseUrl + '/rooms'","method":"POST","contentType":"application/json",
            "headers":{"token":"cookie"},"bodyJson":"{date: query['date'], page: page, periods: weekRanges(query['period'])}"},
          "pagination":{"size":1,"total":"body['total']","maxPages":3},"check":"body['ok'] == true",
          "rows":"body['rooms']","rowTitle":"row['name']","columns":[{"key":"capacity","expr":"str(row['size'])"}]}]}
    """.trimIndent()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusClassroomsTest {
    private val pack = CampusPackParser.parsePack(ClassroomFixture.standard, downloaded = true)
    private val service = CampusPackParser.parseExtension(ClassroomFixture.extension, pack).query("classrooms")
    private val today = LocalDate.of(2026, 12, 28)

    @Test fun extensionRefreshIsIndependentAndNeverInvalidatesTheStandardPack() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        var advertised: String? = null
        var content = "invalid"
        var standardFetches = 0
        val repo = CampusPackRepository(listOf("https://example.org")) { url, _ ->
            when {
                url.endsWith("/index.json") -> ClassroomFixture.index(advertised)
                url.endsWith("/demo_room/standard.json") -> { standardFetches++; ClassroomFixture.standard }
                url.endsWith("/demo_room/extension.json") -> content
                else -> error("Unexpected path")
            }.toByteArray()
        }
        try {
            val initial = repo.downloadPack(context, repo.refreshCatalogue(context).packs.single())
            repo.selectPack(context, pack.id)
            assertNull(repo.installedExtension(context, initial))
            advertised = "1.0.0"
            repo.updateInstalledPack(context, initial)
            assertNull(repo.installedExtension(context, initial))
            content = ClassroomFixture.extension
            repo.refreshCatalogue(context)
            assertEquals("1.0.0", repo.installedExtension(context, initial)?.version)
            advertised = "1.1.0"
            repo.refreshCatalogue(context)
            assertEquals("1.0.0", repo.installedExtension(context, initial)?.version)
            content = content.replace("1.0.0", "1.1.0")
            repo.refreshCatalogue(context)
            assertEquals("1.1.0", repo.installedExtension(context, initial)?.version)
            advertised = null
            repo.refreshCatalogue(context)
            assertNull(repo.installedExtension(context, initial))
            assertEquals(pack.id, repo.activePack(context)?.id)
            assertEquals(1, standardFetches)
        } finally {
            repo.uninstall(context, pack.id)
        }
    }

    @Test fun unsupportedIdentitiesAndRequestsNeverReceiveAcademicCredentials() {
        for (spec in listOf(
            ClassroomFixture.extension.replace("standard", "unspecified"),
            ClassroomFixture.extension.replace("\"auth\":\"academic\"", "\"auth\":\"unknown\""),
            ClassroomFixture.extension.replace("\"POST\"", "\"DELETE\""),
            ClassroomFixture.extension.replace("\"dependsOn\":[\"building\"]", "\"dependsOn\":[\"floor\"]"),
            ClassroomFixture.extension.replace("\"url\":\"baseUrl + '/buildings'\"", "\"method\":\"POST\",\"url\":\"baseUrl + '/buildings'\""),
        )) assertTrue(runCatching { CampusPackParser.parseExtension(spec, pack) }.isFailure)
        for (path in listOf("packs/other/standard.json", "packs/demo_room/../standard.json", "https://example.org/x")) {
            val invalid = ClassroomFixture.index(null).replace("packs/demo_room/standard.json", path)
            assertTrue(runCatching { CampusPackParser.parseCatalogue(invalid, downloaded = true) }.isFailure)
        }
        val invalid = ClassroomFixture.index("1.0.0").replace("demo_room/extension.json", "other/extension.json")
        assertNull(CampusPackParser.parseCatalogue(invalid, downloaded = true).packs.single().extension)
    }

    @Test fun dailyAvailabilityUsesOnePrepareAndNeverTreatsFailedOrUndeclaredPeriodsAsBusy() = runBlocking {
        MockWebServer().use { server ->
            val slots = """[{"number":1,"start":830,"end":915},{"number":2,"start":930,"end":1015},{"number":4,"start":1130,"end":1215}]"""
            server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                    if (request.path == "/prepare") return MockResponse().setBody(slots)
                    val json = request.body.readUtf8()
                    if (request.path != "/rooms" || !json.contains("2026-12-28")) return MockResponse().setResponseCode(400)
                    return when {
                        json.contains("\"periods\":[1]") -> MockResponse().setBody(
                            """{"ok":true,"total":1,"rooms":[{"name":"301","size":80}]}""")
                        json.contains("\"periods\":[2]") -> MockResponse().setBody("""{"ok":true,"total":0,"rooms":[]}""")
                        else -> MockResponse().setBody("""{"ok":false}""")
                    }
                }
            }
            server.start()
            val account = mapOf("baseUrl" to server.url("").toString().trimEnd('/'), "cookie" to "test-token")
            val found = CampusPackRuntime().fetchClassroomDay(pack, account, service, service.defaults(today), listOf(1, 2, 3, 4))
            assertEquals(setOf(1, 2), found.keys)
            assertEquals("301", found.getValue(1).single().title)
            assertTrue(found.getValue(2).isEmpty())
            assertEquals(4, server.requestCount)
        }
    }

    @Test fun classroomQueriesPrepareOptionsAndReturnOnlyCompletePages() = runBlocking {
        val runtime = CampusPackRuntime()
        MockWebServer().use { server ->
            server.start()
            fun respond(json: String) = server.enqueue(MockResponse().setBody(json))
            val account = mapOf("baseUrl" to server.url("").toString().trimEnd('/'), "cookie" to "test-token")
            val query = service.defaults(today) + mapOf("building" to "03", "floor" to "2", "period" to "1-2")
            val next = service.edit(query, "campus", "2")
            assertEquals("", next["building"])
            assertEquals("", next["floor"])
            val slots = """[{"number":1,"start":830,"end":915}]"""
            respond(slots)
            respond("""[{"value":"03","label":"3号楼"},{"value":"03","label":"重复"}]""")
            respond("""[{"value":"2","label":"2楼"}]""")
            val filters = runtime.serviceFilters(pack, account, service, query, setOf("building", "floor", "period"))
            assertEquals("08:30", filters.periods.single().start)
            assertEquals("03", filters.options.getValue("building").single().value)
            assertEquals("2楼", filters.options.getValue("floor").single().label)
            assertEquals("/prepare", server.takeRequest().path)
            assertEquals("/buildings?campus=1", server.takeRequest().path)
            assertEquals("/floors?building=03", server.takeRequest().path)
            val first = """{"ok":true,"total":2,"rooms":[{"name":"301","size":80}]}"""
            respond(slots)
            respond(first)
            respond(first.replace("301", "302"))
            val rooms = runtime.fetchServiceRecords(pack, account, service, query)
            assertEquals(listOf("301", "302"), rooms.map { it.title })
            assertEquals("80", rooms.first().fields["capacity"])
            assertEquals("/prepare", server.takeRequest().path)
            for (page in 1..2) {
                val request = server.takeRequest()
                assertEquals("test-token", request.getHeader("token"))
                val json = request.body.readUtf8()
                assertTrue(json.contains("\"periods\":[1,2]"))
                assertTrue(json.contains("\"page\":$page"))
                assertTrue(json.contains("\"date\":\"2026-12-28\""))
            }
            respond(slots)
            respond("""{"ok":true,"total":0,"rooms":[]}""")
            assertTrue(runtime.fetchServiceRecords(pack, account, service, query).isEmpty())
            respond(slots)
            respond(first)
            respond(first)
            assertTrue(runCatching { runtime.fetchServiceRecords(pack, account, service, query) }.exceptionOrNull() is IOException)
            respond(slots)
            val wrongOrigin = ClassroomFixture.extension.replace("baseUrl + '/rooms'", "'https://other.invalid/rooms'")
            val bad = CampusPackParser.parseExtension(wrongOrigin, pack).query("classrooms")
            val failure = runCatching { runtime.fetchServiceRecords(pack, account, bad, query) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            assertFalse(failure?.message.orEmpty().contains("test-token"))
        }
    }

    @Test fun failureDetailPreservesNonAuthErrorMessagesAndHidesExpiredRawText() {
        assertEquals(
            "空教室查询失败：登录状态可能已失效，请稍后重试",
            com.xiaomanjun.sleepdownschedule.feature.campus.ui.resolveCampusQueryFailureDetail(
                IOException("空教室查询失败：登录状态可能已失效，请稍后重试"),
                expired = false,
            ),
        )
        assertNull(
            com.xiaomanjun.sleepdownschedule.feature.campus.ui.resolveCampusQueryFailureDetail(
                IOException("raw"),
                expired = true,
            ),
        )
        assertNull(
            com.xiaomanjun.sleepdownschedule.feature.campus.ui.resolveCampusQueryFailureDetail(
                IOException("   "),
                expired = false,
            ),
        )
    }

    @Test fun ahmuClassroomPaginationFetchesAllPagesAndExposesServerCheckFailure() = runBlocking {
        val standardFile = java.io.File("../tmp/mcp-campus-contract/packs/ahmu/standard.json")
            .takeIf { it.isFile } ?: java.io.File("tmp/mcp-campus-contract/packs/ahmu/standard.json")
        val extensionFile = java.io.File("../tmp/mcp-campus-contract/packs/ahmu/extension.json")
            .takeIf { it.isFile } ?: java.io.File("tmp/mcp-campus-contract/packs/ahmu/extension.json")
        org.junit.Assume.assumeTrue(standardFile.isFile && extensionFile.isFile)
        val ahmu = CampusPackParser.parsePack(standardFile.readText(), downloaded = true)
        val ahmuRooms = CampusPackParser.parseExtension(extensionFile.readText(), ahmu).query("classrooms")
        val requested = java.util.Collections.synchronizedList(mutableListOf<String>())
        MockWebServer().use { server ->
            server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    requested += path
                    return when {
                        path.contains("courseTableForStd.action") -> MockResponse().setBody(
                            """<script>addInput(form, "ids", "1001"); semesterCalendar({value:"42"});</script><select id="semesterBar1Semester"></select>"""
                        )
                        path.contains("dataQuery.action") -> MockResponse().setBody(
                            """[{id:42,schoolYear:"2026-2027",name:"1"}]"""
                        )
                        path.contains("schoolCalendar!search.action") -> MockResponse().setBody(
                            """<table><tr><td>开始/结束日期：</td><td>2026-09-01(18)</td></tr></table>"""
                        )
                        path.contains("free!search.action") -> {
                            val body = request.body.readUtf8()
                            val page = Regex("""pageNo=(\d+)""").find(body)?.groupValues?.get(1)?.toInt() ?: 1
                            val rows = if (page == 1) (1..200).joinToString("") {
                                "<tr><td>$it</td><td>A$it</td><td>知源楼</td><td>新医科中心</td><td>多媒体</td><td>60</td></tr>"
                            } else (201..278).joinToString("") {
                                "<tr><td>$it</td><td>A$it</td><td>知源楼</td><td>新医科中心</td><td>多媒体</td><td>60</td></tr>"
                            }
                            MockResponse().setBody(
                                """<table class="gridtable"><thead><tr><th>序号</th><th>名称</th><th>教学楼</th><th>校区</th><th>教室设备配置</th><th>容量</th></tr></thead><tbody>$rows</tbody></table><script>page_grid1.pageInfo($page,200,278);</script>"""
                            )
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            server.start()
            val creds = mapOf(
                "baseUrl" to "${server.url("/eams/login.action")}",
                "cookie" to "JSESSIONID=mock",
            )
            val rooms = CampusPackRuntime().fetchServiceRecords(ahmu, creds, ahmuRooms, ahmuRooms.defaults(today))
            assertEquals(278, rooms.size)
            assertEquals(5, requested.size)
            assertEquals(3, requested.count { !it.contains("free!search.action") })
            assertEquals(2, requested.count { it.contains("free!search.action") })
        }
        MockWebServer().use { server ->
            server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    return when {
                        path.contains("courseTableForStd.action") -> MockResponse().setBody(
                            """<script>addInput(form, "ids", "1001"); semesterCalendar({value:"42"});</script><select id="semesterBar1Semester"></select>"""
                        )
                        path.contains("dataQuery.action") -> MockResponse().setBody(
                            """[{id:42,schoolYear:"2026-2027",name:"1"}]"""
                        )
                        path.contains("schoolCalendar!search.action") -> MockResponse().setBody(
                            """<table><tr><td>开始/结束日期：</td><td>2026-09-01(18)</td></tr></table>"""
                        )
                        path.contains("free!search.action") -> MockResponse().setBody(
                            """<html><body>请不要过快点击</body></html>"""
                        )
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            server.start()
            val creds = mapOf(
                "baseUrl" to "${server.url("/eams/login.action")}",
                "cookie" to "JSESSIONID=mock",
            )
            val failure = runCatching {
                CampusPackRuntime().fetchServiceRecords(ahmu, creds, ahmuRooms, ahmuRooms.defaults(today))
            }.exceptionOrNull()
            assertTrue(failure is IOException)
            assertEquals("空教室查询失败：登录状态可能已失效，请稍后重试", failure?.message)
        }
    }
}
