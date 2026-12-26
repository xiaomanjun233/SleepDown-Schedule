package com.xiaomanjun.sleepdownschedule.feature.importing

import android.app.Application
import android.content.Context
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class BuiltinEduAdaptersTest {
    private inline fun withCachedRemoteCatalog(context: Context, block: () -> Unit) {
        val cached = ShiguangWarehouseUpdater.cachedIndexFile(context)
        val previous = cached.takeIf { it.isFile }?.readBytes()
        cached.parentFile?.mkdirs()
        context.assets.open("shiguang_warehouse-main/school_index.pb").use { cached.writeBytes(it.readBytes()) }
        try {
            block()
        } finally {
            if (previous != null) cached.writeBytes(previous) else cached.delete()
        }
    }

    @Test
    fun builtInHnucmAdapterStaysVisibleWhenRemoteCatalogIsCached() {
        val context = RuntimeEnvironment.getApplication()
        withCachedRemoteCatalog(context) {
            assertTrue(ShiguangWarehouseUpdater.hasValidRemoteIndex(context))
            val adapters = ShiguangWarehouse.loadVisibleAdapters(context)
            val adapter = adapters.single { it.school.id == "HNUCM" && it.adapterId == "HNUCM_01" }
            assertEquals("湖南中医药大学", adapter.school.name)
            assertEquals("HNUCM", adapter.school.folder)
            assertEquals("湖南中医药大学移动教务", adapter.adapterName)
            assertEquals("BACHELOR_AND_ASSOCIATE", adapter.category)
            assertEquals("hnucm_01.js", adapter.assetJsPath)
            assertEquals("https://jwxt.hnucm.edu.cn/hnzyydx/#/login", adapter.importUrl)
            assertTrue(adapter.warehouseGeneration.startsWith("builtin-adapters-"))
        }
    }

    @Test
    fun builtInScriptIsReadFromSupplementalAssetInsteadOfRemoteDownload() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        withCachedRemoteCatalog(context) {
            val adapter = ShiguangWarehouse.loadVisibleAdapters(context)
                .single { it.school.id == "HNUCM" && it.adapterId == "HNUCM_01" }
            val script = ShiguangWarehouse.resolveScript(context, adapter)
            assertTrue(script.contains("student/curriculum"))
            assertTrue(script.contains("Get_sjkbms"))
            assertTrue(script.contains("window.shiguangBridgePromise"))
            assertTrue(script.contains("notifyTaskCompletion"))
        }
    }

    @Test
    fun officialAdapterWinsWhenIdentityMatchesBuiltInSupplement() {
        val official = EduAdapter(
            school = EduSchool(id = "HNUCM", name = "湖南中医药大学", folder = "HNUCM", initial = "H"),
            adapterId = "HNUCM_01",
            adapterName = "上游正式适配",
            category = "BACHELOR_AND_ASSOCIATE",
            assetJsPath = "hnucm_01.js",
            importUrl = "https://jwxt.hnucm.edu.cn/hnzyydx/#/login",
            maintainer = "upstream",
            description = "上游版本",
            warehouseGeneration = "a".repeat(64)
        )
        val sameIdentityBuiltIn = official.copy(adapterName = "随包补充版本", warehouseGeneration = "builtin-adapters-v1")
        val extraBuiltIn = sameIdentityBuiltIn.copy(adapterId = "HNUCM_02", adapterName = "随包新增版本")
        val merged = ShiguangWarehouse.mergeOfficialWithBuiltIns(listOf(official), listOf(sameIdentityBuiltIn, extraBuiltIn))
        assertEquals(listOf(official, extraBuiltIn), merged)
    }
}
