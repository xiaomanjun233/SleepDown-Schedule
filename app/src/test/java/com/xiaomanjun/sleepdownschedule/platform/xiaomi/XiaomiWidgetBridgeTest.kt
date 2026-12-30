package com.xiaomanjun.sleepdownschedule.platform.xiaomi

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.core.content.IntentCompat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class XiaomiWidgetBridgeTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun xiaomiDeviceAndHyperOs4DetectionCoverSupportedVersions() {
        assertTrue(XiaomiSystemInfo.isXiaomiDevice("Xiaomi", "Xiaomi"))
        assertTrue(XiaomiSystemInfo.isXiaomiDevice("Xiaomi", "Redmi"))
        assertTrue(XiaomiSystemInfo.isXiaomiDevice("unknown", "POCO"))
        assertFalse(XiaomiSystemInfo.isXiaomiDevice("OPPO", "OPPO"))
        assertFalse(XiaomiSystemInfo.isXiaomiDevice("Samsung", "samsung"))

        assertTrue(XiaomiSystemInfo.isHyperOs4OrLater("4", "OS4.0.1.0.ABC"))
        assertTrue(XiaomiSystemInfo.isHyperOs4OrLater("4", null))
        assertTrue(XiaomiSystemInfo.isHyperOs4OrLater("5", null))
        assertTrue(XiaomiSystemInfo.isHyperOs4OrLater(null, "OS4.0"))
        assertTrue(XiaomiSystemInfo.isHyperOs4OrLater(null, "os4.2.1.0.XYZ"))
        assertFalse(XiaomiSystemInfo.isHyperOs4OrLater("3", "OS3.0.1.0"))
        assertFalse(XiaomiSystemInfo.isHyperOs4OrLater(null, "OS3.9"))
        assertFalse(XiaomiSystemInfo.isHyperOs4OrLater(null, "V14.0.1"))
        assertFalse(XiaomiSystemInfo.isHyperOs4OrLater(null, null))
    }

    @Test
    fun installIntentCarriesTargetReceiverComponentAndExtras() {
        val provider = ComponentName(
            context.packageName,
            "com.xiaomanjun.sleepdownschedule.XiaomiTodayCoursesWidgetProvider"
        )
        val intent = XiaomiWidgetBridge.buildInstallWidgetIntent(provider, uid = 12345)

        assertEquals(XiaomiWidgetBridge.InstallWidgetAction, intent.action)
        assertEquals(
            ComponentName(
                XiaomiWidgetBridge.LauncherPackage,
                XiaomiWidgetBridge.InstallWidgetReceiverClass
            ),
            intent.component
        )
        assertEquals(
            provider,
            IntentCompat.getParcelableExtra(
                intent,
                XiaomiWidgetBridge.ProviderComponentExtra,
                ComponentName::class.java
            )
        )
        assertEquals(12345, intent.getIntExtra(Intent.EXTRA_UID, -1))
        assertEquals(provider.packageName, intent.getStringExtra("packageName"))
        assertEquals(provider.className, intent.getStringExtra("className"))
        assertTrue(intent.getBooleanExtra("install-widget", false))
    }

    @Test
    fun updateIdResolutionAndPendingConfirmationHandleEdgeCases() {
        assertArrayEquals(intArrayOf(), XiaomiWidgetBridge.resolveUpdateIds(intArrayOf(), intArrayOf(1, 2)))
        assertArrayEquals(intArrayOf(3, 4), XiaomiWidgetBridge.resolveUpdateIds(intArrayOf(3, 4), null))
        assertArrayEquals(intArrayOf(3, 4), XiaomiWidgetBridge.resolveUpdateIds(intArrayOf(3, 4), intArrayOf()))
        assertArrayEquals(intArrayOf(4), XiaomiWidgetBridge.resolveUpdateIds(intArrayOf(3, 4), intArrayOf(4, 4, 9)))

        assertTrue(XiaomiWidgetBridge.matchesPendingPin(setOf(1), setOf(1, 2), intArrayOf(2), 1000L, 900L))
        assertFalse(XiaomiWidgetBridge.matchesPendingPin(setOf(1), setOf(1, 2), intArrayOf(1), 1000L, 900L))
        assertFalse(XiaomiWidgetBridge.matchesPendingPin(setOf(1), setOf(1), intArrayOf(2), 1000L, 900L))
        assertFalse(XiaomiWidgetBridge.matchesPendingPin(setOf(1), setOf(1, 2), intArrayOf(2), 1000L, 1001L))
    }

    @Test
    fun permissionIntentsPrioritizeMiuiEditorWithAppDetailsFallback() {
        val intents = XiaomiWidgetBridge.buildPermissionIntents(context.packageName)
        assertEquals(2, intents.size)
        assertEquals("miui.intent.action.APP_PERM_EDITOR", intents[0].action)
        assertEquals(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity"
            ),
            intents[0].component
        )
        assertEquals(context.packageName, intents[0].getStringExtra("extra_pkgname"))
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intents[1].action)
        assertEquals("package:${context.packageName}", intents[1].dataString)
    }
}
