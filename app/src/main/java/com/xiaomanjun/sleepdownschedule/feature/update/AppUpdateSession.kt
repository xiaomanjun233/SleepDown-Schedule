package com.xiaomanjun.sleepdownschedule.feature.update

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.identity.AppDistribution
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One page's update interaction; download transport remains owned by GiteeAppUpdater. */
internal class AppUpdateSession(
    private val context: Context,
    private val scope: CoroutineScope,
    val versionName: String
) {
    var dialog by mutableStateOf<AppUpdateDialog?>(null)
        private set
    var availableRelease by mutableStateOf<GiteeReleaseInfo?>(null)
        private set
    private var downloaded by mutableStateOf<UpdateDownloadState.Completed?>(null)
    private var checkJob: Job? = null
    private var checkToken = 0L
    private var downloadJob: Job? = null
    private var downloadToken = 0L
    private var downloadInBackground = false

    val downloadedReleaseTag: String? get() = downloaded?.releaseTag

    fun dismiss() {
        when (dialog) {
            AppUpdateDialog.Checking -> {
                checkToken++
                checkJob?.cancel()
                checkJob = null
                dialog = null
            }
            is AppUpdateDialog.Downloading -> {
                // Keep UpdateDownloadForegroundService running; its notification handles install.
                downloadInBackground = true
                dialog = null
            }
            else -> dialog = null
        }
    }

    fun resumeInstall() {
        val apk = downloaded?.apk ?: return
        if (GiteeAppUpdater.canRequestPackageInstalls(context)) openInstaller(apk)
    }

    private fun openInstaller(apk: File) {
        if (GiteeAppUpdater.canRequestPackageInstalls(context)) {
            runCatching { GiteeAppUpdater.launchInstaller(context, apk) }
                .onSuccess { dialog = null }
                .onFailure { dialog = AppUpdateDialog.Error(it.readableUpdateMessage()) }
        } else {
            dialog = AppUpdateDialog.InstallPermissionRequired
        }
    }

    fun checkForUpdate(markDailyCheck: Boolean = true) {
        if (dialog is AppUpdateDialog.Checking || dialog is AppUpdateDialog.Downloading) return
        val token = ++checkToken
        checkJob?.cancel()
        dialog = AppUpdateDialog.Checking
        if (markDailyCheck) GiteeAppUpdater.markDailyCheckStarted(context)
        checkJob = scope.launch {
            try {
                val result = GiteeAppUpdater.checkForUpdate(context, versionName)
                if (token != checkToken || dialog !is AppUpdateDialog.Checking) return@launch
                dialog = result.fold(
                    onSuccess = { checked ->
                        GiteeAppUpdater.recordCheckResult(context, checked)
                        availableRelease = (checked as? GiteeUpdateCheckResult.UpdateAvailable)?.release
                        when (checked) {
                            is GiteeUpdateCheckResult.UpdateAvailable -> AppUpdateDialog.Available(checked.release)
                            is GiteeUpdateCheckResult.UpToDate -> AppUpdateDialog.UpToDate(checked.release.tagName)
                        }
                    },
                    onFailure = { AppUpdateDialog.Error(it.readableUpdateMessage()) }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (token == checkToken) checkJob = null
            }
        }
    }

    fun downloadAndInstall(release: GiteeReleaseInfo) {
        if (dialog is AppUpdateDialog.Downloading || dialog == AppUpdateDialog.InstallPermissionRequired) return
        if (release.apkUrl == null) {
            dialog = AppUpdateDialog.NoApk(release)
            return
        }
        val existingApk = downloaded?.takeIf { it.releaseTag == release.tagName }?.apk
        if (existingApk?.isFile == true) {
            openInstaller(existingApk)
            return
        }
        val token = ++downloadToken
        downloadInBackground = false
        downloadJob?.cancel()
        dialog = AppUpdateDialog.Downloading(release)
        downloadJob = scope.launch {
            try {
                val result = GiteeAppUpdater.downloadApk(context, release)
                if (token != downloadToken) return@launch
                val activeForeground = !downloadInBackground &&
                    (dialog as? AppUpdateDialog.Downloading)?.release?.tagName == release.tagName
                result.fold(
                    onSuccess = { apk ->
                        downloaded = UpdateDownloadState.Completed(release.tagName, apk)
                        if (activeForeground) openInstaller(apk)
                    },
                    onFailure = { error ->
                        if (activeForeground) dialog = AppUpdateDialog.Error(error.readableUpdateMessage())
                    }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (token == downloadToken) downloadJob = null
            }
        }
    }

    suspend fun checkDaily(loaded: Boolean, enabled: Boolean) {
        if (!loaded || !AppDistribution.supportsSelfUpdate) return
        GiteeAppUpdater.restoreCachedStatus(context, versionName)
        if (!enabled || !OnboardingConsentStore.hasPrivacyConsent(context) ||
            !GiteeAppUpdater.shouldRunDailyCheck(context)) return
        val token = checkToken
        GiteeAppUpdater.markDailyCheckStarted(context)
        GiteeAppUpdater.checkForUpdate(context, versionName).onSuccess { result ->
            GiteeAppUpdater.recordCheckResult(context, result)
            if (token == checkToken && dialog == null && result is GiteeUpdateCheckResult.UpdateAvailable) {
                availableRelease = result.release
                dialog = AppUpdateDialog.Available(result.release)
            }
        }
    }
}

@Composable
internal fun rememberAppUpdateSession(versionName: String? = null): AppUpdateSession {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentVersion = remember(context, versionName) {
        versionName ?: runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }
    return remember(context, scope, currentVersion) { AppUpdateSession(context, scope, currentVersion) }
}

@Composable
internal fun AutomaticAppUpdateCheck(session: AppUpdateSession, loaded: Boolean, enabled: Boolean) {
    LaunchedEffect(loaded, enabled, session) { session.checkDaily(loaded, enabled) }
}

@Composable
internal fun AppUpdateDialogHost(
    session: AppUpdateSession,
    config: ScheduleConfigEntity,
    onRetry: () -> Unit,
    onOpenRelease: (GiteeReleaseInfo) -> Unit,
    onOpenBackup: () -> Unit
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        session.resumeInstall()
    }
    AppUpdateDialogHost(
        dialog = session.dialog,
        config = config,
        onDismiss = session::dismiss,
        onRetry = onRetry,
        onDownload = session::downloadAndInstall,
        onOpenRelease = onOpenRelease,
        onOpenBackup = onOpenBackup,
        onRequestInstallPermission = {
            permissionLauncher.launch(GiteeAppUpdater.unknownSourcesSettingsIntent(context))
        }
    )
}
