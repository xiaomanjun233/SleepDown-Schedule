package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.browserEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.campusPortalCookies
import com.xiaomanjun.sleepdownschedule.domain.campus.campusSchoolKey
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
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

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        server.shutdown()
        CampusCredentialStore.encryptor = { it }
        CampusCredentialStore.decryptor = { it }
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

    @Test fun sharedPortalPackUsesNewLightAppForEveryStep() = runBlocking {
        val file = java.io.File(System.getenv("CAMPUS_PACK_FIXTURES") ?: "../tmp/campus-packs-fixture", "packs/swu.json")
        org.junit.Assume.assumeTrue(file.isFile)
        val pack = CampusPackParser.parsePack(file.readText())
        assertEquals("https://ywtb.swu.edu.cn", pack.browserEntry(emptyMap())?.trimEnd('/'))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val content = when (request.requestUrl?.encodedPath) {
                    "/new-light-app/basic/academicSemesterList" -> """{"list":[{"code":"T","label":"T","isCurrent":"YES"}]}"""
                    "/new-light-app/basic/weekInfo" -> """{"totalWeeks":1,"startDate":"2026-09-07"}"""
                    "/new-light-app/basic/periodList" -> """{"list":[{"periodNo":1,"startTime":"08:00","endTime":"08:45"},{"periodNo":2,"startTime":"08:55","endTime":"09:40"}]}"""
                    "/new-light-app/schedule/query" -> """{"academicSemesterCode":"T","weekNo":1,"list":[{"courseName":"Math","dayOfWeek":1,"startPeriod":1,"endPeriod":2,"teacherName":"Teacher","courseSelectCode":"abc","classroomName":"A","teachingClassName":"B"}]}"""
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
        val creds = mapOf("username" to "2026001", "password" to "pw ", "baseUrl" to baseUrl, "term" to "2026-2")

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
        val updated = CampusCredentialStore.resolve(pack, loaded, mapOf("user" to "u2", "cookie" to ""))
        assertEquals(" sid=abc ", updated["cookie"])

        // Downloading a pack must not activate it until selected; signing out clears credentials
        // and active selection while keeping the downloaded pack cached locally.
        assertEquals(null, repo.activePack(context))
        repo.selectPack(context, pack.id)
        assertEquals("demo_pack", repo.activePack(context)?.id)
        repo.signOut(context, pack.id)
        assertEquals(null, repo.activePack(context))
        assertTrue(CampusCredentialStore.load(context, pack.id).isEmpty())
        assertEquals("demo_pack", repo.installedPack(context, pack.id)?.id)

        repo.uninstall(context, pack.id)
        assertEquals(null, repo.installedPack(context, pack.id))
        assertTrue(CampusCredentialStore.load(context, pack.id).isEmpty())
    }

    @Test fun portalCookieMergeIsolatesSsoAndAllCataloguePacksParseCleanly() {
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

        assertEquals("西南大学", campusSchoolKey("西南大学融合门户"))
        assertEquals("西南大学", campusSchoolKey("西南大学"))

        val catDir = java.io.File("../tmp/cc1224/catalogue")
        if (catDir.isDirectory) {
            val indexFile = java.io.File(catDir, "index.json")
            val catalogue = CampusPackParser.parseCatalogue(indexFile.readText())
            assertTrue(catalogue.packs.isNotEmpty())
            for (summary in catalogue.packs) {
                val packFile = java.io.File(catDir, summary.path)
                assertTrue("missing ${summary.path}", packFile.isFile)
                val pack = CampusPackParser.parsePack(packFile.readText())
                assertEquals(summary.id, pack.id)
                if (pack.usesCookieField && pack.fields.any { it.kind == com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind.URL && it.defaultValue.isNotBlank() }) {
                    assertTrue("browserEntry blank for ${pack.id}", !pack.browserEntry(emptyMap()).isNullOrBlank())
                }
            }
        }
    }
}
