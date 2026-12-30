package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.data.local.createAppDatabase
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository

import com.xiaomanjun.sleepdownschedule.core.analytics.InstallationAnalytics
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveOwner
import com.xiaomanjun.sleepdownschedule.feature.schedule.PersonalizationSaveCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.PersonalizationSaveOwner
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleRefreshCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleRefreshOwner
import com.xiaomanjun.sleepdownschedule.feature.schedule.refreshScheduleSurfaces
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ScheduleSurfaceRefreshOwner
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.app.widget.XiaomiVendorWidgetBridge
import com.xiaomanjun.sleepdownschedule.feature.widget.VendorWidgetBridge
import com.xiaomanjun.sleepdownschedule.feature.widget.VendorWidgetOwner
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceOwner
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.ManagedAiRemoteConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager
import com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt.ChatGptLoginService
import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.*
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleWorker
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession

import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.core.performance.*
import com.xiaomanjun.sleepdownschedule.core.wallpaper.clearHomeWallpaperCaches
import com.xiaomanjun.sleepdownschedule.core.wallpaper.shouldClearHomeWallpaperCaches
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.feature.reminder.LiveUpdateRecoveryWorker
import com.xiaomanjun.sleepdownschedule.feature.reminder.NotificationScheduler
import com.xiaomanjun.sleepdownschedule.feature.reminder.LegacyDndStateReceiver
import com.xiaomanjun.sleepdownschedule.feature.reminder.ReminderRecoveryBridge

import android.app.ActivityManager
import android.app.Application
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.os.Build
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import com.itos.coui.effect.CouiShaderWarmup
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupRestoreService
import com.xiaomanjun.sleepdownschedule.feature.agent.DayAgentRepository
import com.xiaomanjun.sleepdownschedule.feature.draftrevision.AgentImportRuntime
import com.xiaomanjun.sleepdownschedule.feature.importing.AiDraftReviser
import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportForegroundBridge
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceRepository
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseBridge
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import com.xiaomanjun.sleepdownschedule.platform.coloros.ColorOsStatusBarScrollToTop
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleThemeHooks

/**
 * Process-level dependency owner and lifecycle coordinator.
 *
 * Database schema and repair details stay in the data layer; the Application only
 * controls process-scoped instances and Android lifecycle integration.
 */
class CourseScheduleApp : Application(), ScheduleDataOwner, ScheduleRefreshOwner, ScheduleSurfaceRefreshOwner, GlobalSettingsSaveOwner,
    PersonalizationSaveOwner, ApplicationScopeOwner, WidgetAppearanceOwner, VendorWidgetOwner,
    AiDraftReviser by AiDraftReviser(AgentImportRuntime::revise) {

    override val vendorWidgetBridge: VendorWidgetBridge
        get() = XiaomiVendorWidgetBridge

    private val processExceptionHandler = CoroutineExceptionHandler { _, error ->
        Log.e("CourseScheduleApp", "Uncaught process background task failure", error)
    }

    override val applicationScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + processExceptionHandler
    )
    override val scheduleRefresh by lazy {
        ScheduleRefreshCoordinator(
            scope = applicationScope,
            refresh = { refreshScheduleSurfaces(this, repository) },
            onFailure = { Log.w("CourseScheduleApp", "Schedule surface refresh failed", it) }
        )
    }

    override fun requestScheduleSurfaceRefresh() {
        scheduleRefresh.request()
    }
    private val globalSettingsSaverLazy = lazy {
        GlobalSettingsSaveCoordinator(
            scope = applicationScope,
            persistPatch = repository::saveGlobalSettingsPatch,
            persistFullGlobal = repository::saveGlobalSettings,
            onSaved = scheduleRefresh::request,
            onFailure = { error ->
                Log.w("CourseScheduleApp", "Global settings save failed after retries", error)
            }
        )
    }
    override val globalSettingsSaver: GlobalSettingsSaveCoordinator by globalSettingsSaverLazy

    private val personalizationSaverLazy = lazy {
        PersonalizationSaveCoordinator(
            scope = applicationScope,
            persistSnapshot = repository::savePersonalizationSnapshot,
            onWallpaperChanged = {
                cleanupUnreferencedScheduleWallpapers(this, repository.referencedWallpaperUris())
            },
            onFailure = { error ->
                Log.w("CourseScheduleApp", "Personalization save failed after retries", error)
            }
        )
    }
    override val personalizationSaver: PersonalizationSaveCoordinator by personalizationSaverLazy

    override fun onCreate() {
        super.onCreate()
        CourseScheduleThemeHooks.visualEffectsHost = { content -> ProvideVisualEffects(content) }
        CourseScheduleThemeHooks.statusBarScrollToTop = { ColorOsStatusBarScrollToTop() }
        CourseScheduleThemeHooks.usesLegacyMorphWindow = ActivityTransitionCoordinator::usesLegacyMorphWindow
        CourseScheduleThemeHooks.hasAnchoredMorphSession = ActivityTransitionCoordinator::hasAnchoredMorphSession
        CourseScheduleThemeHooks.isHomeActivity = { it is MainActivity }
        AiImportForegroundBridge.controller = AiImportForegroundService.Controller
        ReminderRecoveryBridge.updateSchedule = LiveUpdateRecoveryWorker::updateSchedule
        ReminderRecoveryBridge.scheduleIslandCheckpoint = LiveUpdateRecoveryWorker::scheduleIslandCheckpoint
        CouiShaderWarmup.warmAsync(this)
        AppMaterialPreferences.load(this)
        com.xiaomanjun.sleepdownschedule.core.performance.GlowMaterialPreferences.load(this)
        com.xiaomanjun.sleepdownschedule.data.preferences.VisualEffectsPreferences.get(this)
        com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository.shared.restoreCachedIfAllowed(this)
        ChatGptAuthManager.initialize(this, ChatGptLoginService::class.java)
        AppIconManager.onIconApplied = { changed ->
            NotificationScheduler.refreshLiveUpdateIcon(this)
            if (changed) com.xiaomanjun.sleepdownschedule.feature.widget.providers.WidgetUpdates.refreshAllAsync(this)
        }
        AppIconManager.applyStoredMode(this)
        val refreshProfile = AutoRefreshScheduleStore.load(this)
        refreshProfile?.browserProfileName?.let { name ->
            runCatching { AutoRefreshWebSession.pruneRetiredProfiles(name) }
        }
        AutoRefreshScheduleWorker.ensureSchedule(this, refreshProfile)
        com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshWorker.ensureSchedule(this)
        OnboardingConsentStore.addChangeListener { app, change ->
            if (change == OnboardingConsentStore.Change.Revoked) {
                com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshWorker.cancelAll(app)
                com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh.cancelAll()
                AutoRefreshScheduleWorker.updateSchedule(app, null)
            }
        }
        com.xiaomanjun.sleepdownschedule.feature.backup.webdav.WebDavAutomation.schedule(this)
        SleepDownRemoteConfig.initialize(this, applicationScope,
            syncInstallation = { InstallationAnalytics(it).sync() },
            onBootstrapLoaded = { appContext ->
                com.xiaomanjun.sleepdownschedule.data.ai.FreeAiQuotaStore.syncBootstrapPolicy(
                    context = appContext,
                    policy = SleepDownRemoteConfig.state.value.bootstrap?.aiQuota,
                    serverTimeSeconds = SleepDownRemoteConfig.estimatedServerTimeSeconds()
                )
                ManagedAiRemoteConfig.activateResolvedProvider(appContext)
            },
            onBootstrapUpdated = AiImportSettingsStore::notifyRemoteConfigChanged)
        ActivityTransitionCoordinator.install(this)
        ColorOSCourseBridge.install(this, database)
        applicationScope.launch(Dispatchers.IO) { XiaomiSuperIsland.restoreInterruptedBypass(this@CourseScheduleApp) }
        ContextCompat.registerReceiver(
            this,
            CourseAlarmReceiver(),
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_USER_PRESENT) },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(this, TodayCoursesWidgetProvider(),
            IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_CONFIGURATION_CHANGED) },
            ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(
            this,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val app = context.applicationContext
                    com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository.shared.restoreCachedIfAllowed(app)
                    if (OnboardingConsentStore.hasPrivacyConsent(app) &&
                        com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences.get(app).current.isNetworkAllowed
                    ) {
                        applicationScope.launch {
                            com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository.shared.syncIfAllowed(app)
                        }
                    }
                }
            },
            IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // Before Android 10, interruption-filter broadcasts reach only registered receivers.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            ContextCompat.registerReceiver(
                this,
                LegacyDndStateReceiver(),
                IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                // Re-evaluate cached holiday windows immediately so expired festive themes turn off even offline.
                com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository.shared.restoreCachedIfAllowed(this@CourseScheduleApp)
                // Foreground background-sync triggers stay silent until the privacy policy is accepted.
                if (OnboardingConsentStore.hasPrivacyConsent(this@CourseScheduleApp)) {
                    com.xiaomanjun.sleepdownschedule.feature.backup.webdav.WebDavAutomation.checkOnForeground(this@CourseScheduleApp)
                    if (com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences.get(this@CourseScheduleApp).current.isNetworkAllowed) {
                        applicationScope.launch {
                            com.xiaomanjun.sleepdownschedule.data.festive.FestiveThemeRepository.shared.syncIfAllowed(this@CourseScheduleApp)
                        }
                    }
                }
                setTaskExcludedFromRecents(false)
                if (globalSettingsSaverLazy.isInitialized()) globalSettingsSaver.flushPending()
                if (personalizationSaverLazy.isInitialized()) personalizationSaver.flushPending()
                NotificationScheduler.requestRefresh(this@CourseScheduleApp)
            }

            override fun onStop(owner: LifecycleOwner) {
                // Some ColorOS/Oplus launchers remove the visible task when a launcher alias is
                // changed during an Activity return/theme handoff. Appearance changes record the
                // desired alias immediately, then publish it only after the process is backgrounded.
                AppIconManager.applyStoredMode(this@CourseScheduleApp)
                if (globalSettingsSaverLazy.isInitialized()) globalSettingsSaver.flushPending()
                if (personalizationSaverLazy.isInitialized()) personalizationSaver.flushPending()
                if (hideFromRecentsEnabled) setTaskExcludedFromRecents(true)
            }
        })
        applicationScope.launch(Dispatchers.IO) {
            cleanupPersistedAppData()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        NotificationScheduler.refreshLiveUpdateIcon(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (shouldClearHomeWallpaperCaches(level)) {
            clearHomeWallpaperCaches()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        clearHomeWallpaperCaches()
    }

    private fun setTaskExcludedFromRecents(excluded: Boolean) {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        activityManager.appTasks.forEach { task ->
            runCatching { task.setExcludeFromRecents(excluded) }
        }
    }

    private suspend fun cleanupPersistedAppData() {
        runCatching {
            BackupRestoreService(this, database).resumePending { cleanupAfterBackupRecovery() }
        }.onSuccess { results ->
            results.flatMap { it.warnings }.forEach { warning ->
                Log.w("CourseScheduleApp", "Backup restore resume: $warning")
            }
        }.onFailure { error ->
            Log.w("CourseScheduleApp", "Backup restore resume failed", error)
        }
    }

    private suspend fun cleanupAfterBackupRecovery() {
        cleanupTransientCacheData()
        runCatching {
            repository.ensureDefaults()
            repository.migrateLegacyPeriodSchemeLibrary(this)
            cleanupUnreferencedScheduleWallpapers(this, repository.referencedWallpaperUris())
            ScheduleSnapshotStore.cleanupUnreferenced(this, repository.referencedScheduleIds())
        }.onFailure { error ->
            Log.w("CourseScheduleApp", "Schedule wallpaper cleanup failed", error)
        }
        runCatching {
            widgetAppearanceRepository.ensureDefaults()
            widgetAppearanceRepository.cleanupUnreferencedFiles()
        }.onFailure { error ->
            Log.w("CourseScheduleApp", "Widget wallpaper cleanup failed", error)
        }
        runCatching {
            DayAgentRepository(this).cleanup(LocalDate.now())
        }.onFailure { error ->
            Log.w("CourseScheduleApp", "Agent history cleanup failed", error)
        }
    }

    private fun cleanupTransientCacheData(now: Long = System.currentTimeMillis()) {
        runCatching {
            com.xiaomanjun.sleepdownschedule.feature.update.GiteeAppUpdater.cleanupDownloads(this)
            File(cacheDir, "shared_schedules").listFiles().orEmpty()
                .filter { now - it.lastModified() >= TRANSIENT_CACHE_MAX_AGE_MILLIS }
                .forEach { it.delete() }
            cacheDir.listFiles().orEmpty()
                .filter {
                    it.isFile &&
                        it.name.startsWith("sleepdown_ai_pdf_") &&
                        now - it.lastModified() >= TRANSIENT_CACHE_MAX_AGE_MILLIS
                }
                .forEach { it.delete() }
        }.onFailure { error ->
            Log.w("CourseScheduleApp", "Transient cache cleanup failed", error)
        }
    }

    override val database: AppDatabase by lazy { createAppDatabase(this) }
    override val repository: ScheduleRepository by lazy { ScheduleRepository(database) }
    override val widgetAppearanceRepository: WidgetAppearanceRepository by lazy {
        WidgetAppearanceRepository(this, database)
    }

    private companion object {
        const val TRANSIENT_CACHE_MAX_AGE_MILLIS = 24L * 60L * 60L * 1_000L
    }
}
