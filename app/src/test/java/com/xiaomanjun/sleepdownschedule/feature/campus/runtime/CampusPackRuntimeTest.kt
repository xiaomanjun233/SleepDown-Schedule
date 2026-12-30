package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.browserEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.campusPortalCookies
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.nio.charset.Charset
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusPackRuntimeTest {
    private lateinit var server: MockWebServer
    private val originalEncryptor = CampusCredentialStore.encryptor
    private val originalDecryptor = CampusCredentialStore.decryptor

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        server.shutdown()
        CampusCredentialStore.encryptor = originalEncryptor
        CampusCredentialStore.decryptor = originalDecryptor
    }

    @Test fun webSessionRenewalNeverRestoresAnOldAccountOrCrossesAuthModes() {
        val context = RuntimeEnvironment.getApplication()
        CampusCredentialStore.encryptor = { Base64.getEncoder().encodeToString(it.toByteArray()) }
        CampusCredentialStore.decryptor = { String(Base64.getDecoder().decode(it)) }
        val baseUrl = "https://jw.test.edu.cn/teaching/"
        val pack = CampusPackParser.parsePack("""
            {"protocol_version":2,"id":"web_test","version":"1.0.0",
              "fields":[{"key":"baseUrl","kind":"url","default":"$baseUrl"},{"key":"cookie","kind":"secret"}],
              "webLogin":{"entry":"https://sso.test.edu.cn/","guide":"进入教务系统"},
              "prepare":[{"request":{"url":"baseUrl"},"check":"body['ok']"}],
              "capabilities":[{"kind":"records","id":"extra","request":{"url":"baseUrl"},
                "rows":"body","rowTitle":"row['title']","columns":[{"expr":"row['value']"}]}]}
        """)
        val values = mapOf("cookie" to "sid=initial", "baseUrl" to baseUrl)
        CampusCredentialStore.saveVerifiedWeb(context, pack, values)
        val before = CampusCredentialStore.load(context, pack.id)
        CampusCredentialStore.renewWeb(context, pack, before, "sid=rotated")
        val renewed = CampusCredentialStore.load(context, pack.id)
        assertTrue(CampusCredentialStore.sameAccount(pack, before, renewed))
        assertEquals("sid=rotated", renewed["cookie"])
        assertTrue(!CampusCredentialStore.isConfigured(pack.copy(webLogin = null), renewed))
        CampusCredentialStore.saveVerifiedWeb(context, pack, values)
        CampusCredentialStore.renewWeb(context, pack, before, "sid=late")
        val rebound = CampusCredentialStore.load(context, pack.id)
        assertTrue(!CampusCredentialStore.sameAccount(pack, before, rebound))
        assertEquals("sid=initial", rebound["cookie"])
        CampusCredentialStore.clear(context, pack.id)
        CampusCredentialStore.renewWeb(context, pack, rebound, "sid=late")
        assertTrue(CampusCredentialStore.load(context, pack.id).isEmpty())
    }

    @Test fun cookiePackRunsOrderedPreparationAndRejectsIncompleteWeeks() = runBlocking {
        val pack = CampusPackParser.parsePack(
            """
            {
              "protocol_version":2,"id":"portal","version":"1",
              "fields":[{"key":"baseUrl","kind":"url","default":"https://portal.example.edu"},
                        {"key":"session","label":"Cookie","kind":"secret"}],
              "prepare":[{"request":{"url":"baseUrl + '/periods'","headers":{"Cookie":"session"}},
                          "outputs":[["slots","body['periods']"],["count","len(slots)"]]}],
              "capabilities":[{"kind":"timetable","id":"timetable","probe":false,
                "request":{"url":"baseUrl + '/week'","headers":{"Cookie":"session"},"body":[["id","str(week)"]]},
                "weekNumber":"body['week']","totalWeeks":"2","term":"body['term']","maxSections":"count",
                "rows":"body['rows']","row":{"name":"row['name']","day":"1","code":"''","sections":"[1,2]"}}]
            }
            """.trimIndent()
        )
        assertEquals("https://portal.example.edu", pack.browserEntry(emptyMap()))
        assertEquals("https://new.example.edu/path", pack.browserEntry(mapOf("baseUrl" to "new.example.edu/path")))
        val creds = mapOf("baseUrl" to server.url("").toString().trimEnd('/'), "session" to "portal=mock")
        val runtime = CampusPackRuntime()
        fun enqueue(second: Int) {
            server.enqueue(MockResponse().addHeader("Set-Cookie", "site=en; Path=/").setBody("""{"periods":[1,2]}"""))
            for (week in listOf(1, second)) {
                server.enqueue(MockResponse().setBody("""{"term":"a","week":$week,"rows":[{"name":"Math"}]}"""))
            }
        }
        enqueue(2)
        assertEquals(listOf(1, 2), runtime.fetchTimetable(pack, creds).courses.single().weeks)
        for (path in listOf("/periods", "/week?id=1", "/week?id=2")) {
            val request = server.takeRequest()
            assertEquals(path, request.path)
            assertEquals("portal=mock", request.getHeader("Cookie"))
        }
        enqueue(1)
        val failure = runCatching { runtime.fetchTimetable(pack, creds) }.exceptionOrNull()
        assertTrue(failure is IOException)
    }

    @Test fun upstreamPortalAndRoomRequestsMatchTheInstalledCatalogue() = runBlocking {
        val root = System.getenv("CAMPUS_PACKS_DIR") ?: System.getenv("CAMPUS_PACK_FIXTURES")
        val directory = java.io.File(root ?: "../tmp/campus-packs-fixture")
        val index = directory.resolve("index.json")
        org.junit.Assume.assumeTrue(root != null || index.isFile)
        val summary = CampusPackParser.parseCatalogue(index.readText(), downloaded = true).packs.single { it.id == "swu" }
        val file = directory.resolve(summary.path)
        val pack = CampusPackParser.parsePack(file.readText())
        assertEquals("https://ywtb.swu.edu.cn", pack.browserEntry(emptyMap())?.trimEnd('/'))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val content = when (request.requestUrl?.encodedPath) {
                    "/new-light-app/basic/academicSemesterList" -> """{"list":[{"code":"T","label":"T","isCurrent":"YES"}]}"""
                    "/new-light-app/basic/weekInfo" -> """{"totalWeeks":1,"startDate":"2026-09-07"}"""
                    "/new-light-app/basic/periodList" -> """{"list":[{"periodNo":1,"startTime":"08:00","endTime":"08:45"},{"periodNo":2,"startTime":"08:55","endTime":"09:40"}]}"""
                    "/new-light-app/schedule/query" -> """{"academicSemesterCode":"T","weekNo":1,"list":[{"courseName":"Math","dayOfWeek":1,"startPeriod":1,"endPeriod":2,"teacherName":"Teacher","courseSelectCode":"abc","classroomName":"A","teachingClassName":"B"}]}"""
                    "/new-light-app/room/buildingList" -> """[{"value":"08","label":"08教"}]"""
                    "/new-light-app/room/floorList" -> """[{"value":"3楼","label":"3楼"}]"""
                    "/new-light-app/room/emptyRoomPageList" -> """{"list":[{"roomName":"08-0301","capacity":80}],"total":1}"""
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setBody("""{"code":"40001","content":$content}""")
            }
        }
        val creds = mapOf("baseUrl" to server.url("").toString().trimEnd('/'), "cookie" to "mock=ok", "semester" to "")
        val result = CampusPackRuntime().fetchTimetable(pack, creds)
        assertEquals(2, result.timeSlots.size)
        assertEquals(listOf(1), result.courses.single().weeks)
        assertEquals(4, server.requestCount)
        repeat(4) { index ->
            val request = server.takeRequest()
            assertEquals("mock=ok", request.getHeader("Cookie"))
            if (index == 3) assertEquals("/new-light-app/schedule/query?academicSemesterCode=T&weekNo=1", request.path)
        }
        if (summary.extension != null) {
            val extension = requireNotNull(summary.extension)
            val service = CampusPackParser.parseExtension(directory.resolve(extension.path).readText(), pack, extension).query("classrooms")
            val date = java.time.LocalDate.of(2026, 9, 7)
            val input = service.defaults(date) + mapOf("building" to "08", "floor" to "3楼", "period" to "1-2")
            val runtime = CampusPackRuntime()
            val options = runtime.serviceFilters(pack, creds, service, input, setOf("building", "floor", "period"))
            assertEquals("08", options.options.getValue("building").single().value)
            assertEquals("3楼", options.options.getValue("floor").single().value)
            assertEquals(2, options.periods.size)
            val room = runtime.fetchServiceRecords(pack, creds, service, input).single()
            assertEquals("08-0301", room.title)
            assertEquals("80", room.fields["capacity"])
            val requests = List(9) { requireNotNull(server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)) }
            assertTrue(requests.all { it.getHeader("Cookie") == "mock=ok" })
            assertEquals("/new-light-app/room/buildingList?campusCode=1", requests[3].path)
            assertEquals("/new-light-app/room/floorList?campusCode=1&buildingCode=08", requests[4].path)
            val json = requests.last().body.readUtf8()
            assertTrue(json.contains("\"periodNos\":[1,2]"))
            assertTrue(json.contains("\"floorNo\":\"3\""))
            assertTrue(json.contains("\"buildingCodes\":[\"08\"]"))
        }
        verifyQiangzhiAndLivingExample(directory)
    }

    private suspend fun verifyQiangzhiAndLivingExample(directory: java.io.File) {
        val catalogue = CampusPackParser.parseCatalogue(directory.resolve("index.json").readText(), downloaded = true)
        val summary = catalogue.packs.single { it.id == "qiangzhi" }
        val pack = CampusPackParser.parsePack(directory.resolve(summary.path).readText())
        val extension = summary.extension
        val service = if (extension == null) {
            requireNotNull(CampusPackRepository.shared.availableServices(RuntimeEnvironment.getApplication(), pack)).query("classrooms")
        } else CampusPackParser.parseExtension(directory.resolve(extension.path).readText(), pack, extension).query("classrooms")
        val account = mapOf("baseUrl" to server.url("/qz/").toString(), "xh" to "demo", "pwd" to "mock")
        server.dispatcher = okhttp3.mockwebserver.QueueDispatcher()
        server.enqueue(MockResponse().setBody("""{"token":"test"}"""))
        server.enqueue(MockResponse().setBody("""{"xnxqh":"T","zc":1}"""))
        server.enqueue(MockResponse().setBody("""{"jsmc":"A201","jzwmc":"A","zws":60}"""))
        val input = service.defaults(java.time.LocalDate.of(2026, 9, 7))
        val runtime = CampusPackRuntime(todayProvider = { java.time.LocalDate.of(2026, 9, 1) })
        val room = runtime.fetchServiceRecords(pack, account, service, input).single()
        assertEquals("A201", room.title)
        assertEquals("60", room.fields["capacity"])
        val requests = List(3) { requireNotNull(server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)) }
        assertEquals(listOf("authUser", "getCurrentTime", "getKxJscx"), requests.map { it.requestUrl?.queryParameter("method") })
        assertEquals("test", requests.last().getHeader("token"))
        assertEquals(if (extension == null) "2026-09-01" else "2026-09-07", requests.last().requestUrl?.queryParameter("time"))
        assertEquals("allday", requests.last().requestUrl?.queryParameter("idleTime"))
        if (extension == null) {
            assertTrue(service.parameters.isEmpty())
            suspend fun rooms(body: String): List<com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord> {
                server.enqueue(MockResponse().setBody("""{"token":"test"}"""))
                server.enqueue(MockResponse().setBody("""{"xnxqh":"T","zc":1}"""))
                server.enqueue(MockResponse().setBody(body))
                return runtime.fetchServiceRecords(pack, account, service, emptyMap())
            }
            assertTrue(rooms("[]").isEmpty())
            assertTrue(runCatching { rooms("""{"msg":"failed"}""") }.exceptionOrNull() is IOException)
            return
        }
        assertEquals(null, CampusPackParser.legacyClassrooms(pack))

        val sample = directory.resolve("examples/example_u/extension.json").readText()
        val demo = CampusPackParser.parseExtension(sample, pack.copy(id = "example_u"))
        assertEquals(null, demo.query("classrooms").auth.independent)
        val bill = demo.query("electricity")
        assertEquals(listOf("access"), requireNotNull(bill.auth.independent).fields.map { it.key })
        assertEquals(mapOf("room" to "A101"), bill.query(mapOf("room" to " A101 ")))
    }

    @Test fun manualRedirectSessionReuseExpiryAndFallbackWorkEndToEnd() = runBlocking {
        val loginCalls = AtomicInteger(0)
        val expiredOnce = AtomicInteger(0)
        val baseUrl = server.url("").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/login") -> {
                        loginCalls.incrementAndGet()
                        MockResponse()
                            .setResponseCode(302)
                            .addHeader("Set-Cookie", "SSO=hop1; Path=/")
                            .addHeader("Location", "/sso-finish")
                    }
                    path.startsWith("/sso-finish") -> {
                        val cookie = request.getHeader("Cookie").orEmpty()
                        if ("SSO=hop1" !in cookie) {
                            MockResponse().setResponseCode(403).setBody("""{"ok":false,"msg":"missing hop cookie"}""")
                        } else {
                            MockResponse()
                                .addHeader("Set-Cookie", "SESSION=ok1; Path=/")
                                .setBody("""{"ok":true,"token":"tok1"}""")
                        }
                    }
                    path.startsWith("/timetable?term=2026-2") -> {
                        MockResponse().setBody("""{"term":"2026-2","rows":[]}""")
                    }
                    path.startsWith("/timetable?term=2026-1") -> {
                        if (expiredOnce.incrementAndGet() == 1) {
                            MockResponse().setResponseCode(401).setBody("expired")
                        } else {
                            MockResponse().setBody(
                                """{"term":"2026-1","rows":[{"name":"高等数学","day":1,"sec":"1-2","weeks":"1-4"},{"name":"高等数学","day":1,"sec":"3-4","weeks":"1-4"}]}"""
                            )
                        }
                    }
                    path.startsWith("/grades?page=1") -> {
                        val gbk = """{"total":2,"rows":[{"title":"线代","score":"90","credit":"3"}]}"""
                            .toByteArray(Charset.forName("GB18030"))
                        MockResponse()
                            .addHeader("Content-Type", "application/json; charset=gbk")
                            .setBody(okio.Buffer().write(gbk))
                    }
                    path.startsWith("/grades?page=2") -> {
                        MockResponse().setBody("""{"total":2,"rows":[{"title":"高数","score":"85","credit":"4"}]}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val packJson = """
            {
              "protocol_version": 2,
              "id": "mock_school",
              "name": "模拟大学",
              "version": "1.0.0",
              "defs": {"term": "'2026-2'"},
              "fields": [
                {"key": "username", "label": "学号", "kind": "text"},
                {"key": "password", "label": "密码", "kind": "secret"},
                {"key": "baseUrl", "label": "地址", "kind": "url"}
              ],
              "login": {
                "attempts": 2,
                "steps": [
                  {
                    "request": {
                      "method": "POST",
                      "url": "baseUrl + '/login'",
                      "manualRedirect": true,
                      "body": [["u", "username"], ["p", "password"]]
                    },
                    "outputs": [["token", "str(body['token'])"]]
                  }
                ],
                "success": "body['ok'] == true",
                "stop": "contains(str(body['msg']), '密码错误')"
              },
              "capabilities": [
                {
                  "id": "timetable",
                  "kind": "timetable",
                  "once": true,
                  "mergeAdjacent": true,
                  "request": {
                    "method": "GET",
                    "url": "baseUrl + '/timetable?term=' + term",
                    "headers": {"X-Token": "token"}
                  },
                  "term": "str(body['term'])",
                  "maxSections": "14",
                  "rows": "body['rows']",
                  "row": {
                    "name": "str(row['name'])",
                    "code": "''",
                    "teacher": "''",
                    "room": "''",
                    "sections": "sections('', row['sec'])",
                    "day": "int(row['day'])",
                    "weeks": "weekRanges(row['weeks'])"
                  },
                  "fallback": {
                    "candidates": "[{'term':'2026-1'}]",
                    "maxTries": 2
                  }
                },
                {
                  "id": "grades",
                  "kind": "records",
                  "request": {
                    "method": "GET",
                    "url": "baseUrl + '/grades?page=' + str(page)"
                  },
                  "rows": "body['rows']",
                  "rowTitle": "str(row['title'])",
                  "columns": [
                    {"label": "成绩", "expr": "str(row['score'])", "key": "score"},
                    {"label": "学分", "expr": "str(row['credit'])", "key": "credits"}
                  ],
                  "pagination": {"size": 1, "total": "int(body['total'])", "maxPages": 4}
                }
              ]
            }
        """.trimIndent()
        val pack = CampusPackParser.parsePack(packJson)
        val cache = CampusSessionCache()
        val runtime = CampusPackRuntime(sessionCache = cache)
        val creds = mapOf("username" to "2026001", "password" to "pw ", "baseUrl" to baseUrl)

        // First call logs in, tries 2026-2 (empty), falls back to 2026-1, hits 401 once, re-logs in, merges 1-2 & 3-4 into 1-4.
        val tt = runtime.fetchTimetable(pack, creds)
        assertEquals("2026-1", tt.term)
        assertEquals(1, tt.courses.size)
        assertEquals(1, tt.courses.single().startSection)
        assertEquals(4, tt.courses.single().endSection)
        assertEquals(2, loginCalls.get())

        // Subsequent records call reuses the cached session (loginCalls stays 2), paginates 2 pages, and decodes GBK.
        val grades = runtime.fetchRecords(pack, creds, pack.recordsCapability("grades")!!)
        assertEquals(2, grades.size)
        assertEquals("线代", grades[0].title)
        assertEquals("高数", grades[1].title)
        assertEquals(2, loginCalls.get())
        runtime.fetchRecords(pack.copy(version = "1.0.1"), creds, pack.recordsCapability("grades")!!)
        assertEquals(3, loginCalls.get())
    }

    @Test fun loginStopAbortsImmediatelyWithoutRetrying() = runBlocking {
        val attempts = AtomicInteger(0)
        val baseUrl = server.url("").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                attempts.incrementAndGet()
                return MockResponse().setBody("""{"ok":false,"msg":"密码错误，请检查"}""")
            }
        }
        val pack = CampusPackParser.parsePack(
            """
            {
              "protocol_version": 2,
              "id": "stop_test",
              "name": "Stop",
              "version": "1.0.0",
              "login": {
                "attempts": 5,
                "steps": [{"request": {"method": "POST", "url": "'$baseUrl/auth'", "body": [["a", "'1'"]]}}],
                "success": "body['ok'] == true",
                "message": "str(body['msg'])",
                "stop": "contains(str(body['msg']), '密码错误')"
              },
              "capabilities": [{
                "id": "timetable", "kind": "timetable", "once": true,
                "request": {"url": "'$baseUrl/tt'"},
                "term": "'t'", "maxSections": "12", "rows": "[]",
                "row": {"name": "''", "code": "''", "sections": "null", "day": "1", "weeks": "[]"}
              }]
            }
            """.trimIndent()
        )
        val runtime = CampusPackRuntime(sessionCache = CampusSessionCache())
        val error = runCatching { runtime.testLogin(pack, emptyMap()) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(1, attempts.get())
    }

    @Test fun repositoryFallsBackOnlineAndCredentialStoreKeepsSecret() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        CampusCredentialStore.encryptor = { Base64.getEncoder().encodeToString(it.toByteArray(Charsets.UTF_8)) }
        CampusCredentialStore.decryptor = { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }

        val indexJson = """
            {"protocol_version":2,"packs":[{"id":"demo_pack","name":"Demo","version":"1.0.0","path":"packs/demo_pack.json"}]}
        """.trimIndent()
        val packJson = """
            {
              "protocol_version": 2, "id": "demo_pack", "name": "Demo", "version": "1.0.0",
              "fields": [
                {"key": "user", "label": "学号", "kind": "text"},
                {"key": "cookie", "label": "Cookie", "kind": "secret"},
                {"key": "baseUrl", "label": "地址", "kind": "url", "default": "https://jw.example.edu.cn"}
              ],
              "capabilities": [{
                "id": "timetable", "kind": "timetable", "once": true,
                "request": {"url": "baseUrl + '/t'"},
                "term": "'2026-1'", "maxSections": "12", "rows": "[]",
                "row": {"name": "''", "code": "''", "sections": "null", "day": "1", "weeks": "[]"}
              }]
            }
        """.trimIndent()
        val called = mutableListOf<String>()
        val repo = CampusPackRepository(
            remotesOverride = listOf("https://bad.example/campus-packs", "https://good.example/campus-packs"),
            downloader = { url, _ ->
                called.add(url)
                if (url.startsWith("https://bad.example")) throw IOException("timeout")
                if (url.endsWith("index.json")) indexJson.toByteArray(Charsets.UTF_8)
                else packJson.toByteArray(Charsets.UTF_8)
            },
        )
        val cat = repo.refreshCatalogue(context)
        assertEquals(1, cat.packs.size)
        val pack = repo.downloadPack(context, cat.packs.single())
        assertEquals("demo_pack", pack.id)
        // Second fetch remembers lastGoodBase so it hits good.example first.
        repo.refreshCatalogue(context)
        assertTrue(called.last().startsWith("https://good.example"))

        val saved = CampusCredentialStore.resolve(pack, emptyMap(), mapOf("user" to "u1", "cookie" to " sid=abc "))
        CampusCredentialStore.save(context, pack.id, saved)
        val loaded = CampusCredentialStore.load(context, pack.id)
        assertEquals(" sid=abc ", loaded["cookie"])
        val decode = CampusCredentialStore.decryptor
        CampusCredentialStore.decryptor = { null }
        assertTrue(CampusCredentialStore.hasUnreadableCredentials(context, pack.id))
        CampusCredentialStore.decryptor = decode
        assertEquals(loaded, CampusCredentialStore.load(context, pack.id))
        val updated = CampusCredentialStore.resolve(pack, loaded, mapOf("user" to "u2", "cookie" to ""))
        assertEquals(" sid=abc ", updated["cookie"])
        val moved = mapOf("user" to "u1", "baseUrl" to "https://new.example.edu", "cookie" to "")
        assertTrue(runCatching { CampusCredentialStore.resolve(pack, loaded, moved) }.isFailure)
        val entered = moved + ("cookie" to " new=1 ")
        assertEquals(" new=1 ", CampusCredentialStore.resolve(pack, loaded, entered)["cookie"])

        // Downloading a pack must not activate it until selected; signing out clears credentials
        // and active selection while keeping the downloaded pack cached locally.
        assertEquals(null, repo.activePack(context))
        repo.selectPack(context, pack.id)
        assertEquals("demo_pack", repo.activePack(context)?.id)
        repo.signOut(context, pack.id)
        assertEquals(null, repo.activePack(context))
        assertTrue(CampusCredentialStore.load(context, pack.id).isEmpty())
        assertTrue(!CampusCredentialStore.hasUnreadableCredentials(context, pack.id))
        assertEquals("demo_pack", repo.installedPack(context, pack.id)?.id)

        repo.uninstall(context, pack.id)
        assertEquals(null, repo.installedPack(context, pack.id))
        assertTrue(CampusCredentialStore.load(context, pack.id).isEmpty())
    }

    @Test fun portalCookieMergeIsolatesSsoAndUsesTheCurrentPath() {
        val mergedSameHost = campusPortalCookies(
            entry = "https://ywtb.swu.edu.cn",
            page = "https://ywtb.swu.edu.cn/new-light-app/schedule",
        ) { url ->
            when {
                url.endsWith("/schedule") -> "JSESSIONID=subpath; route=light"
                else -> "JSESSIONID=root; portal=ok"
            }
        }
        assertEquals("JSESSIONID=subpath; portal=ok; route=light", mergedSameHost)

        val isolatedCrossHost = campusPortalCookies(
            entry = "https://ywtb.swu.edu.cn",
            page = "https://ids.swu.edu.cn/authserver/login",
        ) { url ->
            if ("ids.swu.edu.cn" in url) "CASTGC=secret-sso" else "portal=ok"
        }
        assertEquals("portal=ok", isolatedCrossHost)
    }

    @Test fun optionalCourseClocksAndExplicitCreditsDoneWorkForCqwuStyleData() = runBlocking {
        val pack = CampusPackParser.parsePack(
            """
            {
              "protocol_version":2,"id":"cqwu_demo","version":"1.0.0",
              "fields":[{"key":"baseUrl","kind":"url","default":"https://example.edu"}],
              "capabilities":[
                {
                  "kind":"timetable","id":"timetable","once":true,"probe":false,"mergeAdjacent":true,
                  "request":{"url":"baseUrl + '/tt'"},
                  "term":"'2026-2027-1'","totalWeeks":"20","maxSections":"12",
                  "timeSlots":"['8:20-9:05','9:15-10:00']",
                  "rows":"body['rows']",
                  "row":{
                    "name":"row['name']","code":"row['code']","room":"row['room']",
                    "day":"row['day']","sections":"[row['s'],row['e']]","weeks":"row['w']",
                    "startTime":"row['st']","endTime":"row['et']"
                  }
                },
                {
                  "kind":"records","id":"credits","request":{"url":"baseUrl + '/cr'"},
                  "rows":"body['rows']","rowTitle":"row['title']",
                  "columns":[
                    {"key":"group","label":"分组","expr":"'毕业学分要求'"},
                    {"key":"required","label":"要求学分","expr":"row['req']"},
                    {"key":"done","label":"已修学分","expr":"row['done']"}
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val baseUrl = server.url("").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/tt" -> MockResponse().setBody(
                    """{"rows":[
                      {"name":"食品生物技术","code":"1","room":"XS-1509","day":5,"s":3,"e":4,"w":[12,14],"st":"10:20","et":"12:00"},
                      {"name":"食品生物技术","code":"1","room":"XS-1509","day":5,"s":4,"e":4,"w":[12,14],"st":"12:10","et":"12:55"},
                      {"name":"食品分析","code":"2","room":"XS-1317","day":5,"s":5,"e":8,"w":[9],"st":"14:30","et":"17:30"}
                    ]}"""
                )
                "/cr" -> MockResponse().setBody("""{"rows":[{"title":"2024级主修培养方案","req":"171","done":"98"}]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val runtime = CampusPackRuntime()
        val result = runtime.fetchTimetable(pack, mapOf("baseUrl" to baseUrl))
        assertEquals("08:20", result.timeSlots[0].start)
        assertEquals("09:05", result.timeSlots[0].end)
        assertEquals(3, result.courses.size)
        val lunch = result.courses.single { it.startSection == 4 && it.endSection == 4 }
        assertEquals("12:10", lunch.startTime)
        assertEquals("12:55", lunch.endTime)
        val lab = result.courses.single { it.name == "食品分析" }
        assertEquals("14:30", lab.startTime)
        assertEquals("17:30", lab.endTime)

        val draft = campusTimetableToImportDraft(
            com.xiaomanjun.sleepdownschedule.model.AppState(
                config = com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity(
                    id = 1,
                    totalWeeks = 20,
                    currentWeek = 1,
                    notificationLeadMinutes = 15,
                ),
                periods = emptyList(),
                courses = emptyList(),
            ),
            result,
        )
        assertEquals("12:10", draft.courses.single { it.periods == listOf(4) }.customStartTime)
        assertEquals("12:55", draft.courses.single { it.periods == listOf(4) }.customEndTime)

        val creditRecs = runtime.fetchRecords(pack, mapOf("baseUrl" to baseUrl), pack.recordsCapability("credits")!!)
        val gradeRecs = listOf(
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                title = "高数",
                fields = mapOf("score" to "85", "credits" to "4", "type" to "公共必修"),
            )
        )
        val progress = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator.requirements(creditRecs, gradeRecs)
        assertEquals(171.0, progress.single().required, 1e-6)
        assertEquals(98.0, progress.single().earned, 1e-6)
    }

    @Test fun captchaEngineSupportsLinearAndCnnFloat16Models() {
        // Class 0 ('A'): bias=0, pixels=0; Class 1 ('B'): bias=10, pixels=0
        val f32 = floatArrayOf(0f, 0f, 0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f)
        // Test linear_char float32
        val b32 = java.nio.ByteBuffer.allocate(f32.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        f32.forEach { b32.putFloat(it) }
        val linear = com.xiaomanjun.sleepdownschedule.domain.campus.CampusLinearCaptchaModelSpec(
            name = "lin",
            alphabet = "AB",
            charCount = 2,
            weightsDtype = "float32",
            weightsByteSize = f32.size * 4,
            preprocess = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaPreprocess(
                invert = true, autoContrast = true, otsu = true
            ),
            marginX = 0,
            pad = 0,
            top = 0,
            bottom = 0,
            weightsBase64 = Base64.getEncoder().encodeToString(b32.array()),
        )
        val pixels = IntArray(4 * 2) { 0xFFFFFFFF.toInt() }
        assertEquals("BB", CampusCaptchaEngine.solvePixels(linear, pixels, 4, 2))

        // Negative linear_char window params must be rejected at parse time.
        val badLinear = runCatching {
            CampusPackParser.parsePack(
                """
                {
                  "protocol_version":2,"id":"bad_lin","version":"1.0.0",
                  "captcha_models":{"m":{"type":"linear_char","alphabet":"AB","char_count":1,"margin_x":-2,"weights_base64":"AAAAAA=="}},
                  "capabilities":[{"kind":"timetable","id":"timetable","once":true,"request":{"url":"'https://x'"},"term":"'t'","maxSections":"1","rows":"[]","row":{"name":"''","code":"''","day":"1","sections":"[1,1]","weeks":"[1]"}}]
                }
                """.trimIndent()
            )
        }
        assertTrue(badLinear.isFailure)

        // Test cnn_char split_slots float16 (global_pool avg -> dense(2)), including width < inputWidth.
        // 1ch 8x8 -> global_pool(avg) -> dense(out=2), weights=[w0=0, w1=0, b0=-1, b1=1]
        val halfBytes = java.nio.ByteBuffer.allocate(4 * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        // IEEE-754 float16: 0.0=0x0000, -1.0=0xBC00, 1.0=0x3C00
        halfBytes.putShort(0x0000).putShort(0x0000).putShort(0xBC00.toShort()).putShort(0x3C00)
        val cnn = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnCaptchaModelSpec(
            name = "cnn",
            alphabet = "XY",
            charCount = 2,
            weightsDtype = "float16",
            weightsByteSize = 8,
            preprocess = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaPreprocess(threshold = 100),
            inputWidth = 8,
            inputHeight = 8,
            splitSlots = true,
            layers = listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "global_pool", mode = "avg"),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "dense", outSize = 2, activation = "linear"),
            ),
            weightsBase64 = Base64.getEncoder().encodeToString(halfBytes.array()),
        )
        val bigPixels = IntArray(12 * 8) { 0xFF808080.toInt() }
        assertEquals("YY", CampusCaptchaEngine.solvePixels(cnn, bigPixels, 12, 8))
        val narrowPixels = IntArray(4 * 8) { 0xFF808080.toInt() }
        assertEquals("YY", CampusCaptchaEngine.solvePixels(cnn, narrowPixels, 4, 8))

        // Full CNN conv + maxpool + avgpool + flatten + dense path with leaky_relu
        val convWeights = FloatArray(1 * 1 * 1 * 1 + 1 + 2 * 1 + 2) { 0f }.apply {
            this[0] = 1f // conv kernel
            this[1] = 0f // conv bias
            this[4] = -1f // dense bias 0
            this[5] = 2f // dense bias 1
        }
        val convBuf = java.nio.ByteBuffer.allocate(convWeights.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        convWeights.forEach { convBuf.putFloat(it) }
        val fullCnn = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnCaptchaModelSpec(
            name = "full",
            alphabet = "01",
            charCount = 1,
            weightsDtype = "float32",
            weightsByteSize = convWeights.size * 4,
            preprocess = com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaPreprocess(),
            inputWidth = 8,
            inputHeight = 8,
            splitSlots = false,
            layers = listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(
                    op = "conv", outChannels = 1, kernel = 1, stride = 1, padding = 0, activation = "leaky_relu"
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "maxpool", size = 2, stride = 2),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "avgpool", size = 4, stride = 4),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "flatten"),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnLayerSpec(op = "dense", outSize = 2, activation = "tanh"),
            ),
            weightsBase64 = Base64.getEncoder().encodeToString(convBuf.array()),
        )
        assertEquals("1", CampusCaptchaEngine.solvePixels(fullCnn, IntArray(8 * 8) { 0xFF404040.toInt() }, 8, 8))

        // End-to-end BitmapFactory decode path via PNG bytes
        val bmp = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF808080.toInt())
        val pngOut = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, pngOut)
        bmp.recycle()
        val pack = com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack(
            id = "bmp_test",
            name = com.xiaomanjun.sleepdownschedule.domain.campus.CampusLocalizedText.single("bmp"),
            description = com.xiaomanjun.sleepdownschedule.domain.campus.CampusLocalizedText.Empty,
            version = "1.0.0",
            maintainer = "",
            fields = emptyList(),
            login = null,
            prepare = emptyList(),
            defs = emptyMap(),
            capabilities = emptyList(),
            captchaModels = mapOf("cnn" to cnn),
        )
        assertEquals("YY", CampusCaptchaEngine.solve(pack, pngOut.toByteArray(), "cnn"))
    }

    @Test fun skippedCountAndPaginatedPageEnvAndMultiClockDiffWork() = runBlocking {
        val pack = CampusPackParser.parsePack(
            """
            {
              "protocol_version":2,"id":"pg_demo","version":"1.0.0",
              "fields":[{"key":"baseUrl","kind":"url","default":"https://example.edu"}],
              "capabilities":[
                {
                  "kind":"timetable","id":"timetable","once":true,"probe":false,
                  "request":{"url":"baseUrl + '/tt'"},
                  "term":"'2026-1'","totalWeeks":"10","maxSections":"4",
                  "rows":"body['rows']",
                  "row":{"name":"row['n']","code":"''","day":"1","sections":"[row['s'],row['e']]","weeks":"[1]"}
                },
                {
                  "kind":"records","id":"grades",
                  "request":{"url":"baseUrl + '/g'","body":[["p","str(page)"]]},
                  "pagination":{"size":1,"total":"2","maxPages":5},
                  "rows":"body['rows']","rowTitle":"row['t']",
                  "columns":[{"key":"term","label":"学期","expr":"body['term']"}]
                }
              ]
            }
            """.trimIndent()
        )
        val baseUrl = server.url("").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/tt" -> MockResponse().setBody("""{"rows":[{"n":"OK","s":1,"e":2},{"n":"TooLate","s":5,"e":6}]}""")
                "/g?p=1" -> MockResponse().setBody("""{"term":"2025-1","rows":[{"t":"CourseA"}]}""")
                "/g?p=2" -> MockResponse().setBody("""{"term":"2025-2","rows":[{"t":"CourseB"}]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val runtime = CampusPackRuntime()
        val tt = runtime.fetchTimetable(pack, mapOf("baseUrl" to baseUrl))
        assertEquals(1, tt.courses.size)
        assertEquals(1, tt.skippedCount)

        val grades = runtime.fetchRecords(pack, mapOf("baseUrl" to baseUrl), pack.recordsCapability("grades")!!)
        assertEquals("2025-1", grades[0].fields["term"])
        assertEquals("2025-2", grades[1].fields["term"])

        // D07: Unified diff pairs a unique lesson across time/weekday changes instead of reporting add + remove.
        val existing = listOf(
            com.xiaomanjun.sleepdownschedule.model.CourseEntity(
                id = 1L, name = "实验", teacher = null, location = null, weekday = 5,
                periods = listOf(4), weeks = listOf(12),
                weekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL, note = null,
                customStartTime = "11:15", customEndTime = "12:00",
                customColorArgb = null, scheduleId = 1, customPeriodTimes = null, originalPeriodTimes = null,
            )
        )
        val remote = listOf(
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse(
                name = "实验", code = "", group = "", teacher = "", room = "",
                weekday = 5, startSection = 4, endSection = 4, weeks = listOf(12), note = "",
                startTime = "12:10", endTime = "12:55",
            )
        )
        val diff = computeCampusTimetableDiff(existing, remote)
        assertEquals(0, diff.added.size)
        assertEquals(0, diff.removed.size)
        assertEquals(1, diff.changed.size)

        // Unique course moved from Monday to Tuesday must report 1 change (matching review UI), not 1 add + 1 remove.
        val monExisting = listOf(
            com.xiaomanjun.sleepdownschedule.model.CourseEntity(
                id = 10L, name = "计算机网络", teacher = "陈老师", location = "A201", weekday = 1,
                periods = listOf(1, 2), weeks = listOf(1, 2, 3),
                weekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL, note = null,
                scheduleId = 1,
            )
        )
        val tueRemote = listOf(
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse(
                name = "计算机网络", code = "", group = "", teacher = "陈老师", room = "A201",
                weekday = 2, startSection = 1, endSection = 2, weeks = listOf(1, 2, 3), note = "",
            )
        )
        val movedDiff = computeCampusTimetableDiff(monExisting, tueRemote)
        assertEquals(0, movedDiff.added.size)
        assertEquals(0, movedDiff.removed.size)
        assertEquals(1, movedDiff.changed.size)

        // Multi-segment diff in the same slot must distinguish added, removed, and changed segments.
        fun seg(id: Long, weeks: List<Int>, room: String, parity: com.xiaomanjun.sleepdownschedule.model.WeekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL) =
            com.xiaomanjun.sleepdownschedule.model.CourseEntity(
                id = id, name = "大物", teacher = "T", location = room, weekday = 2,
                periods = listOf(1, 2), weeks = weeks, weekParity = parity, note = null,
                customStartTime = null, customEndTime = null, customColorArgb = null,
                scheduleId = 1, customPeriodTimes = null, originalPeriodTimes = null,
            )
        fun rseg(weeks: List<Int>, room: String, note: String = "") =
            com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse(
                name = "大物", code = "", group = "", teacher = "T", room = room,
                weekday = 2, startSection = 1, endSection = 2, weeks = weeks, note = note,
            )
        val baseExisting = listOf(seg(1, listOf(1, 2, 3, 4), "A101", com.xiaomanjun.sleepdownschedule.model.WeekParity.ODD), seg(2, listOf(5, 6), "B202"))
        val removedDiff = computeCampusTimetableDiff(baseExisting, listOf(rseg(listOf(1, 3), "A101")))
        assertEquals(0, removedDiff.added.size)
        assertEquals(0, removedDiff.changed.size)
        assertEquals(listOf(2L), removedDiff.removed.map { it.id })

        val addedDiff = computeCampusTimetableDiff(baseExisting, listOf(rseg(listOf(1, 3), "A101"), rseg(listOf(5, 6), "B202"), rseg(listOf(9, 10), "C303")))
        assertEquals(listOf("C303"), addedDiff.added.map { it.room })
        assertEquals(0, addedDiff.changed.size)
        assertEquals(0, addedDiff.removed.size)

        val changedDiff = computeCampusTimetableDiff(baseExisting, listOf(rseg(listOf(1, 3), "A101"), rseg(listOf(5, 6), "B203")))
        assertEquals(0, changedDiff.added.size)
        assertEquals(listOf("B203"), changedDiff.changed.map { it.room })
        assertEquals(0, changedDiff.removed.size)

        // Weekly mode skippedCount + HTML error page rejection
        val weeklyPack = CampusPackParser.parsePack(
            """
            {
              "protocol_version":2,"id":"wk_skip","version":"1.0.0",
              "fields":[{"key":"baseUrl","kind":"url","default":"https://example.edu"}],
              "capabilities":[{
                "kind":"timetable","id":"timetable","once":false,"probe":false,
                "request":{"url":"baseUrl + '/w?n=' + str(week)"},
                "term":"'2026-1'","totalWeeks":"2","maxSections":"4",
                "rows":"body['rows']",
                "row":{"name":"row['n']","code":"''","day":"row['d']","sections":"[row['s'],row['e']]"}
              }]
            }
            """.trimIndent()
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/w?n=1" -> MockResponse().setBody("""{"rows":[{"n":"OK","d":1,"s":1,"e":2},{"n":"","d":1,"s":1,"e":2}]}""")
                "/w?n=2" -> MockResponse().setBody("""{"rows":[{"n":"Late","d":1,"s":5,"e":6}]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val weeklyResult = runtime.fetchTimetable(weeklyPack, mapOf("baseUrl" to baseUrl))
        assertEquals(1, weeklyResult.courses.size)
        assertEquals(2, weeklyResult.skippedCount)
        assertTrue(CampusPackRepository.isLikelyHtmlErrorPage("<!DOCTYPE html><html>502</html>".toByteArray()))
    }

    @Test fun defaultRuntimeSolvesCaptchaDuringLoginAndReusesSessionForSync() = runBlocking {
        val png = captchaPng()
        val dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(png)
        val captchaHits = AtomicInteger(0)
        val loginCodes = mutableListOf<String>()
        val baseUrl = server.url("").toString().trimEnd('/')
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/captcha" -> {
                    captchaHits.incrementAndGet()
                    MockResponse().setHeader("Content-Type", "image/png").setBody(okio.Buffer().write(png))
                }
                request.path == "/code" -> MockResponse().setBody("""{"img":"$dataUri"}""")
                request.path == "/login" -> {
                    val code = request.body.readUtf8().substringAfter("code=").substringBefore("&")
                    loginCodes += code
                    if (code == "BB") MockResponse().setBody("""{"ok":true}""")
                    else MockResponse().setBody("""{"ok":false,"msg":"验证码错误"}""")
                }
                request.path == "/tt" -> MockResponse().setBody("""{"rows":[{"n":"Math"}]}""")
                request.path == "/grades" -> MockResponse().setBody("""{"rows":[{"t":"Math"}]}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val binaryPack = CampusPackParser.parsePack(autoCaptchaPackJson(baseUrl, imageExpr = "captcha(body, 'lin')", imagePath = "/captcha", binary = true))
        assertTrue(binaryPack.requiresCaptcha)
        val runtime = CampusPackRuntime(sessionCache = CampusSessionCache())
        runtime.testLogin(binaryPack, emptyMap())
        assertEquals(listOf("BB"), loginCodes)
        assertEquals(1, captchaHits.get())

        val timetable = runtime.fetchTimetable(binaryPack, emptyMap())
        assertEquals("Math", timetable.courses.single().name)
        val grades = runtime.fetchRecords(binaryPack, emptyMap(), binaryPack.recordsCapability("grades")!!)
        assertEquals("Math", grades.single().title)
        assertEquals(1, captchaHits.get())

        loginCodes.clear()
        captchaHits.set(0)
        val dataUriPack = CampusPackParser.parsePack(
            autoCaptchaPackJson(baseUrl, imageExpr = "captcha(body['img'])", imagePath = "/code", binary = false)
        )
        CampusPackRuntime(sessionCache = CampusSessionCache()).testLogin(dataUriPack, emptyMap())
        assertEquals(listOf("BB"), loginCodes)
    }

    private fun captchaPng(): ByteArray {
        val bmp = android.graphics.Bitmap.createBitmap(4, 2, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFFFFFFF.toInt())
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun autoCaptchaPackJson(
        baseUrl: String,
        imageExpr: String,
        imagePath: String,
        binary: Boolean,
    ): String {
        val weights = floatArrayOf(0f, 0f, 0f, 0f, 0f, 10f, 0f, 0f, 0f, 0f)
        val buf = java.nio.ByteBuffer.allocate(weights.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        weights.forEach { buf.putFloat(it) }
        val weightsBase64 = Base64.getEncoder().encodeToString(buf.array())
        val binaryFlag = if (binary) ""","binary":true""" else ""
        return """
            {
              "protocol_version":2,"id":"auto_captcha","version":"1.0.0",
              "captcha_models":{"lin":{"type":"linear_char","alphabet":"AB","char_count":2,"margin_x":0,"pad":0,"top":0,"bottom":0,
                "preprocess":{"invert":true,"auto_contrast":true,"threshold":"otsu"},
                "weights_base64":"$weightsBase64"}},
              "login":{
                "attempts":2,
                "steps":[
                  {"request":{"method":"GET","url":"'$baseUrl$imagePath'"$binaryFlag},
                   "check":"len($imageExpr) == 2",
                   "outputs":[["code","$imageExpr"]]},
                  {"request":{"method":"POST","url":"'$baseUrl/login'","body":[["code","code"]]}}
                ],
                "success":"body['ok'] == true",
                "message":"str(body['msg'])"
              },
              "capabilities":[
                {"kind":"timetable","id":"timetable","once":true,"probe":false,
                 "request":{"url":"'$baseUrl/tt'"},
                 "term":"'t'","maxSections":"4",
                 "rows":"body['rows']","row":{"name":"row['n']","code":"''","day":"1","sections":"[1,2]","weeks":"[1]"}},
                {"kind":"records","id":"grades",
                 "request":{"url":"'$baseUrl/grades'"},
                 "rows":"body['rows']","rowTitle":"row['t']","columns":[]}
              ]
            }
        """.trimIndent()
    }
}
