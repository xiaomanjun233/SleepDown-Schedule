package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import com.itos.coui.chip.CouiChipTabDefaults
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.pageVerticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabItem
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.sleepdown.backdrop.Backdrop
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.EduImportActivity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.core.ui.controls.AlphabetFastScroller
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LandscapePageTransition
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.defaultConfig
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCapabilitySummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.browserEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.campusSchoolKey
import com.xiaomanjun.sleepdownschedule.domain.campus.portalField
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCatalogue
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCategory
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableFrequency
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshCoordinator
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshWorker
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshFrequency
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleProfile
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleWorker
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.RefreshConnection
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.ShiguangApiAdapterCatalog
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.SwuUnifiedAuthActivity
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlNameDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceCategory
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroupPosition
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class AdaptedFilterMode { Schools, Tools, All }

/** The settings host owns the only toolbar, also while editing a school account. */
internal class CampusSettingsNavigation {
    var title by mutableStateOf<String?>(null)
    var onBack by mutableStateOf<(() -> Unit)?>(null)
}

private sealed interface CampusAccountRoute {
    data object Dashboard : CampusAccountRoute
    data object Directory : CampusAccountRoute
    data object TimetableUpdate : CampusAccountRoute
    data class PackSetup(
        val packId: String,
        val summary: CampusPackSummary?,
        val fromDirectory: Boolean,
    ) : CampusAccountRoute
}

private data class OtherSchoolEntry(
    val adapter: EduAdapter,
    val displayName: String,
    val initial: String,
    val pinyinFull: String,
    val pinyinInitials: String,
)

private data class OtherSchoolSection(
    val letter: String,
    val entries: List<OtherSchoolEntry>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusSchoolAccountPage(
    backdrop: Backdrop?,
    panelBackdrop: Backdrop? = null,
    appState: AppState? = null,
    scheduleId: Int = 1,
    onDataChanged: () -> Unit,
    onOpenUpdate: () -> Unit = {},
    onReviewStaged: () -> Unit = {},
    embeddedInSettings: Boolean = false,
    settingsDark: Boolean = false,
    warehouseRefreshRequest: Int = 0,
    settingsNavigation: CampusSettingsNavigation? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val repository = remember { CampusPackRepository.shared }
    val runtime = remember { CampusPackRuntime() }

    var activePack by remember { mutableStateOf(repository.activePack(context)) }
    var autoRefreshProfile by remember { mutableStateOf(AutoRefreshScheduleStore.load(context)) }
    var catalogue by remember { mutableStateOf<CampusPackCatalogue?>(null) }
    var catalogueLoaded by remember { mutableStateOf(false) }
    var installedPacks by remember { mutableStateOf(listOfNotNull(activePack)) }
    var githubPreferred by remember { mutableStateOf(repository.isGithubPreferred(context)) }
    LaunchedEffect(context) {
        val (loadedCatalogue, loadedInstalled) = withContext(Dispatchers.IO) {
            repository.cachedCatalogue(context) to repository.installedPacks(context)
        }
        catalogue = loadedCatalogue
        installedPacks = loadedInstalled
        catalogueLoaded = true
    }
    var searchQuery by remember { mutableStateOf("") }
    var adaptedFilter by remember { mutableStateOf(AdaptedFilterMode.Schools) }
    val showAdaptedSchools = adaptedFilter != AdaptedFilterMode.Tools
    val showGeneralTools = adaptedFilter != AdaptedFilterMode.Schools
    var confirmingSignOut by remember { mutableStateOf(false) }
    var credentialVersion by remember { mutableIntStateOf(0) }

    var refreshingCatalogue by remember { mutableStateOf(false) }
    var bannerText by remember { mutableStateOf<String?>(null) }
    var bannerIsError by remember { mutableStateOf(false) }
    var bannerIsSuccess by remember { mutableStateOf(false) }

    var route by remember {
        mutableStateOf<CampusAccountRoute>(
            if (activePack != null || autoRefreshProfile != null) CampusAccountRoute.Dashboard
            else CampusAccountRoute.Directory
        )
    }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadingPackId by remember { mutableStateOf<String?>(null) }

    fun setStatus(message: String, error: Boolean = false, success: Boolean = false) {
        bannerText = message
        bannerIsError = error
        bannerIsSuccess = success
    }

    fun reloadLocal() {
        installedPacks = repository.installedPacks(context)
        activePack = repository.activePack(context)
        autoRefreshProfile = AutoRefreshScheduleStore.load(context)
        onDataChanged()
    }

    fun cancelInFlightDownload() {
        downloadJob?.cancel()
        downloadJob = null
        downloadingPackId = null
        downloadError = null
    }

    // Download on demand into local cache without hijacking the active logged-in account.
    fun startPackDownload(summary: CampusPackSummary) {
        downloadJob?.cancel()
        downloadError = null
        downloadingPackId = summary.id
        downloadJob = scope.launch {
            try {
                repository.downloadPack(context, summary)
                downloadJob = null
                downloadingPackId = null
                installedPacks = repository.installedPacks(context)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Throwable) {
                downloadJob = null
                downloadingPackId = null
                downloadError = err.message ?: err.javaClass.simpleName
            }
        }
    }

    var showRefreshingDialog by remember { mutableStateOf(false) }
    var refreshResultMessage by remember { mutableStateOf<String?>(null) }

    fun refreshCatalogueNow(showDialogs: Boolean = true) {
        if (refreshingCatalogue) return
        refreshingCatalogue = true
        if (showDialogs) showRefreshingDialog = true
        scope.launch {
            runCatching { repository.refreshCatalogue(context) }
                .onSuccess { fetched ->
                    catalogue = fetched
                    onDataChanged()
                    val okMsg = context.getString(R.string.campus_shell_refresh_ok, fetched.packs.size)
                    setStatus(okMsg, success = true)
                    if (showDialogs) refreshResultMessage = okMsg
                }
                .onFailure { err ->
                    val failMsg = context.getString(R.string.campus_shell_refresh_fail, err.message ?: err.javaClass.simpleName)
                    setStatus(failMsg, error = true)
                    if (showDialogs) refreshResultMessage = failMsg
                }
            refreshingCatalogue = false
            showRefreshingDialog = false
        }
    }

    LaunchedEffect(warehouseRefreshRequest) {
        if (warehouseRefreshRequest > 0) {
            refreshCatalogueNow()
        } else if (repository.catalogueNeedsRefresh(context)) {
            refreshCatalogueNow(showDialogs = false)
        }
    }

    LaunchedEffect(activePack?.id) {
        val current = activePack ?: return@LaunchedEffect
        if (!repository.packCheckNeedsRefresh(context)) return@LaunchedEffect
        runCatching { repository.updateInstalledPack(context, current) }
            .onSuccess { latest ->
                catalogue = repository.cachedCatalogue(context) ?: catalogue
                installedPacks = repository.installedPacks(context)
                activePack = latest
                onDataChanged()
            }
    }

    // Cached schools also remain available offline, including after a failed index refresh.
    val allPacks = remember(catalogue, installedPacks) {
        val listed = catalogue?.packs.orEmpty()
        listed + installedPacks.filter { pack -> listed.none { it.id == pack.id } }.map { pack ->
            CampusPackSummary(
                id = pack.id, name = pack.name, description = pack.description, version = pack.version,
                category = pack.category, maintainer = pack.maintainer,
                path = CampusPackParser.expectedPath(pack.id),
                capabilities = pack.capabilities.map { CampusCapabilitySummary(it.id, it.title) },
            )
        }
    }
    val installedMap = remember(installedPacks) { installedPacks.associateBy { it.id } }

    val otherSchoolAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            repository.clearSelection(context)
        }
        reloadLocal()
        if (result.resultCode == Activity.RESULT_OK || AutoRefreshScheduleStore.load(context) != null) {
            route = CampusAccountRoute.Dashboard
        }
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val adaptedListState = rememberLazyListState()
    val otherListState = rememberLazyListState()

    LaunchedEffect(adaptedListState, otherListState) {
        snapshotFlow { adaptedListState.isScrollInProgress || otherListState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }
            }
    }

    fun openPackSetupFromDirectory(summary: CampusPackSummary) {
        cancelInFlightDownload()
        route = CampusAccountRoute.PackSetup(summary.id, summary, fromDirectory = true)
    }

    fun openActivePackSetup(pack: CampusPack) {
        cancelInFlightDownload()
        route = CampusAccountRoute.PackSetup(pack.id, allPacks.find { it.id == pack.id }, fromDirectory = false)
    }

    fun navigateBackFromSetup(fromDirectory: Boolean) {
        cancelInFlightDownload()
        keyboard?.hide()
        focusManager.clearFocus()
        route = if (fromDirectory) {
            CampusAccountRoute.Directory
        } else if (activePack != null || autoRefreshProfile != null) {
            CampusAccountRoute.Dashboard
        } else {
            CampusAccountRoute.Directory
        }
    }

    val currentSetup = route as? CampusAccountRoute.PackSetup
    val onTimetableUpdate = route is CampusAccountRoute.TimetableUpdate
    val directoryWithAccount = route is CampusAccountRoute.Directory && (activePack != null || autoRefreshProfile != null)
    val canGoBack = currentSetup != null || onTimetableUpdate || directoryWithAccount
    val goBack by rememberUpdatedState<() -> Unit> {
        if (currentSetup != null) navigateBackFromSetup(currentSetup.fromDirectory)
        else if (onTimetableUpdate) route = CampusAccountRoute.Dashboard
        else if (directoryWithAccount) route = CampusAccountRoute.Dashboard
    }
    BackHandler(enabled = canGoBack) { goBack() }
    if (settingsNavigation != null) {
        val updateTitle = stringResource(R.string.campus_service_update)
        val nestedTitle = when {
            currentSetup != null ->
                installedMap[currentSetup.packId]?.name?.resolve()
                    ?: currentSetup.summary?.name?.resolve()
                    ?: currentSetup.packId
            onTimetableUpdate -> updateTitle
            else -> null
        }
        DisposableEffect(settingsNavigation, nestedTitle, canGoBack) {
            settingsNavigation.title = nestedTitle
            settingsNavigation.onBack = if (canGoBack) ({ goBack() }) else null
            onDispose {
                settingsNavigation.title = null
                settingsNavigation.onBack = null
            }
        }
    }

    LandscapePageTransition(target = route, modifier = Modifier.fillMaxSize()) { currentRoute ->
        when (currentRoute) {
            CampusAccountRoute.TimetableUpdate -> {
                CampusTimetableUpdatePage(
                    backdrop = backdrop,
                    panelBackdrop = panelBackdrop,
                    appState = appState,
                    onDataChanged = { reloadLocal() },
                    onOpenSchoolAccount = { route = CampusAccountRoute.Dashboard },
                    onReviewStaged = onReviewStaged,
                    onImportDraft = null,
                    embeddedInSettings = embeddedInSettings,
                    settingsDark = settingsDark,
                    onBack = { route = CampusAccountRoute.Dashboard },
                )
            }

            is CampusAccountRoute.PackSetup -> {
                val summary = currentRoute.summary
                val installedPack = installedMap[currentRoute.packId]?.takeIf {
                    summary == null || !CampusPackRepository.isNewerVersion(summary.version, it.version) ||
                        repository.isDebugPack(it.id)
                }
                LaunchedEffect(currentRoute.packId, installedPack == null) {
                    if (installedPack == null && summary != null && downloadingPackId != summary.id && downloadError == null) {
                        startPackDownload(summary)
                    } else if (installedPack != null && summary?.extension != null) {
                        repository.syncExtension(context, installedPack, summary)
                    }
                }
                CampusPackSetupPage(
                    packId = currentRoute.packId,
                    summary = summary,
                    pack = installedPack,
                    credentialVersion = credentialVersion,
                    downloadError = downloadError,
                    backdrop = backdrop,
                    panelBackdrop = panelBackdrop,
                    embeddedInSettings = embeddedInSettings,
                    settingsDark = settingsDark,
                    runtime = runtime,
                    onRetryDownload = { summary?.let(::startPackDownload) },
                    onSaved = { savedPack, msg ->
                        repository.selectPack(context, savedPack.id)
                        CampusDashboardRefresh.request(context, savedPack.id, afterBinding = true)
                        CampusTimetableRefreshWorker.updateSchedule(context)
                        credentialVersion += 1
                        setStatus(msg, success = true)
                        reloadLocal()
                        route = CampusAccountRoute.Dashboard
                    },
                    onBack = { navigateBackFromSetup(currentRoute.fromDirectory) },
                )
            }

            CampusAccountRoute.Dashboard -> {
                val currentPack = activePack
                val currentAuto = autoRefreshProfile
                var metaVersion by remember { mutableIntStateOf(0) }

                val matchingPacks = remember(currentPack, currentAuto?.schoolName, allPacks) {
                    val key = campusSchoolKey(currentAuto?.schoolName.orEmpty())
                    if (currentPack != null || key.length < 2) emptyList() else allPacks.filter { summary ->
                        summary.category != CampusPackCategory.TOOL &&
                            summary.name.values.values.any { campusSchoolKey(it) == key }
                    }
                }
                if (currentPack == null && currentAuto == null) {
                    LaunchedEffect(Unit) { route = CampusAccountRoute.Directory }
                } else {
                    CampusRawPageScaffold(
                        title = stringResource(R.string.campus_service_school),
                        onBack = onBack,
                        backdrop = backdrop,
                        panelBackdrop = panelBackdrop,
                        embeddedInSettings = embeddedInSettings,
                        settingsDark = settingsDark,
                    ) { padding, _ ->
                        CampusAccountDashboard(
                            pack = currentPack,
                            autoRefresh = currentAuto,
                            metaVersion = metaVersion,
                            sharedPackAvailable = matchingPacks.isNotEmpty(),
                            credentialVersion = credentialVersion,
                            dialogConfig = appState?.config ?: defaultConfig(),
                            backdrop = backdrop,
                            bannerText = bannerText,
                            bannerIsError = bannerIsError,
                            bannerIsSuccess = bannerIsSuccess,
                            confirmingSignOut = confirmingSignOut,
                            topPadding = padding.calculateTopPadding() + 4.dp,
                            bottomPadding = padding.calculateBottomPadding() + 24.dp,
                            onProfileChanged = {
                                autoRefreshProfile = AutoRefreshScheduleStore.load(context)
                                metaVersion++
                                onDataChanged()
                            },
                            onEditCredentials = {
                                val match = matchingPacks.singleOrNull()
                                when {
                                    currentPack != null -> openActivePackSetup(currentPack)
                                    match != null -> route = CampusAccountRoute.PackSetup(match.id, match, fromDirectory = false)
                                    else -> {
                                        searchQuery = campusSchoolKey(currentAuto?.schoolName.orEmpty())
                                        adaptedFilter = AdaptedFilterMode.Schools
                                        route = CampusAccountRoute.Directory
                                    }
                                }
                            },
                            onSwitchSchool = {
                                confirmingSignOut = false
                                route = CampusAccountRoute.Directory
                            },
                            onOpenTimetableUpdate = {
                                if (embeddedInSettings) route = CampusAccountRoute.TimetableUpdate
                                else onOpenUpdate()
                            },
                            onRequestSignOut = { confirmingSignOut = true },
                            onCancelSignOut = { confirmingSignOut = false },
                            onConfirmSignOut = {
                                confirmingSignOut = false
                                scope.launch {
                                    if (currentPack != null) {
                                        // Sign out clears credentials & active selection without uninstalling the cached pack.
                                        repository.signOut(context, currentPack.id)
                                        if (AutoRefreshReviewStore.load(context)?.isCampusPackReview == true) {
                                            AutoRefreshReviewStore.clear(context)
                                        }
                                        CampusTimetableRefreshWorker.updateSchedule(context)
                                        setStatus(context.getString(R.string.campus_school_sign_out_ok), success = true)
                                    } else if (currentAuto != null) {
                                        runCatching { AutoRefreshScheduleCoordinator.logout(context) }
                                        setStatus(context.getString(R.string.campus_school_sign_out_ok), success = true)
                                    }
                                    reloadLocal()
                                    if (activePack == null && autoRefreshProfile == null) {
                                        route = CampusAccountRoute.Directory
                                    }
                                }
                            },
                        )
                    }
                }
            }

            CampusAccountRoute.Directory -> {
                // A signed-in dashboard needs no directory or pinyin index. Load them only
                // while this route is composed, including the outgoing page during a transition.
                var indexedSchools by remember { mutableStateOf<List<CampusIndexedPack>>(emptyList()) }
                var indexedTools by remember { mutableStateOf<List<CampusIndexedPack>>(emptyList()) }
                var otherSchoolEntries by remember { mutableStateOf<List<OtherSchoolEntry>>(emptyList()) }
                var indexing by remember { mutableStateOf(true) }
                var loginAdaptersLoaded by remember { mutableStateOf(false) }
                LaunchedEffect(context, allPacks, catalogueLoaded) {
                    if (!catalogueLoaded) return@LaunchedEffect
                    val (schools, tools) = withContext(Dispatchers.Default) {
                        val (tools, schools) = allPacks.partition { it.category == CampusPackCategory.TOOL }
                        CampusPackIndex.index(schools) to CampusPackIndex.index(tools)
                    }
                    indexedSchools = schools
                    indexedTools = tools
                    indexing = false
                    val adapters = withContext(Dispatchers.IO) {
                        runCatching { ShiguangApiAdapterCatalog.loadLoginAdapters(context) }
                            .getOrDefault(emptyList())
                    }
                    otherSchoolEntries = withContext(Dispatchers.Default) {
                        val adapted = schools.flatMap { it.summary.name.values.values.map(::campusSchoolKey) }
                            .filter { it.length >= 2 }.toSet()
                        val seen = mutableSetOf<String>()
                        adapters.mapNotNull { adapter ->
                            val name = adapter.school.name
                            if (!seen.add(adapter.school.id) || campusSchoolKey(name) in adapted) return@mapNotNull null
                            val (initial, full, initials) = CampusPackIndex.indexKey(name)
                            OtherSchoolEntry(adapter, name, initial, full, initials)
                        }
                    }
                    loginAdaptersLoaded = true
                }
                val filteredSchools = remember(indexedSchools, searchQuery) {
                    CampusPackIndex.filter(indexedSchools, searchQuery)
                }
                val filteredTools = remember(indexedTools, searchQuery) {
                    CampusPackIndex.filter(indexedTools, searchQuery)
                }
                val schoolSections = remember(filteredSchools) {
                    CampusPackIndex.groupByLetter(filteredSchools)
                }

                val filteredOtherSchools = remember(otherSchoolEntries, searchQuery) {
                    val q = searchQuery.trim().lowercase(Locale.ROOT)
                    if (q.isEmpty()) otherSchoolEntries
                    else otherSchoolEntries.filter {
                        it.displayName.contains(q, ignoreCase = true) ||
                            it.pinyinFull.contains(q) ||
                            it.pinyinInitials.contains(q) ||
                            it.adapter.adapterName.contains(q, ignoreCase = true)
                    }
                }
                val otherSchoolSections = remember(filteredOtherSchools) {
                    val grouped = sortedMapOf<String, MutableList<OtherSchoolEntry>>(
                        Comparator { a, b ->
                            when {
                                a == b -> 0
                                a == "#" -> 1
                                b == "#" -> -1
                                else -> a.compareTo(b)
                            }
                        }
                    )
                    filteredOtherSchools.forEach { grouped.getOrPut(it.initial) { mutableListOf() }.add(it) }
                    grouped.entries.map { (letter, list) ->
                        OtherSchoolSection(letter, list.sortedWith(compareBy({ it.pinyinFull }, { it.displayName })))
                    }
                }

                val isSearching = searchQuery.isNotBlank()
                val showToolsSection = showGeneralTools && filteredTools.isNotEmpty()
                val showSchoolsSection = showAdaptedSchools && schoolSections.isNotEmpty()
                val adaptedHeaderCount = remember(
                    isSearching,
                    bannerText != null,
                    showGeneralTools,
                    filteredTools.size,
                    allPacks.isEmpty(),
                ) {
                    var count = 0
                    if (!isSearching) {
                        if (bannerText != null) count += 1
                        count += 1 // repo source card
                    }
                    if (allPacks.isNotEmpty() && showToolsSection) {
                        count += 1 + filteredTools.size
                    }
                    count
                }
                val schoolSectionPositions = remember(schoolSections, adaptedHeaderCount, showSchoolsSection) {
                    if (!showSchoolsSection) emptyMap()
                    else buildMap {
                        var cursor = adaptedHeaderCount
                        schoolSections.forEach { section ->
                            put(section.letter, cursor)
                            cursor += 1 + section.packs.size
                        }
                    }
                }
                val otherSectionPositions = remember(otherSchoolSections, isSearching) {
                    buildMap {
                        var cursor = if (isSearching) 0 else 1
                        otherSchoolSections.forEach { section ->
                            put(section.letter, cursor)
                            cursor += 1 + section.entries.size
                        }
                    }
                }

                CampusRawPageScaffold(
                    title = stringResource(R.string.campus_service_school),
                    onBack = {
                        if (activePack != null || autoRefreshProfile != null) route = CampusAccountRoute.Dashboard
                        else onBack()
                    },
                    backdrop = backdrop,
                    panelBackdrop = panelBackdrop,
                    embeddedInSettings = embeddedInSettings,
                    settingsDark = settingsDark,
                    actions = { topBarBackdrop ->
                        CampusTopBarActionIcon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = stringResource(R.string.campus_shell_refresh_catalogue),
                            loading = refreshingCatalogue,
                            backdrop = topBarBackdrop,
                            onClick = { refreshCatalogueNow(showDialogs = true) },
                        )
                    },
                    topBarExtra = { extraBackdrop, extraCouiBackdrop ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CampusCouiSegmented(
                                labels = listOf(
                                    stringResource(R.string.campus_tab_adapted_short),
                                    stringResource(R.string.campus_tab_other_schools),
                                ),
                                selectedIndex = pagerState.currentPage,
                                onSelected = { idx ->
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                },
                                small = false,
                                backdrop = extraBackdrop,
                                couiBackdropOverride = extraCouiBackdrop,
                                modifier = Modifier
                                    .then(if (embeddedInSettings) Modifier.widthIn(max = CampusControlTokens.MaxContentWidth) else Modifier)
                                    .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 6.dp),
                            )
                            if (pagerState.currentPage == 0) {
                                val isDark = if (embeddedInSettings) CouiTheme.isDark else true
                                val accent = MaterialTheme.colorScheme.primary
                                val filterItems = remember(context) {
                                    listOf(
                                        CouiChipTabItem(AdaptedFilterMode.Schools, context.getString(R.string.campus_tab_adapted_schools)),
                                        CouiChipTabItem(AdaptedFilterMode.Tools, context.getString(R.string.campus_tab_general_tools)),
                                        CouiChipTabItem(AdaptedFilterMode.All, context.getString(R.string.campus_tab_all)),
                                    )
                                }
                                val usesGlowChips = LocalVisualEffects.current.usesGlowMaterials
                                val chipMaterialEnabled = LocalCouiMaterialEnabled.current && !AppMaterialPreferences.effectiveSuperPerformance
                                Box(
                                    modifier = Modifier
                                        .then(if (embeddedInSettings) Modifier.widthIn(max = CampusControlTokens.MaxContentWidth) else Modifier)
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                ) {
                                    if (usesGlowChips && chipMaterialEnabled && Build.VERSION.SDK_INT >= 33) {
                                        val contourEnabled = LocalCouiContourGlowEnabled.current
                                        val lightUnderlay = LocalCampusLightUnderlay.current
                                        val baseFill = if (isDark) CampusControlTokens.translucentChromeFill(lightUnderlay)
                                        else CampusControlTokens.TranslucentChromeLightFill
                                        val unselectedText = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant
                                        else Color(0xB8FFFFFF)
                                        val selectedOverlay = accent.copy(alpha = if (isDark) 0.28f else 0.16f)
                                        val chipTextStyle = CouiChipTabDefaults.textStyle.copy(
                                            fontFamily = CouiTheme.typography.chipLabelFontFamily
                                                ?: CouiChipTabDefaults.textStyle.fontFamily,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 6.dp)
                                                .selectableGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            filterItems.forEach { item ->
                                                val mode = item.key as AdaptedFilterMode
                                                val isSelected = adaptedFilter == mode
                                                val press = rememberCouiPressMotion()
                                                val source = remember { MutableInteractionSource() }
                                                val (lightInput, drawLight) = rememberCouiSpotlight(
                                                    interactive = true,
                                                    preset = SpotlightPreset.ChipTab,
                                                    dark = isDark,
                                                    cancelOnConsumedMove = true,
                                                )
                                                val overlayColor by animateColorAsState(
                                                    targetValue = if (isSelected) selectedOverlay else Color.Transparent,
                                                    animationSpec = spring(stiffness = 650f, dampingRatio = 1f),
                                                    label = "campus-glow-chip-bg",
                                                )
                                                val labelColor by animateColorAsState(
                                                    targetValue = if (isSelected) accent else unselectedText,
                                                    animationSpec = spring(stiffness = 650f, dampingRatio = 1f),
                                                    label = "campus-glow-chip-text",
                                                )
                                                val chipModifier = rememberCampusGlowLightSurfaceModifier(
                                                    shape = CouiCapsuleShape,
                                                    surfaceColor = baseFill,
                                                    contourStyle = CouiContourStyle.MaterialCapsule,
                                                    contourEnabled = contourEnabled,
                                                    lineAlpha = if (isSelected) 0.50f else 0.34f,
                                                    innerGlowAlpha = if (isSelected) 0.10f else 0.06f,
                                                    edgeWidthDp = 1.6f,
                                                    cornerWeight = 1f,
                                                    overlayColor = overlayColor,
                                                    drawLight = drawLight,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .height(32.dp)
                                                        .widthIn(min = 52.dp)
                                                        .couiPressMotion(press, enabled = true, cancelOnConsumedMove = true)
                                                        .then(lightInput)
                                                        .selectable(
                                                            selected = isSelected,
                                                            interactionSource = source,
                                                            indication = null,
                                                            role = Role.Tab,
                                                            onClick = { adaptedFilter = mode },
                                                        )
                                                        .graphicsLayer {
                                                            scaleX = press.scale.value
                                                            scaleY = press.scale.value
                                                        }
                                                        .then(chipModifier)
                                                        .padding(horizontal = 12.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    BasicText(
                                                        text = item.label,
                                                        style = chipTextStyle.copy(color = labelColor),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    } else if (Build.VERSION.SDK_INT >= 34 && !AppMaterialPreferences.effectiveSuperPerformance) {
                                        ChipTabRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            items = filterItems,
                                            selectedKey = adaptedFilter,
                                            onSelectedKeyChange = { adaptedFilter = it as AdaptedFilterMode },
                                            backdrop = extraCouiBackdrop,
                                            dark = isDark,
                                            contentColor = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant else Color(0xB8FFFFFF),
                                            selectedContentColor = accent,
                                            selectedColor = accent.copy(alpha = if (isDark) 0.24f else 0.13f),
                                            themeTint = if (embeddedInSettings) CouiTheme.materialTintFor(isDark) else Color.Transparent,
                                            blurRadiusOverride = 0f,
                                        )
                                    } else {
                                        val chipColors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accent.copy(alpha = if (isDark) 0.24f else 0.14f),
                                            selectedLabelColor = accent,
                                            labelColor = if (embeddedInSettings) CouiTheme.colorScheme.onSurfaceVariant else Color(0xB8FFFFFF),
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 4.dp)
                                                .selectableGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            filterItems.forEach { item ->
                                                val mode = item.key as AdaptedFilterMode
                                                FilterChip(
                                                    selected = adaptedFilter == mode,
                                                    onClick = { adaptedFilter = mode },
                                                    label = { Text(item.label) },
                                                    colors = chipColors,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    floatingBottom = { bottomBackdrop ->
                        CampusFloatingSearchBar(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = stringResource(R.string.campus_search_pack_hint),
                            backdrop = bottomBackdrop,
                        )
                    },
                ) { padding, dockClearance ->
                    val sideInset = LocalCampusSecondaryHorizontalInset.current
                    val pageContainerModifier = if (!embeddedInSettings && sideInset > 0.dp) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .widthIn(max = CampusControlTokens.MaxContentWidth)
                            .fillMaxSize()
                    }
                    val listTopPad = padding.calculateTopPadding() + 6.dp
                    val listBottomPad = padding.calculateBottomPadding() + 24.dp + dockClearance
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 0,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            if (page == 0) {
                                Box(
                                    modifier = pageContainerModifier,
                                ) {
                                    SleepDownLazyColumn(
                                        state = adaptedListState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = sideInset,
                                            end = sideInset,
                                            top = listTopPad,
                                            bottom = listBottomPad,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        addTopManagementItems(
                                            isSearching = isSearching,
                                            bannerText = bannerText,
                                            bannerIsError = bannerIsError,
                                            bannerIsSuccess = bannerIsSuccess,
                                            backdrop = backdrop,
                                            config = appState?.config,
                                            githubPreferred = githubPreferred,
                                            repoEnabled = !refreshingCatalogue,
                                            onSourceChanged = { wantGithub ->
                                                if (wantGithub != githubPreferred) {
                                                    githubPreferred = wantGithub
                                                    repository.setPreferredSource(context, wantGithub)
                                                    refreshCatalogueNow(showDialogs = true)
                                                }
                                            },
                                        )

                                        if (!catalogueLoaded || (indexing && allPacks.isNotEmpty())) {
                                            item(key = "adapted-loading") {
                                                CampusCouiEmptyGroup(
                                                    message = stringResource(R.string.campus_other_schools_loading),
                                                    backdrop = backdrop,
                                                )
                                            }
                                        } else if (allPacks.isEmpty()) {
                                            item(key = "adapted-empty-cat") {
                                                CampusCouiEmptyGroup(
                                                    message = stringResource(R.string.campus_catalogue_empty_hint),
                                                    backdrop = backdrop,
                                                    actionText = stringResource(
                                                        if (refreshingCatalogue) R.string.campus_shell_refreshing
                                                        else R.string.campus_shell_refresh_catalogue
                                                    ),
                                                    onAction = { refreshCatalogueNow(showDialogs = true) },
                                                )
                                            }
                                        } else if (!showToolsSection && !showSchoolsSection) {
                                            item(key = "adapted-empty-search") {
                                                CampusCouiEmptyGroup(
                                                    message = stringResource(R.string.campus_search_empty_hint),
                                                    backdrop = backdrop,
                                                )
                                            }
                                        } else {
                                            if (showToolsSection) {
                                                item(key = "tools-header") {
                                                    Text(
                                                        text = stringResource(R.string.campus_tab_general_tools),
                                                        color = CouiTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 26.dp, top = 6.dp, end = 26.dp)
                                                            .semantics { heading() },
                                                    )
                                                }
                                                items(
                                                    filteredTools,
                                                    key = { "tool-${it.summary.id}" },
                                                    contentType = { "packCard" },
                                                ) { entry ->
                                                    CampusSinglePackCard(
                                                        summary = entry.summary,
                                                        displayName = entry.displayName,
                                                        backdrop = backdrop,
                                                        onAction = { openPackSetupFromDirectory(entry.summary) },
                                                        modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin),
                                                    )
                                                }
                                            }
                                            if (showSchoolsSection) {
                                                schoolSections.forEach { section ->
                                                    item(key = "letter-${section.letter}", contentType = "sectionHeader") {
                                                        Text(
                                                            text = section.letter,
                                                            color = CouiTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(start = 26.dp, top = 6.dp, end = 26.dp)
                                                                .semantics { heading() },
                                                        )
                                                    }
                                                    items(
                                                        section.packs,
                                                        key = { "school-${it.summary.id}" },
                                                        contentType = { "packCard" },
                                                    ) { entry ->
                                                        CampusSinglePackCard(
                                                            summary = entry.summary,
                                                            displayName = entry.displayName,
                                                            backdrop = backdrop,
                                                            onAction = { openPackSetupFromDirectory(entry.summary) },
                                                            modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (schoolSectionPositions.size >= 2) {
                                        val scrollerBackdrop = LocalCampusButtonBackdrop.current ?: backdrop
                                        AlphabetFastScroller(
                                            listState = adaptedListState,
                                            sectionPositions = schoolSectionPositions,
                                            dark = if (embeddedInSettings) CouiTheme.isDark else true,
                                            topPadding = listTopPad,
                                            bottomPadding = listBottomPad,
                                            modifier = Modifier.padding(horizontal = sideInset),
                                            minItemCount = 8,
                                            fastScrollDescription = stringResource(R.string.campus_fast_scroll_desc),
                                            inkOverride = if (embeddedInSettings) Color.Unspecified else CampusControlTokens.TextPrimary,
                                            thumbSurface = if (embeddedInSettings) null else { surfMod, corner, content ->
                                                CampusControlCardSurface(
                                                    backdrop = scrollerBackdrop,
                                                    preblurred = LocalCampusCardPreblurred.current,
                                                    highlighted = false,
                                                    dialogCard = false,
                                                    dark = true,
                                                    cornerRadius = corner,
                                                    cornerWeight = 2f,
                                                    interactiveSpotlight = false,
                                                    modifier = surfMod,
                                                ) { content() }
                                            },
                                        )
                                    }
                                }
                            } else {
                                // Right tab: Other schools using Edu Import's grouped list layout.
                                val otherDialogConfig = appState?.config ?: defaultConfig()
                                Box(
                                    modifier = pageContainerModifier,
                                ) {
                                    SleepDownLazyColumn(
                                        state = otherListState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = sideInset,
                                            end = sideInset,
                                            top = listTopPad,
                                            bottom = listBottomPad,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(0.dp),
                                    ) {
                                        if (!isSearching) {
                                            item(key = "other-notice") {
                                                CampusCouiNoticeGroup(
                                                    text = stringResource(R.string.campus_other_schools_notice),
                                                    backdrop = backdrop,
                                                )
                                            }
                                        }
                                        if (!catalogueLoaded || !loginAdaptersLoaded || refreshingCatalogue) {
                                            item(key = "other-loading") {
                                                CampusCouiEmptyGroup(
                                                    message = stringResource(R.string.campus_other_schools_loading),
                                                    backdrop = backdrop,
                                                )
                                            }
                                        } else if (catalogue == null) {
                                            item(key = "other-no-catalogue") {
                                                CampusCouiEmptyGroup(
                                                    message = bannerText ?: stringResource(R.string.campus_catalogue_empty_hint),
                                                    backdrop = backdrop,
                                                    actionText = stringResource(R.string.campus_shell_refresh_catalogue),
                                                    onAction = { refreshCatalogueNow() },
                                                )
                                            }
                                        } else if (otherSchoolSections.isEmpty()) {
                                            item(key = "other-empty") {
                                                CampusCouiEmptyGroup(
                                                    message = stringResource(
                                                        if (isSearching) R.string.campus_search_empty_hint
                                                        else R.string.campus_other_schools_empty
                                                    ),
                                                    backdrop = backdrop,
                                                )
                                            }
                                        } else if (embeddedInSettings) {
                                            otherSchoolSections.forEach { section ->
                                                item(key = "other-letter-${section.letter}") {
                                                    GlassPreferenceCategory(section.letter)
                                                }
                                                itemsIndexed(section.entries, key = { _, e -> "other-${e.adapter.school.id}" }) { index, entry ->
                                                    val position = when {
                                                        section.entries.size == 1 -> SettingsGroupPosition.Whole
                                                        index == 0 -> SettingsGroupPosition.First
                                                        index == section.entries.lastIndex -> SettingsGroupPosition.Last
                                                        else -> SettingsGroupPosition.Middle
                                                    }
                                                    SettingsGroup(
                                                        backdrop = backdrop,
                                                        config = otherDialogConfig,
                                                        topSpacing = 0.dp,
                                                        position = position,
                                                    ) {
                                                        SettingsNavigationRow(
                                                            title = entry.displayName,
                                                            subtitle = entry.adapter.adapterName,
                                                            onClick = {
                                                                otherSchoolAuthLauncher.launch(
                                                                    SwuUnifiedAuthActivity.intent(
                                                                        context,
                                                                        entry.adapter,
                                                                        scheduleId,
                                                                    )
                                                                )
                                                            },
                                                        )
                                                        if (index < section.entries.lastIndex) SettingsDivider()
                                                    }
                                                }
                                            }
                                        } else {
                                            otherSchoolSections.forEach { section ->
                                                item(key = "other-letter-${section.letter}", contentType = "sectionHeader") {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(top = CouiPageDefaults.categoryTopSpacing)
                                                            .padding(horizontal = 32.dp, vertical = 8.dp)
                                                            .heightIn(min = 16.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        CouiText(
                                                            text = section.letter,
                                                            kind = CouiTextKind.GroupTitle,
                                                            color = CouiTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.weight(1f).semantics { heading() },
                                                            textAlign = TextAlign.Start,
                                                        )
                                                    }
                                                }
                                                itemsIndexed(
                                                    section.entries,
                                                    key = { _, e -> "other-${e.adapter.school.id}" },
                                                    contentType = { _, _ -> "otherSchoolRow" },
                                                ) { index, entry ->
                                                    val position = when {
                                                        section.entries.size == 1 -> CampusRowGroupPosition.Whole
                                                        index == 0 -> CampusRowGroupPosition.First
                                                        index == section.entries.lastIndex -> CampusRowGroupPosition.Last
                                                        else -> CampusRowGroupPosition.Middle
                                                    }
                                                    CampusAdaptiveSurface(
                                                        backdrop = backdrop,
                                                        cornerRadius = CampusControlTokens.GroupCornerRadius,
                                                        cornerWeight = CampusControlTokens.GroupCornerWeight,
                                                        groupPosition = position,
                                                        groupIndex = index,
                                                        groupCount = section.entries.size,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = CouiPageDefaults.horizontalMargin),
                                                    ) {
                                                        Column(modifier = Modifier.fillMaxWidth()) {
                                                            CampusCouiItem(
                                                                title = entry.displayName,
                                                                summary = entry.adapter.adapterName,
                                                                trailing = {
                                                                    Icon(
                                                                        imageVector = CouiIcons.Next,
                                                                        contentDescription = null,
                                                                        tint = CouiTheme.colorScheme.onSurfaceVariant,
                                                                        modifier = Modifier.size(width = 12.dp, height = 24.dp),
                                                                    )
                                                                },
                                                                onClick = {
                                                                    otherSchoolAuthLauncher.launch(
                                                                        SwuUnifiedAuthActivity.intent(
                                                                            context,
                                                                            entry.adapter,
                                                                            scheduleId,
                                                                        )
                                                                    )
                                                                },
                                                            )
                                                            if (index < section.entries.lastIndex) CampusCouiDivider()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (otherSectionPositions.size >= 2) {
                                        val scrollerBackdrop = LocalCampusButtonBackdrop.current ?: backdrop
                                        AlphabetFastScroller(
                                            listState = otherListState,
                                            sectionPositions = otherSectionPositions,
                                            dark = if (embeddedInSettings) CouiTheme.isDark else true,
                                            topPadding = listTopPad,
                                            bottomPadding = listBottomPad,
                                            modifier = Modifier.padding(horizontal = sideInset),
                                            minItemCount = 8,
                                            fastScrollDescription = stringResource(R.string.campus_fast_scroll_desc),
                                            inkOverride = if (embeddedInSettings) Color.Unspecified else CampusControlTokens.TextPrimary,
                                            thumbSurface = if (embeddedInSettings) null else { surfMod, corner, content ->
                                                CampusControlCardSurface(
                                                    backdrop = scrollerBackdrop,
                                                    preblurred = LocalCampusCardPreblurred.current,
                                                    highlighted = false,
                                                    dialogCard = false,
                                                    dark = true,
                                                    cornerRadius = corner,
                                                    cornerWeight = 2f,
                                                    interactiveSpotlight = false,
                                                    modifier = surfMod,
                                                ) { content() }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val dialogConfig = appState?.config ?: defaultConfig()
    if (showRefreshingDialog) {
        LiquidAlertDialog(
            title = stringResource(R.string.settings_detail_updating_adapter),
            message = stringResource(R.string.settings_detail_fetch_adapter_list),
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.settings_detail_continue_background),
                    style = LiquidAlertActionStyle.Secondary,
                ) {
                    showRefreshingDialog = false
                }
            ),
            config = dialogConfig,
            onDismissRequest = { showRefreshingDialog = false },
        )
    }
    refreshResultMessage?.let { result ->
        LiquidAlertDialog(
            title = stringResource(R.string.settings_detail_adapter_refresh_result),
            message = result,
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.settings_detail_got_it),
                    style = LiquidAlertActionStyle.Primary,
                ) {
                    refreshResultMessage = null
                }
            ),
            config = dialogConfig,
            onDismissRequest = { refreshResultMessage = null },
        )
    }
}

private fun LazyListScope.addTopManagementItems(
    isSearching: Boolean,
    bannerText: String?,
    bannerIsError: Boolean,
    bannerIsSuccess: Boolean,
    backdrop: Backdrop?,
    config: com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity?,
    githubPreferred: Boolean,
    repoEnabled: Boolean,
    onSourceChanged: (Boolean) -> Unit,
) {
    if (isSearching) return
    bannerText?.let { msg ->
        item(key = "banner-top") {
            CampusCouiNoticeGroup(
                text = msg,
                backdrop = backdrop,
                isError = bannerIsError,
                isSuccess = bannerIsSuccess,
            )
        }
    }
    item(key = "repo-top") {
        val embedded = LocalCampusEmbeddedSettings.current
        CampusCouiGroup(
            backdrop = backdrop,
            title = stringResource(R.string.import_repo_section),
            topSpacing = 6.dp,
        ) {
            if (embedded && config != null) {
                SleepDownLiquidDropdownPreference(
                    items = listOf("Gitee", "GitHub"),
                    selectedIndex = if (githubPreferred) 1 else 0,
                    title = stringResource(R.string.import_repo_source_title),
                    summary = stringResource(R.string.import_repo_source_summary),
                    backdrop = backdrop,
                    config = config,
                    enabled = repoEnabled,
                    onSelectedIndexChange = { idx -> onSourceChanged(idx == 1) },
                )
            } else {
                CampusCouiDropdownItem(
                    title = stringResource(R.string.import_repo_source_title),
                    summary = stringResource(R.string.import_repo_source_summary),
                    items = listOf("Gitee", "GitHub"),
                    selectedIndex = if (githubPreferred) 1 else 0,
                    enabled = repoEnabled,
                    backdrop = backdrop,
                    config = config,
                    onSelectedIndexChange = { idx -> onSourceChanged(idx == 1) },
                )
            }
        }
    }
}

/**
 * Full-page pack download & login setup screen (replaces popup dialogs).
 */
@Composable
private fun CampusPackSetupPage(
    packId: String,
    summary: CampusPackSummary?,
    pack: CampusPack?,
    credentialVersion: Int,
    downloadError: String?,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    embeddedInSettings: Boolean,
    settingsDark: Boolean,
    runtime: CampusPackRuntime,
    onRetryDownload: () -> Unit,
    onSaved: (CampusPack, String) -> Unit,
    onBack: () -> Unit,
) = key(packId, pack?.version, credentialVersion) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = pack?.name?.resolve()
        ?: summary?.name?.resolve()
        ?: packId

    CampusRawPageScaffold(
        title = title,
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        embeddedInSettings = embeddedInSettings,
        settingsDark = settingsDark,
    ) { padding, _ ->
        val colors = CouiTheme.colorScheme
        val imeInsets = rememberCouiImeInsets()
        val sideInset = LocalCampusSecondaryHorizontalInset.current
        val columnModifier = if (!embeddedInSettings && sideInset > 0.dp) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = columnModifier
                    .windowInsetsPadding(imeInsets)
                    .pageVerticalScroll(rememberScrollState())
                    .padding(
                        start = sideInset,
                        end = sideInset,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = padding.calculateBottomPadding() + 28.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (pack == null) {
                    CampusCouiGroup(backdrop = backdrop, topSpacing = 4.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CouiText(
                                text = stringResource(
                                    if (downloadError != null) R.string.campus_download_dialog_failed
                                    else R.string.campus_download_dialog_title
                                ),
                                kind = CouiTextKind.ItemTitle,
                                color = colors.onSurface,
                            )
                            Text(
                                text = title,
                                color = colors.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                            if (downloadError == null) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CampusControlTokens.AccentSchool,
                                    trackColor = colors.onSurface.copy(alpha = 0.14f),
                                )
                            } else {
                                Text(
                                    text = downloadError,
                                    color = CampusControlTokens.StatusError,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CampusCouiButton(
                                    text = stringResource(R.string.campus_action_cancel),
                                    onClick = onBack,
                                    primary = false,
                                    modifier = Modifier.weight(1f),
                                )
                                if (downloadError != null && summary != null) {
                                    CampusCouiButton(
                                        text = stringResource(R.string.campus_action_retry),
                                        onClick = onRetryDownload,
                                        primary = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    return@Column
                }

                val storedKeys = remember(pack.id, credentialVersion) {
                    CampusCredentialStore.load(context, pack.id)
                }
                val credentialsUnreadable = remember(pack.id, credentialVersion) {
                    storedKeys.isEmpty() && CampusCredentialStore.hasUnreadableCredentials(context, pack.id)
                }
                val draftValues = remember(pack.id) {
                    mutableStateMapOf<String, String>().apply {
                        for (field in pack.fields) {
                            put(
                                field.key,
                                if (field.kind == CampusFieldKind.SECRET) "" else storedKeys[field.key] ?: field.defaultValue,
                            )
                        }
                    }
                }
                val reuseSecrets = CampusCredentialStore.canReuseSecrets(pack, storedKeys, draftValues)
                val revealedSecrets = remember(pack.id) { mutableStateMapOf<String, Boolean>() }
                var testingLogin by remember(pack.id) { mutableStateOf(false) }
                var feedback by remember(pack.id) { mutableStateOf<String?>(null) }
                var feedbackError by remember(pack.id) { mutableStateOf(false) }

                var pendingCookieKey by remember(pack.id) { mutableStateOf<String?>(null) }
                val browser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    val key = pendingCookieKey
                    pendingCookieKey = null
                    if (key != null && result.resultCode == Activity.RESULT_OK) {
                        SwuUnifiedAuthActivity.consumeCapturedCookie(result.data)?.let { cookie ->
                            draftValues[key] = cookie
                            feedback = context.getString(R.string.campus_cookie_filled)
                            feedbackError = false
                        }
                    }
                }
                // Only declared cookie fields can request a browser. Keep results in the draft until save/test.
                for (field in pack.fields.filter { it.looksLikeCookie }) {
                    val browserUrl = pack.browserEntry(draftValues)
                    CampusCouiGroup(backdrop = backdrop, topSpacing = 4.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = CampusControlTokens.AccentSchool,
                                    modifier = Modifier.size(18.dp),
                                )
                                CouiText(
                                    text = if (pack.fields.count { it.looksLikeCookie } > 1) field.label.resolve()
                                        else stringResource(R.string.campus_setup_open_browser),
                                    kind = CouiTextKind.ItemTitle,
                                    color = colors.onSurface,
                                )
                            }
                            Text(
                                text = if (browserUrl != null) {
                                    feedback?.takeUnless { feedbackError } ?: stringResource(R.string.campus_setup_browser_hint)
                                } else stringResource(R.string.campus_webview_login_no_url),
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            CampusCouiButton(
                                text = stringResource(R.string.campus_setup_open_browser),
                                onClick = {
                                    val url = pack.browserEntry(draftValues)
                                    if (url.isNullOrBlank()) {
                                        feedback = context.getString(R.string.campus_webview_login_no_url)
                                        feedbackError = true
                                    } else {
                                        feedback = null
                                        pack.portalField()?.let { draftValues[it.key] = url }
                                        pendingCookieKey = field.key
                                        browser.launch(
                                            SwuUnifiedAuthActivity.campusCookieIntent(
                                                context = context,
                                                title = pack.name.resolve(),
                                                initialUrl = url,
                                                packId = pack.id,
                                                guide = pack.description.resolve(),
                                            )
                                        )
                                    }
                                },
                                primary = true,
                            )
                        }
                    }
                }

                // 2. Account & parameter fields (flexible capsule inputs).
                if (pack.fields.isNotEmpty()) {
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = stringResource(R.string.campus_setup_credentials_title),
                        topSpacing = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pack.description.resolve().takeIf { it.isNotBlank() }?.let { desc ->
                                Text(
                                    text = desc,
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            if (pack.requiresCaptcha) {
                                Text(
                                    text = stringResource(R.string.campus_school_captcha_hint),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            for (field in pack.fields) {
                                val isSecret = field.kind == CampusFieldKind.SECRET
                                val hasSaved = isSecret && reuseSecrets && storedKeys[field.key].orEmpty().isNotEmpty()
                                val placeholder = when {
                                    hasSaved -> stringResource(R.string.campus_school_secret_saved_hint)
                                    field.defaultValue.isNotEmpty() -> field.defaultValue
                                    else -> field.label.resolve()
                                }
                                val revealed = revealedSecrets[field.key] == true
                                CampusFlexibleCapsuleInput(
                                    value = draftValues[field.key].orEmpty(),
                                    onValueChange = { draftValues[field.key] = it },
                                    label = field.label.resolve() + if (field.required) " *" else "",
                                    placeholder = placeholder,
                                    backdrop = backdrop,
                                    isSecret = isSecret,
                                    secretVisible = revealed,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when (field.kind) {
                                            CampusFieldKind.SECRET -> KeyboardType.Password
                                            CampusFieldKind.URL -> KeyboardType.Uri
                                            CampusFieldKind.TEXT -> KeyboardType.Text
                                        }
                                    ),
                                    trailing = if (isSecret) {
                                        {
                                            Icon(
                                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null,
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clickable(role = Role.Button) { revealedSecrets[field.key] = !revealed },
                                            )
                                        }
                                    } else null,
                                )
                            }
                            val credentialHint = if (credentialsUnreadable && feedback == null)
                                stringResource(R.string.campus_credentials_unreadable) else null
                            (feedback ?: credentialHint)?.let { msg ->
                                Text(
                                    text = msg,
                                    color = if (feedbackError || credentialHint != null) CampusControlTokens.StatusError else CampusControlTokens.StatusSuccess,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CampusCouiButton(
                                    text = stringResource(R.string.campus_action_save),
                                    onClick = {
                                        runCatching {
                                            val resolved = CampusCredentialStore.resolve(pack, storedKeys, draftValues.toMap())
                                            CampusCredentialStore.save(context, pack.id, resolved)
                                            onSaved(pack, context.getString(R.string.campus_school_save_ok))
                                        }.onFailure { err ->
                                            feedback = context.getString(
                                                R.string.campus_error_prefix,
                                                err.message ?: err.javaClass.simpleName,
                                            )
                                            feedbackError = true
                                        }
                                    },
                                    primary = true,
                                    modifier = Modifier.weight(1f),
                                )
                                CampusCouiButton(
                                    text = stringResource(
                                        if (testingLogin) R.string.campus_action_testing
                                        else R.string.campus_action_test_login
                                    ),
                                    onClick = {
                                        val resolved = runCatching {
                                            CampusCredentialStore.resolve(pack, storedKeys, draftValues.toMap())
                                        }.getOrElse { err ->
                                            feedback = context.getString(
                                                R.string.campus_error_prefix,
                                                err.message ?: err.javaClass.simpleName,
                                            )
                                            feedbackError = true
                                            return@CampusCouiButton
                                        }
                                        testingLogin = true
                                        feedback = null
                                        scope.launch {
                                            runCatching {
                                                runtime.testLogin(pack, resolved)
                                                withContext(Dispatchers.IO) { CampusCredentialStore.save(context, pack.id, resolved) }
                                            }.onSuccess {
                                                onSaved(pack, context.getString(R.string.campus_school_login_ok))
                                            }.onFailure { err ->
                                                feedback = context.getString(
                                                    R.string.campus_error_prefix,
                                                    err.message ?: err.javaClass.simpleName,
                                                )
                                                feedbackError = true
                                            }
                                            testingLogin = false
                                        }
                                    },
                                    primary = false,
                                    loading = testingLogin,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Post-login School Account screen: customizable avatar & nickname header, account actions,
 * and sign-out. Timetable auto-refresh settings live exclusively in [CampusTimetableUpdatePage]
 * (with a direct navigation link when hosted inside Settings).
 */
@Composable
private fun CampusAccountDashboard(
    pack: CampusPack?,
    autoRefresh: AutoRefreshScheduleProfile?,
    metaVersion: Int,
    sharedPackAvailable: Boolean,
    credentialVersion: Int,
    dialogConfig: ScheduleConfigEntity,
    backdrop: Backdrop?,
    bannerText: String?,
    bannerIsError: Boolean,
    bannerIsSuccess: Boolean,
    confirmingSignOut: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onProfileChanged: () -> Unit,
    onEditCredentials: () -> Unit,
    onSwitchSchool: () -> Unit,
    onOpenTimetableUpdate: () -> Unit,
    onRequestSignOut: () -> Unit,
    onCancelSignOut: () -> Unit,
    onConfirmSignOut: () -> Unit,
) {
    val context = LocalContext.current
    var profileVersion by remember { mutableIntStateOf(0) }
    val packConfigured = remember(pack?.id, bannerText, credentialVersion) {
        pack?.let { CampusCredentialStore.isConfigured(context, it) } == true
    }
    val meta = remember(profileVersion, metaVersion, autoRefresh?.avatarPath) {
        CampusCacheStore.loadMeta(context)
    }
    val customNickname = meta.userNickname.trim()
    val resolvedAvatarPath = remember(meta.userAvatarPath, autoRefresh?.avatarPath, profileVersion) {
        CampusCacheStore.resolveUserAvatarPath(context, autoRefresh?.avatarPath)
    }
    var avatarBitmap by remember(resolvedAvatarPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(resolvedAvatarPath) {
        avatarBitmap = resolvedAvatarPath?.let { path ->
            withContext(Dispatchers.IO) {
                loadWallpaperSource(context.applicationContext, Uri.fromFile(File(path)), 512).bitmap
            }
        }
    }

    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cropVisible by rememberSaveable { mutableStateOf(false) }
    var showAvatarOptions by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var nicknameDraft by remember { mutableStateOf("") }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            cropUri = uri.toString()
            cropVisible = true
        }
    }

    val embeddedInSettings = LocalCampusEmbeddedSettings.current
    val packSupportsTimetable = pack?.timetableCapability() != null
    val schoolName = pack?.name?.resolve() ?: autoRefresh?.schoolName.orEmpty()
    val statusLine = when {
        pack != null && packConfigured -> stringResource(R.string.campus_account_signed_in)
        pack != null -> stringResource(R.string.campus_account_pending_config)
        autoRefresh != null -> autoRefresh.connection.localizedLabel(context.resources)
        else -> ""
    }
    val frequencyLabel = when {
        pack != null -> when (CampusTimetableFrequency.selectedIndex(meta.update.intervalHours)) {
            1 -> stringResource(R.string.settings_detail_daily)
            2 -> stringResource(R.string.settings_detail_weekly)
            else -> stringResource(R.string.settings_detail_never)
        }
        autoRefresh != null -> when (AutoRefreshFrequency.selectedIndex(autoRefresh.automatic, autoRefresh.frequencyMinutes)) {
            1 -> stringResource(R.string.settings_detail_daily)
            2 -> stringResource(R.string.settings_detail_weekly)
            else -> stringResource(R.string.settings_detail_never)
        }
        else -> ""
    }

    val sideInset = LocalCampusSecondaryHorizontalInset.current
    val embedded = LocalCampusEmbeddedSettings.current
    val columnModifier = if (!embedded && sideInset > 0.dp) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = columnModifier
                .pageVerticalScroll(rememberScrollState())
                .padding(start = sideInset, end = sideInset, top = topPadding, bottom = bottomPadding),
        ) {
            bannerText?.let { msg ->
                CampusCouiNoticeGroup(
                    text = msg,
                    backdrop = backdrop,
                    isError = bannerIsError,
                    isSuccess = bannerIsSuccess,
                )
            }

            CampusCouiGroup(backdrop = backdrop, topSpacing = 8.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier.size(76.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(CampusControlTokens.AccentSchool.copy(alpha = 0.16f))
                                .clickable(role = Role.Button) { avatarLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = avatarBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                                    tint = CampusControlTokens.AccentSchool,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (LocalCampusEmbeddedSettings.current) MaterialTheme.colorScheme.surface
                                    else Color(0xE638383C)
                                )
                                .border(1.dp, CouiTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(role = Role.Button) { avatarLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.campus_profile_avatar_title),
                                tint = CouiTheme.colorScheme.onSurface,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    CouiText(
                        text = customNickname.ifBlank { schoolName },
                        kind = CouiTextKind.TopBar,
                        color = CouiTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (customNickname.isNotBlank() && schoolName.isNotBlank()) {
                            if (statusLine.isNotBlank()) "$schoolName · $statusLine" else schoolName
                        } else statusLine,
                        color = CouiTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            CampusCouiGroup(backdrop = backdrop) {
                CampusCouiItem(
                    title = stringResource(R.string.campus_profile_nickname_title),
                    value = customNickname.ifBlank { stringResource(R.string.campus_profile_not_set) },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            CouiText(
                                text = customNickname.ifBlank { stringResource(R.string.campus_profile_not_set) },
                                kind = CouiTextKind.ItemValue,
                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        }
                    },
                    onClick = {
                        nicknameDraft = customNickname
                        showNicknameDialog = true
                    },
                )
                CampusCouiDivider()
                CampusCouiItem(
                    title = stringResource(R.string.campus_profile_avatar_title),
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            CouiText(
                                text = stringResource(
                                    if (resolvedAvatarPath != null) R.string.campus_profile_avatar_set
                                    else R.string.campus_profile_not_set
                                ),
                                kind = CouiTextKind.ItemValue,
                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        }
                    },
                    onClick = {
                        if (resolvedAvatarPath != null) showAvatarOptions = true
                        else avatarLauncher.launch("image/*")
                    },
                )
                CampusCouiDivider()
                if (pack != null) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_account_edit_credentials),
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        },
                        onClick = onEditCredentials,
                    )
                    CampusCouiDivider()
                    if (CampusDashboardRefresh.hasRecords(pack) || packSupportsTimetable) {
                        val hasRecords = CampusDashboardRefresh.hasRecords(pack)
                        CampusCouiDropdownItem(
                            title = stringResource(R.string.settings_detail_auto_refresh),
                            summary = stringResource(
                                when {
                                    hasRecords && packSupportsTimetable -> R.string.campus_unified_refresh_summary
                                    packSupportsTimetable -> R.string.settings_detail_auto_refresh_summary
                                    else -> R.string.campus_records_refresh_summary
                                }
                            ),
                            items = listOf(
                                stringResource(R.string.settings_detail_never),
                                stringResource(R.string.settings_detail_daily),
                                stringResource(R.string.settings_detail_weekly),
                            ),
                            selectedIndex = CampusTimetableFrequency.selectedIndex(meta.update.intervalHours),
                            enabled = packConfigured,
                            backdrop = backdrop,
                            config = dialogConfig,
                            onSelectedIndexChange = { index ->
                                val hours = CampusTimetableFrequency.hoursForIndex(index)
                                CampusCacheStore.updateMeta(context) {
                                    it.copy(
                                        dailyRecordsEnabled = hours > 0,
                                        update = it.update.copy(intervalHours = hours),
                                    )
                                }
                                CampusTimetableRefreshWorker.updateSchedule(context)
                                profileVersion++
                                onProfileChanged()
                            },
                        )
                        CampusCouiDivider()
                    }
                } else if (autoRefresh != null && sharedPackAvailable) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_account_shared_login),
                        summary = autoRefresh.schoolName,
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        },
                        onClick = onEditCredentials,
                    )
                    CampusCouiDivider()
                }
                CampusCouiItem(
                    title = stringResource(R.string.campus_account_switch_school),
                    trailing = {
                        Icon(
                            imageVector = CouiIcons.Next,
                            contentDescription = null,
                            tint = CouiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(width = 12.dp, height = 24.dp),
                        )
                    },
                    onClick = onSwitchSchool,
                )
            }

            if (embeddedInSettings && ((pack != null && packSupportsTimetable) || autoRefresh != null)) {
                CampusCouiGroup(backdrop = backdrop) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_service_update),
                        summary = if (pack != null) null else stringResource(R.string.settings_detail_auto_refresh),
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                if (frequencyLabel.isNotBlank()) {
                                    CouiText(
                                        text = frequencyLabel,
                                        kind = CouiTextKind.ItemValue,
                                        color = CouiTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = CouiIcons.Next,
                                    contentDescription = null,
                                    tint = CouiTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(width = 12.dp, height = 24.dp),
                                )
                            }
                        },
                        onClick = onOpenTimetableUpdate,
                    )
                }
            }

            CampusCouiActionBar {
                if (confirmingSignOut) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CampusCouiButton(
                            text = stringResource(R.string.campus_action_cancel),
                            onClick = onCancelSignOut,
                            primary = false,
                            modifier = Modifier.weight(1f),
                        )
                        CampusCouiButton(
                            text = stringResource(R.string.campus_account_sign_out_confirm),
                            onClick = onConfirmSignOut,
                            primary = false,
                            destructive = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    CampusCouiButton(
                        text = stringResource(R.string.campus_account_sign_out),
                        onClick = onRequestSignOut,
                        primary = false,
                        destructive = true,
                    )
                }
            }
        }
    }

    if (showNicknameDialog) {
        ControlNameDialog(
            title = stringResource(R.string.campus_profile_nickname_title),
            initialName = customNickname,
            dark = if (embeddedInSettings) CouiTheme.isDark else appUsesDarkTheme(dialogConfig),
            maxLength = 24,
            placeholder = stringResource(R.string.campus_profile_nickname_hint),
            message = stringResource(R.string.campus_profile_nickname_dialog_message),
            requireNonBlank = false,
            onDismiss = { showNicknameDialog = false },
            onConfirm = { draft ->
                val cleaned = draft.trim().replace("\n", "").take(24)
                CampusCacheStore.updateMeta(context) { it.copy(userNickname = cleaned) }
                profileVersion++
                showNicknameDialog = false
                onProfileChanged()
            },
        )
    }

    if (showAvatarOptions) {
        LiquidAlertDialog(
            title = stringResource(R.string.campus_profile_avatar_title),
            message = stringResource(R.string.campus_profile_avatar_dialog_message),
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.campus_profile_avatar_choose),
                    style = LiquidAlertActionStyle.Primary,
                    onClick = {
                        showAvatarOptions = false
                        avatarLauncher.launch("image/*")
                    },
                ),
                LiquidAlertAction(
                    label = stringResource(R.string.campus_profile_avatar_reset),
                    style = LiquidAlertActionStyle.Destructive,
                    onClick = {
                        val oldMetaPath = meta.userAvatarPath
                        val oldAutoPath = autoRefresh?.avatarPath
                        CampusCacheStore.updateMeta(context) { it.copy(userAvatarPath = null) }
                        runCatching { AutoRefreshScheduleStore.update(context) { it.copy(avatarPath = null) } }
                        CampusCacheStore.deleteManagedAvatar(context, oldMetaPath)
                        if (oldAutoPath != oldMetaPath) {
                            CampusCacheStore.deleteManagedAvatar(context, oldAutoPath)
                        }
                        profileVersion++
                        showAvatarOptions = false
                        onProfileChanged()
                    },
                ),
                LiquidAlertAction(
                    label = stringResource(R.string.campus_action_cancel),
                    style = LiquidAlertActionStyle.Cancel,
                    onClick = { showAvatarOptions = false },
                ),
            ),
            config = dialogConfig,
            onDismissRequest = { showAvatarOptions = false },
        )
    }

    cropUri?.let { uriString ->
        CampusAvatarCropDialog(
            uri = Uri.parse(uriString),
            show = cropVisible,
            config = dialogConfig,
            onDismiss = { cropVisible = false },
            onDismissFinished = { cropUri = null },
            onSaved = { newPath ->
                val oldMetaPath = meta.userAvatarPath
                val oldAutoPath = autoRefresh?.avatarPath
                CampusCacheStore.updateMeta(context) { it.copy(userAvatarPath = newPath) }
                runCatching { AutoRefreshScheduleStore.update(context) { it.copy(avatarPath = newPath) } }
                if (oldMetaPath != newPath) CampusCacheStore.deleteManagedAvatar(context, oldMetaPath)
                if (oldAutoPath != newPath && oldAutoPath != oldMetaPath) {
                    CampusCacheStore.deleteManagedAvatar(context, oldAutoPath)
                }
                profileVersion++
                cropVisible = false
                onProfileChanged()
            },
        )
    }
}

/**
 * Shared card surface helper: uses normal Settings `container` color when embedded in Settings, or
 * the exact untinted Campus Life home card material (`dialogCard = false, dark = true`) otherwise.
 */
@Composable
private fun CampusAdaptiveSurface(
    backdrop: Backdrop?,
    cornerRadius: Dp,
    cornerWeight: Float,
    modifier: Modifier = Modifier,
    groupPosition: CampusRowGroupPosition = CampusRowGroupPosition.Whole,
    groupIndex: Int = 0,
    groupCount: Int = 1,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    if (LocalCampusEmbeddedSettings.current) {
        Box(
            modifier = modifier
                .clip(CouiShape(cornerRadius, cornerWeight))
                .background(CouiTheme.colorScheme.container),
            content = content,
        )
    } else {
        CampusControlCardSurface(
            backdrop = backdrop,
            preblurred = LocalCampusCardPreblurred.current,
            dialogCard = false,
            dark = true,
            cornerRadius = cornerRadius,
            cornerWeight = cornerWeight,
            interactiveSpotlight = false,
            groupPosition = groupPosition,
            groupIndex = groupIndex,
            groupCount = groupCount,
            modifier = modifier,
            content = content,
        )
    }
}

/** One individual smooth G2 card per school or tool pack with a clean trailing arrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusSinglePackCard(
    summary: CampusPackSummary,
    displayName: String,
    backdrop: Backdrop?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colorScheme
    CampusAdaptiveSurface(
        backdrop = backdrop,
        cornerRadius = CampusControlTokens.GroupCornerRadius,
        cornerWeight = CampusControlTokens.GroupCornerWeight,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onAction),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = displayName,
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summary.description.resolve().ifBlank { summary.id },
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                    )
                }
                Icon(
                    imageVector = CouiIcons.Next,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(width = 12.dp, height = 24.dp),
                )
            }
            if (summary.capabilities.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (cap in summary.capabilities) {
                        CampusCouiBadge(
                            label = cap.title.resolve().ifBlank { cap.id },
                            tint = CampusControlTokens.AccentSchool,
                        )
                    }
                }
            }
        }
    }
}
