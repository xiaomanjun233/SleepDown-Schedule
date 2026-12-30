package com.xiaomanjun.sleepdownschedule.feature.campus.account

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCapabilitySummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCatalogue
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableFrequency
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshWorker
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.RefreshConnection
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.ShiguangApiAdapterCatalog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Only the fields rendered by the account page. Browser URLs and interaction answers stay in storage. */
internal data class LinkedSchool(
    val schoolName: String, val connection: RefreshConnection, val automatic: Boolean, val frequencyMinutes: Long,
)

internal data class CampusAccountOverview(
    val pack: CampusPack?,
    val configured: Boolean,
    val linkedSchool: LinkedSchool?,
    val nickname: String,
    val avatarPath: String?,
    val intervalHours: Int,
    val bindingId: String?,
) {
    val hasAccount get() = pack != null || linkedSchool != null
}

internal data class CampusDirectoryCache(
    val entries: List<CampusPackSummary>,
    val githubPreferred: Boolean,
    val needsRefresh: Boolean,
    val hasCatalogue: Boolean,
)

/** No stored password or cookie is put in the form. Empty secret fields are resolved only at submit. */
internal class CampusLoginFields(
    val pack: CampusPack,
    private val savedPublicFields: Map<String, String>,
    val savedSecrets: Set<String>,
    val unreadable: Boolean,
    val bindingId: String,
    val selectedPackId: String?,
) {
    val defaults = pack.fields.filter { it.kind != CampusFieldKind.SECRET }
        .associate { field ->
            val value = if (field.key == "baseUrl" && pack.webLogin != null) pack.webLogin.directory
                else savedPublicFields[field.key] ?: field.defaultValue
            field.key to value
        }

    fun canReuseSecrets(draft: Map<String, String>) =
        CampusCredentialStore.canReuseSecrets(pack, savedPublicFields, draft)
}

/** Blocking storage, keystore and pack operations are confined to IO, including calls from click handlers. */
internal class CampusAccountStore(
    context: Context,
    private val packs: CampusPackRepository = CampusPackRepository.shared,
    private val verifyLogin: suspend (CampusPack, Map<String, String>) -> Map<String, String> = { pack, values ->
        CampusPackRuntime().testLogin(pack, values)
    },
    private val requestRefresh: (Context, String) -> Unit = { app, id ->
        CampusDashboardRefresh.request(app, id, afterBinding = true)
    },
    private val scheduleWork: (Context) -> Unit = { CampusTimetableRefreshWorker.updateSchedule(it) },
) {
    private val app = context.applicationContext

    suspend fun overview(): CampusAccountOverview = withContext(Dispatchers.IO) {
        val meta = CampusCacheStore.loadMeta(app)
        val pack = meta.selectedPackId?.let { packs.installedPack(app, it) }
        val auto = AutoRefreshScheduleStore.load(app)
        CampusAccountOverview(
            pack, pack != null && CampusCredentialStore.isConfigured(app, pack),
            auto?.let { LinkedSchool(it.schoolName, it.connection, it.automatic, it.frequencyMinutes) },
            meta.userNickname.trim(), CampusCacheStore.resolveUserAvatarPath(app, auto?.avatarPath),
            meta.update.intervalHours, pack?.let { CampusCredentialStore.bindingId(app, it.id) } ?: auto?.bindingId,
        )
    }

    suspend fun avatar(path: String): Bitmap? = withContext(Dispatchers.IO) {
        loadWallpaperSource(app, Uri.fromFile(File(path)), 512).bitmap
    }

    suspend fun directory(): CampusDirectoryCache = withContext(Dispatchers.IO) {
        val catalogue = packs.cachedCatalogue(app)
        val listed = catalogue?.packs.orEmpty()
        val ids = listed.mapTo(hashSetOf()) { it.id }
        val offline = (packs.installedIds(app) - ids).mapNotNull { packs.installedPack(app, it) }.map { pack ->
            CampusPackSummary(
                id = pack.id, name = pack.name, description = pack.description, version = pack.version,
                category = pack.category, maintainer = pack.maintainer, path = CampusPackParser.expectedPath(pack.id),
                capabilities = pack.capabilities.map { CampusCapabilitySummary(it.id, it.title) },
            )
        }
        CampusDirectoryCache(listed + offline, packs.isGithubPreferred(app),
            packs.catalogueNeedsRefresh(app, catalogue = catalogue), catalogue != null)
    }

    suspend fun otherSchools() = ShiguangApiAdapterCatalog.loadLoginAdapters(app)

    suspend fun packNeedsRefresh(pack: CampusPack): Boolean = withContext(Dispatchers.IO) {
        !packs.isDebugPack(pack.id) && packs.packCheckNeedsRefresh(app)
    }

    suspend fun refreshCatalogue(github: Boolean?): CampusPackCatalogue = withContext(Dispatchers.IO) {
        if (github != null) packs.setPreferredSource(app, github)
        packs.refreshCatalogue(app)
    }

    suspend fun updatePack(pack: CampusPack, catalogue: CampusPackCatalogue) {
        packs.updateInstalledPack(app, pack, catalogue)
    }

    suspend fun loginFields(id: String, summary: CampusPackSummary?): CampusLoginFields = withContext(Dispatchers.IO) {
        val local = packs.installedPack(app, id)
        val pack = when {
            summary == null -> requireNotNull(local) { app.getString(R.string.campus_need_config) }
            local == null || (!packs.isDebugPack(id) && CampusPackRepository.isNewerVersion(summary.version, local.version)) ->
                packs.downloadPack(app, summary)
            else -> local
        }
        ensureActive()
        synchronized(CampusCacheStore.lock) {
            val stored = CampusCredentialStore.load(app, id)
            val (secrets, publicFields) = pack.fields.partition { it.kind == CampusFieldKind.SECRET }
            CampusLoginFields(
                pack, publicFields.mapNotNull { field -> stored[field.key]?.let { field.key to it } }.toMap(),
                secrets.mapNotNullTo(mutableSetOf()) { it.key.takeIf { key -> !stored[key].isNullOrEmpty() } },
                stored.isEmpty() && CampusCredentialStore.hasUnreadableCredentials(app, id),
                CampusCredentialStore.bindingId(app, id), CampusCacheStore.loadMeta(app).selectedPackId,
            )
        }
    }

    suspend fun syncExtension(pack: CampusPack, summary: CampusPackSummary) =
        packs.syncExtension(app, pack, summary)

    private fun checkBinding(fields: CampusLoginFields) {
        check(CampusCredentialStore.bindingId(app, fields.pack.id) == fields.bindingId &&
            CampusCacheStore.loadMeta(app).selectedPackId == fields.selectedPackId) {
            app.getString(R.string.auto_refresh_review_binding_changed)
        }
    }

    suspend fun bind(fields: CampusLoginFields, draft: Map<String, String>, test: Boolean) = withContext(Dispatchers.IO) {
        val pack = fields.pack
        val values = synchronized(CampusCacheStore.lock) {
            checkBinding(fields)
            CampusCredentialStore.resolve(pack, CampusCredentialStore.load(app, pack.id), draft)
        }
        val verified = if (test || pack.webLogin != null) verifyLogin(pack, values) else values
        // A back action or a later account change must win over a late verification response.
        synchronized(CampusCacheStore.lock) {
            ensureActive()
            checkBinding(fields)
            check(pack.id in packs.installedIds(app)) { app.getString(R.string.campus_need_config) }
            if (pack.webLogin != null) CampusCredentialStore.saveVerifiedWeb(app, pack, verified)
            else CampusCredentialStore.save(app, pack.id, verified)
            packs.selectPack(app, pack.id)
        }
        AutoRefreshReviewStore.invalidateStaleBinding(app)
        requestRefresh(app, pack.id)
        scheduleWork(app)
    }

    suspend fun clearPackSelection() = withContext(Dispatchers.IO) {
        packs.clearSelection(app)
        AutoRefreshReviewStore.invalidateStaleBinding(app)
    }

    suspend fun signOut(account: CampusAccountOverview) = withContext(Dispatchers.IO) {
        val pack = account.pack
        if (pack != null) {
            synchronized(CampusCacheStore.lock) {
                checkActive(account)
                packs.signOut(app, pack.id)
            }
            AutoRefreshReviewStore.invalidateStaleBinding(app)
            scheduleWork(app)
        } else if (account.linkedSchool != null) {
            AutoRefreshScheduleCoordinator.logout(app, account.bindingId)
        }
    }

    private fun checkActive(account: CampusAccountOverview) {
        val id = requireNotNull(account.pack).id
        check(CampusCacheStore.loadMeta(app).selectedPackId == id &&
            CampusCredentialStore.bindingId(app, id) == account.bindingId) {
            app.getString(R.string.auto_refresh_review_binding_changed)
        }
    }

    suspend fun setFrequency(account: CampusAccountOverview, index: Int) = withContext(Dispatchers.IO) {
        val hours = CampusTimetableFrequency.hoursForIndex(index)
        CampusCacheStore.updateMeta(app) {
            checkActive(account)
            it.copy(dailyRecordsEnabled = hours > 0, update = it.update.copy(intervalHours = hours))
        }
        scheduleWork(app)
    }

    suspend fun setNickname(value: String) = withContext(Dispatchers.IO) {
        val cleaned = value.trim().replace("\n", "").take(24)
        CampusCacheStore.updateMeta(app) { it.copy(userNickname = cleaned) }
    }

    suspend fun setAvatar(path: String?) = withContext(Dispatchers.IO) {
        val oldMeta = CampusCacheStore.loadMeta(app).userAvatarPath
        val oldAuto = AutoRefreshScheduleStore.load(app)?.avatarPath
        CampusCacheStore.updateMeta(app) { it.copy(userAvatarPath = path) }
        AutoRefreshScheduleStore.update(app) { it.copy(avatarPath = path) }
        // Only retire files after both stores have stopped referencing them.
        setOfNotNull(oldMeta, oldAuto).filterNot { it == path }.forEach { CampusCacheStore.deleteManagedAvatar(app, it) }
    }
}
