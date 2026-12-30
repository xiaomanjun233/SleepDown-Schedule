package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Application
import android.os.Looper
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusAccountStore
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CampusAccountStateTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val encrypt = CampusCredentialStore.encryptor
    private val decrypt = CampusCredentialStore.decryptor
    private var refreshes = 0
    private var requests = 0
    private var offline = false
    private var updates = 0
    private var schedules = 0
    private var checkLogin: suspend () -> Unit = {}
    private val packs = CampusPackRepository(listOf("https://fixture.invalid")) { url, _ ->
        assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
        if (offline) throw IOException("offline")
        if (url.endsWith("index.json")) {
            requests++
            index.toByteArray()
        } else pack.toByteArray()
    }
    private val store get() = CampusAccountStore(
        app, packs,
        verifyLogin = { _, values -> checkLogin(); values },
        requestRefresh = { _, _ -> refreshes++ },
        scheduleWork = { schedules++ },
    )

    private val index = """
        {"protocol_version":2,"packs":[
            {"id":"demo","name":"Demo","version":"1.0.0","path":"packs/demo.json"}
        ]}
    """.trimIndent()
    private val pack = """
        {"protocol_version":2,"id":"demo","name":"Demo","version":"1.0.0",
          "fields":[{"key":"user","kind":"text","label":"User"},
            {"key":"cookie","kind":"secret","label":"Cookie"},
            {"key":"url","kind":"url","label":"Portal","default":"https://fixture.invalid"}],
          "capabilities":[{"id":"timetable","kind":"timetable","once":true,"request":{"url":"url"},
            "term":"'term'","maxSections":"12","rows":"[]",
            "row":{"name":"''","code":"''","sections":"null","day":"1","weeks":"[]"}}]}
    """.trimIndent()

    @Before fun install() = runBlocking {
        CampusCredentialStore.encryptor = { raw ->
            assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
            raw
        }
        CampusCredentialStore.decryptor = CampusCredentialStore.encryptor
        val listing = packs.refreshCatalogue(app)
        packs.downloadPack(app, listing.packs.single())
        requests = 0
    }

    @After fun restore() {
        CampusCredentialStore.encryptor = encrypt
        CampusCredentialStore.decryptor = decrypt
    }

    private suspend fun CoroutineScope.settle() {
        val parent = coroutineContext.job
        withTimeout(5_000) {
            while (parent.children.any { it !== coroutineContext.job }) {
                parent.children.filterNot { it === coroutineContext.job }.toList().joinAll()
            }
        }
    }

    private fun CoroutineScope.page() = CampusAccountState(store, app.resources, this) { updates++ }

    private suspend fun CoroutineScope.open(state: CampusAccountState): CampusAccountRoute.PackSetup {
        state.start(0)
        settle()
        state.selectSchool(requireNotNull(state.directory).entries.single())
        settle()
        return state.route as CampusAccountRoute.PackSetup
    }

    @Test fun draftsNeverContainStoredSecretsAndOnlyOneSubmitCanCommit() = runBlocking {
        val state = page()
        val setup = open(state)
        val values = mapOf("user" to "first", "cookie" to " session ")
        state.submit(setup, values, test = false)
        state.submit(setup, values + ("user" to "second"), test = true)
        settle()
        assertEquals(CampusAccountRoute.Dashboard, state.route)
        assertEquals(1, refreshes)
        assertEquals(1, schedules)
        assertEquals(1, updates)
        state.editCredentials()
        settle()
        val fields = requireNotNull((state.route as CampusAccountRoute.PackSetup).fields)
        assertEquals("first", fields.defaults["user"])
        assertFalse("cookie" in fields.defaults)
        assertTrue("cookie" in fields.savedSecrets)
        assertTrue(fields.canReuseSecrets(fields.defaults))
        val changed = fields.defaults + ("url" to "https://elsewhere.invalid")
        assertFalse(fields.canReuseSecrets(changed))
        assertTrue(runCatching { store.bind(fields, changed, false) }.isFailure)
        assertEquals(1, refreshes)
        state.back()
        assertEquals(CampusAccountRoute.Dashboard, state.route)
    }

    @Test fun newDefaultPortalCannotAuthorizeReuseOfAnOlderSecret() = runBlocking {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CampusCredentialStore.save(app, "demo", mapOf("user" to "a", "cookie" to "session"))
        }
        val fields = store.loginFields("demo", null)
        assertEquals("https://fixture.invalid", fields.defaults["url"])
        assertFalse(fields.canReuseSecrets(fields.defaults))
        assertTrue(runCatching { store.bind(fields, fields.defaults, false) }.isFailure)
        assertEquals(0, refreshes)
    }

    @Test fun failedLoginDoesNotSaveAndCanBeRetried() = runBlocking {
        val state = page()
        val setup = open(state)
        val draft = mapOf("user" to "a", "cookie" to "one")
        checkLogin = { throw IOException("offline") }
        state.submit(setup, draft, test = true)
        settle()
        assertSame(setup, state.route)
        assertNull(setup.submitting)
        assertNotNull(setup.failure)
        assertNull(store.overview().pack)
        assertEquals(0, refreshes)
        checkLogin = {}
        state.submit(setup, draft, test = true)
        settle()
        assertNull(setup.failure)
        assertEquals(CampusAccountRoute.Dashboard, state.route)
        assertEquals(1, refreshes)
    }

    @Test fun backDuringVerificationDiscardsTheResponseEvenIfThePageIsReopened() = runBlocking {
        val state = page()
        val setup = open(state)
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<Unit>()
        checkLogin = { started.complete(Unit); response.await() }
        state.submit(setup, mapOf("user" to "first", "cookie" to "test"), test = true)
        withTimeout(5_000) { started.await() }
        state.back()
        assertEquals(CampusAccountRoute.Directory, state.route)
        state.selectSchool(requireNotNull(setup.summary))
        response.complete(Unit)
        settle()
        assertNotSame(setup, state.route)
        assertNull(store.overview().pack)
        assertEquals(0, refreshes)
        assertEquals(0, updates)
    }

    @Test fun staleEditorCannotOverwriteNewerBindingOrSignItOut() = runBlocking {
        val fields = store.loginFields("demo", null)
        store.bind(fields, mapOf("user" to "a", "cookie" to "one"), false)
        val before = store.overview()
        val old = store.loginFields("demo", null)
        store.bind(old, mapOf("user" to "b", "cookie" to "two"), false)
        assertTrue(runCatching { store.bind(old, old.defaults, false) }.isFailure)
        assertTrue(runCatching { store.signOut(before) }.isFailure)
        assertEquals("b", store.loginFields("demo", null).defaults["user"])
        assertEquals(2, refreshes)
    }

    @Test fun startupChecksTheActivePackAndCatalogueOnceAndKeepsInstalledSchoolsOffline() = runBlocking {
        packs.selectPack(app, "demo")
        CampusCacheStore.updateMeta(app) { it.copy(catalogueUpdatedAt = 0, packCheckedAt = 0) }
        val state = page()
        state.start(0)
        settle()
        assertEquals(1, requests)
        assertEquals(CampusAccountRoute.Dashboard, state.route)
        state.showDirectory()
        offline = true
        state.refreshCatalogue()
        settle()
        assertTrue(state.notice?.error == true)
        assertFalse(state.refreshing)
        assertEquals("demo", state.directory?.entries?.single()?.id)
        state.back()
        assertEquals(CampusAccountRoute.Dashboard, state.route)
        state.nickname("  Alice\n ")
        state.frequency(2)
        settle()
        assertEquals(168, state.account?.intervalHours)
        assertEquals("Alice", state.account?.nickname)
        state.signOut()
        settle()
        assertEquals(CampusAccountRoute.Directory, state.route)
        assertFalse(state.canGoBack)
        assertEquals("demo", state.directory?.entries?.single()?.id)
    }

    @Test fun searchDeduplicatesOtherSchoolsAndMatchesAdapterName() = runBlocking {
        val initial = CampusSchoolIndex.build(store.directory().entries)
        fun adapter(id: String, name: String) =
            EduAdapter(EduSchool(id, name, ""), "web", "Portal", "", "", "", "", "")
        val other = adapter("two", "Beta School")
        val result = initial.withAdapters(listOf(adapter("one", "Demo"), other, other))
        assertEquals("demo", result.search("dem").schoolSections.single().packs.single().summary.id)
        assertEquals(listOf("two"), result.search("portal").otherSections.flatMap { section ->
            section.entries.map { it.adapter.school.id }
        })
    }
}
