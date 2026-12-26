package com.xiaomanjun.sleepdownschedule.data.festive

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.preferences.FestiveThemePreferences
import com.xiaomanjun.sleepdownschedule.domain.festive.FestiveDateMatcher
import com.xiaomanjun.sleepdownschedule.domain.festive.FestiveThemeParser
import com.xiaomanjun.sleepdownschedule.domain.festive.LunarCalendarResolver
import com.xiaomanjun.sleepdownschedule.model.festive.ActiveFestiveTheme
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidayIndex
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidaySummary
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveThemePack
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveThemeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Online-only repository for `xiaomanjun233/SleepDown-Themes` (Protocol v1).
 *
 * Guarantees:
 * - Zero HTTP calls are ever made before the user explicitly accepts and enables festive themes.
 * - Fixed Gitee-primary -> GitHub-fallback mirror order (remembering [lastGoodBase] in memory),
 *   handling Gitee's HTML anti-hotlink redirect transparently.
 * - Atomic disk cache under `filesDir/festive/` with SHA-256 verification and silent fallback
 *   so network errors never disrupt the user experience.
 */
class FestiveThemeRepository(
    private val preferencesProvider: (Context) -> FestiveThemePreferences = FestiveThemePreferences::get,
    private val lunarResolver: LunarCalendarResolver = AndroidLunarCalendarResolver,
    private val remotesOverride: List<String>? = null,
    private val downloader: (url: String, maxBytes: Long) -> ByteArray = ::httpGet,
    private val nowMillisProvider: () -> Long = System::currentTimeMillis,
    private val consentProvider: (Context) -> () -> Boolean = OnboardingConsentStore::currentConsent,
) {
    companion object {
        private const val Tag = "SleepDownFestive"
        const val GITEE_BASE = "https://gitee.com/xiaomanjun233/SleepDown-Themes/raw/main"
        const val GITHUB_BASE = "https://raw.githubusercontent.com/xiaomanjun233/SleepDown-Themes/main"

        private const val RootDirName = "festive"
        private const val IndexFileName = "index.json"
        private const val MaxIndexBytes = 256L * 1024L
        private const val MaxThemeBytes = 128L * 1024L
        private const val MaxAssetBytes = 256L * 1024L
        private val AssetPruneAgeMs = TimeUnit.DAYS.toMillis(30)

        val shared: FestiveThemeRepository by lazy { FestiveThemeRepository() }

        fun rootDir(context: Context): File =
            File(context.applicationContext.filesDir, RootDirName).apply { mkdirs() }

        fun indexFile(context: Context): File = File(rootDir(context), IndexFileName)

        fun themeFile(context: Context, id: String): File {
            require(FestiveThemeParser.isValidId(id)) { "节日主题 id 不合法：$id" }
            val dir = File(rootDir(context), "themes").apply { mkdirs() }
            val target = File(dir, "$id.json")
            require(target.canonicalFile.toPath().startsWith(dir.canonicalFile.toPath())) {
                "节日主题路径越界：$id"
            }
            return target
        }

        fun assetFile(context: Context, relativePath: String): File {
            require(FestiveThemeParser.isValidAssetPath(relativePath)) { "节日资源路径不合法：$relativePath" }
            val root = rootDir(context)
            val target = File(root, relativePath)
            target.parentFile?.mkdirs()
            require(target.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())) {
                "节日资源路径越界：$relativePath"
            }
            return target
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

        internal fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }

        private fun httpGet(url: String, maxBytes: Long): ByteArray {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.useCaches = false
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json, image/webp, */*")
            connection.setRequestProperty("User-Agent", "SleepDown-Schedule/FestiveThemes")
            return try {
                val status = connection.responseCode
                if (status !in 200..299) throw IOException("节日主题请求失败：HTTP $status")
                connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw IOException("节日主题响应超出大小上限")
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
    private var debugForcedHolidayId: String? = null

    private val _activeTheme = MutableStateFlow<ActiveFestiveTheme?>(null)
    val activeTheme: StateFlow<ActiveFestiveTheme?> = _activeTheme.asStateFlow()

    private val _status = MutableStateFlow(FestiveThemeStatus())
    val status: StateFlow<FestiveThemeStatus> = _status.asStateFlow()

    fun orderedRemotes(): List<String> {
        val baseList = remotesOverride ?: listOf(GITEE_BASE, GITHUB_BASE)
        val good = lastGoodBase ?: return baseList
        return listOf(good) + baseList.filter { it != good }
    }

    /** Synchronously restores cached theme state on startup or date rollover (zero network). */
    fun restoreCachedIfAllowed(context: Context, today: LocalDate = LocalDate.now()) {
        val app = context.applicationContext
        val prefs = preferencesProvider(app)
        val settings = prefs.current
        val consent = consentProvider(app)
        if (!settings.isNetworkAllowed || !consent()) {
            clearActiveState()
            return
        }
        val cachedIndex = readCachedIndex(app)
        if (cachedIndex == null) {
            clearActiveState()
            return
        }
        publishFromCache(app, cachedIndex, today, settings.particlesEnabled)
    }

    /** Called immediately when the user turns off festive themes in Settings or declines consent. */
    fun clearActiveState() {
        _activeTheme.value = null
        _status.value = FestiveThemeStatus()
    }

    /** Updates particle visibility immediately without re-fetching. */
    fun setParticlesEnabled(context: Context, enabled: Boolean) {
        preferencesProvider(context.applicationContext).setParticlesEnabled(enabled)
        _activeTheme.value = _activeTheme.value?.copy(particlesEnabled = enabled)
    }

    /** Accepts consent, enables festive themes, and immediately syncs today's theme. */
    suspend fun acceptAndSync(context: Context, today: LocalDate = LocalDate.now()): ActiveFestiveTheme? {
        val app = context.applicationContext
        preferencesProvider(app).acceptAndEnable()
        return syncIfAllowed(app, today = today, force = true)
    }

    /** Enables or disables festive themes from Settings. Enabling immediately triggers a sync. */
    suspend fun setEnabled(context: Context, enabled: Boolean, today: LocalDate = LocalDate.now()): ActiveFestiveTheme? {
        val app = context.applicationContext
        preferencesProvider(app).setEnabled(enabled)
        if (!enabled) {
            clearActiveState()
            return null
        }
        return syncIfAllowed(app, today = today, force = true)
    }

    /**
     * Hard-gated sync entry point.
     * Returns immediately with zero network traffic whenever consent has not been granted or the
     * feature is disabled.
     */
    suspend fun syncIfAllowed(
        context: Context,
        today: LocalDate = LocalDate.now(),
        force: Boolean = false,
    ): ActiveFestiveTheme? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val consent = consentProvider(app)
        val prefs = preferencesProvider(app)
        fun allowed() = consent() && prefs.current.isNetworkAllowed
        mutex.withLock {
            val settings = prefs.current
            // Festive opt-in alone is not enough: overall privacy consent must still be in effect.
            if (!allowed()) {
                clearActiveState()
                return@withLock null
            }

            // Immediately display cached theme if already present so UI has zero cold-start flicker.
            val cachedIndex = readCachedIndex(app)
            if (cachedIndex != null) {
                publishFromCache(app, cachedIndex, today, settings.particlesEnabled)
            }

            val now = nowMillisProvider()
            val refreshIntervalMs = TimeUnit.HOURS.toMillis((cachedIndex?.refreshIntervalHours ?: 24).toLong())
            val needsIndexRefresh = force ||
                cachedIndex == null ||
                prefs.lastIndexFetchAtMillis() <= 0L ||
                now - prefs.lastIndexFetchAtMillis() >= refreshIntervalMs

            _status.value = _status.value.copy(syncing = true)
            try {
                val activeIndex = if (needsIndexRefresh) {
                    runCatching { fetchAndCacheIndex(app, prefs, now, ::allowed) }
                        .onFailure { Log.w(Tag, "Festive index refresh failed; falling back to cache", it) }
                        .getOrNull() ?: cachedIndex
                } else {
                    cachedIndex
                }

                if (!allowed() || activeIndex == null) {
                    clearActiveState()
                    return@withLock null
                }

                val targetSummary = resolveTargetSummary(activeIndex, today)
                val nextSummary = if (targetSummary == null) {
                    FestiveDateMatcher.nextUpcomingHoliday(activeIndex, today, lunarResolver)
                } else {
                    null
                }

                if (targetSummary == null) {
                    _activeTheme.value = null
                    _status.value = FestiveThemeStatus(
                        nextHolidayNameZh = nextSummary?.nameZh,
                        nextHolidayNameEn = nextSummary?.nameEn,
                        syncing = false,
                    )
                    return@withLock null
                }

                val pack = ensureThemePack(app, targetSummary, force, ::allowed)
                if (!allowed()) {
                    clearActiveState()
                    return@withLock null
                }
                if (pack == null) {
                    if (_activeTheme.value?.pack?.id != targetSummary.id) {
                        _activeTheme.value = null
                    }
                    _status.value = FestiveThemeStatus(
                        activeHolidayNameZh = _activeTheme.value?.pack?.nameZh,
                        activeHolidayNameEn = _activeTheme.value?.pack?.nameEn,
                        syncing = false,
                    )
                    return@withLock _activeTheme.value
                }

                val assets = ensureThemeAssets(app, pack, ::allowed)
                val active = ActiveFestiveTheme(
                    pack = pack,
                    assetFiles = assets,
                    particlesEnabled = preferencesProvider(app).current.particlesEnabled,
                )
                // Re-check gate in case user toggled off while network IO was in flight.
                if (!allowed()) {
                    clearActiveState()
                    return@withLock null
                }
                _activeTheme.value = active
                _status.value = FestiveThemeStatus(
                    activeHolidayNameZh = pack.nameZh,
                    activeHolidayNameEn = pack.nameEn,
                    syncing = false,
                )
                pruneStaleCache(app, activeIndex, active.pack, now)
                active
            } finally {
                if (_status.value.syncing) {
                    _status.value = _status.value.copy(syncing = false)
                }
            }
        }
    }

    internal suspend fun debugSetForcedHoliday(context: Context, holidayId: String?, today: LocalDate = LocalDate.now()) {
        debugForcedHolidayId = holidayId?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        syncIfAllowed(context, today = today, force = true)
    }

    private fun resolveTargetSummary(index: FestiveHolidayIndex, today: LocalDate): FestiveHolidaySummary? {
        val forced = debugForcedHolidayId
        if (forced != null) {
            return index.holidays.firstOrNull { it.id == forced }
        }
        return FestiveDateMatcher.resolveActiveHoliday(index, today, lunarResolver)
    }

    private fun publishFromCache(
        app: Context,
        index: FestiveHolidayIndex,
        today: LocalDate,
        particlesEnabled: Boolean,
    ) {
        val target = resolveTargetSummary(index, today)
        if (target == null) {
            val next = FestiveDateMatcher.nextUpcomingHoliday(index, today, lunarResolver)
            _activeTheme.value = null
            _status.value = FestiveThemeStatus(
                nextHolidayNameZh = next?.nameZh,
                nextHolidayNameEn = next?.nameEn,
                syncing = _status.value.syncing,
            )
            return
        }
        val cachedPack = readCachedTheme(app, target.id)
        if (cachedPack == null) {
            if (_activeTheme.value?.pack?.id != target.id) {
                _activeTheme.value = null
                _status.value = FestiveThemeStatus(syncing = _status.value.syncing)
            }
            return
        }
        val localAssets = buildMap {
            for ((rel, _) in cachedPack.referencedAssets()) {
                val f = assetFile(app, rel)
                if (f.isFile && f.length() > 0L) put(rel, f.absolutePath)
            }
        }
        if (localAssets.size == cachedPack.referencedAssets().size) {
            _activeTheme.value = ActiveFestiveTheme(cachedPack, localAssets, particlesEnabled)
            _status.value = FestiveThemeStatus(
                activeHolidayNameZh = cachedPack.nameZh,
                activeHolidayNameEn = cachedPack.nameEn,
                syncing = _status.value.syncing,
            )
        } else if (_activeTheme.value?.pack?.id != target.id) {
            _activeTheme.value = null
            _status.value = FestiveThemeStatus(syncing = _status.value.syncing)
        }
    }

    /** Every mirror, signed URL and asset belongs to the consent session that started this sync. */
    private fun downloadWithAntiHotlink(url: String, maxBytes: Long, allowed: () -> Boolean): ByteArray? {
        var currentUrl = url
        repeat(2) { attempt ->
            if (!allowed()) return null
            val bytes = downloader(currentUrl, maxBytes)
            if (!allowed()) return null
            if (bytes.isEmpty()) throw IOException("节日主题仓库响应为空")
            if (attempt == 0 && isGiteeAntiHotlinkPage(bytes)) {
                currentUrl = extractGiteeSignedUrl(bytes) ?: throw IOException("无法解析 Gitee 防盗链签名链接")
            } else return bytes
        }
        throw IOException("Gitee 防盗链跳转次数过多")
    }

    private fun fetchAndCacheIndex(
        app: Context,
        prefs: FestiveThemePreferences,
        nowMillis: Long,
        allowed: () -> Boolean,
    ): FestiveHolidayIndex? {
        var lastError: Throwable? = null
        for (base in orderedRemotes()) {
            val attempt = runCatching {
                val bytes = downloadWithAntiHotlink("$base/$IndexFileName", MaxIndexBytes, allowed) ?: return null
                val parsed = FestiveThemeParser.parseIndex(bytes.toString(Charsets.UTF_8))
                atomicWrite(indexFile(app), bytes)
                prefs.recordIndexFetchAt(nowMillis)
                lastGoodBase = base
                parsed
            }
            attempt.getOrNull()?.let { return it }
            lastError = attempt.exceptionOrNull()
        }
        throw (lastError ?: IOException("节日索引下载失败"))
    }

    private fun ensureThemePack(
        app: Context,
        summary: FestiveHolidaySummary,
        force: Boolean,
        allowed: () -> Boolean,
    ): FestiveThemePack? {
        val cached = readCachedTheme(app, summary.id)
        val cachedFile = themeFile(app, summary.id)
        val shaMatches = summary.sha256 == null ||
            (cachedFile.isFile && runCatching { sha256Hex(AtomicFile(cachedFile).readFully()) == summary.sha256 }.getOrDefault(false))
        if (!force && cached != null && cached.version == summary.version && shaMatches) {
            return cached
        }
        var lastError: Throwable? = null
        for (base in orderedRemotes()) {
            val attempt = runCatching {
                val bytes = downloadWithAntiHotlink("$base/${summary.path}", MaxThemeBytes, allowed) ?: return null
                summary.sha256?.let { expected ->
                    if (sha256Hex(bytes) != expected) throw IOException("节日主题校验和不一致：${summary.id}")
                }
                val parsed = FestiveThemeParser.parseThemePack(bytes.toString(Charsets.UTF_8))
                if (parsed.id != summary.id) throw IOException("节日主题 id 与索引不一致")
                atomicWrite(cachedFile, bytes)
                lastGoodBase = base
                parsed
            }
            attempt.getOrNull()?.let { return it }
            lastError = attempt.exceptionOrNull()
        }
        Log.w(Tag, "Festive theme pack download failed for ${summary.id}; using cache if available", lastError)
        return cached
    }

    private fun ensureThemeAssets(app: Context, pack: FestiveThemePack, allowed: () -> Boolean): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for ((rel, expectedSha) in pack.referencedAssets()) {
            val target = assetFile(app, rel)
            val cachedValid = target.isFile && target.length() > 0L && (
                expectedSha == null || runCatching { sha256Hex(target.readBytes()) == expectedSha }.getOrDefault(false)
            )
            if (cachedValid) {
                target.setLastModified(nowMillisProvider())
                result[rel] = target.absolutePath
                continue
            }
            var downloaded = false
            for (base in orderedRemotes()) {
                val attempt = runCatching {
                    val bytes = downloadWithAntiHotlink("$base/$rel", MaxAssetBytes, allowed) ?: return emptyMap()
                    expectedSha?.let { sha ->
                        if (sha256Hex(bytes) != sha) throw IOException("节日资源校验和不一致：$rel")
                    }
                    atomicWrite(target, bytes)
                    lastGoodBase = base
                }
                if (attempt.isSuccess) {
                    result[rel] = target.absolutePath
                    downloaded = true
                    break
                }
            }
            if (!downloaded && target.isFile && target.length() > 0L) {
                result[rel] = target.absolutePath
            }
        }
        return result
    }

    private fun readCachedIndex(app: Context): FestiveHolidayIndex? {
        val file = indexFile(app)
        if (!file.isFile) return null
        return runCatching {
            FestiveThemeParser.parseIndex(AtomicFile(file).readFully().toString(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun readCachedTheme(app: Context, id: String): FestiveThemePack? {
        if (!FestiveThemeParser.isValidId(id)) return null
        val file = themeFile(app, id)
        if (!file.isFile) return null
        return runCatching {
            FestiveThemeParser.parseThemePack(AtomicFile(file).readFully().toString(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun pruneStaleCache(
        app: Context,
        index: FestiveHolidayIndex,
        activePack: FestiveThemePack,
        nowMillis: Long,
    ) {
        val validIds = index.holidays.mapTo(HashSet()) { it.id }
        val activeAssets = activePack.referencedAssets().mapTo(HashSet()) { it.first }
        File(rootDir(app), "themes").listFiles()?.forEach { f ->
            val id = f.nameWithoutExtension
            if (id !in validIds && id != activePack.id) f.delete()
        }
        File(rootDir(app), "assets").listFiles()?.forEach { f ->
            val rel = "assets/${f.name}"
            if (rel !in activeAssets && nowMillis - f.lastModified() > AssetPruneAgeMs) {
                f.delete()
            }
        }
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
