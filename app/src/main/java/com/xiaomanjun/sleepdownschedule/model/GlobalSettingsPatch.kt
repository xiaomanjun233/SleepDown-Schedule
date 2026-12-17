package com.xiaomanjun.sleepdownschedule.model

import androidx.compose.runtime.Immutable

/**
 * Field-level patch for process-wide global settings.
 *
 * Only non-null fields are written onto the latest stored row inside a database transaction,
 * so retrying a transiently failed edit never overwrites a newer change to a sibling field
 * (for example, a Today Agent toggle committed while the retry was pending).
 */
@Immutable
data class GlobalSettingsPatch(
    val followSystemDarkMode: Boolean? = null,
    val darkMode: Boolean? = null,
    val dockAlignment: DockAlignment? = null,
    val defaultWallpaperStyle: DefaultWallpaperStyle? = null,
    val defaultHomeMode: HomeStartMode? = null,
    val hideFromRecents: Boolean? = null,
    val autoCheckUpdates: Boolean? = null,
    val notificationsEnabled: Boolean? = null,
    val notificationMode: NotificationMode? = null,
    val notificationLeadMinutes: Int? = null,
    val liveUpdateChipTextMode: LiveUpdateChipTextMode? = null,
    val liveUpdateActionsEnabled: Boolean? = null,
    val homeChromeBlurScale: Float? = null,
) {
    val isEmpty: Boolean
        get() = followSystemDarkMode == null &&
            darkMode == null &&
            dockAlignment == null &&
            defaultWallpaperStyle == null &&
            defaultHomeMode == null &&
            hideFromRecents == null &&
            autoCheckUpdates == null &&
            notificationsEnabled == null &&
            notificationMode == null &&
            notificationLeadMinutes == null &&
            liveUpdateChipTextMode == null &&
            liveUpdateActionsEnabled == null &&
            homeChromeBlurScale == null

    /** Overlay [newer] on top of this patch field-by-field, keeping earlier untouched fields. */
    fun overlay(newer: GlobalSettingsPatch): GlobalSettingsPatch = GlobalSettingsPatch(
        followSystemDarkMode = newer.followSystemDarkMode ?: followSystemDarkMode,
        darkMode = newer.darkMode ?: darkMode,
        dockAlignment = newer.dockAlignment ?: dockAlignment,
        defaultWallpaperStyle = newer.defaultWallpaperStyle ?: defaultWallpaperStyle,
        defaultHomeMode = newer.defaultHomeMode ?: defaultHomeMode,
        hideFromRecents = newer.hideFromRecents ?: hideFromRecents,
        autoCheckUpdates = newer.autoCheckUpdates ?: autoCheckUpdates,
        notificationsEnabled = newer.notificationsEnabled ?: notificationsEnabled,
        notificationMode = newer.notificationMode ?: notificationMode,
        notificationLeadMinutes = newer.notificationLeadMinutes ?: notificationLeadMinutes,
        liveUpdateChipTextMode = newer.liveUpdateChipTextMode ?: liveUpdateChipTextMode,
        liveUpdateActionsEnabled = newer.liveUpdateActionsEnabled ?: liveUpdateActionsEnabled,
        homeChromeBlurScale = newer.homeChromeBlurScale ?: homeChromeBlurScale,
    )

    companion object {
        fun fromGeneral(config: ScheduleConfigEntity): GlobalSettingsPatch = GlobalSettingsPatch(
            followSystemDarkMode = config.followSystemDarkMode,
            darkMode = config.darkMode,
            dockAlignment = config.dockAlignment,
            defaultWallpaperStyle = config.defaultWallpaperStyle,
            defaultHomeMode = config.defaultHomeMode,
            hideFromRecents = config.hideFromRecents,
            autoCheckUpdates = config.autoCheckUpdates,
        )

        fun diffGeneral(
            baseline: ScheduleConfigEntity,
            updated: ScheduleConfigEntity,
        ): GlobalSettingsPatch = GlobalSettingsPatch(
            followSystemDarkMode = updated.followSystemDarkMode.takeIf { it != baseline.followSystemDarkMode },
            darkMode = updated.darkMode.takeIf { it != baseline.darkMode },
            dockAlignment = updated.dockAlignment.takeIf { it != baseline.dockAlignment },
            defaultWallpaperStyle = updated.defaultWallpaperStyle.takeIf { it != baseline.defaultWallpaperStyle },
            defaultHomeMode = updated.defaultHomeMode.takeIf { it != baseline.defaultHomeMode },
            hideFromRecents = updated.hideFromRecents.takeIf { it != baseline.hideFromRecents },
            autoCheckUpdates = updated.autoCheckUpdates.takeIf { it != baseline.autoCheckUpdates },
        )

        fun fromNotification(config: ScheduleConfigEntity): GlobalSettingsPatch = GlobalSettingsPatch(
            notificationsEnabled = config.notificationsEnabled,
            notificationMode = config.notificationMode,
            notificationLeadMinutes = config.notificationLeadMinutes,
            liveUpdateChipTextMode = config.liveUpdateChipTextMode,
            liveUpdateActionsEnabled = config.liveUpdateActionsEnabled,
        )

        fun diffNotification(
            baseline: ScheduleConfigEntity,
            updated: ScheduleConfigEntity,
        ): GlobalSettingsPatch = GlobalSettingsPatch(
            notificationsEnabled = updated.notificationsEnabled.takeIf { it != baseline.notificationsEnabled },
            notificationMode = updated.notificationMode.takeIf { it != baseline.notificationMode },
            notificationLeadMinutes = updated.notificationLeadMinutes.takeIf { it != baseline.notificationLeadMinutes },
            liveUpdateChipTextMode = updated.liveUpdateChipTextMode.takeIf { it != baseline.liveUpdateChipTextMode },
            liveUpdateActionsEnabled = updated.liveUpdateActionsEnabled.takeIf { it != baseline.liveUpdateActionsEnabled },
        )

        fun diffGlobal(
            baseline: ScheduleConfigEntity,
            updated: ScheduleConfigEntity,
        ): GlobalSettingsPatch = diffGeneral(baseline, updated)
            .overlay(diffNotification(baseline, updated))
            .overlay(
                GlobalSettingsPatch(
                    homeChromeBlurScale = normalizedHomeChromeBlurScale(updated.homeChromeBlurScale)
                        .takeIf { it != normalizedHomeChromeBlurScale(baseline.homeChromeBlurScale) }
                )
            )
    }
}

fun ScheduleConfigEntity.applying(patch: GlobalSettingsPatch): ScheduleConfigEntity = copy(
    followSystemDarkMode = patch.followSystemDarkMode ?: followSystemDarkMode,
    darkMode = patch.darkMode ?: darkMode,
    dockAlignment = patch.dockAlignment ?: dockAlignment,
    defaultWallpaperStyle = patch.defaultWallpaperStyle ?: defaultWallpaperStyle,
    defaultHomeMode = patch.defaultHomeMode ?: defaultHomeMode,
    hideFromRecents = patch.hideFromRecents ?: hideFromRecents,
    autoCheckUpdates = patch.autoCheckUpdates ?: autoCheckUpdates,
    notificationsEnabled = patch.notificationsEnabled ?: notificationsEnabled,
    notificationMode = patch.notificationMode ?: notificationMode,
    notificationLeadMinutes = patch.notificationLeadMinutes ?: notificationLeadMinutes,
    liveUpdateChipTextMode = patch.liveUpdateChipTextMode ?: liveUpdateChipTextMode,
    liveUpdateActionsEnabled = patch.liveUpdateActionsEnabled ?: liveUpdateActionsEnabled,
    homeChromeBlurScale = patch.homeChromeBlurScale?.let(::normalizedHomeChromeBlurScale) ?: homeChromeBlurScale,
)
