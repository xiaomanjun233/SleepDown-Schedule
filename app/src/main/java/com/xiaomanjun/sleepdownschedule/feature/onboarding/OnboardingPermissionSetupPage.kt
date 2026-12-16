package com.xiaomanjun.sleepdownschedule.feature.onboarding

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences

/**
 * Step 7: Dedicated runtime & optional system permissions onboarding step
 * covering Notifications, Coarse Location (for Weather), Exact Alarms, and Auto-DND policy.
 */
@Composable
internal fun OnboardingPermissionSetupPage(
    title: String,
    reducedMotion: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()

    fun checkNotification(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun checkCoarseLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun checkExactAlarm(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun checkDndPolicy(): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    var hasNotificationPermission by remember(context) { mutableStateOf(checkNotification()) }
    var hasLocationPermission by remember(context) { mutableStateOf(checkCoarseLocation()) }
    var hasExactAlarmPermission by remember(context) { mutableStateOf(checkExactAlarm()) }
    var hasDndPermission by remember(context) { mutableStateOf(checkDndPolicy()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = checkNotification()
        hasLocationPermission = checkCoarseLocation()
        hasExactAlarmPermission = checkExactAlarm()
        hasDndPermission = checkDndPolicy()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || checkNotification()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val ok = granted || checkCoarseLocation()
        hasLocationPermission = ok
        if (ok) {
            DayAgentPreferences.setWeatherEnabled(context, true)
        }
    }

    OnboardingScrollableStepPage(
        step = OnboardingStep.PermissionSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "核心功能权限",
            footer = "所有权限均按需本地使用；可在此集中授权，也可稍后开启某项功能时再授权",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiValueRow(
                title = "通知权限",
                summary = "用于按时推送上课提醒、明日睡前提醒与实时活动",
                value = if (hasNotificationPermission) "已授权" else "去授权",
                onClick = {
                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= 33) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = "位置权限（今日天气）",
                summary = "仅读取系统大致位置查询附近天气并缓存在本机",
                value = if (hasLocationPermission) "已授权" else "去授权",
                onClick = {
                    if (!hasLocationPermission) {
                        locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                    }
                },
            )
        }

        CouiGroup(
            title = "增强体验（可选）",
            footer = "若暂不需要精确整点唤醒或上课自动勿扰，可直接点击「继续」进入下一步",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiValueRow(
                title = "精确闹钟与提醒",
                summary = "确保课前倒计时、实时活动与睡前提醒在后台准时触发",
                value = if (hasExactAlarmPermission) "已允许" else "去设置",
                onClick = {
                    if (Build.VERSION.SDK_INT >= 31) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    .setData(Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                    }
                },
            )

            CouiDivider(color = pageColors.divider)

            OnboardingCouiValueRow(
                title = "勿扰权限（上课自动勿扰）",
                summary = "仅用于在你授权后通过系统规则自动开启或恢复勿扰状态",
                value = if (hasDndPermission) "已授权" else "去设置",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                },
            )
        }
    }
}
