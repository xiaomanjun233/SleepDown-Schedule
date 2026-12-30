package com.xiaomanjun.sleepdownschedule.feature.update

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

internal sealed interface AppUpdateDialog {
    data object Checking : AppUpdateDialog
    data class Available(val release: GiteeReleaseInfo) : AppUpdateDialog
    data class UpToDate(val latestTag: String) : AppUpdateDialog
    data class Downloading(val release: GiteeReleaseInfo) : AppUpdateDialog
    data class NoApk(val release: GiteeReleaseInfo) : AppUpdateDialog
    data class Error(val message: String) : AppUpdateDialog
    data object InstallPermissionRequired : AppUpdateDialog
}

@Composable
internal fun AppUpdateDialogHost(
    dialog: AppUpdateDialog?,
    config: ScheduleConfigEntity,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (GiteeReleaseInfo) -> Unit,
    onOpenRelease: (GiteeReleaseInfo) -> Unit,
    onOpenBackup: () -> Unit,
    onRequestInstallPermission: () -> Unit
) {
    when (dialog) {
        null -> Unit
        AppUpdateDialog.Checking -> LiquidAlertDialog(
            title = stringResource(R.string.update_dialog_checking_title),
            message = stringResource(R.string.update_dialog_checking_message),
            actions = listOf(LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel, onClick = onDismiss)),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Available -> {
            val release = dialog.release
            val notes = release.notes.trim().ifBlank { stringResource(R.string.update_dialog_no_notes) }
            LiquidAlertDialog(
                title = stringResource(R.string.update_dialog_available_title, release.name),
                message = stringResource(R.string.update_dialog_available_message, notes),
                actions = listOf(
                    LiquidAlertAction(stringResource(R.string.update_dialog_later), LiquidAlertActionStyle.Cancel, onClick = onDismiss),
                    LiquidAlertAction(stringResource(R.string.update_download_and_install), LiquidAlertActionStyle.Primary) { onDownload(release) }
                ),
                config = config,
                onDismissRequest = onDismiss
            )
        }
        is AppUpdateDialog.UpToDate -> LiquidAlertDialog(
            title = stringResource(R.string.update_up_to_date),
            message = stringResource(R.string.update_dialog_up_to_date_message, dialog.latestTag),
            actions = listOf(LiquidAlertAction(stringResource(R.string.ui_got_it), LiquidAlertActionStyle.Primary, onClick = onDismiss)),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Downloading -> LiquidAlertDialog(
            title = stringResource(R.string.update_dialog_downloading_title, dialog.release.name),
            message = stringResource(R.string.update_dialog_downloading_message),
            actions = listOf(
                LiquidAlertAction(
                    stringResource(R.string.update_dialog_background_download),
                    LiquidAlertActionStyle.Secondary,
                    onClick = onDismiss
                )
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.NoApk -> LiquidAlertDialog(
            title = stringResource(R.string.update_dialog_no_apk_title),
            message = stringResource(R.string.update_dialog_no_apk_message, dialog.release.name),
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.update_backup_download), LiquidAlertActionStyle.Secondary, onClick = onOpenBackup),
                LiquidAlertAction(stringResource(R.string.update_dialog_open_release_page), LiquidAlertActionStyle.Primary) { onOpenRelease(dialog.release) }
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Error -> LiquidAlertDialog(
            title = stringResource(R.string.update_check_failed),
            message = dialog.message,
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.update_backup_download), LiquidAlertActionStyle.Secondary, onClick = onOpenBackup),
                LiquidAlertAction(stringResource(R.string.update_retry), LiquidAlertActionStyle.Primary, onClick = onRetry)
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        AppUpdateDialog.InstallPermissionRequired -> LiquidAlertDialog(
            title = stringResource(R.string.update_dialog_install_perm_title),
            message = stringResource(R.string.update_dialog_install_perm_message),
            actions = listOf(
                LiquidAlertAction(stringResource(R.string.ui_cancel), LiquidAlertActionStyle.Cancel, onClick = onDismiss),
                LiquidAlertAction(stringResource(R.string.update_dialog_go_authorize), LiquidAlertActionStyle.Primary, onClick = onRequestInstallPermission)
            ),
            config = config,
            onDismissRequest = onDismiss
        )
    }
}

internal fun Throwable.readableUpdateMessage(resources: Resources? = null): String =
    message?.takeIf { it.isNotBlank() }
        ?: resources?.getString(R.string.update_default_error)
        ?: "网络请求或安装包处理失败，请稍后重试。"
