package com.xiaomanjun.sleepdownschedule.feature.settings.experimental

import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationModes
import com.xiaomanjun.sleepdownschedule.feature.experimental.ExperimentalNotificationMode
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsValueRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ExperimentalNotificationSettingsRow(
    selected: ExperimentalNotificationMode,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    onSelected: (ExperimentalNotificationMode) -> Unit
) {
    val strings = LocalContext.current.resources
    val modes = remember { ExperimentalNotificationModes.available() }
    SleepDownLiquidDropdownPreference(
        items = modes.map { strings.getString(it.labelRes) },
        selectedIndex = modes.indexOf(selected).coerceAtLeast(0),
        title = strings.getString(R.string.exp_notification_style),
        backdrop = backdrop,
        config = config,
        selectedBadgeText = if (selected.experimental) strings.getString(R.string.settings_experimental) else null,
        maxHeight = 320.dp,
        onSelectedIndexChange = { index -> onSelected(modes[index.coerceIn(modes.indices)]) }
    )
}

@Composable
internal fun XiaomiSuperIslandSettingsSection(config: ScheduleConfigEntity, backdrop: Backdrop?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemSupported = remember { XiaomiSuperIsland.isSystemSupported() }
    var shizukuRunning by remember { mutableStateOf(false) }
    var shizukuAuthorized by remember { mutableStateOf(false) }
    var rootAuthorized by remember { mutableStateOf(false) }
    var focusPermission by remember { mutableStateOf<Boolean?>(null) }
    var focusPermissionChecked by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var requestingShizuku by remember { mutableStateOf(false) }
    var requestingRoot by remember { mutableStateOf(false) }
    var showAuthorization by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var diagnosticRefresh by remember { mutableIntStateOf(0) }
    var refreshingDiagnostics by remember { mutableStateOf(false) }
    val permissionRequest = remember { arrayOfNulls<() -> Unit>(1) }
    var options by remember { mutableStateOf(XiaomiSuperIsland.options(context)) }

    fun refresh() { diagnosticRefresh++ }

    LaunchedEffect(diagnosticRefresh) {
        refreshingDiagnostics = true
        try {
            shizukuRunning = XiaomiSuperIsland.isShizukuRunning()
            shizukuAuthorized = XiaomiSuperIsland.isShizukuAuthorized()
            rootAuthorized = XiaomiSuperIsland.isRootAuthorized(context)
            focusPermission = withContext(Dispatchers.IO) { XiaomiSuperIsland.focusPermission(context) }
            focusPermissionChecked = true
        } finally {
            refreshingDiagnostics = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    DisposableEffect(context) {
        val stop = XiaomiSuperIsland.observeShizukuState { scope.launch { refresh() } }
        onDispose { permissionRequest[0]?.invoke(); stop() }
    }

    val strings = context.resources
    val shizukuDownload = Uri.parse("https://shizuku.rikka.app/download/")
    val authorizationBusy = requestingShizuku || requestingRoot || restoring
    val authorizationStatus = strings.getString(
        when {
            restoring -> R.string.exp_island_auth_restoring
            requestingShizuku -> R.string.exp_island_auth_waiting_shizuku
            requestingRoot -> R.string.exp_island_auth_verifying_root
            shizukuAuthorized -> R.string.exp_island_auth_shizuku_ok
            rootAuthorized -> R.string.exp_island_auth_root_ok
            else -> R.string.exp_island_auth_choose
        }
    )
    val focusStatus = strings.getString(
        when {
            !focusPermissionChecked -> R.string.exp_checking
            focusPermission == true -> R.string.exp_island_focus_on
            focusPermission == false -> R.string.exp_island_focus_off
            else -> R.string.exp_island_focus_unknown
        }
    )

    suspend fun finishAuthorization() {
        restoring = true
        try {
            withContext(Dispatchers.IO) { XiaomiSuperIsland.restoreInterruptedBypass(context) }
        } finally {
            restoring = false
        }
        NotificationScheduler.requestReschedule(context)
        refresh()
    }

    fun authorizeShizuku() {
        if (authorizationBusy) return
        if (!XiaomiSuperIsland.isShizukuRunning()) {
            val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                ?: Intent(Intent.ACTION_VIEW, shizukuDownload)
            context.startActivity(launch)
            return
        }
        requestingShizuku = true
        permissionRequest[0] = XiaomiSuperIsland.requestShizukuPermission { granted ->
            scope.launch {
                requestingShizuku = false
                shizukuAuthorized = granted
                if (granted) finishAuthorization()
                else android.widget.Toast.makeText(context,
                    context.getString(R.string.exp_island_shizuku_denied),
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun authorizeRoot() {
        if (authorizationBusy) return
        requestingRoot = true
        scope.launch {
            try {
                rootAuthorized = withContext(Dispatchers.IO) { XiaomiSuperIsland.requestRootAuthorization(context) }
                if (rootAuthorized) finishAuthorization()
            } finally {
                requestingRoot = false
            }
        }
    }

    GlassPreferenceSection(strings.getString(R.string.exp_island_section)) {
        SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
            SettingsNavigationRow(strings.getString(R.string.exp_island_auth_method), authorizationStatus, enabled = !authorizationBusy) {
                showAuthorization = true
            }
            SettingsDivider()
            SettingsNavigationRow(strings.getString(R.string.exp_island_focus_notif), focusStatus) {
                context.startActivity(NotificationScheduler.notificationSettingsIntent(context))
            }
            SettingsDivider()
            SettingsNavigationRow(strings.getString(R.string.exp_help_title)) {
                showHelp = true
                refresh()
            }
        }
    }
    GlassPreferenceSection(strings.getString(R.string.exp_island_display_section)) {
        SettingsGroup(backdrop, config, Modifier.fillMaxWidth()) {
            val leftChoices = listOf(
                strings.getString(R.string.exp_island_opt_course_name),
                strings.getString(R.string.exp_island_opt_location),
                strings.getString(R.string.exp_island_opt_next_event)
            )
            val rightChoices = listOf(
                strings.getString(R.string.exp_island_opt_course_name),
                strings.getString(R.string.exp_island_opt_location),
                strings.getString(R.string.exp_island_opt_countdown)
            )
            SleepDownLiquidDropdownPreference(
                items = leftChoices,
                selectedIndex = options.left,
                title = strings.getString(R.string.exp_island_left),
                backdrop = backdrop,
                config = config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onSelectedIndexChange = { mode ->
                    XiaomiSuperIsland.setLeft(context, mode)
                    options = XiaomiSuperIsland.options(context)
                    NotificationScheduler.requestRefresh(context)
                }
            )
            SettingsDivider()
            SleepDownLiquidDropdownPreference(
                items = rightChoices,
                selectedIndex = options.right,
                title = strings.getString(R.string.exp_island_right),
                backdrop = backdrop,
                config = config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onSelectedIndexChange = { mode ->
                    XiaomiSuperIsland.setRight(context, mode)
                    options = XiaomiSuperIsland.options(context)
                    NotificationScheduler.requestRefresh(context)
                }
            )
            SettingsDivider()
            SleepDownLiquidDropdownPreference(
                items = listOf(
                    strings.getString(R.string.exp_island_opt_course_name),
                    strings.getString(R.string.exp_island_opt_location)
                ),
                selectedIndex = options.aod,
                title = strings.getString(R.string.exp_island_aod),
                backdrop = backdrop,
                config = config,
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onSelectedIndexChange = { mode ->
                    XiaomiSuperIsland.setAod(context, mode)
                    options = XiaomiSuperIsland.options(context)
                    NotificationScheduler.requestRefresh(context)
                }
            )
            SettingsDivider()
            SettingsToggleRow(
                strings.getString(R.string.exp_island_expand_glow),
                strings.getString(R.string.exp_island_expand_glow_summary),
                options.expandGlow, backdrop
            ) { enabled ->
                XiaomiSuperIsland.setExpandGlow(context, enabled)
                options = XiaomiSuperIsland.options(context)
                NotificationScheduler.requestRefresh(context)
            }
        }
    }

    if (showAuthorization) {
        LiquidAlertDialog(
            title = strings.getString(R.string.exp_island_auth_method),
            message = strings.getString(R.string.exp_island_auth_dialog_message),
            actions = listOf(
                LiquidAlertAction("Shizuku", LiquidAlertActionStyle.Primary) {
                    showAuthorization = false
                    authorizeShizuku()
                },
                LiquidAlertAction("root", LiquidAlertActionStyle.Secondary) {
                    showAuthorization = false
                    authorizeRoot()
                },
                LiquidAlertAction(strings.getString(R.string.ui_cancel), LiquidAlertActionStyle.Cancel) { showAuthorization = false },
            ),
            config = config,
            onDismissRequest = { showAuthorization = false },
        )
    }

    ExperimentalNotificationHelpSheet(
        visible = showHelp,
        config = config,
        refreshing = refreshingDiagnostics,
        onRefresh = ::refresh,
        onDismiss = { showHelp = false },
    ) { sheetBackdrop ->
        item("tutorial") {
            GlassPreferenceSection(strings.getString(R.string.exp_tutorial_section)) {
                SettingsGroup(sheetBackdrop, config) {
                    SettingsInfoRow(
                        strings.getString(R.string.exp_island_enable_title),
                        strings.getString(R.string.exp_island_enable_body)
                    )
                    SettingsDivider()
                    SettingsInfoRow(
                        strings.getString(R.string.exp_island_shizuku_title),
                        strings.getString(R.string.exp_island_shizuku_body)
                    )
                    if (!shizukuRunning) {
                        SettingsDivider()
                        SettingsNavigationRow(strings.getString(R.string.exp_island_download_shizuku)) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, shizukuDownload))
                        }
                    }
                    SettingsDivider()
                    SettingsInfoRow(
                        strings.getString(R.string.exp_island_test_title),
                        strings.getString(R.string.exp_island_test_body)
                    )
                }
            }
        }
        item("diagnostics") {
            GlassPreferenceSection(strings.getString(R.string.exp_diagnostics_section)) {
                SettingsGroup(sheetBackdrop, config) {
                    SettingsValueRow(
                        strings.getString(R.string.exp_island_diag_system),
                        strings.getString(
                            if (systemSupported) R.string.exp_island_diag_detected
                            else R.string.exp_island_diag_not_detected
                        )
                    )
                    SettingsDivider()
                    SettingsValueRow(strings.getString(R.string.exp_island_diag_focus_perm), focusStatus)
                    SettingsDivider()
                    SettingsValueRow(
                        "Shizuku",
                        strings.getString(
                            when {
                                !shizukuRunning -> R.string.exp_island_diag_not_running
                                !shizukuAuthorized -> R.string.exp_island_diag_unauthorized
                                else -> R.string.exp_island_diag_authorized
                            }
                        )
                    )
                    SettingsDivider()
                    SettingsValueRow(
                        "root",
                        strings.getString(
                            if (rootAuthorized) R.string.exp_island_diag_authorized
                            else R.string.exp_island_diag_unauthorized
                        )
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = strings.getString(R.string.exp_island_reopen_title),
                        subtitle = strings.getString(R.string.exp_island_reopen_summary),
                        buttonText = strings.getString(R.string.update_retry),
                        iconRes = R.drawable.ic_refresh,
                        backdrop = sheetBackdrop,
                        onClick = { NotificationScheduler.reopenCurrentIsland(context) },
                    )
                }
            }
        }
    }
}
