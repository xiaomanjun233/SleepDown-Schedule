package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.browserEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.campusPortalCookies
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class CampusWebLoginTest {
    private val directory = "https://jw.test.edu.cn/gw/jw/"
    private val entry = "https://portal.test.edu.cn/"
    private val credentials = mapOf("baseUrl" to directory, "cookie" to "sid=old; lang=en")
    private val source = """
        {"protocol_version":2, "id":"demo","version":"1.0.0",
        "webLogin":{"entry":"$entry","guide":{"zh-CN":"先登录","en":"Sign in"}},
        "fields":[{"key":"baseUrl","kind":"url","default":"$directory"},{"key":"cookie","kind":"secret"}],
        "prepare":[{"request":{"url":"baseUrl + 'verify?a=%20'","acceptHttpError":true},
                    "check":"body['ok'] == true"},
                   {"request":{"url":"baseUrl + 'term'"},"outputs":[["term","body['term']"]]}],
        "capabilities":[{"kind":"timetable","id":"timetable","probe":false,
            "request":{"url":"baseUrl + 'week'"},"totalWeeks":"1","term":"term","maxSections":"8",
            "rows":"body['rows']","row":{"name":"row['name']","day":"1","code":"''","sections":"[1,2]"}}]}
    """.trimIndent()

    private val pack = CampusPackParser.parsePack(source, downloaded = true)
    private val requests = mutableListOf<String>()
    private fun runtime(status: Int = 200, loggedIn: Boolean = true): CampusPackRuntime {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath.substringAfterLast('/')
            requests += path
            assertEquals("jw.test.edu.cn", request.url.host)
            val session = if (path == "verify") "sid=old" else "sid=new"
            assertEquals(setOf(session, "lang=en"), request.header("Cookie")!!.split("; ").toSet())
            val body = when (path) {
                "verify" -> """{"ok":$loggedIn}"""
                "term" -> """{"term":"spring"}"""
                "week" -> """{"rows":[{"name":"Math"}]}"""
                else -> error("Unexpected request")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("test")
                .addHeader("Set-Cookie", "sid=new; Path=/; Secure")
                .addHeader("Location", "https://portal.test.edu.cn/")
                .body(body.toResponseBody()).build()
        }
        return CampusPackRuntime(httpClient = CampusHttpClient(client = client))
    }

    @Test fun portalIsSeparateAndOnlyTheFirstCheckVerifiesTheSession() = runBlocking {
        assertEquals(entry, pack.browserEntry(mapOf("baseUrl" to "https://other.test.edu.cn/")))
        assertEquals("Sign in", pack.webLogin!!.guide.resolve("en"))
        val verified = runtime().testLogin(pack, credentials)
        assertEquals(listOf("verify"), requests)
        assertEquals(setOf("sid=new", "lang=en"), verified.getValue("cookie").split("; ").toSet())
        requests.clear()
        assertEquals("Math", runtime().fetchTimetable(pack, credentials).courses.single().name)
        assertEquals(listOf("verify", "term", "week"), requests)
    }

    @Test fun redirectAndAuthFailuresStopEvenWithAcceptHttpError() = runBlocking {
        for (code in listOf(302, 307, 401, 403)) {
            requests.clear()
            val failure = runCatching { runtime(code).testLogin(pack, credentials) }.exceptionOrNull()
            assertTrue(failure is CampusSessionExpiredException)
            assertEquals(listOf("verify"), requests)
        }
        assertTrue(runCatching { runtime(loggedIn = false).testLogin(pack, credentials) }.isFailure)
    }

    @Test fun directoryIsCheckedBeforeSendingAnything() = runBlocking {
        val other = credentials + ("baseUrl" to entry)
        assertTrue(runCatching { CampusCredentialStore.resolve(pack, credentials, other) }.isFailure)
        assertTrue(runCatching { runtime().testLogin(pack, other) }.isFailure)
        for (suffix in listOf("../a", "a/./b", "%2e%2e/", "b%2fc", "a#fragment", "a\\b")) {
            assertTrue(runCatching { pack.webLogin!!.checkTarget(directory + suffix) }.isFailure)
        }
        val changed = CampusPackParser.parsePack(source.replace("baseUrl + 'verify?a=%20'", "'https://jw.test.edu.cn/other/'"))
        assertTrue(runCatching { runtime().testLogin(changed, credentials) }.isFailure)
        assertTrue(requests.isEmpty())
    }

    @Test fun portalCookiesKeepMostSpecificPathAndPreferCurrentPage() {
        val entryUrl = "https://jwgl.test.edu.cn/eams/login.action"
        val homeUrl = "https://jwgl.test.edu.cn/eams/homeExt.action"
        val ssoUrl = "https://cas.test.edu.cn/cas/login"
        val store = mapOf(
            entryUrl to "JSESSIONID=stale-eams; route=r1; JSESSIONID=stale-root",
            homeUrl to "JSESSIONID=fresh-eams; lang=zh; JSESSIONID=stale-root",
            ssoUrl to "CASTGC=secret-sso",
        )
        assertEquals(
            "JSESSIONID=fresh-eams; route=r1; lang=zh",
            campusPortalCookies(entryUrl, homeUrl) { store[it] }
        )
        assertEquals(
            "JSESSIONID=stale-eams; route=r1",
            campusPortalCookies(entryUrl, ssoUrl) { store[it] }
        )
    }

    @Test fun malformedDeclarationsAndScriptAccessAreRejected() {
        for (bad in listOf(
            source.replace(entry, "https://login.different.edu.cn/"),
            source.replace(directory, "http://jw.test.edu.cn/"),
            source.replace(entry, entry + "../"),
            source.replace("\"guide\":", "\"extra\":true,\"guide\":"),
            source.replace("\"webLogin\":", "\"login\":{},\"webLogin\":"),
            source.replace("\"kind\":\"secret\"", "\"kind\":\"secret\",\"required\":false"),
            source.replace("\"check\":", "\"unused\":"),
            source.replace("\"acceptHttpError\":true", "\"headers\":{\"Cookie\":\"'value'\"}"),
            source.replace("\"acceptHttpError\":true", "\"headers\":[[\"cOoKiE\",\"cookie\"]]"),
            source.replace("baseUrl + 'week'", "baseUrl + cookies")
        )) assertTrue(runCatching { CampusPackParser.parsePack(bad) }.isFailure)
    }
}
