package com.xiaomanjun.sleepdownschedule.platform.xiaomi

import android.app.AppOpsManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.widget.Toast

/** Low-level Xiaomi launcher (`com.miui.home`) widget install, permission, and refresh contract. */
object XiaomiWidgetBridge {
    const val InstallWidgetAction = "com.miui.home.launcher.action.INSTALL_WIDGET"
    const val UpdateWidgetAction = "miui.appwidget.action.APPWIDGET_UPDATE"
    const val LauncherPackage = "com.miui.home"
    const val InstallWidgetReceiverClass = "com.miui.home.launcher.InstallWidgetReceiver"
    const val ProviderComponentExtra = "miui.intent.extra.provider_component_name"
    const val ShortcutAppOp = 10017

    private const val PendingPrefs = "xiaomi_widget_pin_pending"
    private const val PendingExpiryMs = 60_000L
    private const val Tag = "XiaomiWidget"

    enum class PinResult {
        REQUESTED,
        SHORTCUT_PERMISSION_REQUIRED,
        UNAVAILABLE
    }

    fun buildInstallWidgetIntent(
        provider: ComponentName,
        uid: Int = Process.myUid()
    ): Intent = Intent(InstallWidgetAction).apply {
        component = ComponentName(LauncherPackage, InstallWidgetReceiverClass)
        putExtra(ProviderComponentExtra, provider)
        putExtra(Intent.EXTRA_UID, uid)
        putExtra("packageName", provider.packageName)
        putExtra("className", provider.className)
        putExtra("install-widget", true)
    }

    fun buildPermissionIntents(packageName: String): List<Intent> = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity"
            )
            putExtra("extra_pkgname", packageName)
        },
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
    )

    fun resolveUpdateIds(installedIds: IntArray, requestedIds: IntArray?): IntArray {
        if (installedIds.isEmpty()) return IntArray(0)
        if (requestedIds == null || requestedIds.isEmpty()) return installedIds
        val installed = installedIds.toHashSet()
        return requestedIds.filter { it in installed }.distinct().toIntArray()
    }

    fun matchesPendingPin(
        existingIds: Set<Int>,
        installedIds: Set<Int>,
        updatedIds: IntArray,
        expiresAtMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (nowMillis > expiresAtMillis) return false
        return updatedIds.any { id -> id in installedIds && id !in existingIds }
    }

    private fun queryInstallReceivers(context: Context, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryBroadcastReceivers(
                intent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryBroadcastReceivers(intent, 0)
        }

    private fun isShortcutOpAllowed(context: Context, uid: Int = Process.myUid()): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = runCatching {
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            method.invoke(appOps, ShortcutAppOp, uid, context.packageName) as? Int
        }.getOrNull()
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun requestPin(
        context: Context,
        provider: ComponentName,
        pendingKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PinResult {
        val installIntent = buildInstallWidgetIntent(provider)
        val receiver = queryInstallReceivers(context, installIntent)
            .firstOrNull { info -> info.activityInfo?.let { it.exported && it.enabled } == true }
            ?.activityInfo
            ?: return PinResult.UNAVAILABLE
        val requiredPermission = receiver.permission
        if (requiredPermission != null &&
            context.checkSelfPermission(requiredPermission) != PackageManager.PERMISSION_GRANTED
        ) {
            return PinResult.SHORTCUT_PERMISSION_REQUIRED
        }
        if (!isShortcutOpAllowed(context)) {
            return PinResult.SHORTCUT_PERMISSION_REQUIRED
        }
        val manager = AppWidgetManager.getInstance(context)
        val existingIds = manager.getAppWidgetIds(provider).toSet()
        savePendingPin(context, pendingKey, existingIds, nowMillis + PendingExpiryMs)
        return try {
            context.sendBroadcast(installIntent)
            PinResult.REQUESTED
        } catch (error: SecurityException) {
            clearPendingPin(context, pendingKey)
            Log.w(Tag, "Failed to send INSTALL_WIDGET broadcast for $pendingKey", error)
            PinResult.UNAVAILABLE
        }
    }

    fun confirmPin(
        context: Context,
        provider: ComponentName,
        pendingKey: String,
        updatedIds: IntArray,
        successMessageRes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val pending = readPendingPin(context, pendingKey) ?: return
        if (nowMillis > pending.second) {
            clearPendingPin(context, pendingKey)
            return
        }
        val installedIds = AppWidgetManager.getInstance(context).getAppWidgetIds(provider).toSet()
        if (matchesPendingPin(pending.first, installedIds, updatedIds, pending.second, nowMillis)) {
            clearPendingPin(context, pendingKey)
            val appContext = context.applicationContext
            val showToast = {
                Toast.makeText(appContext, successMessageRes, Toast.LENGTH_SHORT).show()
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                showToast()
            } else {
                Handler(Looper.getMainLooper()).post(showToast)
            }
        }
    }

    private fun savePendingPin(
        context: Context,
        pendingKey: String,
        existingIds: Set<Int>,
        expiresAtMillis: Long
    ) {
        context.applicationContext.getSharedPreferences(PendingPrefs, Context.MODE_PRIVATE)
            .edit()
            .putString("${pendingKey}_ids", existingIds.joinToString(","))
            .putLong("${pendingKey}_expires", expiresAtMillis)
            .apply()
    }

    private fun readPendingPin(
        context: Context,
        pendingKey: String
    ): Pair<Set<Int>, Long>? {
        val prefs = context.applicationContext.getSharedPreferences(PendingPrefs, Context.MODE_PRIVATE)
        val expiresAt = prefs.getLong("${pendingKey}_expires", 0L)
        if (expiresAt <= 0L) return null
        val ids = prefs.getString("${pendingKey}_ids", "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        return ids to expiresAt
    }

    private fun clearPendingPin(context: Context, pendingKey: String) {
        context.applicationContext.getSharedPreferences(PendingPrefs, Context.MODE_PRIVATE)
            .edit()
            .remove("${pendingKey}_ids")
            .remove("${pendingKey}_expires")
            .apply()
    }
}
