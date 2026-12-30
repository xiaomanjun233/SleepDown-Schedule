package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.schedule.ScheduleScreenViewModel
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduBrowserActionFailure
import com.xiaomanjun.sleepdownschedule.feature.importing.web.commitSystemCredentialAutofill
import com.xiaomanjun.sleepdownschedule.domain.campus.campusPortalCookies
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduBridgeInteractionDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.EduBrowserPrimaryAction
import com.xiaomanjun.sleepdownschedule.feature.importing.EduImportActivityScreen
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool
import com.xiaomanjun.sleepdownschedule.domain.importing.eduAdapterFromIntentKey
import com.xiaomanjun.sleepdownschedule.domain.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalLegacyProgressiveBlur
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Retains the existing Activity identity; all auto-refresh schools and campus browser logins reuse the education browser. */
class SwuUnifiedAuthActivity : LocalizedActivity() {
    private lateinit var bindingId: String
    private var profileName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { AutoRefreshWebSession.pruneRetiredProfiles(AutoRefreshScheduleStore.load(this)?.browserProfileName) }
        bindingId = savedInstanceState?.getString(BindingState) ?: AutoRefreshWebSession.newBindingId()
        profileName = bindingId.takeIf { AutoRefreshWebSession.isSupported() }?.let(AutoRefreshWebSession::profileName)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val app = application
            val viewModel: ScheduleScreenViewModel = viewModel(factory = ScheduleScreenViewModel.Factory(app, app.scheduleData.repository))
            val state by viewModel.state.collectAsStateWithLifecycle()
            val campusCookieMode = remember { intent.getBooleanExtra(CampusCookieModeExtra, false) }
            val campusTitle = remember { intent.getStringExtra(CampusTitleExtra).orEmpty() }
            val campusInitialUrl = remember { intent.getStringExtra(CampusInitialUrlExtra).orEmpty() }
            val campusPackId = remember { intent.getStringExtra(CampusPackIdExtra).orEmpty() }
            val campusGuide = remember { intent.getStringExtra(CampusGuideExtra).orEmpty() }
            val sessionDirectory = remember { intent.getStringExtra(SessionDirectoryExtra) }
            val requested = remember { eduAdapterFromIntentKey(intent.getStringExtra(AdapterExtra)) }
            var adapter by remember {
                mutableStateOf(
                    if (campusCookieMode) {
                        EduAdapter(
                            school = EduSchool(
                                id = campusPackId.ifBlank { "campus" },
                                name = campusTitle.ifBlank { getString(R.string.campus_webview_login_title) },
                                folder = "",
                                initial = "#",
                            ),
                            adapterId = campusPackId.ifBlank { "campus" },
                            adapterName = campusTitle.ifBlank { getString(R.string.campus_webview_login_title) },
                            category = "BACHELOR_AND_ASSOCIATE",
                            assetJsPath = "",
                            importUrl = campusInitialUrl,
                            maintainer = "",
                            description = "",
                        )
                    } else null
                )
            }
            var error by remember { mutableStateOf<String?>(null) }
            var loginPageReady by remember { mutableStateOf(campusCookieMode) }
            var interaction by remember { mutableStateOf<AutoRefreshLoginInteraction?>(null) }
            val previous = remember { if (campusCookieMode) null else AutoRefreshScheduleStore.load(app) }
            LaunchedEffect(requested, campusCookieMode) {
                if (campusCookieMode) return@LaunchedEffect
                try {
                    val choice = requested
                    adapter = choice?.let {
                        ShiguangApiAdapterCatalog.find(ShiguangApiAdapterCatalog.loadLoginAdapters(app),
                            it.school.id, it.adapterId, it.source.name)
                    }
                    if (adapter == null) error = getString(R.string.auto_refresh_auth_entry_updated)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = getString(R.string.auto_refresh_auth_schools_failed)
                }
            }
            val webBackdrop = rememberGlassLayerBackdrop(
                domain = GlassBackdropDomain.Content,
                providerId = "auto-refresh-login-web"
            )
            val webToolbarColor = remember(adapter) {
                androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.Color?>(null)
            }
            CourseScheduleTheme(config = state.config) {
                CompositionLocalProvider(LocalLegacyProgressiveBlur provides true) {
                    DetailActivityScaffold(
                        title = if (campusCookieMode) {
                            campusTitle.ifBlank { adapter?.school?.name ?: stringResource(R.string.campus_webview_login_title) }
                        } else {
                            adapter?.school?.name ?: stringResource(R.string.auto_refresh_auth_title)
                        },
                        config = state.config,
                        onBack = ::finish,
                        isolateContentFromBackdrop = true,
                        preserveStatusBarSpace = true,
                        topBarBackdropOverride = webBackdrop,
                        topBarBackgroundColor = webToolbarColor
                    ) { _ ->
                        interaction?.let { pending ->
                            EduBridgeInteractionDialog(
                                request = pending.request,
                                bridge = pending.bridge,
                                state = state,
                                onFinished = { if (interaction === pending) interaction = null },
                                resolveInteraction = { _, value -> pending.resolve(value) }
                            )
                        }
                        val selected = adapter
                        if (selected == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (error == null) CircularProgressIndicator() else Text(error!!)
                            }
                        } else {
                            val primaryAction = if (campusCookieMode) {
                                EduBrowserPrimaryAction(
                                    label = stringResource(if (sessionDirectory != null) R.string.campus_web_capture else R.string.campus_webview_login_capture),
                                    progressMessage = stringResource(R.string.auto_refresh_auth_verifying),
                                    guide = campusGuide.ifBlank { stringResource(R.string.campus_webview_login_hint) },
                                    enabled = true,
                                    onInvoke = { webView, _, _ ->
                                        val currentUrl = webView.url.orEmpty()
                                        val cookies = AutoRefreshWebSession.cookieManager(webView, profileName)
                                        cookies.flush()
                                        val captured = if (sessionDirectory != null) cookies.getCookie(sessionDirectory)
                                        else campusPortalCookies(campusInitialUrl, currentUrl) {
                                            cookies.getCookie(it)
                                        }
                                        if (captured.isNullOrBlank()) {
                                            throw EduBrowserActionFailure(getString(R.string.campus_webview_login_empty_cookie))
                                        }
                                        webView.commitSystemCredentialAutofill()
                                        val token = storeCapturedCookie(captured)
                                        setResult(
                                            Activity.RESULT_OK,
                                            Intent().putExtra(CampusCookieResultTokenExtra, token),
                                        )
                                        finish()
                                        getString(R.string.campus_school_save_ok)
                                    }
                                )
                            } else {
                                EduBrowserPrimaryAction(
                                    label = stringResource(R.string.auto_refresh_auth_verify),
                                    progressMessage = stringResource(R.string.auto_refresh_auth_verifying),
                                    guide = stringResource(R.string.auto_refresh_auth_guide),
                                    enabled = loginPageReady,
                                    onPageStarted = { _, _ -> loginPageReady = false },
                                    onPageFinished = { _, url -> loginPageReady = AutoRefreshLoginRoutes.isSessionPage(url) },
                                    onInvoke = { webView, _, desktopMode ->
                                        val currentUrl = webView.url.orEmpty()
                                        if (!AutoRefreshLoginRoutes.isSessionPage(currentUrl)) {
                                            throw EduBrowserActionFailure(getString(R.string.auto_refresh_auth_need_schedule_page))
                                        }
                                        AutoRefreshWebSession.flush(webView)
                                        val result = AutoRefreshScheduleCoordinator.connect(
                                            context = app,
                                            adapter = selected,
                                            scheduleId = intent.getIntExtra(ScheduleExtra, state.config.id),
                                            bindingId = bindingId,
                                            isolatedBrowser = profileName != null,
                                            authenticatedUrl = currentUrl,
                                            desktopMode = desktopMode,
                                            onInteraction = { interaction = it }
                                        )
                                        if (result.success) {
                                            webView.commitSystemCredentialAutofill()
                                            setResult(Activity.RESULT_OK)
                                            finish()
                                        }
                                        result.message
                                    }
                                )
                            }
                            EduImportActivityScreen(
                                state = state,
                                adapter = selected,
                                browserProfileName = profileName,
                                initialUrl = if (campusCookieMode) campusInitialUrl.takeIf { it.isNotBlank() } else null,
                                initialDesktopMode = if (campusCookieMode) false else (previous?.takeIf {
                                    it.matches(
                                        selected.school.id,
                                        selected.adapterId,
                                        intent.getIntExtra(ScheduleExtra, state.config.id),
                                    )
                                }?.desktopMode ?: false),
                                webContentBackdrop = webBackdrop,
                                webToolbarColor = webToolbarColor,
                                primaryAction = primaryAction,
                                onParsed = {}
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(BindingState, bindingId)
    }

    override fun onDestroy() {
        if (isFinishing && AutoRefreshScheduleStore.load(this)?.bindingId != bindingId) {
            runCatching { AutoRefreshWebSession.retire(profileName) }
        }
        super.onDestroy()
    }

    companion object {
        private const val BindingState = "auto_refresh_binding_attempt"
        private const val AdapterExtra = "auto_refresh_auth_adapter"
        private const val ScheduleExtra = "auto_refresh_auth_schedule"
        private const val CampusCookieModeExtra = "campus_cookie_mode"
        private const val CampusTitleExtra = "campus_title"
        private const val CampusInitialUrlExtra = "campus_initial_url"
        private const val CampusPackIdExtra = "campus_pack_id"
        private const val CampusGuideExtra = "campus_guide"
        private const val SessionDirectoryExtra = "campus_session_directory"
        internal const val CampusCookieResultTokenExtra = "campus_cookie_result_token"

        private val capturedCookies = ConcurrentHashMap<String, String>()

        private fun storeCapturedCookie(cookie: String): String {
            capturedCookies.clear()
            val token = UUID.randomUUID().toString()
            capturedCookies[token] = cookie
            return token
        }

        internal fun consumeCapturedCookie(data: Intent?): String? {
            val token = data?.getStringExtra(CampusCookieResultTokenExtra) ?: return null
            return capturedCookies.remove(token)
        }

        internal fun intent(context: Context, adapter: EduAdapter, scheduleId: Int): Intent =
            Intent(context, SwuUnifiedAuthActivity::class.java)
                .putExtra(AdapterExtra, adapter.toIntentKey())
                .putExtra(ScheduleExtra, scheduleId)

        internal fun campusCookieIntent(
            context: Context,
            title: String,
            initialUrl: String,
            packId: String,
            guide: String = "",
            sessionDirectory: String? = null,
        ): Intent = Intent(context, SwuUnifiedAuthActivity::class.java)
            .putExtra(CampusCookieModeExtra, true)
            .putExtra(CampusTitleExtra, title)
            .putExtra(CampusInitialUrlExtra, initialUrl)
            .putExtra(CampusPackIdExtra, packId)
            .putExtra(CampusGuideExtra, guide)
            .putExtra(SessionDirectoryExtra, sessionDirectory)
    }
}
