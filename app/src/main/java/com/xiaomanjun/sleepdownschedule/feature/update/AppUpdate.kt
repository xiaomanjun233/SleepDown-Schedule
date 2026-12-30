package com.xiaomanjun.sleepdownschedule.feature.update

import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames

import com.xiaomanjun.sleepdownschedule.core.identity.AppDistribution
import com.xiaomanjun.sleepdownschedule.core.identity.applyAppNotificationIcon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.graphics.drawable.Icon
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody

private const val GiteeOwner = "xiaomanjun233"
private const val GiteeRepository = "SleepDown-Schedule"
private const val GiteeApiBase = "https://gitee.com/api/v5"
private const val GiteeRepositoryUrl = "https://gitee.com/$GiteeOwner/$GiteeRepository"
private const val MaxReleaseListBytes = 8L * 1024 * 1024
private const val MaxUpdateApkBytes = 256L * 1024 * 1024
private const val ApkMimeType = "application/vnd.android.package-archive"
private const val UpdatePreferences = "app_update_state"
private const val LastCheckDateKey = "last_check_date"
private const val LatestTagKey = "latest_tag"
private const val IncludeBetaKey = "include_beta"
private const val BetaDefaultMigrationKey = "beta_default_enabled_v1"

data class GiteeReleaseInfo(
    val name: String,
    val tagName: String,
    val notes: String,
    val apkName: String?,
    val apkUrl: String?,
    val releaseUrl: String,
    val prerelease: Boolean,
    val packageKind: DownloadPackageKind = DownloadPackageKind.AppUpdate
)

enum class DownloadPackageKind {
    AppUpdate,
    CourseComponent
}

sealed interface GiteeUpdateCheckResult {
    data class UpdateAvailable(val release: GiteeReleaseInfo) : GiteeUpdateCheckResult
    data class UpToDate(val release: GiteeReleaseInfo) : GiteeUpdateCheckResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val releaseTag: String,
        val releaseName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState {
        val progressPercent: Int?
            get() = totalBytes.takeIf { it > 0L }
                ?.let { ((downloadedBytes * 100L) / it).toInt().coerceIn(0, 100) }
    }
    data class Completed(val releaseTag: String, val apk: File) : UpdateDownloadState
    data class Failed(val releaseTag: String, val message: String) : UpdateDownloadState
}

object GiteeAppUpdater {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http by lazy {
        OkHttpClient.Builder().followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    }
    private val _updateAvailable = MutableStateFlow(false)
    val updateAvailable: StateFlow<Boolean> = _updateAvailable.asStateFlow()
    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    @Synchronized
    fun includesBeta(context: Context): Boolean {
        val prefs = preferences(context)
        if (!prefs.getBoolean(BetaDefaultMigrationKey, false)) {
            prefs.edit {
                putBoolean(IncludeBetaKey, true)
                putBoolean(BetaDefaultMigrationKey, true)
                remove(LastCheckDateKey)
                remove(LatestTagKey)
            }
        }
        return prefs.getBoolean(IncludeBetaKey, true)
    }

    fun setIncludesBeta(context: Context, enabled: Boolean) {
        preferences(context).edit {
            putBoolean(IncludeBetaKey, enabled)
            putBoolean(BetaDefaultMigrationKey, true)
            remove(LastCheckDateKey)
            remove(LatestTagKey)
        }
        _updateAvailable.value = false
    }

    fun restoreCachedStatus(context: Context, currentVersionName: String) {
        if (!AppDistribution.supportsSelfUpdate) {
            _updateAvailable.value = false
            return
        }
        val latestTag = preferences(context).getString(LatestTagKey, null)
        _updateAvailable.value = latestTag?.let {
            val version = ParsedVersion.parse(it)
            !version.isExperimental && (includesBeta(context) || !version.isPrerelease) && isVersionNewer(it, currentVersionName)
        } == true
    }

    fun shouldRunDailyCheck(context: Context, date: LocalDate = LocalDate.now()): Boolean =
        AppDistribution.supportsSelfUpdate &&
            preferences(context).getString(LastCheckDateKey, null) != date.toString()

    fun markDailyCheckStarted(context: Context, date: LocalDate = LocalDate.now()) {
        preferences(context).edit {putString(LastCheckDateKey, date.toString())}
    }

    fun recordCheckResult(context: Context, result: GiteeUpdateCheckResult) {
        val release = when (result) {
            is GiteeUpdateCheckResult.UpdateAvailable -> result.release
            is GiteeUpdateCheckResult.UpToDate -> result.release
        }
        preferences(context).edit {putString(LatestTagKey, release.tagName)}
        _updateAvailable.value = result is GiteeUpdateCheckResult.UpdateAvailable
    }

    suspend fun checkForUpdate(context: Context, currentVersionName: String): Result<GiteeUpdateCheckResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(AppDistribution.supportsSelfUpdate) {
                    "当前应用商店发行版不支持应用内 APK 更新"
                }
                val releases = readReleaseObjects().map { it.toReleaseInfo() }
                val release = selectRelease(releases, includesBeta(context))
                    ?: error("当前更新渠道暂无可用版本")
                if (isVersionNewer(release.tagName, currentVersionName)) {
                    GiteeUpdateCheckResult.UpdateAvailable(release)
                } else {
                    GiteeUpdateCheckResult.UpToDate(release)
                }
            }
        }

    suspend fun findReleaseAsset(
        expectedNames: Set<String>,
        displayName: String,
        packageKind: DownloadPackageKind
    ): Result<GiteeReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedNames = expectedNames.mapTo(linkedSetOf()) { it.lowercase() }
            val candidates = readReleaseObjects().mapNotNull { release ->
                if ((release["draft"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
                val asset = release.releaseAssets().firstOrNull {
                    it.name.lowercase() in normalizedNames
                } ?: return@mapNotNull null
                val sourceTag = release.string("tag_name").ifBlank { release.string("name") }
                require(sourceTag.isNotBlank()) { "Gitee 版本缺少版本标签" }
                val releasePage = release.string("html_url").takeIf(::isSecureUpdateUrl) ?: run {
                    "$GiteeRepositoryUrl/releases/tag/${Uri.encode(sourceTag)}"
                }
                GiteeReleaseInfo(
                    name = displayName,
                    tagName = sourceTag,
                    notes = release.string("body"),
                    apkName = asset.name,
                    apkUrl = asset.url,
                    releaseUrl = releasePage,
                    prerelease = true,
                    packageKind = packageKind
                )
            }
            val latest = selectLatestAssetRelease(candidates)
                ?: error("暂未找到课程组件，请稍后重试")
            latest.copy(tagName = "course-component-${latest.tagName}-${latest.apkUrl.hashCode()}")
        }
    }

    internal fun selectLatestAssetRelease(releases: List<GiteeReleaseInfo>): GiteeReleaseInfo? =
        releases.filter { !it.apkUrl.isNullOrBlank() }.maxWithOrNull { left, right ->
            when {
                isVersionNewer(left.tagName, right.tagName) -> 1
                isVersionNewer(right.tagName, left.tagName) -> -1
                else -> 0
            }
        }

    suspend fun downloadApk(context: Context, release: GiteeReleaseInfo): Result<File> {
        if (!AppDistribution.supportsSelfUpdate) {
            return Result.failure(IllegalStateException("当前应用商店发行版不支持应用内 APK 更新"))
        }
        val downloadUrl = release.apkUrl
            ?: return Result.failure(IllegalStateException("这个 Release 没有附带 APK 安装包"))
        startDownloadService(context, release, downloadUrl)
        return when (val terminal = downloadState.first { state ->
            when (state) {
                is UpdateDownloadState.Completed -> state.releaseTag == release.tagName
                is UpdateDownloadState.Failed -> state.releaseTag == release.tagName
                else -> false
            }
        }) {
            is UpdateDownloadState.Completed -> Result.success(terminal.apk)
            is UpdateDownloadState.Failed -> Result.failure(IllegalStateException(terminal.message))
            else -> error("unreachable")
        }
    }

    @Synchronized
    private fun startDownloadService(context: Context, release: GiteeReleaseInfo, downloadUrl: String) {
        val current = _downloadState.value
        if (current is UpdateDownloadState.Downloading) {
            if (current.releaseTag == release.tagName) return
            _downloadState.value = UpdateDownloadState.Failed(
                release.tagName,
                "已有其他版本正在下载，请等待完成后重试"
            )
            return
        }
        if (current is UpdateDownloadState.Completed && current.releaseTag == release.tagName && current.apk.exists()) return
        _downloadState.value = UpdateDownloadState.Downloading(release.tagName, release.name, 0L, -1L)
        val intent = Intent(context, UpdateDownloadForegroundService::class.java)
            .setAction(UpdateDownloadForegroundService.ACTION_DOWNLOAD)
            .putExtra(UpdateDownloadForegroundService.EXTRA_URL, downloadUrl)
            .putExtra(UpdateDownloadForegroundService.EXTRA_TAG, release.tagName)
            .putExtra(UpdateDownloadForegroundService.EXTRA_NAME, release.name)
            .putExtra(UpdateDownloadForegroundService.EXTRA_APK_NAME, release.apkName)
            .putExtra(UpdateDownloadForegroundService.EXTRA_PACKAGE_KIND, release.packageKind.name)
        ContextCompat.startForegroundService(context.applicationContext, intent)
    }

    internal fun publishDownloadState(state: UpdateDownloadState) {
        _downloadState.value = state
    }

    internal suspend fun performDownload(
        context: Context,
        url: String,
        tag: String,
        apkName: String?,
        packageKind: DownloadPackageKind,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            cleanupDownloads(context)
            val safeName = apkName
                ?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?: "SleepDown-${tag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
            val target = File.createTempFile(safeName.dropLast(4).take(100).padEnd(3, '_') + "-", ".apk", updateDir)
            try {
                downloadToFile(url, target, onProgress)
                require(target.length() > 0L) { "下载到的安装包为空" }
                // Course components have their own package, metadata and signature checks in settings.
                // Main APKs must be verified before either the UI or the notification can offer installation.
                if (packageKind == DownloadPackageKind.AppUpdate) verifyAppUpdate(context, target)
                target
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyAppUpdate(context: Context, target: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28) {
            signingInfo?.apkContentsSigners.orEmpty().toSet()
        } else signatures.orEmpty().toSet()
        val archive = pm.getPackageArchiveInfo(target.absolutePath, flags)
        val installed = pm.getPackageInfo(context.packageName, flags)
        require(archive != null && matchesUpdateIdentity(
            context.packageName, installed.signers(), archive.packageName, archive.signers()
        )) { context.getString(R.string.update_invalid_identity) }
    }

    internal fun <T> matchesUpdateIdentity(
        expectedPackage: String, expectedSigners: Set<T>, archivePackage: String, archiveSigners: Set<T>
    ): Boolean = expectedPackage == archivePackage && expectedSigners.isNotEmpty() && expectedSigners == archiveSigners

    // Completed notifications reference a specific file across process restarts.
    internal fun cleanupDownloads(context: Context) {
        val cutoff = System.currentTimeMillis() - java.util.concurrent.TimeUnit.DAYS.toMillis(7)
        File(context.cacheDir, "updates").listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) && it.lastModified() < cutoff }
            .forEach { it.delete() }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        )

    fun launchInstaller(context: Context, apk: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, ApkMimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    internal fun isVersionNewer(latest: String, current: String): Boolean {
        val latestVersion = ParsedVersion.parse(latest)
        val currentVersion = ParsedVersion.parse(current)
        val maxSize = maxOf(latestVersion.numbers.size, currentVersion.numbers.size)
        repeat(maxSize) { index ->
            val latestPart = latestVersion.numbers.getOrElse(index) { 0 }
            val currentPart = currentVersion.numbers.getOrElse(index) { 0 }
            if (latestPart != currentPart) return latestPart > currentPart
        }
        if (latestVersion.isPrerelease != currentVersion.isPrerelease) {
            return !latestVersion.isPrerelease
        }
        if (latestVersion.stage != currentVersion.stage) return latestVersion.stage > currentVersion.stage
        if (latestVersion.sequence != currentVersion.sequence) return latestVersion.sequence > currentVersion.sequence
        return latestVersion.revision > currentVersion.revision
    }

    internal fun selectRelease(releases: List<GiteeReleaseInfo>, includeBeta: Boolean): GiteeReleaseInfo? =
        releases.filter {
            val version = ParsedVersion.parse(it.tagName)
            !version.isExperimental && (includeBeta || (!it.prerelease && !version.isPrerelease))
        }
            .maxWithOrNull { left, right ->
                when {
                    isVersionNewer(left.tagName, right.tagName) -> 1
                    isVersionNewer(right.tagName, left.tagName) -> -1
                    else -> 0
                }
            }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(UpdatePreferences, Context.MODE_PRIVATE)

    private fun JsonObject.toReleaseInfo(): GiteeReleaseInfo {
        val tag = string("tag_name").ifBlank { string("name") }
        require(tag.isNotBlank()) { "Gitee Release 缺少版本标签" }
        val asset = releaseAssets().firstOrNull(ReleaseAsset::isAppUpdateApk)
        val releasePage = string("html_url").takeIf(::isSecureUpdateUrl) ?: run {
            "$GiteeRepositoryUrl/releases/tag/${Uri.encode(tag)}"
        }
        return GiteeReleaseInfo(
            name = string("name").ifBlank { tag },
            tagName = tag,
            notes = string("body"),
            apkName = asset?.name,
            apkUrl = asset?.url,
            releaseUrl = releasePage,
            prerelease = (this["prerelease"] as? JsonPrimitive)?.booleanOrNull ?: false
        )
    }

    private fun readReleaseObjects(): List<JsonObject> {
        val releases = mutableListOf<JsonObject>()
        var page = 1
        do {
            val endpoint = "$GiteeApiBase/repos/$GiteeOwner/$GiteeRepository/releases?page=$page&per_page=100"
            val entries = json.parseToJsonElement(readText(endpoint)) as? JsonArray
                ?: error("Gitee 返回了无法识别的版本列表")
            releases += entries.map { it.jsonObjectOrThrow() }
            page++
        } while (entries.size == 100)
        return releases
    }

    private fun JsonObject.releaseAssets(): List<ReleaseAsset> {
        val containers = listOfNotNull(this["assets"], this["attach_files"])
        return containers.flatMap { it.collectReleaseAssets() }.distinctBy { it.url }
    }

    private fun JsonElement.collectReleaseAssets(): List<ReleaseAsset> = when (this) {
        is JsonArray -> flatMap { it.collectReleaseAssets() }
        is JsonObject -> {
            val name = string("name").ifBlank { string("filename") }
            val url = listOf("browser_download_url", "download_url", "url")
                .asSequence()
                .map(::string)
                .firstOrNull(::isSecureUpdateUrl)
            val current = if (url != null) listOf(ReleaseAsset(name, url)) else emptyList()
            current + values.flatMap { child ->
                if (child is JsonArray || child is JsonObject) child.collectReleaseAssets() else emptyList()
            }
        }
        else -> emptyList()
    }

    internal fun isSecureUpdateUrl(value: String): Boolean = value.toHttpUrlOrNull()?.run {
        isHttps && username.isEmpty() && password.isEmpty()
    } == true

    private fun readText(url: String): String = get(url, http) { body ->
        val source = body.source()
        require(!source.request(MaxReleaseListBytes + 1)) { "版本列表过大" }
        source.readUtf8()
    }

    private fun downloadToFile(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        val downloadClient = http.newBuilder().connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS).build()
        get(url, downloadClient) { body ->
            val totalBytes = body.contentLength()
            require(totalBytes <= MaxUpdateApkBytes) { "安装包过大" }
            val input = body.byteStream()
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var downloaded = 0L
                var lastReportedAt = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(downloaded + count <= MaxUpdateApkBytes) { "安装包过大" }
                    output.write(buffer, 0, count)
                    downloaded += count
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastReportedAt >= 180L || downloaded == totalBytes) {
                        onProgress(downloaded, totalBytes)
                        lastReportedAt = now
                    }
                }
                require(totalBytes < 0 || downloaded == totalBytes) { "安装包下载不完整" }
                onProgress(downloaded, totalBytes)
            }
        }
    }

    private inline fun <T> get(url: String, client: OkHttpClient, block: (ResponseBody) -> T): T {
        require(isSecureUpdateUrl(url)) { "更新地址必须使用 HTTPS" }
        val request = Request.Builder().url(url)
            .header("Accept", "application/json, application/octet-stream")
            .header("User-Agent", "SleepDown-Schedule/${BuildConfig.VERSION_NAME}").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Gitee 请求失败（${response.code}）" }
            return block(checkNotNull(response.body))
        }
    }
}

class UpdateDownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var activeTag: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_DOWNLOAD) return START_NOT_STICKY
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val tag = intent.getStringExtra(EXTRA_TAG).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { tag }
        val apkName = intent.getStringExtra(EXTRA_APK_NAME)
        val packageKind = intent.getStringExtra(EXTRA_PACKAGE_KIND)
            ?.let { runCatching { DownloadPackageKind.valueOf(it) }.getOrNull() }
            ?: DownloadPackageKind.AppUpdate
        if (url.isBlank() || tag.isBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (downloadJob?.isActive == true) {
            if (activeTag != tag) {
                GiteeAppUpdater.publishDownloadState(
                    UpdateDownloadState.Failed(tag, "已有其他版本正在下载，请等待完成后重试")
                )
            }
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, progressNotification(name, null, packageKind))
        activeTag = tag
        downloadJob = serviceScope.launch {
            try {
                var lastPercent: Int? = null
                GiteeAppUpdater.performDownload(this@UpdateDownloadForegroundService, url, tag, apkName, packageKind) { downloaded, total ->
                    val state = UpdateDownloadState.Downloading(tag, name, downloaded, total)
                    GiteeAppUpdater.publishDownloadState(state)
                    val percent = state.progressPercent
                    if (percent != lastPercent || percent == null) {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, progressNotification(name, percent, packageKind))
                        lastPercent = percent
                    }
                }.fold(
                    onSuccess = { apk ->
                        GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Completed(tag, apk))
                        finishForeground(completedNotification(name, apk, packageKind))
                    },
                    onFailure = { error ->
                        val message = error.message ?: "更新下载失败"
                        GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Failed(tag, message))
                        finishForeground(failedNotification(name, message, packageKind))
                    }
                )
            } finally {
                activeTag = null
                stopSelf(startId)
            }
        }
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        downloadJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun progressNotification(
        name: String,
        progress: Int?,
        packageKind: DownloadPackageKind
    ): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            6101,
            packageManager.getLaunchIntentForPackage(packageName) ?: AppComponentNames.intentFor(this, AppComponentNames.MainActivity),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(
                getString(
                    if (packageKind == DownloadPackageKind.CourseComponent) R.string.update_notif_downloading_component
                    else R.string.update_notif_downloading_app
                )
            )
            .setContentText(if (progress == null) name else "$name · $progress%")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setColor(Notification.COLOR_DEFAULT)
            .requestPromotedOngoing(if (progress == null) getString(R.string.update_notif_downloading_short) else "$progress%")
        if (Build.VERSION.SDK_INT >= 36) {
            Api36DownloadProgressStyle.apply(this, builder, progress)
        } else {
            builder.setProgress(100, progress ?: 0, progress == null)
        }
        return builder.build()
    }

    private fun completedNotification(
        name: String,
        apk: File,
        packageKind: DownloadPackageKind
    ): Notification {
        val installIntent = if (packageKind == DownloadPackageKind.CourseComponent) {
            // The settings page checks the downloaded component's identity and version before
            // installation. A notification must not bypass that check.
            packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: AppComponentNames.intentFor(this, AppComponentNames.MainActivity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, ApkMimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val install = PendingIntent.getActivity(
            this,
            6102,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(
                getString(
                    if (packageKind == DownloadPackageKind.CourseComponent) R.string.update_notif_component_done
                    else R.string.update_notif_app_done
                )
            )
            .setContentText(
                if (packageKind == DownloadPackageKind.CourseComponent) getString(R.string.update_notif_component_done_text)
                else getString(R.string.update_notif_app_done_text, name)
            )
            .setContentIntent(install)
            .setOngoing(packageKind != DownloadPackageKind.CourseComponent)
            .setAutoCancel(packageKind == DownloadPackageKind.CourseComponent)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setColor(Notification.COLOR_DEFAULT)
            .let { builder ->
                if (packageKind == DownloadPackageKind.CourseComponent) builder
                else builder.requestPromotedOngoing(getString(R.string.update_notif_ready_install_short))
            }
            .apply {
                if (Build.VERSION.SDK_INT >= 36) {
                    Api36DownloadProgressStyle.apply(this@UpdateDownloadForegroundService, this, 100)
                } else {
                    setProgress(100, 100, false)
                }
            }
            .build()
    }

    private fun failedNotification(
        name: String,
        message: String,
        packageKind: DownloadPackageKind
    ): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(
                getString(
                    if (packageKind == DownloadPackageKind.CourseComponent) R.string.update_notif_component_failed
                    else R.string.update_notif_app_failed
                )
            )
            .setContentText("$name · $message")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ERROR)
            .build()

    private fun finishForeground(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        stopForeground(STOP_FOREGROUND_DETACH)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.update_notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = getString(R.string.update_notif_channel_desc)
                setShowBadge(false)
            }
        )
    }

    private fun Notification.Builder.requestPromotedOngoing(shortText: String): Notification.Builder = apply {
        // 不设置 largeIcon，避免卡片里出现第二个应用图标（与课程实时活动一致）。
        runCatching {
            javaClass.getMethod("setRequestPromotedOngoing", java.lang.Boolean.TYPE).invoke(this, true)
            extras.putBoolean("android.requestPromotedOngoing", true)
            javaClass.getMethod("setShortCriticalText", String::class.java).invoke(this, shortText)
        }
    }

    companion object {
        val ACTION_DOWNLOAD = "${BuildConfig.APPLICATION_ID}.action.DOWNLOAD_UPDATE"
        const val EXTRA_URL = "update_url"
        const val EXTRA_TAG = "update_tag"
        const val EXTRA_NAME = "update_name"
        const val EXTRA_APK_NAME = "update_apk_name"
        const val EXTRA_PACKAGE_KIND = "update_package_kind"
        private const val CHANNEL_ID = "app_update_live_progress"
        private const val NOTIFICATION_ID = 20260720
    }
}

private object Api36DownloadProgressStyle {
    @RequiresApi(36)
    fun apply(context: Context, builder: Notification.Builder, progress: Int?) {
        builder.setStyle(
            Notification.ProgressStyle()
                // 与课程进度实时活动一致：用单个白色小圆点作为 tracker 图标，
                // 不再叠加 Point，避免进度条上出现两个重叠的进度图示。
                .setProgressTrackerIcon(
                    Icon.createWithResource(context, R.drawable.ic_live_dot)
                )
                .setProgressSegments(
                    listOf(
                        Notification.ProgressStyle.Segment(100)
                    )
                )
                .setProgress(progress ?: 0)
                .setProgressIndeterminate(progress == null)
        )
    }
}

private data class ReleaseAsset(val name: String, val url: String)

private data class ParsedVersion(
    val numbers: List<Int>,
    val stage: Int,
    val sequence: Int,
    val revision: Int,
    val isExperimental: Boolean
) {
    val isPrerelease: Boolean get() = stage < 5
    companion object {
        fun parse(raw: String): ParsedVersion {
            val normalized = raw.trim().removePrefix("v").removePrefix("V")
            val main = Regex("\\d+(?:\\.\\d+)*").find(normalized)
                ?: error("无法识别版本号：$raw")
            val numbers = main.value.split('.').map { it.toInt() }
            val suffix = normalized.substring(main.range.last + 1).substringBefore('+')
            val pre = Regex("(?i)(experimental|exp|dev|alpha|beta|preview|rc)[\\s._-]*(\\d*)").find(suffix)
            val stage = when (pre?.groupValues?.get(1)?.lowercase()) {
                "experimental", "exp" -> 0
                "dev" -> 0
                "alpha" -> 1
                "beta" -> 2
                "preview" -> 3
                "rc" -> 4
                else -> 5
            }
            val stageName = pre?.groupValues?.get(1)?.lowercase()
            return ParsedVersion(
                numbers = numbers,
                stage = stage,
                sequence = pre?.groupValues?.get(2)?.toIntOrNull() ?: 0,
                revision = Regex("(?i)(?:^|[\\s._-])r(\\d+)$").find(suffix.trim())
                    ?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                isExperimental = stageName == "experimental" || stageName == "exp"
            )
        }
    }
}

private fun ReleaseAsset.isAppUpdateApk(): Boolean {
    val normalizedName = name.lowercase()
    val normalizedUrl = url.substringBefore('?').lowercase()
    val isApk = normalizedName.endsWith(".apk") || normalizedUrl.endsWith(".apk")
    val isCourseComponent = normalizedName.contains("coloros-course-component") ||
        normalizedName.contains("wakeup-proxy")
    return isApk && !isCourseComponent
}

private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonElement.jsonObjectOrThrow(): JsonObject =
    this as? JsonObject ?: error("Gitee 返回了无法识别的数据")
