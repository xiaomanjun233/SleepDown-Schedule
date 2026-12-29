package com.xiaomanjun.sleepdownschedule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsetsController
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomanjun.sleepdownschedule.app.state.*
import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveOwner
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import com.xiaomanjun.sleepdownschedule.app.entrypoints.VersionWelcomeActivity
import com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeEntry
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.CrossActivityTransitionHost
import com.xiaomanjun.sleepdownschedule.transition.PlatformSharedViewKitApi
import com.xiaomanjun.sleepdownschedule.transition.TransitionFeatureGate
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayloadStore
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteCatalog
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.TransitionSessionState
import com.xiaomanjun.sleepdownschedule.transition.transitionSessionIdOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val OpenScheduleWeekExtra = "com.xiaomanjun.sleepdownschedule.extra.OPEN_SCHEDULE_WEEK"
internal const val OpenOnboardingImportExtra = "com.xiaomanjun.sleepdownschedule.extra.OPEN_ONBOARDING_IMPORT"
class MainActivity : LocalizedActivity() {
    private val pendingExternalBackup = MutableStateFlow<Uri?>(null)
    private val pendingExternalIcsUri = MutableStateFlow<Uri?>(null)
    private val pendingExternalIcsUriFlow = pendingExternalIcsUri.asStateFlow()
    private val pendingScheduleWeek = MutableStateFlow<Int?>(null)
    private val pendingOnboardingImport = MutableStateFlow(false)
    private val startupContentReady = AtomicBoolean(false)
    private var startupPreDrawListener: ViewTreeObserver.OnPreDrawListener? = null
    private var inlineWelcomeVisible by mutableStateOf(false)
    private var prepareFirstLaunch by mutableStateOf(false)
    private var inlineWelcomeMode by mutableStateOf(com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeMode.ColorOsOnboarding)
    private var prepareInlineHome by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val welcomeSession = TransitionPayloadStore.session(intent.transitionSessionIdOrNull())
            ?.takeIf { it.routeId == TransitionRouteId.WelcomeToHome }
        if (welcomeSession != null) ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val splashPrefs = getSharedPreferences("sleepdown_splash_theme", Context.MODE_PRIVATE)
            if (splashPrefs.contains("mode")) {
                runCatching { splashScreen.setSplashScreenTheme(0) }
                splashPrefs.edit().clear().apply()
            }
        }
        val restoreInlineWelcome = savedInstanceState?.getBoolean(InlineWelcomeVisibleState) == true
        if (welcomeSession == null && (restoreInlineWelcome || VersionWelcomeEntry.shouldShow(this, intent))) {
            val resolvedMode = VersionWelcomeEntry.modeForIntent(this, intent)
            prepareFirstLaunch = if (restoreInlineWelcome) {
                savedInstanceState.getBoolean(InlineFirstLaunchState)
            } else VersionWelcomeEntry.shouldPrepareFirstLaunch(this, intent)
            VersionWelcomeEntry.consumeReplay(intent)
            if (!restoreInlineWelcome && useNativeWelcome()) {
                showVersionWelcome(resolvedMode)
                return
            }
            inlineWelcomeMode = resolvedMode
            inlineWelcomeVisible = true
        }
        acceptEntryIntent(intent)
        WindowCompat.setDecorFitsSystemWindows(window, Build.VERSION.SDK_INT < 35)
        if (welcomeSession != null) ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        val contentRoot = findViewById<View>(android.R.id.content)
        val systemBars = WindowCompat.getInsetsController(window, contentRoot)
        startupPreDrawListener = ViewTreeObserver.OnPreDrawListener {
            if (inlineWelcomeVisible || startupContentReady.get()) {
                startupPreDrawListener?.let { listener ->
                    if (contentRoot.viewTreeObserver.isAlive) {
                        contentRoot.viewTreeObserver.removeOnPreDrawListener(listener)
                    }
                }
                startupPreDrawListener = null
                true
            } else {
                false
            }
        }.also(contentRoot.viewTreeObserver::addOnPreDrawListener)
        setContent {
            val dataOwner = application.scheduleData
            val globalSettingsSaver = (application as GlobalSettingsSaveOwner).globalSettingsSaver
            val viewModel: ScheduleViewModel = viewModel(
                factory = ScheduleViewModelFactory(application, dataOwner.repository)
            )
            val themeSlice by viewModel.themeSlice.collectAsStateWithLifecycle()
            val externalIcsUri by pendingExternalIcsUriFlow.collectAsStateWithLifecycle()
            val backupUri by pendingExternalBackup.collectAsStateWithLifecycle()
            LaunchedEffect(backupUri, inlineWelcomeVisible) {
                val source = backupUri ?: return@LaunchedEffect
                if (!inlineWelcomeVisible && OnboardingConsentStore.hasPrivacyConsent(this@MainActivity)) {
                    pendingExternalBackup.compareAndSet(source, null)
                    this@MainActivity.intent.data = null
                    startActivity(Intent(this@MainActivity, SettingsDetailActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .setData(source)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
            val requestedScheduleWeek by pendingScheduleWeek.collectAsStateWithLifecycle()
            val openOnboardingImport by pendingOnboardingImport.collectAsStateWithLifecycle()
            var homeReady by remember { mutableStateOf(false) }
            var prepareHomeReveal by remember { mutableStateOf(false) }
            var lightWelcomeNavigation by remember { mutableStateOf(false) }
            val homeRevealLayer = rememberGraphicsLayer()
            val homeRevealRecordedKey = remember { java.util.concurrent.atomic.AtomicReference<Any?>(null) }
            var homeRevealLayerReady by remember { mutableStateOf(false) }
            val homeRevealActive = remember { AtomicBoolean(false) }
            var homeExitFreezeActive by remember { mutableStateOf(false) }
            var welcomeEffectsVisible by remember { mutableStateOf(inlineWelcomeVisible) }
            var statusBarsHiddenByWelcome by remember { mutableStateOf(false) }
            val welcomeSchedulesState = if (inlineWelcomeVisible || homeExitFreezeActive) {
                viewModel.allSchedulesState.collectAsStateWithLifecycle().value
            } else {
                null
            }
            val welcomeState = welcomeSession?.state?.collectAsStateWithLifecycle()?.value
            val nativeWelcomeOpening = welcomeState != null && !welcomeState.terminal && welcomeState != TransitionSessionState.Open
            val welcomeOpening = nativeWelcomeOpening || inlineWelcomeVisible
            val darkTheme = appUsesDarkTheme(themeSlice)
            LaunchedEffect(inlineWelcomeVisible) {
                if (inlineWelcomeVisible) {
                    welcomeEffectsVisible = true
                } else {
                    homeRevealActive.set(false)
                    // Spread teardown across separate frames so InlineVersionWelcome disposal,
                    // live Home re-rasterization, and CourseScheduleAppUi post-welcome recomposition
                    // never collide on a single handoff frame.
                    if (homeExitFreezeActive) {
                        androidx.compose.runtime.withFrameNanos { }
                        homeExitFreezeActive = false
                    }
                    homeRevealLayerReady = false
                    homeRevealRecordedKey.set(null)
                    homeRevealLayer.clip = false
                    homeRevealLayer.setRectOutline()
                    homeRevealLayer.compositingStrategy = CompositingStrategy.Auto
                    if (welcomeEffectsVisible) {
                        delay(160L)
                        welcomeEffectsVisible = false
                    }
                }
            }
            CourseScheduleTheme(theme = themeSlice) {
                val visualMode = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.effectiveMode
                val homeRevealSnapshotKey = remember(homeReady, themeSlice, welcomeSchedulesState, visualMode) {
                    listOf(homeReady, themeSlice, welcomeSchedulesState, visualMode)
                }
                LaunchedEffect(homeRevealSnapshotKey, inlineWelcomeVisible) {
                    if (inlineWelcomeVisible && !homeRevealActive.get()) {
                        homeRevealLayerReady = false
                    }
                }
                val view = LocalView.current
                val useOffscreenHomeReveal = Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated
                val freezeHomeForInlineWelcome =
                    ((inlineWelcomeVisible && prepareInlineHome && prepareHomeReveal) || homeExitFreezeActive) &&
                        homeReady && useOffscreenHomeReveal
                LaunchedEffect(inlineWelcomeVisible, prepareInlineHome, prepareHomeReveal, homeReady, useOffscreenHomeReveal) {
                    if (inlineWelcomeVisible && prepareInlineHome && prepareHomeReveal && homeReady && useOffscreenHomeReveal) {
                        homeExitFreezeActive = true
                    }
                }
                val timetable: @Composable () -> Unit = {
                    val homeSemantics = if (inlineWelcomeVisible) Modifier.clearAndSetSemantics {} else Modifier
                    val homeFreezeModifier = if (freezeHomeForInlineWelcome) {
                        Modifier.drawWithContent {
                            val frameSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                            if (frameSize.width <= 0 || frameSize.height <= 0) {
                                drawContent()
                                return@drawWithContent
                            }
                            val desiredKey = homeRevealSnapshotKey to frameSize
                            val layerValid = homeRevealRecordedKey.get() == desiredKey && homeRevealLayer.size == frameSize
                            if (homeRevealActive.get() && layerValid) {
                                // InlineVersionWelcome composites homeRevealLayer directly inside
                                // the expanding rounded card, so avoid a redundant full-screen blit.
                                return@drawWithContent
                            }
                            if (!layerValid) {
                                homeRevealLayer.clip = false
                                homeRevealLayer.setRectOutline()
                                homeRevealLayer.compositingStrategy = CompositingStrategy.Offscreen
                                homeRevealLayer.record(size = frameSize) {
                                    this@drawWithContent.drawContent()
                                }
                                homeRevealRecordedKey.set(desiredKey)
                            }
                            if (!homeRevealLayerReady) {
                                homeRevealLayerReady = true
                            }
                            drawLayer(homeRevealLayer)
                        }
                    } else Modifier
                    Box(Modifier.fillMaxSize().then(homeSemantics).then(homeFreezeModifier)) {
                        if (!inlineWelcomeVisible || prepareInlineHome) CourseScheduleAppUi(
                            viewModel = viewModel,
                            externalIcsUri = externalIcsUri.takeUnless { inlineWelcomeVisible },
                            onExternalIcsConsumed = { pendingExternalIcsUri.compareAndSet(it, null) },
                            requestedScheduleWeekId = requestedScheduleWeek,
                            onRequestedScheduleWeekShown = { id ->
                                if (pendingScheduleWeek.compareAndSet(id, null) && intent.getIntExtra(OpenScheduleWeekExtra, 0) == id) {
                                    intent.removeExtra(OpenScheduleWeekExtra)
                                }
                            },
                            onStartupContentReady = {
                                homeReady = true
                                if (startupContentReady.compareAndSet(false, true)) contentRoot.postInvalidateOnAnimation()
                            },
                            versionWelcomeVisible = nativeWelcomeOpening || welcomeEffectsVisible,
                            inlineWelcomeUsed = prepareInlineHome,
                            openOnboardingImport = openOnboardingImport,
                            onOnboardingImportConsumed = {
                                pendingOnboardingImport.value = false
                                if (intent.getBooleanExtra(OpenOnboardingImportExtra, false)) {
                                    intent.removeExtra(OpenOnboardingImportExtra)
                                }
                            },
                        )
                    }
                }
                if (welcomeSession != null) CrossActivityTransitionHost(
                    activity = this@MainActivity,
                    sourceContent = {},
                    openingReady = homeReady,
                    handleSystemBack = false,
                ) { timetable() } else timetable()
                BackHandler(enabled = nativeWelcomeOpening) { }
                if (inlineWelcomeVisible) {
                    val welcomeSchedules = welcomeSchedulesState ?: AppState()
                    InlineVersionWelcome(
                        activity = this@MainActivity,
                        homeReady = homeReady && (!useOffscreenHomeReveal || homeRevealLayerReady),
                        homeRevealLayer = homeRevealLayer.takeIf { useOffscreenHomeReveal && homeRevealLayerReady },
                        state = welcomeSchedules,
                        viewModel = viewModel,
                        mode = inlineWelcomeMode,
                        prepareFirstLaunch = prepareFirstLaunch,
                        initialConfig = welcomeSchedules.config,
                        hasExistingCourses = welcomeSchedules.allCourses.isNotEmpty(),
                        onSaveGeneralConfig = { globalSettingsSaver.enqueueGeneral(it, baseline = welcomeSchedules.config) },
                        onSaveNotificationConfig = { globalSettingsSaver.enqueueNotification(it, baseline = welcomeSchedules.config) },
                        onPrepareHome = { prepareInlineHome = true },
                        onPrepareHomeReveal = { prepareHomeReveal = it },
                        onRevealActiveChanged = { active -> homeRevealActive.set(active) },
                        onLightBackground = { lightWelcomeNavigation = it },
                        onFinished = { openImport ->
                            VersionWelcomeEntry.markSeen(this@MainActivity)
                            homeRevealActive.set(false)
                            inlineWelcomeVisible = false
                            if (openImport) pendingOnboardingImport.value = true
                        },
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= 35) {
                LaunchedEffect(inlineWelcomeVisible) {
                    if (inlineWelcomeVisible) {
                        statusBarsHiddenByWelcome = true
                        systemBars.hide(WindowInsetsCompat.Type.statusBars())
                    } else if (statusBarsHiddenByWelcome) {
                        // Let the post-reveal Home handoff frame finish before starting insets_animation.
                        delay(140L)
                        statusBarsHiddenByWelcome = false
                        systemBars.show(WindowInsetsCompat.Type.statusBars())
                    }
                }
                DisposableEffect(systemBars) {
                    onDispose {
                        if (statusBarsHiddenByWelcome) {
                            statusBarsHiddenByWelcome = false
                            systemBars.show(WindowInsetsCompat.Type.statusBars())
                        }
                    }
                }
            }
            LaunchedEffect(welcomeOpening, darkTheme, inlineWelcomeVisible, lightWelcomeNavigation) {
                systemBars.isAppearanceLightNavigationBars = if (inlineWelcomeVisible) lightWelcomeNavigation else !darkTheme
                if (inlineWelcomeVisible && Build.VERSION.SDK_INT < 35) {
                    systemBars.isAppearanceLightStatusBars = lightWelcomeNavigation
                }
                if (welcomeSession != null && !welcomeOpening) {
                    if (Build.VERSION.SDK_INT >= 30) setTranslucent(false)
                    window.applyAppThemeSurface(darkTheme)
                    VersionWelcomeEntry.markSeen(this@MainActivity)
                }
            }
        }
    }

    private fun useNativeWelcome(): Boolean =
        intent.action != Intent.ACTION_VIEW && intent.action != Intent.ACTION_SEND &&
        !isInMultiWindowMode && !isInPictureInPictureMode &&
            resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
            TransitionFeatureGate.allowsSharedViewKit(TransitionRouteCatalog.get(TransitionRouteId.WelcomeToHome)) &&
            runCatching { PlatformSharedViewKitApi.supportedProtocol() > 0 }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun showVersionWelcome(
        mode: com.xiaomanjun.sleepdownschedule.feature.onboarding.VersionWelcomeMode,
    ) {
        val target = Intent(this, VersionWelcomeActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        intent?.extras?.let(target::putExtras)
        VersionWelcomeEntry.writeModeExtra(target, mode)
        VersionWelcomeEntry.writeFirstLaunchExtra(target, prepareFirstLaunch)
        startActivity(target)
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        val contentRoot = findViewById<View>(android.R.id.content)
        startupPreDrawListener?.let { listener ->
            if (contentRoot?.viewTreeObserver?.isAlive == true) {
                contentRoot.viewTreeObserver.removeOnPreDrawListener(listener)
            }
        }
        startupPreDrawListener = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (VersionWelcomeEntry.shouldShow(this, intent)) {
            val resolvedMode = VersionWelcomeEntry.modeForIntent(this, intent)
            prepareFirstLaunch = VersionWelcomeEntry.shouldPrepareFirstLaunch(this, intent)
            VersionWelcomeEntry.consumeReplay(intent)
            if (useNativeWelcome()) {
                showVersionWelcome(resolvedMode)
            } else {
                inlineWelcomeMode = resolvedMode
                inlineWelcomeVisible = true
                acceptEntryIntent(intent)
            }
        } else acceptEntryIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(InlineWelcomeVisibleState, inlineWelcomeVisible)
        outState.putBoolean(InlineFirstLaunchState, prepareFirstLaunch)
    }

    private fun acceptEntryIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW || intent?.action == Intent.ACTION_SEND) {
            val source = externalDocumentUri(intent) ?: return
            if (intent.component?.className?.endsWith(".OpenBackup") == true) {
                if (intent.action == Intent.ACTION_VIEW) pendingExternalBackup.value = source
            } else {
                pendingExternalIcsUri.value = source
            }
            return
        }
        val scheduleId = intent?.getIntExtra(OpenScheduleWeekExtra, 0) ?: 0
        if (scheduleId > 0) pendingScheduleWeek.value = scheduleId
        if (intent?.getBooleanExtra(OpenOnboardingImportExtra, false) == true) {
            pendingOnboardingImport.value = true
        }
    }

    @Suppress("DEPRECATION")
    private fun externalDocumentUri(intent: Intent): Uri? {
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            else -> null
        } ?: return null
        return when (uri.scheme) {
            "content" -> {
                val authority = uri.authority?.substringAfterLast('@')?.takeIf { it.isNotBlank() } ?: return null
                uri.takeUnless { packageManager.resolveContentProvider(authority, 0)?.packageName == packageName }
            }
            "file" -> runCatching {
                val file = java.io.File(requireNotNull(uri.path)).canonicalFile
                val root = android.os.Environment.getExternalStorageDirectory().canonicalFile
                Uri.fromFile(file).takeIf { file.startsWith(root) && file.isFile }
            }.getOrNull()
            else -> null
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (hideFromRecentsEnabled) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.appTasks.forEach { it.setExcludeFromRecents(true) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (hideFromRecentsEnabled) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.appTasks.forEach { it.setExcludeFromRecents(false) }
        }
    }

    private companion object {
        const val InlineWelcomeVisibleState = "inline_welcome_visible"
        const val InlineFirstLaunchState = "inline_welcome_first_launch"
    }
}

@Composable
fun CourseScheduleTheme(
    config: ScheduleConfigEntity = defaultConfig(),
    content: @Composable () -> Unit
) {
    CourseScheduleTheme(theme = config.toThemeSlice(), content = content)
}

@Composable
fun CourseScheduleTheme(
    theme: AppThemeSlice,
    content: @Composable () -> Unit
) {
    com.xiaomanjun.sleepdownschedule.platform.coloros.ColorOsStatusBarScrollToTop()
    com.xiaomanjun.sleepdownschedule.app.ui.ProvideVisualEffects {
        CourseScheduleThemeContent(theme, content)
    }
}

@Composable
private fun CourseScheduleThemeContent(
    theme: AppThemeSlice,
    content: @Composable () -> Unit
) {
    val darkTheme = appUsesDarkTheme(theme)
    val view = LocalView.current
    LaunchedEffect(theme.followSystemDarkMode, darkTheme, view.context) {
        // Changing launcher aliases during the settings-to-home handoff can make ColorOS/Oplus
        // remove the visible task. Record the desired appearance here; CourseScheduleApp applies
        // the alias only after the whole process enters the background.
        if (view.context is MainActivity) {
            AppIconManager.syncAppearance(
                context = view.context.applicationContext,
                followsSystemDarkMode = theme.followSystemDarkMode,
                darkTheme = darkTheme
            )
        }
    }
    LaunchedEffect(darkTheme, view) {
        val activity = view.context as? ComponentActivity ?: return@LaunchedEffect
        val window = activity.window
        if (!com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator.usesLegacyMorphWindow(activity)) {
            window.applyAppThemeSurface(darkTheme)
        }
        window.makeSystemBarsTransparent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                if (darkTheme) 0 else {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                },
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                if (darkTheme) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
    val glow = com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls
    val wallpaperAccentInt = com.xiaomanjun.sleepdownschedule.ui.material.rememberWallpaperThemeAccent(theme.wallpaperUri)
    val useWallpaperAccent = glow || (
        com.xiaomanjun.sleepdownschedule.core.ui.material.LocalPersonalizedAccentEnabled.current &&
            wallpaperAccentInt != com.xiaomanjun.sleepdownschedule.ui.material.DefaultThemeAccent
        )
    val blue = if (useWallpaperAccent) Color(wallpaperAccentInt) else Color(0xFF007AFF)
    val blueContainer = if (useWallpaperAccent) androidx.compose.ui.graphics.lerp(blue, Color.White, 0.84f) else Color(0xFFD6E9FF)
    val darkBlueContainer = if (useWallpaperAccent) androidx.compose.ui.graphics.lerp(blue, Color.Black, 0.55f) else Color(0xFF003A66)
    MaterialTheme(
        shapes = com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownContinuousShapes,
        colorScheme = if (darkTheme) {
            darkColorScheme(
                primary = blue,
                onPrimary = Color.White,
                primaryContainer = darkBlueContainer,
                onPrimaryContainer = blueContainer,
                secondary = blue,
                secondaryContainer = darkBlueContainer,
                tertiary = blue,
                tertiaryContainer = darkBlueContainer,
                background = Color.Black,
                surface = Color(0xFF111111),
                surfaceVariant = Color(0xFF1C1C1E),
                surfaceContainerHigh = Color(0xFF1C1C1E)
            )
        } else {
            lightColorScheme(
                primary = blue,
                onPrimary = Color.White,
                primaryContainer = blueContainer,
                onPrimaryContainer = darkBlueContainer,
                secondary = blue,
                secondaryContainer = blueContainer,
                tertiary = blue,
                tertiaryContainer = blueContainer,
                background = SleepDownDesignTokens.LightPageBackground,
                surface = Color.White,
                surfaceVariant = Color(0xFFF2F2F7),
                surfaceContainerHigh = Color.White
            )
        }
    ) {
        val morphWindow = (view.context as? ComponentActivity)?.let(ActivityTransitionCoordinator::hasAnchoredMorphSession) == true
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (morphWindow) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content,
        )
    }
}

@Suppress("DEPRECATION")
private fun android.view.Window.makeSystemBarsTransparent() {
    statusBarColor = android.graphics.Color.TRANSPARENT
    navigationBarColor = android.graphics.Color.TRANSPARENT
}

internal fun android.view.Window.applyAppThemeSurface(darkTheme: Boolean) {
    val backgroundColor = if (darkTheme) {
        android.graphics.Color.BLACK
    } else {
        SleepDownDesignTokens.LightPageBackground.toArgb()
    }
    setBackgroundDrawable(android.graphics.drawable.ColorDrawable(backgroundColor))
    decorView.setBackgroundColor(backgroundColor)
}
