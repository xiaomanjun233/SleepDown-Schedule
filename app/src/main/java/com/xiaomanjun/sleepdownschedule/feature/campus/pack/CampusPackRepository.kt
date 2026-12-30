package com.xiaomanjun.sleepdownschedule.feature.campus.pack

import android.content.Context
import android.util.AtomicFile
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExtension
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackCatalogue
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * Online-only repository for `edu-ai-dock/campus-packs` v2.
 * Never bundles packs in APK assets; downloads the index and validated pack paths on demand
 * from GitHub/Gitee with anti-hotlink handling, caches atomically under `filesDir/campus/`,
 * and keeps [lastGoodBase] in memory to avoid repeating timeouts.
 */
class CampusPackRepository(
    private val remotesOverride: List<String>? = null,
    private val downloader: (url: String, maxBytes: Long) -> ByteArray = ::downloadWithAntiHotlink,
) {
    companion object {
        const val GITHUB_BASE = "https://raw.githubusercontent.com/HaoZai000/edu-ai-dock/main/campus-packs"
        const val GITEE_BASE = "https://gitee.com/com_haooz_account/edu-ai-dock/raw/main/campus-packs"
        private const val CatalogueFileName = "index.json"
        private const val SharedSourcePrefs = "shiguang_warehouse_metadata"
        private const val SharedSourceKey = "repo_url"
        private const val CampusSourceKey = "campus_repo_source"
        private const val MaxDownloadBytes = 1L * 1024L * 1024L
        private val AutoUpdateIntervalMs = TimeUnit.DAYS.toMillis(7)

        val shared: CampusPackRepository by lazy { CampusPackRepository() }

        internal fun isNewerVersion(candidate: String, installed: String): Boolean {
            if (!CampusPackParser.isValidVersion(candidate)) return false
            if (!CampusPackParser.isValidVersion(installed)) return true
            val current = installed.split('.').map(String::toInt)
            val next = candidate.split('.').map(String::toInt)
            for (index in next.indices) {
                if (next[index] != current[index]) return next[index] > current[index]
            }
            return false
        }

        fun catalogueFile(context: Context): File =
            File(CampusCacheStore.rootDir(context), CatalogueFileName)

        fun packFile(context: Context, id: String): File {
            require(CampusPackParser.isValidId(id)) { "功能包 id 不合法" }
            val root = File(CampusCacheStore.rootDir(context), "packs").apply { mkdirs() }
            val target = File(root, "$id.json")
            require(target.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())) {
                "功能包路径越界：$id"
            }
            return target
        }

        private fun extensionFile(context: Context, id: String): File {
            require(CampusPackParser.isValidId(id))
            return File(CampusCacheStore.rootDir(context), "extensions/$id.json")
        }

        internal fun downloadWithAntiHotlink(url: String, maxBytes: Long): ByteArray {
            var currentUrl = url
            repeat(2) { attempt ->
                val bytes = httpGet(currentUrl, maxBytes)
                if (bytes.isEmpty()) throw IOException("功能包仓库响应为空")
                if (attempt == 0 && isGiteeAntiHotlinkPage(bytes)) {
                    currentUrl = extractGiteeSignedUrl(bytes)
                        ?: throw IOException("无法解析 Gitee 防盗链签名链接")
                    return@repeat
                }
                if (isLikelyHtmlErrorPage(bytes)) {
                    throw IOException("功能包仓库返回了无效 HTML 页面")
                }
                return bytes
            }
            throw IOException("Gitee 防盗链跳转次数过多")
        }

        internal fun isLikelyHtmlErrorPage(bytes: ByteArray): Boolean {
            if (bytes.isEmpty()) return false
            val head = bytes.copyOf(minOf(bytes.size, 512)).toString(Charsets.UTF_8).trimStart().lowercase()
            return head.startsWith("<!doctype html") || head.startsWith("<html")
        }

        internal fun isGiteeAntiHotlinkPage(bytes: ByteArray): Boolean {
            if (bytes.isEmpty() || bytes.size > 1024) return false
            val head = bytes.toString(Charsets.UTF_8).trimStart()
            return head.startsWith("<") && head.contains("raw.giteeusercontent.com")
        }

        internal fun extractGiteeSignedUrl(bytes: ByteArray): String? =
            Regex("href=\"([^\"]+)\"").find(bytes.toString(Charsets.UTF_8))
                ?.groupValues?.get(1)
                ?.replace("&amp;", "&")

        private fun httpGet(url: String, maxBytes: Long): ByteArray {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.connectTimeout = 15_000
            connection.readTimeout = 25_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json, */*")
            connection.setRequestProperty("User-Agent", "SleepDown-Schedule/CampusPacks")
            return try {
                val status = connection.responseCode
                if (status !in 200..299) throw IOException("功能包请求失败：HTTP $status")
                connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw IOException("功能包响应超过大小限制")
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private val mutex = Mutex()

    @Volatile
    private var lastGoodBase: String? = null

    @Volatile
    private var debugPack: CampusPack? = null

    fun isDebugPack(id: String): Boolean = debugPack?.id == id

    fun loadDebugPack(json: String): CampusPack {
        val pack = CampusPackParser.parsePack(json)
        debugPack = pack
        return pack
    }

    fun isGithubPreferred(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(SharedSourcePrefs, Context.MODE_PRIVATE)
        val explicit = prefs.getString(CampusSourceKey, null)
        if (explicit != null) return explicit.equals("github", ignoreCase = true)
        return prefs.getString(SharedSourceKey, "").orEmpty().contains("github.com", ignoreCase = true)
    }

    fun setPreferredSource(context: Context, github: Boolean) {
        context.applicationContext
            .getSharedPreferences(SharedSourcePrefs, Context.MODE_PRIVATE)
            .edit()
            .putString(CampusSourceKey, if (github) "github" else "gitee")
            .apply()
        lastGoodBase = null
    }

    fun orderedRemotes(context: Context): List<String> {
        val preferred = remotesOverride ?: if (isGithubPreferred(context)) {
            listOf(GITHUB_BASE, GITEE_BASE)
        } else {
            listOf(GITEE_BASE, GITHUB_BASE)
        }
        val good = lastGoodBase ?: return preferred
        return listOf(good) + preferred.filter { it != good }
    }

    fun cachedCatalogue(context: Context): CampusPackCatalogue? {
        val file = catalogueFile(context)
        if (!file.isFile) return null
        return runCatching {
            CampusPackParser.parseCatalogue(AtomicFile(file).readFully().toString(Charsets.UTF_8))
        }.getOrNull()
    }

    fun catalogueNeedsRefresh(
        context: Context, nowMillis: Long = System.currentTimeMillis(),
        catalogue: CampusPackCatalogue? = cachedCatalogue(context),
    ): Boolean {
        if (catalogue == null) return true
        val last = CampusCacheStore.loadMeta(context).catalogueUpdatedAt
        return last <= 0L || nowMillis - last >= AutoUpdateIntervalMs
    }

    fun packCheckNeedsRefresh(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val last = CampusCacheStore.loadMeta(context).packCheckedAt
        return last <= 0L || nowMillis - last >= AutoUpdateIntervalMs
    }

    suspend fun refreshCatalogue(context: Context): CampusPackCatalogue = withContext(Dispatchers.IO) {
        mutex.withLock {
            val app = context.applicationContext
            var lastError: Throwable? = null
            for (base in orderedRemotes(app)) {
                val attempt = runCatching {
                    val bytes = downloader("$base/$CatalogueFileName", MaxDownloadBytes)
                    val catalogue = CampusPackParser.parseCatalogue(bytes.toString(Charsets.UTF_8), downloaded = true)
                    if (catalogue.packs.isEmpty()) throw IOException("功能包目录为空")
                    if (catalogue.packs.any { !CampusPackParser.isValidVersion(it.version) }) throw IOException("功能包版本号无效")
                    ensureActive()
                    atomicWrite(catalogueFile(app), bytes)
                    CampusCacheStore.updateMeta(app) { it.copy(catalogueUpdatedAt = System.currentTimeMillis()) }
                    lastGoodBase = base
                    catalogue
                }
                attempt.onFailure { if (it is CancellationException) throw it }
                attempt.getOrNull()?.let { catalogue ->
                    val active = activePack(app)
                    if (active != null) {
                        catalogue.packs.firstOrNull { it.id == active.id }?.let { summary ->
                            syncExtensionLocked(app, active, summary)
                        }
                    }
                    return@withLock catalogue
                }
                lastError = attempt.exceptionOrNull()
            }
            throw (lastError ?: IOException("功能包列表下载失败"))
        }
    }

    suspend fun downloadPack(context: Context, summary: CampusPackSummary): CampusPack = withContext(Dispatchers.IO) {
        mutex.withLock {
            val app = context.applicationContext
            require(CampusPackParser.isValidId(summary.id)) { "功能包 id 不合法" }
            require(CampusPackParser.isStandardPath(summary.id, summary.path)) { "功能包路径不合法" }
            require(CampusPackParser.isValidVersion(summary.version)) { "功能包版本号无效" }
            val installed = installedPack(app, summary.id)
            if (installed != null && isNewerVersion(installed.version, summary.version)) return@withLock installed
            var lastError: Throwable? = null
            for (base in orderedRemotes(app)) {
                val attempt = runCatching {
                    val bytes = downloader("$base/${summary.path}", MaxDownloadBytes)
                    val pack = CampusPackParser.parsePack(bytes.toString(Charsets.UTF_8), downloaded = true)
                    if (pack.id != summary.id) throw IOException("功能包 id 与目录索引不一致")
                    if (pack.version != summary.version) throw IOException("功能包版本与目录索引不一致")
                    if (pack.category != summary.category || (summary.capabilities.isNotEmpty() &&
                            pack.capabilities.map { it.id }.toSet() != summary.capabilities.map { it.id }.toSet())
                    ) throw IOException("功能包分类或能力与目录索引不一致")
                    ensureActive()
                    atomicWrite(packFile(app, summary.id), bytes)
                    if (debugPack?.id == summary.id) debugPack = null
                    CampusCacheStore.updateMeta(app) { meta ->
                        meta.copy(installedIds = meta.installedIds + summary.id)
                    }
                    lastGoodBase = base
                    pack
                }
                attempt.onFailure { if (it is CancellationException) throw it }
                attempt.getOrNull()?.let { pack ->
                    syncExtensionLocked(app, pack, summary)
                    return@withLock pack
                }
                lastError = attempt.exceptionOrNull()
            }
            throw (lastError ?: IOException("功能包下载失败"))
        }
    }

    fun availableServices(context: Context, pack: CampusPack): CampusExtension? {
        val extension = installedExtension(context, pack)
        val legacy = CampusPackParser.legacyClassrooms(pack) ?: return extension
        if (extension?.classrooms != null) return extension
        return CampusExtension(extension?.version ?: pack.version, extension?.services.orEmpty() + legacy)
    }

    internal fun installedExtension(context: Context, pack: CampusPack): CampusExtension? {
        if (isDebugPack(pack.id)) return null
        val catalogue = cachedCatalogue(context)
        if (catalogue != null) {
            val summary = catalogue.packs.firstOrNull { it.id == pack.id }?.extension ?: return null
            val cached = readExtension(context, pack) ?: return null
            val active = cached.services.filter { it.id in summary.capabilities }
            return cached.copy(services = active).takeIf { active.isNotEmpty() }
        }
        return readExtension(context, pack)
    }

    private fun readExtension(context: Context, pack: CampusPack): CampusExtension? {
        val file = extensionFile(context, pack.id)
        if (!file.isFile || file.length() > MaxDownloadBytes) return null
        return runCatching { CampusPackParser.parseExtension(file.readText(), pack) }.getOrNull()
    }

    suspend fun syncExtension(context: Context, pack: CampusPack, summary: CampusPackSummary) =
        withContext(Dispatchers.IO) {
            mutex.withLock { syncExtensionLocked(context.applicationContext, pack, summary) }
        }

    // Updates independently of the standard version. A bad mirror cannot replace the last good copy.
    private suspend fun syncExtensionLocked(context: Context, pack: CampusPack, summary: CampusPackSummary) {
        val extension = summary.extension ?: return
        if (isDebugPack(pack.id) || pack.id != summary.id || pack.version != summary.version ||
            extension.path != CampusPackParser.extensionPath(pack.id)
        ) return
        val cached = readExtension(context, pack)
        if (cached != null && !isNewerVersion(extension.version, cached.version)) return
        for (base in orderedRemotes(context)) {
            currentCoroutineContext().ensureActive()
            try {
                val bytes = downloader("$base/${extension.path}", MaxDownloadBytes)
                require(bytes.size <= MaxDownloadBytes)
                CampusPackParser.parseExtension(bytes.toString(Charsets.UTF_8), pack, extension)
                currentCoroutineContext().ensureActive()
                atomicWrite(extensionFile(context, pack.id), bytes)
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // This service is optional. Continue to the other mirror, leaving the standard pack intact.
            }
        }
    }

    suspend fun updateInstalledPack(
        context: Context, pack: CampusPack, catalogue: CampusPackCatalogue? = null,
    ): CampusPack = withContext(Dispatchers.IO) {
        if (isDebugPack(pack.id)) return@withContext pack
        val app = context.applicationContext
        val current = installedPack(app, pack.id) ?: pack
        val summary = (catalogue ?: refreshCatalogue(app)).packs.firstOrNull { it.id == current.id }
        val latest = if (summary != null && isNewerVersion(summary.version, current.version)) {
            downloadPack(app, summary)
        } else {
            current
        }
        CampusCacheStore.updateMeta(app) { it.copy(packCheckedAt = System.currentTimeMillis()) }
        latest
    }

    fun installedIds(context: Context): Set<String> {
        val persisted = CampusCacheStore.loadMeta(context).installedIds
        val debugId = debugPack?.id ?: return persisted
        return persisted + debugId
    }

    fun selectedPackId(context: Context): String? {
        val selected = CampusCacheStore.loadMeta(context).selectedPackId ?: return null
        return selected.takeIf { it in installedIds(context) }
    }

    fun selectPack(context: Context, id: String) {
        if (!CampusPackParser.isValidId(id) || id !in installedIds(context)) return
        CampusCacheStore.updateMeta(context) {
            if (it.selectedPackId == id) it else it.copy(selectedPackId = id, capabilitySyncedAt = emptyMap())
        }
    }

    fun clearSelection(context: Context) {
        CampusCacheStore.updateMeta(context) { it.copy(selectedPackId = null) }
    }

    fun installedPack(context: Context, id: String): CampusPack? {
        debugPack?.takeIf { it.id == id }?.let { return it }
        if (id !in installedIds(context)) return null
        val file = packFile(context, id)
        if (!file.isFile) return null
        return runCatching {
            CampusPackParser.parsePack(AtomicFile(file).readFully().toString(Charsets.UTF_8))
        }.getOrNull()
    }

    fun installedPacks(context: Context): List<CampusPack> =
        installedIds(context).mapNotNull { installedPack(context, it) }

    fun activePack(context: Context): CampusPack? {
        val selectedId = selectedPackId(context) ?: return null
        return installedPack(context, selectedId)
    }

    /**
     * Signs out of the given pack by clearing its encrypted credentials, in-memory session,
     * and active selection while keeping the downloaded pack JSON cached locally.
     */
    fun signOut(context: Context, id: String) {
        val app = context.applicationContext
        CampusCredentialStore.clear(app, id)
        com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache.shared.invalidatePack(id)
        com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache.sharedServices.invalidatePack(id)
        CampusCacheStore.updateMeta(app) { meta ->
            meta.copy(selectedPackId = meta.selectedPackId?.takeUnless { it == id })
        }
    }

    fun uninstall(context: Context, id: String) {
        val app = context.applicationContext
        if (debugPack?.id == id) debugPack = null
        if (CampusPackParser.isValidId(id)) {
            packFile(app, id).delete()
            extensionFile(app, id).delete()
        }
        com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache.shared.invalidatePack(id)
        com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache.sharedServices.invalidatePack(id)
        CampusCacheStore.updateMeta(app) { meta ->
            meta.copy(
                installedIds = meta.installedIds - id,
                selectedPackId = meta.selectedPackId?.takeUnless { it == id },
            )
        }
        CampusCredentialStore.clear(app, id)
    }

    private fun atomicWrite(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            tmp.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
}
