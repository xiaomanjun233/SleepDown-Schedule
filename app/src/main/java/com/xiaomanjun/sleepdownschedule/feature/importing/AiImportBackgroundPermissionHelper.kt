package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

/** One-time, non-blocking guidance for OEM background network restrictions. */
internal object AiImportBackgroundPermissionHelper {
    private const val PreferencesName = "ai_import_background_permission"
    internal const val TipShownKey = "ai_import_background_tip_shown"

    fun isBatteryOptimizationIgnored(context: Context): Boolean = runCatching {
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)

    fun shouldShowTip(context: Context): Boolean = shouldShowTip(
        batteryOptimizationIgnored = isBatteryOptimizationIgnored(context),
        tipAlreadyShown = preferences(context).getBoolean(TipShownKey, false)
    )

    internal fun shouldShowTip(
        batteryOptimizationIgnored: Boolean,
        tipAlreadyShown: Boolean
    ): Boolean = !batteryOptimizationIgnored && !tipAlreadyShown

    fun markTipShown(context: Context) {
        preferences(context).edit().putBoolean(TipShownKey, true).apply()
    }

    fun requestIntent(context: Context): Intent = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    )

    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(
        PreferencesName,
        Context.MODE_PRIVATE
    )
}

@Stable
internal class AiImportBackgroundPermissionGateState(
    private val context: Context
) {
    var showTip by mutableStateOf(false)
        private set

    private var pendingAction: (() -> Unit)? = null
    internal var launchPermissionRequest: (() -> Unit)? = null

    fun continueWithPermissionTip(action: () -> Unit) {
        if (!AiImportBackgroundPermissionHelper.shouldShowTip(context)) {
            action()
            return
        }
        // Persist before rendering so process recreation cannot turn this into a repeated prompt.
        AiImportBackgroundPermissionHelper.markTipShown(context)
        pendingAction = action
        showTip = true
    }

    fun cancelAndContinue() {
        showTip = false
        continuePendingAction()
    }

    fun requestPermission() {
        showTip = false
        launchPermissionRequest?.invoke() ?: continuePendingAction()
    }

    fun onPermissionRequestReturned() {
        // Re-read the system state as requested. Permission remains optional either way.
        AiImportBackgroundPermissionHelper.isBatteryOptimizationIgnored(context)
        continuePendingAction()
    }

    fun onPermissionRequestUnavailable() {
        continuePendingAction()
    }

    private fun continuePendingAction() {
        val action = pendingAction
        pendingAction = null
        action?.invoke()
    }
}

@Composable
internal fun rememberAiImportBackgroundPermissionGate(): AiImportBackgroundPermissionGateState {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appContext = context.applicationContext
    val state = remember(appContext) { AiImportBackgroundPermissionGateState(appContext) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        state.onPermissionRequestReturned()
    }
    state.launchPermissionRequest = {
        runCatching { launcher.launch(AiImportBackgroundPermissionHelper.requestIntent(context)) }
            .onFailure { state.onPermissionRequestUnavailable() }
    }
    return state
}

@Composable
internal fun AiImportBackgroundPermissionTip(
    state: AiImportBackgroundPermissionGateState,
    config: ScheduleConfigEntity
) {
    if (!state.showTip) return
    LiquidAlertDialog(
        title = stringResource(R.string.import_bg_perm_title),
        message = stringResource(R.string.import_bg_perm_message),
        actions = listOf(
            LiquidAlertAction(
                label = stringResource(R.string.action_cancel),
                style = LiquidAlertActionStyle.Cancel,
                onClick = state::cancelAndContinue
            ),
            LiquidAlertAction(
                label = stringResource(R.string.import_bg_perm_enable),
                style = LiquidAlertActionStyle.Primary,
                onClick = state::requestPermission
            )
        ),
        config = config,
        onDismissRequest = state::cancelAndContinue
    )
}
