package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.app.Application
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusDashboardRefreshTest {
    @Test fun onlySelectedSchoolRecordsAreRequestedAndAFailureRetainsItsPreviousCache() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val repo = CampusPackRepository.shared
        val server = MockWebServer()
        server.start()
        val pack = repo.loadDebugPack("""
            {"protocol_version":2,"id":"binding","name":"Test","version":"1.0.0","fields":[],
             "capabilities":[
              {"id":"grades","kind":"records","request":{"url":"'${server.url("/grades")}'"},
               "rows":"body['rows']","rowTitle":"row","columns":[]},
              {"id":"credits","kind":"records","request":{"url":"'${server.url("/credits")}'"},
               "rows":"body['rows']","rowTitle":"row","columns":[]}
             ]}
        """.trimIndent())
        try {
            repo.selectPack(context, pack.id)
            CampusCacheStore.saveGrades(context, pack.id, listOf(CampusRecord(title = "cached")), 10)
            server.enqueue(MockResponse().setResponseCode(500))
            server.enqueue(MockResponse().setBody("""{"rows":["new"]}"""))
            assertFalse(CampusDashboardRefresh.refresh(context, pack.id) { false })
            assertFalse(CampusDashboardRefresh.refresh(context, "another_school"))
            assertEquals(0, server.requestCount)
            assertFalse(CampusDashboardRefresh.refresh(context, pack.id))
            assertEquals(2, server.requestCount)
            assertEquals("/grades", server.takeRequest().path)
            assertEquals("/credits", server.takeRequest().path)
            assertEquals("cached", CampusCacheStore.loadGrades(context).records.single().title)
            assertEquals("new", CampusCacheStore.loadCredits(context).records.single().title)
            server.enqueue(MockResponse().setBody("""{"rows":["updated"]}"""))
            server.enqueue(MockResponse().setBody("""{"rows":["other"]}"""))
            assertTrue(CampusDashboardRefresh.refresh(context, pack.id))
            assertEquals(4, server.requestCount)
            assertEquals("updated", CampusCacheStore.loadGrades(context).records.single().title)
            assertTrue(CampusDashboardRefresh.hasRecords(pack))
            assertTrue(CampusCacheStore.loadMeta(context).dailyRecordsEnabled)
            assertEquals(24, CampusCacheStore.loadMeta(context).update.intervalHours)
            server.enqueue(MockResponse().setBody("""{"rows":["today"]}"""))
            assertTrue(CampusDashboardRefresh.refreshDaily(context) { true })
            assertEquals(4, server.requestCount)
            CampusCacheStore.updateMeta(context) {
                it.copy(
                    update = it.update.copy(intervalHours = 0),
                    capabilitySyncedAt = it.capabilitySyncedAt + (CampusCacheStore.CapabilityGrades to 1L),
                    dailyRecordsEnabled = false,
                )
            }
            assertTrue(CampusDashboardRefresh.refreshDaily(context) { true })
            assertEquals(4, server.requestCount)
            CampusCacheStore.updateMeta(context) {
                it.copy(
                    update = it.update.copy(intervalHours = 24),
                    dailyRecordsEnabled = true,
                )
            }
            assertTrue(CampusDashboardRefresh.refreshDaily(context) { false })
            assertEquals(4, server.requestCount)
            assertTrue(CampusDashboardRefresh.refreshDaily(context) { true })
            assertTrue(CampusDashboardRefresh.refreshDaily(context) { true })
            assertEquals(5, server.requestCount)
            assertEquals("today", CampusCacheStore.loadGrades(context).records.single().title)
            assertEquals("other", CampusCacheStore.loadCredits(context).records.single().title)
            assertEquals(24, CampusCacheStore.loadMeta(context).update.intervalHours)
        } finally {
            repo.uninstall(context, pack.id)
            server.shutdown()
        }
    }
}
