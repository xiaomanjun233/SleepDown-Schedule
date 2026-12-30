package com.xiaomanjun.sleepdownschedule.feature.backup.webdav

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import android.content.Context
import androidx.core.content.edit
import androidx.work.*
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupExportBlockedByRestoreException
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupExportService
import com.xiaomanjun.sleepdownschedule.feature.backup.writeVerifiedBackup
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class WebDavAutomationState(
    val backup: Boolean = false,
    val restoreCheck: Boolean = false,
    val intervalHours: Int = 24,
    val lastUploadAt: Long = 0,
    val lastUploadedName: String = "",
    val lastReviewedAt: Long = 0,
    val pending: WebDavEntry? = null,
    val acknowledged: String = "",
    val status: String = "",
    val lastCheckAt: Long = 0,
    val lastUploadedEtag: String? = null,
    val authorizedProfile: String = "",
    val remoteBaselineAt: Long = 0,
    val acknowledgedKeys: List<String> = emptyList(),
    val ownUploadKeys: List<String> = emptyList()
)

internal fun WebDavEntry.changeKey() = "$name\n${etag.orEmpty()}\n${modified.orEmpty()}\n${size ?: -1}"
internal fun WebDavEntry.modifiedMillis(): Long? = runCatching {
    ZonedDateTime.parse(modified, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
}.getOrNull()

private fun ownUploadKey(name: String, etag: String?): String? =
    etag?.takeIf { it.isNotBlank() }?.let { "$name\n$it" }

private fun isOwnUpload(entry: WebDavEntry, state: WebDavAutomationState): Boolean {
    if (entry.name == state.lastUploadedName && state.lastUploadedEtag != null && entry.etag == state.lastUploadedEtag) {
        return true
    }
    val key = ownUploadKey(entry.name, entry.etag) ?: return false
    return key in state.ownUploadKeys
}

internal fun isAcknowledged(entry: WebDavEntry, state: WebDavAutomationState): Boolean {
    val key = entry.changeKey()
    return key == state.acknowledged || key in state.acknowledgedKeys
}

internal fun newestRestoreCandidate(entries: List<WebDavEntry>, state: WebDavAutomationState): WebDavEntry? {
    fun isEligibleRemote(entry: WebDavEntry): Boolean =
        entry.modifiedMillis() != null && !isOwnUpload(entry, state) && !isAcknowledged(entry, state)

    // Keep an existing unreviewed pending backup as long as it still exists on remote and has not
    // been superseded by a newer explicitly reviewed remote version; local uploads never evict it.
    val retainedPending = state.pending?.let { pending ->
        entries.firstOrNull { it.changeKey() == pending.changeKey() }
    }?.takeIf { candidate ->
        isEligibleRemote(candidate) && (candidate.modifiedMillis() ?: Long.MIN_VALUE) >= state.lastReviewedAt
    }

    val remoteCutoff = if (state.remoteBaselineAt > 0L || state.lastReviewedAt > 0L) {
        maxOf(state.remoteBaselineAt, state.lastReviewedAt)
    } else {
        state.lastUploadAt
    }
    val fresh = entries.filter { entry ->
        val time = entry.modifiedMillis()
        // Use >= so distinct remote files sharing the same second are not dropped; own uploads and
        // acknowledged versions are already excluded by name/etag/changeKey.
        time != null && time >= remoteCutoff && isEligibleRemote(entry)
    }
    val candidates = buildList {
        retainedPending?.let(::add)
        addAll(fresh)
    }
    return candidates.maxWithOrNull(compareBy<WebDavEntry> { it.modifiedMillis() }.thenBy { it.name })
}

/** Local opt-ins are intentionally outside the ordinary backup preference whitelist. */
internal object WebDavAutomation {
    private const val MaxTrackedAcknowledgedKeys = 64
    private const val MaxTrackedOwnUploadKeys = 32
    @Volatile private var connectionSession = Any()

    fun currentConnection(): () -> Boolean {
        val session = connectionSession
        return { session === connectionSession }
    }

    fun profileFingerprint(connection: WebDavConnection): String =
        MessageDigest.getInstance("SHA-256").digest(
            (WebDavClient.folderUrl(connection.address).toString() + "\n" + connection.username)
                .toByteArray(Charsets.UTF_8)
        ).joinToString("") { "%02x".format(it) }

    val frequencies = listOf(6 to "每 6 小时", 12 to "每 12 小时", 24 to "每天", 168 to "每周")
    private val mutable = MutableStateFlow(WebDavAutomationState())
    val state = mutable.asStateFlow()
    private fun prefs(context: Context) = context.getSharedPreferences("webdav_automation", Context.MODE_PRIVATE)

    private fun readStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (index in 0 until array.length()) {
                    val value = array.optString(index)
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeStringList(values: List<String>): String =
        JSONArray().apply { values.forEach(::put) }.toString()

    @Synchronized fun load(context: Context): WebDavAutomationState {
        val p = prefs(context)
        val pending = runCatching { JSONObject(p.getString("pending", "")!!).let {
            WebDavEntry(it.getString("name"), it.optLong("size", -1).takeIf { value -> value >= 0 },
                it.optString("modified").ifBlank { null }, it.optString("etag").ifBlank { null })
        } }.getOrNull()
        val backup = p.getBoolean("backup", false)
        val restoreCheck = p.getBoolean("restore", false)
        val legacyProfile = p.getString("profile", "").orEmpty()
        val authorizedProfile = if (p.contains("authorizedProfile")) {
            p.getString("authorizedProfile", "").orEmpty()
        } else if (legacyProfile.isNotBlank() && (backup || restoreCheck)) {
            legacyProfile
        } else {
            ""
        }
        return WebDavAutomationState(
            backup = backup,
            restoreCheck = restoreCheck,
            intervalHours = p.getInt("hours", 24).takeIf { value -> frequencies.any { it.first == value } } ?: 24,
            lastUploadAt = p.getLong("uploadAt", 0),
            lastUploadedName = p.getString("uploadedName", "").orEmpty(),
            lastReviewedAt = p.getLong("reviewedAt", 0),
            pending = pending,
            acknowledged = p.getString("acknowledged", "").orEmpty(),
            status = p.getString("status", "").orEmpty(),
            lastCheckAt = p.getLong("checkAt", 0),
            lastUploadedEtag = p.getString("uploadedEtag", null),
            authorizedProfile = authorizedProfile,
            remoteBaselineAt = p.getLong("remoteBaselineAt", 0),
            acknowledgedKeys = readStringList(p.getString("acknowledgedKeys", null)),
            ownUploadKeys = readStringList(p.getString("ownUploadKeys", null))
        ).also { mutable.value = it }
    }

    @Synchronized fun update(
        context: Context,
        isCurrent: () -> Boolean = { true },
        commit: Boolean = false,
        transform: (WebDavAutomationState) -> WebDavAutomationState
    ) {
        if (!isCurrent()) return
        val next = transform(load(context))
        prefs(context).edit(commit = commit) {
            putBoolean("backup", next.backup); putBoolean("restore", next.restoreCheck); putInt("hours", next.intervalHours)
            putString("uploadedEtag", next.lastUploadedEtag)
            putLong("uploadAt", next.lastUploadAt); putString("uploadedName", next.lastUploadedName)
            putLong("reviewedAt", next.lastReviewedAt); putString("acknowledged", next.acknowledged)
            putString("status", next.status); putLong("checkAt", next.lastCheckAt)
            putString("authorizedProfile", next.authorizedProfile)
            putLong("remoteBaselineAt", next.remoteBaselineAt)
            putString("acknowledgedKeys", writeStringList(next.acknowledgedKeys.takeLast(MaxTrackedAcknowledgedKeys)))
            putString("ownUploadKeys", writeStringList(next.ownUploadKeys.takeLast(MaxTrackedOwnUploadKeys)))
            putString("pending", next.pending?.let { JSONObject().put("name", it.name).put("size", it.size ?: -1)
                .put("modified", it.modified.orEmpty()).put("etag", it.etag.orEmpty()).toString() }.orEmpty())
        }
        mutable.value = next
    }

    fun recordLocalUpload(
        context: Context,
        name: String,
        uploadedEtag: String?,
        status: String? = null,
        uploadedAt: Long = System.currentTimeMillis(),
        isCurrent: () -> Boolean = { true }
    ) = update(context, isCurrent) { current ->
        val ownKey = ownUploadKey(name, uploadedEtag)
        val nextOwnKeys = if (ownKey != null) {
            (current.ownUploadKeys.filterNot { it == ownKey } + ownKey).takeLast(MaxTrackedOwnUploadKeys)
        } else {
            current.ownUploadKeys
        }
        current.copy(
            lastUploadAt = uploadedAt,
            lastUploadedName = name,
            lastUploadedEtag = uploadedEtag,
            ownUploadKeys = nextOwnKeys,
            status = status ?: current.status
        )
    }

    fun acknowledge(context: Context, entry: WebDavEntry) = update(context) { current ->
        val key = entry.changeKey()
        val nextKeys = (current.acknowledgedKeys.filterNot { it == key } + key).takeLast(MaxTrackedAcknowledgedKeys)
        current.copy(
            acknowledged = key,
            acknowledgedKeys = nextKeys,
            lastReviewedAt = maxOf(current.lastReviewedAt, entry.modifiedMillis() ?: 0),
            pending = current.pending?.takeUnless { it.changeKey() == key }
        )
    }

    /**
     * Revokes automation authorization synchronously before new credentials hit disk so a crash
     * between credential write and profile update can never leak auto-backup to a different target.
     */
    @Synchronized fun prepareConnectionChange(context: Context, connection: WebDavConnection) {
        connectionSession = Any()
        val nextProfile = profileFingerprint(connection)
        val p = prefs(context)
        val previous = p.getString("profile", null)
        val current = load(context)
        val profileChanged = (previous != null && previous != nextProfile) ||
            (current.authorizedProfile.isNotBlank() && current.authorizedProfile != nextProfile)
        if (profileChanged) {
            update(context, commit = true) { WebDavAutomationState(intervalHours = it.intervalHours) }
            runCatching { schedule(context) }
        }
    }

    @Synchronized fun connectionSaved(context: Context, connection: WebDavConnection) {
        connectionSession = Any()
        val profile = profileFingerprint(connection)
        val p = prefs(context)
        val previous = p.getString("profile", null)
        val current = load(context)
        if ((previous != null && previous != profile) ||
            (current.authorizedProfile.isNotBlank() && current.authorizedProfile != profile)) {
            // Opt-ins and pending restores belong to one remote folder/account.
            update(context, commit = true) { WebDavAutomationState(intervalHours = it.intervalHours) }
            runCatching { schedule(context) }
        }
        p.edit(commit = true) { putString("profile", profile) }
    }

    @Synchronized fun verifyAuthorization(
        context: Context,
        connection: WebDavConnection,
        isCurrent: () -> Boolean = { true }
    ): Boolean {
        val current = load(context)
        val liveProfile = profileFingerprint(connection)
        if (current.authorizedProfile.isNotBlank() && current.authorizedProfile == liveProfile) {
            return true
        }
        update(context, isCurrent, commit = true) {
            it.copy(
                backup = false,
                restoreCheck = false,
                authorizedProfile = "",
                pending = null,
                status = "WebDAV 账号或目录已变化，已暂停自动备份，请确认后重新开启"
            )
        }
        runCatching { schedule(context) }
        return false
    }

    fun configure(
        context: Context,
        backup: Boolean,
        restore: Boolean,
        hours: Int,
        connection: WebDavConnection? = null,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val activeProfile = connection?.let(::profileFingerprint)
            ?: runCatching { WebDavCredentials.read(context)?.let(::profileFingerprint) }.getOrNull()
            ?: prefs(context).getString("profile", "").orEmpty()
        val canEnable = activeProfile.isNotBlank()
        val effectiveBackup = backup && canEnable
        val effectiveRestore = restore && canEnable
        update(context, commit = true) { current ->
            val nextBaseline = when {
                !effectiveRestore -> current.remoteBaselineAt
                current.remoteBaselineAt > 0L -> current.remoteBaselineAt
                current.lastReviewedAt > 0L -> current.lastReviewedAt
                else -> nowMillis
            }
            current.copy(
                backup = effectiveBackup,
                restoreCheck = effectiveRestore,
                intervalHours = hours,
                authorizedProfile = if (effectiveBackup || effectiveRestore) activeProfile else "",
                remoteBaselineAt = nextBaseline,
                pending = if (effectiveRestore) current.pending else null
            )
        }
        runCatching {
            schedule(context)
            checkOnForeground(context, force = true)
        }
    }

    fun schedule(context: Context) {
        val settings = load(context)
        val manager = WorkManager.getInstance(context)
        if (!settings.backup && !settings.restoreCheck) {
            manager.cancelUniqueWork("webdav-periodic"); manager.cancelUniqueWork("webdav-check")
            return
        }
        manager.enqueueUniquePeriodicWork("webdav-periodic", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<WebDavBackupWorker>(settings.intervalHours.toLong(), TimeUnit.HOURS)
                .setConstraints(networkConstraints()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build())
    }

    fun checkOnForeground(context: Context, force: Boolean = false) {
        val settings = load(context)
        if (!settings.restoreCheck || (!force && System.currentTimeMillis() - settings.lastCheckAt < 15 * 60_000L)) return
        WorkManager.getInstance(context).enqueueUniqueWork("webdav-check", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<WebDavBackupWorker>().setInputData(workDataOf("checkOnly" to true))
                .setConstraints(networkConstraints()).build())
    }
    private fun networkConstraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}

/** WorkManager schedules opportunistically; no exact alarms, wake locks or new sync protocol. */
class WebDavBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    // Capture both before waiting. A queued check must not inherit a new account or consent.
    override suspend fun doWork(): Result = runBackup(
        OnboardingConsentStore.currentConsent(applicationContext),
        WebDavAutomation.currentConnection()
    )

    private suspend fun runBackup(consent: () -> Boolean, sameConnection: () -> Boolean): Result = mutex.withLock {
        val app = applicationContext
        fun allowed() = consent() && sameConnection()
        if (!allowed()) return@withLock Result.success()
        val initial = WebDavAutomation.load(app)
        if (!initial.backup && !initial.restoreCheck) return@withLock Result.success()
        try {
            val connection = withContext(Dispatchers.IO) { WebDavCredentials.read(app) }
            if (!allowed()) return@withLock Result.success()
            if (connection == null) {
                WebDavAutomation.update(app, sameConnection) { it.copy(status = "请在 WebDAV 页面重新保存连接") }
                return@withLock Result.failure()
            }
            if (!WebDavAutomation.verifyAuthorization(app, connection, sameConnection)) {
                return@withLock Result.success()
            }
            val client = WebDavClient(connection)
            if (initial.restoreCheck && WebDavAutomation.load(app).restoreCheck) {
                if (!allowed()) return@withLock Result.success()
                val entries = client.list()
                if (!allowed()) return@withLock Result.success()
                WebDavAutomation.update(app, sameConnection) { current ->
                    if (!current.restoreCheck) current else current.copy(lastCheckAt = System.currentTimeMillis(),
                        pending = newestRestoreCandidate(entries, current))
                }
            }
            val settings = WebDavAutomation.load(app)
            if (!allowed()) return@withLock Result.success()
            if (settings.backup && !inputData.getBoolean("checkOnly", false) &&
                System.currentTimeMillis() - settings.lastUploadAt >= TimeUnit.HOURS.toMillis(settings.intervalHours.toLong())) {
                val file = withContext(Dispatchers.IO) { File.createTempFile("webdav-auto-", ".sleepdown", app.cacheDir) }
                try {
                    val archive = BackupExportService(app, app.scheduleData.database).export()
                    withContext(Dispatchers.IO) { file.writeVerifiedBackup(archive) }
                    currentCoroutineContext().ensureActive()
                    if (!allowed() || !WebDavAutomation.load(app).backup ||
                        !WebDavAutomation.verifyAuthorization(app, connection, sameConnection)) {
                        return@withLock Result.success()
                    }
                    val name = "SleepDown-auto-${System.currentTimeMillis()}-${UUID.randomUUID()}.sleepdown"
                    val uploadedEtag = client.upload(file, name)
                    WebDavAutomation.recordLocalUpload(
                        context = app,
                        name = name,
                        uploadedEtag = uploadedEtag,
                        status = "自动备份已完成",
                        isCurrent = sameConnection
                    )
                } finally { withContext(NonCancellable + Dispatchers.IO) { file.delete() } }
            } else WebDavAutomation.update(app, sameConnection) { it.copy(status = "远端检查已完成") }
            Result.success()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (blocked: BackupExportBlockedByRestoreException) {
            if (!allowed()) return@withLock Result.success()
            WebDavAutomation.update(app, sameConnection) { it.copy(status = "等待未完成的恢复完成后再自动备份") }
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        catch (error: Exception) {
            if (!allowed()) return@withLock Result.success()
            val reason = (error as? WebDavFailure)?.reason
            WebDavAutomation.update(app, sameConnection) { it.copy(status = reason?.message ?: "自动备份检查未完成，请检查连接和存储") }
            if (reason in setOf(WebDavFailure.Reason.NETWORK, WebDavFailure.Reason.TIMEOUT) && runAttemptCount < 2)
                Result.retry() else Result.failure()
        }
    }

    companion object { private val mutex = Mutex() }
}
