package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExpr
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.campusPortalCookies
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusCookieJar
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class CampusPackProtocolTest {
    private val server = MockWebServer()
    private val runtime = CampusPackRuntime()
    private val pack = CampusPackParser.parsePack(
        """
        {
          "protocol_version":2,"id":"fixture","version":"1.0.0",
          "fields":[{"key":"baseUrl","kind":"url"}],
          "defs":{"term":"'current'"},
          "capabilities":[
            {"id":"timetable","kind":"timetable","once":true,"probe":false,
             "request":{"url":"baseUrl + '/table/' + term + '/' + str(week)",
                        "vars":[["before","cookies"]],"headers":{"X-Empty":"before + cookies + 'ok'"}},
             "term":"term","maxSections":"3","check":"body['ok'] == true","message":"body['error']",
             "rows":"maxSections == 3 ? body['rows'] : null",
             "row":{"name":"row['name']","code":"''","day":"1","sections":"[1,2]","weeks":"[1,2]"},
             "fallback":{"candidates":"body['terms']"}},
            {"id":"grades","kind":"records","request":{"url":"baseUrl + '/grades'"},
             "rows":"body['rows']","rowTitle":"row","columns":[],
             "pagination":{"size":2,"total":"body['total']","maxPages":2}}
          ]
        }
        """.trimIndent(), downloaded = true,
    )
    private val credentials get() = mapOf("baseUrl" to server.url("/").toString().trimEnd('/'))

    @Before fun start() = server.start()
    @After fun stop() = server.shutdown()

    @Test fun onceUsesPrimaryResponseForFallbackAndHonorsProbeAndRowScope() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"ok":true,"rows":[],"terms":[{"term":"previous"}]}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true,"rows":[{"name":"Math"}]}"""))
        val table = runtime.fetchTimetable(pack, credentials)
        assertEquals("previous", table.term)
        assertEquals("Math", table.courses.single().name)
        val request = server.takeRequest()
        assertEquals("/table/current/1", request.path)
        assertEquals("ok", request.getHeader("X-Empty"))
        assertEquals("/table/previous/1", server.takeRequest().path)
    }

    @Test fun failedCheckMalformedRowsAndProtectedParametersDoNotAdvanceToAnotherTerm() = runBlocking {
        suspend fun failure(body: String): Throwable? {
            server.enqueue(MockResponse().setBody(body))
            return runCatching { runtime.fetchTimetable(pack, credentials) }.exceptionOrNull()
        }
        assertTrue(failure("""{"ok":true,"rows":null,"terms":[]}""") is IOException)
        assertTrue(failure("""{"ok":true,"rows":[],"terms":[{"baseUrl":"bad"}]}""") is IOException)
        server.enqueue(MockResponse().setBody("""{"ok":true,"rows":[],"terms":[{"term":"p"}]}"""))
        assertEquals("unavailable", failure("""{"ok":false,"error":"unavailable"}""")?.message)
        assertEquals(4, server.requestCount)
    }

    @Test fun onlyWholeNullWeeklyResponsesMeanNoCourses() = runBlocking {
        val spec = pack.timetableCapability()!!.copy(
            once = false, totalWeeks = CampusExpr.parse("1"), check = null, fallback = null,
            rows = CampusExpr.parse("body == null ? null : body['rows']"),
        )
        server.enqueue(MockResponse().setBody("null"))
        assertTrue(runtime.fetchTimetable(pack, credentials, spec).courses.isEmpty())
        server.enqueue(MockResponse().setBody("{}"))
        assertTrue(runCatching { runtime.fetchTimetable(pack, credentials, spec) }.exceptionOrNull() is IOException)
        server.enqueue(MockResponse().setBody("""{"rows":[]}"""))
        val invalid = spec.copy(totalWeeks = CampusExpr.parse("31"))
        assertTrue(runCatching { runtime.fetchTimetable(pack, credentials, invalid) }.exceptionOrNull() is IOException)
    }

    @Test fun incompleteRepeatedAndTruncatedPagesCannotReplaceCachedRecords() = runBlocking {
        val grades = pack.recordsCapability("grades")!!
        suspend fun fetch(vararg bodies: String) = runCatching {
            bodies.forEach { server.enqueue(MockResponse().setBody(it)) }
            runtime.fetchRecords(pack, credentials, grades)
        }
        val first = """{"rows":["A","B"],"total":4}"""
        assertTrue(fetch("""{"rows":null}""").exceptionOrNull() is IOException)
        assertTrue(fetch(first, first).exceptionOrNull() is IOException)
        assertTrue(fetch(first, """{"rows":[]}""").exceptionOrNull() is IOException)
        assertTrue(fetch(first, """{"rows":["C"]}""").exceptionOrNull() is IOException)
        val full = """{"rows":["A","B"],"total":0}"""
        assertTrue(fetch(full, """{"rows":["C","D"]}""").exceptionOrNull() is IOException)
        assertEquals(listOf("A", "B", "C"), fetch(full, """{"rows":["C"]}""").getOrThrow().map { it.title })
    }

    @Test fun redirectRetainsBodyOnlyOnSameOriginAndManualRedirectBecomesGet() {
        val http = CampusHttpClient()
        val jar = CampusCookieJar()
        fun send(manual: Boolean) = http.execute(
            method = "POST", url = server.url("/start").toString(),
            headers = listOf("X-Ticket" to "only-here", "Cookie" to "manual=1"),
            bodyBytes = "form=1".toByteArray(), contentType = "application/x-www-form-urlencoded",
            cookieJar = jar, manualRedirect = manual, acceptHttpError = false,
        )
        for (manual in listOf(false, true)) {
            server.enqueue(MockResponse().setResponseCode(307).addHeader("Location", "/next"))
            server.enqueue(MockResponse().setBody("ok"))
            send(manual)
            server.takeRequest()
            val next = server.takeRequest()
            assertEquals(if (manual) "GET" else "POST", next.method)
            assertEquals(if (manual) "" else "form=1", next.body.readUtf8())
            assertEquals("manual=1", next.getHeader("Cookie"))
        }
        MockWebServer().use { other ->
            other.start()
            server.enqueue(MockResponse().setResponseCode(308)
                .addHeader("Location", other.url("/finish")).addHeader("Set-Cookie", "site=one; Path=/"))
            other.enqueue(MockResponse().setBody("ok"))
            send(false)
            val next = other.takeRequest()
            assertEquals(0L, next.bodySize)
            assertNull(next.getHeader("Cookie"))
            assertNull(next.getHeader("X-Ticket"))
            val restored = CampusCookieJar().apply { restore(jar.snapshot()) }
            assertEquals("site=one", restored.headerFor(server.url("/").toString()))
            assertEquals("", restored.headerFor(other.url("/").toString()))
        }
    }

    @Test fun browserCookiesOnlyMergeOnThePortalOrigin() {
        val entry = "https://example.edu/"
        for (page in listOf("http://example.edu/", "https://example.edu:8443/", "https://www.example.edu/")) {
            assertEquals("site=1", campusPortalCookies(entry, page) { if (it == entry) "site=1" else "other=2" })
        }
    }

    @Test fun versionComparisonIsNumericAndIncompleteCataloguesAreRejectedBeforeCaching() {
        assertTrue(CampusPackRepository.isNewerVersion("1.10.0", "1.9.9"))
        assertFalse(CampusPackRepository.isNewerVersion("1.9.9", "1.10.0"))
        assertFalse(CampusPackRepository.isNewerVersion("1.9.9", "1.9.9"))
        val entry = """{"id":"school","version":"1.0.0","path":"packs/school.json"}"""
        val incomplete = """{"protocol_version":2,"packs":[$entry,{}]}"""
        assertTrue(runCatching { CampusPackParser.parseCatalogue(incomplete, downloaded = true) }.isFailure)
        assertEquals(1, CampusPackParser.parseCatalogue(incomplete).packs.size)
    }
}
