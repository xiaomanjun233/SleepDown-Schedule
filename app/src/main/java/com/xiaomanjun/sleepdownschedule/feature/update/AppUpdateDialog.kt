package com.xiaomanjun.sleepdownschedule.feature.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertDialog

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
    backdrop: Backdrop?,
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
            title = "正在检查更新",
            message = "正在获取最新版本信息…",
            actions = listOf(LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel, onClick = onDismiss)),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Available -> {
            val release = dialog.release
            val notes = release.notes.trim().ifBlank { "暂无更新说明。" }
            LiquidAlertDialog(
                title = "发现新版本 ${release.name}",
                message = "$notes\n\n将从 Gitee 下载安装包，下载完成后需确认安装。",
                actions = listOf(
                    LiquidAlertAction("稍后", LiquidAlertActionStyle.Cancel, onClick = onDismiss),
                    LiquidAlertAction("下载并安装", LiquidAlertActionStyle.Primary) { onDownload(release) }
                ),
                config = config,
                onDismissRequest = onDismiss
            )
        }
        is AppUpdateDialog.UpToDate -> LiquidAlertDialog(
            title = "已是最新版本",
            message = "当前已是最新版本（${dialog.latestTag}）。",
            actions = listOf(LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary, onClick = onDismiss)),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Downloading -> LiquidAlertDialog(
            title = "正在下载 ${dialog.release.name}",
            message = "正在从 Gitee 下载安装包，返回或切到后台后仍会继续下载，进度可在通知栏查看。",
            actions = listOf(
                LiquidAlertAction(
                    "后台下载",
                    LiquidAlertActionStyle.Secondary,
                    onClick = onDismiss
                )
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.NoApk -> LiquidAlertDialog(
            title = "暂未提供安装包",
            message = "已发现新版本 ${dialog.release.name}，但暂未附带安装包。可前往发布页查看或使用备用下载。",
            actions = listOf(
                LiquidAlertAction("备用下载", LiquidAlertActionStyle.Secondary, onClick = onOpenBackup),
                LiquidAlertAction("打开发布页", LiquidAlertActionStyle.Primary) { onOpenRelease(dialog.release) }
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        is AppUpdateDialog.Error -> LiquidAlertDialog(
            title = "检查更新失败",
            message = dialog.message,
            actions = listOf(
                LiquidAlertAction("备用下载", LiquidAlertActionStyle.Secondary, onClick = onOpenBackup),
                LiquidAlertAction("重试", LiquidAlertActionStyle.Primary, onClick = onRetry)
            ),
            config = config,
            onDismissRequest = onDismiss
        )
        AppUpdateDialog.InstallPermissionRequired -> LiquidAlertDialog(
            title = "允许安装更新",
            message = "请先开启「安装未知应用」权限，授权返回后将继续安装更新。",
            actions = listOf(
                LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel, onClick = onDismiss),
                LiquidAlertAction("去授权", LiquidAlertActionStyle.Primary, onClick = onRequestInstallPermission)
            ),
            config = config,
            onDismissRequest = onDismiss
        )
    }
}

internal fun Throwable.readableUpdateMessage(): String =
    message?.takeIf { it.isNotBlank() } ?: "网络请求或安装包处理失败，请稍后重试。"
