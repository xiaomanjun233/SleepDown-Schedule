package com.xiaomanjun.sleepdownschedule.feature.onboarding

import com.xiaomanjun.sleepdownschedule.R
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
    val strings = LocalContext.current.resources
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
            title = strings.getString(R.string.guide_required),
            footer = strings.getString(R.string.guide_required_hint),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            OnboardingCouiValueRow(
                title = strings.getString(R.string.guide_notifications),
                summary = strings.getString(R.string.guide_notifications_hint),
                value = if (hasNotificationPermission) strings.getString(R.string.guide_granted) else strings.getString(R.string.guide_grant),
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
                title = strings.getString(R.string.guide_location),
                summary = strings.getString(R.string.guide_location_hint),
                value = if (hasLocationPermission) strings.getString(R.string.guide_granted) else strings.getString(R.string.guide_grant),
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
            title = strings.getString(R.string.guide_optional),
            footer = strings.getString(R.string.guide_optional_hint),
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            OnboardingCouiValueRow(
                title = strings.getString(R.string.guide_alarms),
                summary = strings.getString(R.string.guide_alarms_hint),
                value = if (hasExactAlarmPermission) strings.getString(R.string.guide_allowed) else strings.getString(R.string.guide_go_settings),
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
                title = strings.getString(R.string.guide_dnd),
                summary = strings.getString(R.string.guide_dnd_hint),
                value = if (hasDndPermission) strings.getString(R.string.guide_granted) else strings.getString(R.string.guide_go_settings),
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                },
            )
        }
    }
}
