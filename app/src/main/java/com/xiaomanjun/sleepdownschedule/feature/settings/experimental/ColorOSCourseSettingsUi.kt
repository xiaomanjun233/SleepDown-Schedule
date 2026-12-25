package com.xiaomanjun.sleepdownschedule.feature.settings.experimental

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.BuildConfig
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
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsValueRow
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseComponentInstaller
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseContract
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseDiagnostics
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseExperiment
import com.xiaomanjun.sleepdownschedule.feature.coloros.CourseComponentDownloadCheck
import com.xiaomanjun.sleepdownschedule.feature.update.GiteeAppUpdater
import com.xiaomanjun.sleepdownschedule.feature.update.UpdateDownloadState
import com.xiaomanjun.sleepdownschedule.model.AppState
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
internal fun ColorOSCourseSettingsSection(
    state: AppState,
    backdrop: Backdrop?
) {
    if (!BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var diagnostics by remember { mutableStateOf<ColorOSCourseDiagnostics?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var diagnosticRefresh by remember { mutableIntStateOf(0) }
    var refreshingDiagnostics by remember { mutableStateOf(false) }
    var componentError by remember { mutableStateOf<String?>(null) }
    var downloadedComponent by remember { mutableStateOf<File?>(null) }
    var checkingComponent by remember { mutableStateOf(false) }
    var componentStatus by remember { mutableStateOf<String?>(null) }
    val downloadState by GiteeAppUpdater.downloadState.collectAsStateWithLifecycle()
    val componentDownloadState = downloadState.takeIf(ColorOSCourseComponentInstaller::isComponentDownload)

    fun reload() { diagnosticRefresh++ }

    LaunchedEffect(diagnosticRefresh) {
        refreshingDiagnostics = true
        try {
            diagnostics = ColorOSCourseExperiment.diagnose(context)
        } finally {
            refreshingDiagnostics = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        reload()
    }

    fun installComponent(apk: File) {
        runCatching { GiteeAppUpdater.launchInstaller(context, apk) }
            .onFailure { componentError = it.message ?: context.getString(R.string.exp_component_open_installer_failed) }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val apk = downloadedComponent
        if (apk != null && GiteeAppUpdater.canRequestPackageInstalls(context)) {
            installComponent(apk)
        }
    }

    fun downloadOrInstallComponent() {
        if (checkingComponent || componentDownloadState is UpdateDownloadState.Downloading) return
        checkingComponent = true
        componentError = null
        componentStatus = null
        scope.launch {
            try {
                ColorOSCourseComponentInstaller.download(context).fold(
                    onSuccess = { result ->
                        when (result) {
                            is CourseComponentDownloadCheck.Install -> {
                                downloadedComponent = result.apk
                                componentStatus = context.getString(R.string.exp_component_found_install, result.versionName)
                                if (GiteeAppUpdater.canRequestPackageInstalls(context)) {
                                    installComponent(result.apk)
                                } else {
                                    installPermissionLauncher.launch(GiteeAppUpdater.unknownSourcesSettingsIntent(context))
                                }
                            }
                            is CourseComponentDownloadCheck.NoUpdate -> {
                                downloadedComponent = null
                                componentStatus = if (result.downloadedIsOlder) {
                                    context.getString(
                                        R.string.exp_component_newer_installed,
                                        result.installedVersionName,
                                        result.downloadedVersionName
                                    )
                                } else {
                                    context.getString(R.string.exp_component_up_to_date, result.installedVersionName)
                                }
                            }
                        }
                    },
                    onFailure = { componentError = it.message ?: context.getString(R.string.exp_component_download_failed) }
                )
            } finally {
                checkingComponent = false
            }
        }
    }

    val resources = context.resources
    val current = diagnostics
    val isHonor = current?.device?.isHonor ?: ColorOSCourseExperiment.deviceStatus().isHonor
    val supportedDevice = current?.device?.isColorOSFamily
        ?: ColorOSCourseExperiment.deviceStatus().isColorOSFamily
    val wakeUpConflict = current?.officialWakeUpConflict == true
    val proxyReady = current?.let { it.proxyIsSleepDown && it.proxyVersionSupported } == true
    val vendorName = stringResource(if (isHonor) R.string.exp_vendor_yoyo else R.string.exp_vendor_fluid_cloud)
    val componentSummary = current?.let {
        when {
            proxyReady -> stringResource(R.string.exp_component_installed, it.proxyVersionName)
            it.proxyIsSleepDown -> stringResource(R.string.exp_component_needs_update, it.proxyVersionName)
            wakeUpConflict -> stringResource(R.string.exp_component_wakeup_conflict)
            else -> stringResource(R.string.exp_component_not_installed)
        }
    } ?: stringResource(R.string.exp_checking)
    val syncSummary = when {
        current == null -> stringResource(R.string.exp_checking)
        !current.proxyProviderAccessible -> stringResource(R.string.exp_component_not_connected)
        !current.exportValid -> stringResource(R.string.exp_component_export_error)
        current.lastSystemQueryAt > 0 -> stringResource(
            R.string.exp_component_last_system_query,
            current.lastSystemQueryAt.toDisplayTime(resources)
        )
        else -> stringResource(R.string.exp_component_waiting_query)
    }
    val componentActionSubtitle = when {
        checkingComponent && componentDownloadState is UpdateDownloadState.Downloading ->
            componentDownloadState.progressPercent?.let { stringResource(R.string.exp_component_downloading_percent, it) }
                ?: stringResource(R.string.exp_component_downloading)
        checkingComponent -> stringResource(R.string.exp_component_checking_version)
        componentStatus != null -> componentStatus.orEmpty()
        componentDownloadState is UpdateDownloadState.Failed -> stringResource(R.string.exp_component_download_failed_retry)
        else -> componentSummary
    }
    val componentActionButton = when (val state = componentDownloadState) {
        is UpdateDownloadState.Downloading -> state.progressPercent?.let { "$it%" }
            ?: stringResource(R.string.exp_component_btn_downloading)
        else -> stringResource(
            when {
                checkingComponent -> R.string.exp_component_btn_checking
                proxyReady -> R.string.about_check_update
                else -> R.string.exp_component_btn_download_install
            }
        )
    }

    GlassPreferenceSection(vendorName) {
        SettingsGroup(
            backdrop = backdrop,
            config = state.config,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!wakeUpConflict && supportedDevice) {
                SettingsActionRow(
                    title = stringResource(R.string.exp_component_title),
                    subtitle = componentActionSubtitle,
                    buttonText = componentActionButton,
                    iconRes = R.drawable.ic_download,
                    backdrop = backdrop,
                    onClick = ::downloadOrInstallComponent
                )
            } else {
                SettingsValueRow(
                    stringResource(R.string.exp_component_title),
                    if (wakeUpConflict) componentSummary else stringResource(R.string.exp_component_unsupported)
                )
            }
            if (current?.proxyIsSleepDown == true) {
                SettingsDivider()
                SettingsActionRow(
                    title = stringResource(R.string.exp_resync_title),
                    subtitle = syncSummary,
                    buttonText = stringResource(R.string.exp_resync_btn),
                    iconRes = R.drawable.ic_refresh,
                    backdrop = backdrop,
                    onClick = {
                        ColorOSCourseExperiment.synchronizeFromUserAction(context)
                        reload()
                    }
                )
            }
            SettingsDivider()
            SettingsNavigationRow(stringResource(R.string.exp_help_title), onClick = {
                showHelp = true
                reload()
            })
        }
    }

    ExperimentalNotificationHelpSheet(
        visible = showHelp,
        config = state.config,
        refreshing = refreshingDiagnostics,
        onRefresh = ::reload,
        onDismiss = { showHelp = false },
    ) { sheetBackdrop ->
        item("tutorial") {
            GlassPreferenceSection(stringResource(R.string.exp_tutorial_section)) {
                SettingsGroup(sheetBackdrop, state.config) {
                    SettingsInfoRow(
                        title = stringResource(R.string.exp_configure_vendor, vendorName),
                        body = stringResource(
                            if (isHonor) R.string.exp_configure_honor_body
                            else R.string.exp_configure_coloros_body
                        )
                    )
                    if (current?.proxyIsSleepDown == true) {
                        SettingsDivider()
                        SettingsNavigationRow(stringResource(R.string.exp_component_startup_perm), onClick = { openCourseComponentSettings(context, startup = true) })
                        SettingsDivider()
                        SettingsNavigationRow(stringResource(R.string.exp_component_bg_run), onClick = { openCourseComponentSettings(context, startup = false) })
                    }
                    SettingsDivider()
                    SettingsInfoRow(
                        stringResource(R.string.exp_bg_run_title),
                        stringResource(if (isHonor) R.string.exp_bg_run_body_honor else R.string.exp_bg_run_body)
                    )
                    if (ColorOSCourseExperiment.allowsParallelLiveUpdate(context)) {
                        SettingsDivider()
                        SettingsInfoRow(
                            stringResource(R.string.exp_parallel_live_title),
                            stringResource(if (isHonor) R.string.exp_parallel_live_honor else R.string.exp_parallel_live_coloros)
                        )
                    }
                    SettingsDivider()
                    SettingsInfoRow(
                        stringResource(R.string.exp_test_course_title),
                        stringResource(R.string.exp_test_course_body)
                    )
                }
            }
        }
        item("diagnostics") {
            GlassPreferenceSection(stringResource(R.string.exp_diagnostics_section)) {
                SettingsGroup(sheetBackdrop, state.config) {
                    if (current == null) {
                        SettingsValueRow(stringResource(R.string.exp_diag_status), stringResource(R.string.exp_checking))
                    } else {
                        SettingsValueRow(stringResource(R.string.exp_diag_device), "${current.device.manufacturer} ${current.device.brand}")
                        SettingsDivider()
                        val support = stringResource(if (supportedDevice) R.string.exp_diag_supported else R.string.exp_diag_unsupported)
                        val systemVersion = current.device.colorOSVersion?.let { " · $it" }.orEmpty()
                        SettingsValueRow(stringResource(R.string.exp_diag_system_support), support + systemVersion)
                        SettingsDivider()
                        SettingsValueRow(stringResource(R.string.exp_component_title), componentSummary)
                        SettingsDivider()
                        SettingsValueRow(
                            stringResource(R.string.exp_diag_connection),
                            stringResource(if (current.proxyProviderAccessible) R.string.exp_diag_ok else R.string.exp_diag_disconnected)
                        )
                        SettingsDivider()
                        SettingsValueRow(
                            stringResource(R.string.exp_diag_course_read),
                            if (current.exportValid) {
                                stringResource(R.string.exp_diag_course_read_ok, current.todayCourseCount, current.tomorrowCourseCount)
                            } else stringResource(R.string.exp_diag_error)
                        )
                        SettingsDivider()
                        SettingsValueRow(stringResource(R.string.exp_diag_last_sync), current.lastRefreshAt.toDisplayTime(resources))
                        SettingsDivider()
                        SettingsValueRow(
                            stringResource(R.string.exp_diag_system_read),
                            if (current.lastSystemQueryAt > 0) {
                                current.lastSystemQueryAt.toDisplayTime(resources)
                            } else stringResource(R.string.exp_component_waiting_query)
                        )
                        if (current.lastSystemQueryPath.isNotBlank()) {
                            SettingsDivider()
                            SettingsValueRow(stringResource(R.string.exp_diag_read_path), current.lastSystemQueryPath)
                        }
                        current.error?.let { error ->
                            SettingsDivider()
                            SettingsInfoRow(stringResource(R.string.exp_diag_error_detail), error)
                        }
                    }
                }
            }
        }
    }

    componentError?.let { message ->
        LiquidAlertDialog(
            title = stringResource(R.string.exp_component_check_failed_title),
            message = message,
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.ui_got_it), LiquidAlertActionStyle.Primary) {
                    componentError = null
                }
            ),
            config = state.config,
            onDismissRequest = { componentError = null }
        )
    }
}

private fun openCourseComponentSettings(context: Context, startup: Boolean) {
    if (startup) {
        // This entry is exposed by current ColorOS. Other systems use app details.
        val opened = runCatching {
            context.startActivity(
                Intent("com.oplus.battery.permission.startup.StartupAppListActivity")
                    .setPackage("com.oplus.battery")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (opened) return
    }
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${ColorOSCourseContract.PROXY_PACKAGE}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

private fun Long?.toDisplayTime(resources: Resources): String {
    val timestamp = this?.takeIf { it > 0 } ?: return resources.getString(R.string.exp_none)
    return Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))
}
