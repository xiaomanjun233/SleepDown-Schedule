package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecordsSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCategory
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.campusSchoolKey
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusAccountOverview
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusAccountStore
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusDirectoryCache
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusLoginFields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface CampusAccountRoute {
    data object Dashboard : CampusAccountRoute
    data object Directory : CampusAccountRoute
    data object TimetableUpdate : CampusAccountRoute
    data class Records(val pack: CampusPack, val spec: CampusRecordsSpec) : CampusAccountRoute

    // Each visit owns its result. Outgoing AnimatedContent can keep rendering without starting work again.
    class PackSetup(val packId: String, val summary: CampusPackSummary?, val fromDirectory: Boolean) : CampusAccountRoute {
        var fields by mutableStateOf<CampusLoginFields?>(null)
        var downloadError by mutableStateOf<String?>(null)
        var submitting by mutableStateOf<LoginAction?>(null)
        var failure by mutableStateOf<String?>(null)
    }
}

internal enum class LoginAction { Save, Verify }

internal data class AccountNotice(val text: String, val error: Boolean = false)

internal enum class AdaptedFilterMode { Schools, Tools, All }

/** Page-scoped state shared by Settings and the campus panel. Its scope ends with the host composition. */
internal class CampusAccountState(
    private val store: CampusAccountStore,
    private val strings: Resources,
    private val scope: CoroutineScope,
    private val onDataChanged: () -> Unit,
) {
    private val localChanges = Mutex()
    private var setupJob: Job? = null
    private var avatarJob: Job? = null
    private var lastRefreshRequest = 0

    var account by mutableStateOf<CampusAccountOverview?>(null)
        private set
    var avatar by mutableStateOf<Bitmap?>(null)
        private set
    var route by mutableStateOf<CampusAccountRoute>(CampusAccountRoute.Directory)
        private set
    var directory by mutableStateOf<CampusDirectoryCache?>(null)
        private set
    var notice by mutableStateOf<AccountNotice?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var showRefreshingDialog by mutableStateOf(false)
        private set
    var refreshResult by mutableStateOf<String?>(null)
        private set
    var signingOut by mutableStateOf(false)
        private set
    var searchQuery by mutableStateOf("")
    var adaptedFilter by mutableStateOf(AdaptedFilterMode.Schools)

    val canGoBack get() = when (route) {
        CampusAccountRoute.Dashboard -> false
        CampusAccountRoute.Directory -> account?.hasAccount == true
        else -> true
    }

    fun start(request: Int) {
        notice = null
        scope.launch {
            try {
                localChanges.withLock {
                    val initial = store.overview()
                    directory = store.directory()
                    publish(initial)
                    home()
                }
                if (request > 0) refreshRequested(request)
                else refreshCatalogue(automatic = true)
            } catch (error: Exception) {
                notice = failure(error)
            }
        }
    }

    private fun publish(next: CampusAccountOverview) {
        val previousPath = account?.avatarPath
        account = next
        if (previousPath == next.avatarPath) return
        avatarJob?.cancel()
        avatar = null
        val path = next.avatarPath ?: return
        avatarJob = scope.launch {
            try {
                avatar = store.avatar(path)
            } catch (error: Exception) {
                notice = failure(error)
            }
        }
    }

    private fun failure(error: Exception): AccountNotice {
        if (error is CancellationException) throw error
        return AccountNotice(strings.getString(R.string.campus_error_prefix,
            error.message ?: error.javaClass.simpleName), error = true)
    }

    fun refreshRequested(request: Int) {
        if (request <= 0 || request == lastRefreshRequest || directory == null) return
        lastRefreshRequest = request
        refreshCatalogue()
    }

    fun refreshCatalogue(automatic: Boolean = false, github: Boolean? = null) {
        if (refreshing) {
            if (!automatic) showRefreshingDialog = true
            return
        }
        refreshing = true
        showRefreshingDialog = !automatic
        scope.launch {
            try {
                val current = account?.pack
                val checkPack = current != null && store.packNeedsRefresh(current)
                if (automatic && !checkPack && directory?.needsRefresh == false && !showRefreshingDialog) return@launch
                val fetched = store.refreshCatalogue(github)
                // The catalogue has already been committed even if a separate pack download fails.
                directory = store.directory()
                if (checkPack && current != null) {
                    store.updatePack(current, fetched)
                    localChanges.withLock { publish(store.overview()) }
                }
                onDataChanged()
                val message = strings.getString(R.string.campus_shell_refresh_ok, fetched.packs.size)
                if (!automatic || showRefreshingDialog) {
                    notice = AccountNotice(message)
                    refreshResult = message
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Keep the installed schools and the last readable index available offline.
                val message = strings.getString(R.string.campus_shell_refresh_fail, error.message ?: error.javaClass.simpleName)
                if (!automatic || showRefreshingDialog || directory?.entries.isNullOrEmpty()) {
                    notice = AccountNotice(message, error = true)
                }
                if (!automatic || showRefreshingDialog) refreshResult = message
                if (github != null) directory = directory?.copy(githubPreferred = github)
            } finally {
                refreshing = false
                showRefreshingDialog = false
            }
        }
    }

    fun hideProgress() { showRefreshingDialog = false }
    fun dismissResult() { refreshResult = null }

    var schoolIndex by mutableStateOf<CampusSchoolIndex?>(null)
        private set

    suspend fun indexDirectory(cache: CampusDirectoryCache) {
        val initial = withContext(Dispatchers.Default) { CampusSchoolIndex.build(cache.entries) }
        schoolIndex = initial
        val adapters = try {
            store.otherSchools()
        } catch (error: Exception) {
            notice = failure(error)
            emptyList()
        }
        schoolIndex = withContext(Dispatchers.Default) { initial.withAdapters(adapters) }
    }

    fun matchingPacks(): List<CampusPackSummary> {
        val key = campusSchoolKey(account?.linkedSchool?.schoolName.orEmpty())
        if (account?.pack != null || key.length < 2) return emptyList()
        return directory?.entries.orEmpty().filter { summary ->
            summary.category != CampusPackCategory.TOOL && summary.name.values.values.any { campusSchoolKey(it) == key }
        }
    }

    fun editCredentials() {
        val active = account?.pack
        val match = if (active != null) directory?.entries?.find { it.id == active.id } else matchingPacks().singleOrNull()
        val id = active?.id ?: match?.id
        if (id != null) openSetup(CampusAccountRoute.PackSetup(id, match, fromDirectory = false))
        else {
            searchQuery = campusSchoolKey(account?.linkedSchool?.schoolName.orEmpty())
            adaptedFilter = AdaptedFilterMode.Schools
            showDirectory()
        }
    }

    fun selectSchool(summary: CampusPackSummary) =
        openSetup(CampusAccountRoute.PackSetup(summary.id, summary, fromDirectory = true))

    fun retrySetup() {
        val setup = route as? CampusAccountRoute.PackSetup ?: return
        openSetup(setup)
    }

    private fun openSetup(setup: CampusAccountRoute.PackSetup) {
        setupJob?.cancel()
        route = setup
        setup.downloadError = null
        setupJob = scope.launch {
            try {
                val fields = store.loginFields(setup.packId, setup.summary)
                ensureActive()
                setup.fields = fields
                val summary = setup.summary
                if (summary?.extension != null) store.syncExtension(fields.pack, summary)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                setup.downloadError = error.message ?: error.javaClass.simpleName
            }
        }
    }

    fun submit(setup: CampusAccountRoute.PackSetup, draft: Map<String, String>, test: Boolean) {
        val fields = setup.fields ?: return
        if (setup !== route || setup.submitting != null) return
        val values = draft.toMap()
        setup.failure = null
        setup.submitting = if (test) LoginAction.Verify else LoginAction.Save
        setupJob?.cancel()
        setupJob = scope.launch {
            try {
                store.bind(fields, values, test)
                localChanges.withLock { publish(store.overview()) }
                ensureActive()
                if (route !== setup) return@launch
                notice = AccountNotice(strings.getString(if (test) R.string.campus_school_login_ok else R.string.campus_school_save_ok))
                home()
                onDataChanged()
            } catch (error: Exception) {
                setup.failure = failure(error).text
            } finally {
                setup.submitting = null
            }
        }
    }

    fun back() {
        val current = route
        if (current is CampusAccountRoute.PackSetup) {
            setupJob?.cancel()
            setupJob = null
            if (current.fromDirectory) return showDirectory()
        }
        home()
    }

    private fun home() {
        route = if (account?.hasAccount == true) CampusAccountRoute.Dashboard else CampusAccountRoute.Directory
    }

    fun showDirectory() { route = CampusAccountRoute.Directory }
    fun showTimetable() { route = CampusAccountRoute.TimetableUpdate }
    fun showRecords(id: String) {
        val pack = account?.takeIf { it.configured }?.pack ?: return
        val spec = pack.additionalRecords().firstOrNull { it.id == id } ?: return
        route = CampusAccountRoute.Records(pack, spec)
    }

    fun otherSchoolResult(connected: Boolean) = change(after = {
        if (connected || account?.linkedSchool != null) home()
    }) {
        if (connected) store.clearPackSelection()
    }

    fun reload() = change { }
    fun nickname(value: String) = change { store.setNickname(value) }
    fun avatar(path: String?) = change { store.setAvatar(path) }
    fun frequency(index: Int) {
        val current = account ?: return
        change { store.setFrequency(current, index) }
    }

    fun signOut() {
        val current = account ?: return
        if (signingOut) return
        signingOut = true
        change(after = {
            notice = AccountNotice(strings.getString(R.string.campus_school_sign_out_ok))
            home()
        }, finished = { signingOut = false }) { store.signOut(current) }
    }

    /** Serialize local writes with their readbacks. Network authentication never holds this lock. */
    private fun change(after: () -> Unit = {}, finished: () -> Unit = {}, write: suspend () -> Unit) {
        scope.launch {
            try {
                localChanges.withLock {
                    write()
                    publish(store.overview())
                    if (route == CampusAccountRoute.Dashboard && account?.hasAccount == false) home()
                    after()
                }
                onDataChanged()
            } catch (error: Exception) {
                notice = failure(error)
            } finally {
                finished()
            }
        }
    }
}
