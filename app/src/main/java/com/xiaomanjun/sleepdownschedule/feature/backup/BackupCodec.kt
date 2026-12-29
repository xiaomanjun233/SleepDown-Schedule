package com.xiaomanjun.sleepdownschedule.feature.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.LinkedHashMap
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * ZIP codec for the stable v1 protocol. This class is deliberately independent from Android
 * Context, Room and Repository so it can be exercised with ordinary JVM tests.
 */
object BackupCodec {
    private val mimeTypePattern = Regex(
        "[A-Za-z0-9][A-Za-z0-9!#\$&^_.+\\-]*/[A-Za-z0-9][A-Za-z0-9!#\$&^_.+\\-]*"
    )

    fun encode(archive: BackupArchive): ByteArray {
        val output = ByteArrayOutputStream()
        write(output, archive)
        return output.toByteArray()
    }

    fun write(output: OutputStream, archive: BackupArchive) = BackupZip.write(output, prepare(archive))

    fun decode(bytes: ByteArray): DecodedBackupArchive = decode(ByteArrayInputStream(bytes))

    fun decode(input: InputStream): DecodedBackupArchive = decodeEntries(BackupZip.read(input))

    /**
     * Streams and validates an archive end-to-end (ZIP structure, limits, manifest, SHA-256
     * checksums, secret-free preferences, and content rules) without buffering asset payloads in RAM.
     */
    fun verify(input: InputStream): BackupManifest {
        val streamed = BackupZip.readStreaming(input, assetStagingDir = null)
        return validateStreamedArchive(streamed, stagingDirectory = null).manifest
    }

    /**
     * Streams and validates an archive into a private [stagingDirectory] so preview and restore
     * never hold decoded asset byte arrays in heap memory. Cleans up [stagingDirectory] on failure.
     */
    fun decodeToStaging(input: InputStream, stagingDirectory: File): DecodedBackupArchive {
        return try {
            val streamed = BackupZip.readStreaming(input, assetStagingDir = stagingDirectory)
            validateStreamedArchive(streamed, stagingDirectory = stagingDirectory)
        } catch (error: Throwable) {
            runCatching { if (stagingDirectory.exists()) stagingDirectory.deleteRecursively() }
            throw error
        }
    }

    private fun prepare(archive: BackupArchive): List<Pair<String, ByteArray>> {
        validateMetadata(archive.metadata)
        val assetsById = validateAssets(archive.assets)
        val dataBytes = encodeJson("data.json", archive.data)
        val preferencesBytes = encodeJson("preferences.json", archive.preferences)
        validateSecretFreePreferences(preferencesBytes)
        BackupContentValidation.validate(
            archive.data, archive.preferences, assetsById.keys,
            archive.assets.map { it.ownerId }
        )

        val assetManifest = archive.assets.map { asset ->
            val path = assetPath(asset.category, asset.assetId)
            val bytes = asset.bytes
            if (bytes == null) {
                if (asset.missingReason.isNullOrBlank()) {
                    invalidBackup("缺失 asset 必须提供 missingReason: ${asset.assetId}")
                }
                BackupAssetManifestEntry(
                    assetId = asset.assetId,
                    category = asset.category,
                    purpose = asset.purpose,
                    relativePath = path,
                    mediaType = asset.mediaType,
                    byteLength = 0,
                    sha256 = "",
                    present = false,
                    optional = asset.optional,
                    ownerId = asset.ownerId,
                    missingReason = asset.missingReason
                )
            } else {
                BackupAssetManifestEntry(
                    assetId = asset.assetId,
                    category = asset.category,
                    purpose = asset.purpose,
                    relativePath = path,
                    mediaType = asset.mediaType,
                    byteLength = bytes.size.toLong(),
                    sha256 = sha256(bytes),
                    present = true,
                    optional = asset.optional,
                    ownerId = asset.ownerId,
                    missingReason = null
                )
            }
        }
        val manifest = BackupManifest(
            formatVersion = BackupFormatV1.FORMAT_VERSION,
            product = BackupFormatV1.PRODUCT,
            createdAt = archive.metadata.createdAt,
            sourceAppVersionName = archive.metadata.sourceAppVersionName,
            sourceVersionCode = archive.metadata.sourceVersionCode,
            sourcePackageName = archive.metadata.sourcePackageName,
            sourceDatabaseVersion = archive.metadata.sourceDatabaseVersion,
            devicePlatform = archive.metadata.devicePlatform,
            assetCount = assetManifest.count { it.present },
            missingAssetCount = assetManifest.count { !it.present },
            assets = assetManifest
        )
        val manifestBytes = encodeJson(BackupFormatV1.MANIFEST_ENTRY, manifest)
        val assetEntries = archive.assets.mapNotNull { asset ->
            asset.bytes?.let { assetPath(asset.category, asset.assetId) to it }
        }
        val checksumEntries = linkedMapOf(
            BackupFormatV1.MANIFEST_ENTRY to sha256(manifestBytes),
            BackupFormatV1.DATA_ENTRY to sha256(dataBytes),
            BackupFormatV1.PREFERENCES_ENTRY to sha256(preferencesBytes)
        )
        assetEntries.sortedBy { it.first }.forEach { (path, bytes) ->
            checksumEntries[path] = sha256(bytes)
        }
        val checksums = BackupChecksums(
            checksumVersion = BackupFormatV1.CHECKSUM_VERSION,
            algorithm = BackupFormatV1.CHECKSUM_ALGORITHM,
            entries = checksumEntries
        )
        val checksumsBytes = encodeJson(BackupFormatV1.CHECKSUMS_ENTRY, checksums)
        val entries = listOf(
            BackupFormatV1.MANIFEST_ENTRY to manifestBytes,
            BackupFormatV1.DATA_ENTRY to dataBytes,
            BackupFormatV1.PREFERENCES_ENTRY to preferencesBytes,
            BackupFormatV1.CHECKSUMS_ENTRY to checksumsBytes
        ) + assetEntries.sortedBy { it.first }
        if (entries.sumOf { it.second.size.toLong() } > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
            invalidBackup("备份解压后总大小超过限制")
        }
        return entries
    }

    private fun decodeEntries(entries: Map<String, ByteArray>): DecodedBackupArchive {
        BackupFormatV1.fixedEntries.forEach { required ->
            if (required !in entries) invalidBackup("备份缺少必需 entry: $required")
        }
        entries.keys.forEach { name ->
            if (name !in BackupFormatV1.fixedEntries && !name.startsWith("assets/")) {
                invalidBackup("未知备份 entry: $name")
            }
        }

        val manifest = decodeJson<BackupManifest>(BackupFormatV1.MANIFEST_ENTRY, entries.getValue(BackupFormatV1.MANIFEST_ENTRY))
        validateManifest(manifest, entries.keys)
        val dataBytes = entries.getValue(BackupFormatV1.DATA_ENTRY)
        val preferencesBytes = entries.getValue(BackupFormatV1.PREFERENCES_ENTRY)
        val checksums = decodeJson<BackupChecksums>(BackupFormatV1.CHECKSUMS_ENTRY, entries.getValue(BackupFormatV1.CHECKSUMS_ENTRY))
        validateChecksums(manifest, checksums, entries)
        validateSecretFreePreferences(preferencesBytes)
        val data = decodeJson<BackupData>(BackupFormatV1.DATA_ENTRY, dataBytes)
        val preferences = decodeJson<BackupPreferences>(BackupFormatV1.PREFERENCES_ENTRY, preferencesBytes)
        val assetsById = manifest.assets.associateBy { it.assetId }
        BackupContentValidation.validate(
            data, preferences, assetsById.keys,
            manifest.assets.map { it.ownerId }
        )
        val assets = manifest.assets.map { descriptor ->
            val assetBytes = if (descriptor.present) entries[descriptor.relativePath] else null
            if (descriptor.present && assetBytes!!.size.toLong() != descriptor.byteLength) {
                invalidBackup("asset ${descriptor.assetId} 的实际大小与 manifest 不一致")
            }
            BackupAsset(
                assetId = descriptor.assetId,
                category = descriptor.category,
                purpose = descriptor.purpose,
                mediaType = descriptor.mediaType,
                bytes = assetBytes,
                optional = descriptor.optional,
                ownerId = descriptor.ownerId,
                missingReason = descriptor.missingReason
            )
        }
        return DecodedBackupArchive(manifest, data, preferences, checksums, assets)
    }

    private fun validateStreamedArchive(
        streamed: StreamedZipArchive,
        stagingDirectory: File?
    ): DecodedBackupArchive {
        val entryNames = streamed.entrySizes.keys
        BackupFormatV1.fixedEntries.forEach { required ->
            if (required !in streamed.fixedEntries) invalidBackup("备份缺少必需 entry: $required")
        }
        entryNames.forEach { name ->
            if (name !in BackupFormatV1.fixedEntries && !name.startsWith("assets/")) {
                invalidBackup("未知备份 entry: $name")
            }
        }
        val manifest = decodeJson<BackupManifest>(
            BackupFormatV1.MANIFEST_ENTRY,
            streamed.fixedEntries.getValue(BackupFormatV1.MANIFEST_ENTRY)
        )
        validateManifest(manifest, entryNames)
        val dataBytes = streamed.fixedEntries.getValue(BackupFormatV1.DATA_ENTRY)
        val preferencesBytes = streamed.fixedEntries.getValue(BackupFormatV1.PREFERENCES_ENTRY)
        val checksums = decodeJson<BackupChecksums>(
            BackupFormatV1.CHECKSUMS_ENTRY,
            streamed.fixedEntries.getValue(BackupFormatV1.CHECKSUMS_ENTRY)
        )
        validateStreamedChecksums(manifest, checksums, streamed.entryDigests)
        validateSecretFreePreferences(preferencesBytes)
        val data = decodeJson<BackupData>(BackupFormatV1.DATA_ENTRY, dataBytes)
        val preferences = decodeJson<BackupPreferences>(BackupFormatV1.PREFERENCES_ENTRY, preferencesBytes)
        val assetsById = manifest.assets.associateBy { it.assetId }
        BackupContentValidation.validate(
            data, preferences, assetsById.keys,
            manifest.assets.map { it.ownerId }
        )
        val assets = manifest.assets.map { descriptor ->
            if (descriptor.present) {
                val actualLength = streamed.entrySizes[descriptor.relativePath]
                    ?: invalidBackup("manifest 声明的 asset 不在 ZIP 中: ${descriptor.assetId}")
                if (actualLength != descriptor.byteLength) {
                    invalidBackup("asset ${descriptor.assetId} 的实际大小与 manifest 不一致")
                }
                val actualDigest = streamed.entryDigests[descriptor.relativePath]
                    ?: invalidBackup("asset ${descriptor.assetId} 缺少校验摘要")
                if (actualDigest != descriptor.sha256) {
                    invalidBackup("asset checksum mismatch: ${descriptor.assetId}")
                }
            }
            val stagedFile = if (descriptor.present && stagingDirectory != null) {
                streamed.stagedAssetFiles[descriptor.relativePath]
                    ?: invalidBackup("asset ${descriptor.assetId} 未写入暂存文件")
            } else null
            BackupAsset(
                assetId = descriptor.assetId,
                category = descriptor.category,
                purpose = descriptor.purpose,
                mediaType = descriptor.mediaType,
                bytes = null,
                optional = descriptor.optional,
                ownerId = descriptor.ownerId,
                missingReason = descriptor.missingReason,
                stagedFile = stagedFile
            )
        }
        return DecodedBackupArchive(
            manifest = manifest,
            data = data,
            preferences = preferences,
            checksums = checksums,
            assets = assets,
            stagingDirectory = stagingDirectory
        )
    }

    private fun validateStreamedChecksums(
        manifest: BackupManifest,
        checksums: BackupChecksums,
        digests: Map<String, String>
    ) {
        if (checksums.checksumVersion != BackupFormatV1.CHECKSUM_VERSION) invalidBackup("未知 checksum 版本")
        if (checksums.algorithm != BackupFormatV1.CHECKSUM_ALGORITHM) invalidBackup("不支持的 checksum 算法")
        val expected = linkedSetOf(
            BackupFormatV1.MANIFEST_ENTRY,
            BackupFormatV1.DATA_ENTRY,
            BackupFormatV1.PREFERENCES_ENTRY
        ).apply {
            manifest.assets.filter { it.present }.forEach { add(it.relativePath) }
        }
        if (checksums.entries.keys != expected) invalidBackup("checksums 覆盖范围不完整或包含未知 entry")
        checksums.entries.forEach { (name, digest) ->
            if (!digest.matches(sha256Pattern)) invalidBackup("checksum 格式非法: $name")
            val actual = digests[name] ?: invalidBackup("checksum 对应的 entry 不存在: $name")
            if (actual != digest) invalidBackup("checksum mismatch: $name")
        }
    }

    private inline fun <reified T> encodeJson(name: String, value: T): ByteArray {
        return try {
            BackupJson.encodeToString(value).toByteArray(StandardCharsets.UTF_8).also {
                if (it.size > BackupCodecLimits.MAX_JSON_BYTES) invalidBackup("$name 超过 JSON 大小限制")
            }
        } catch (error: BackupCodecException) {
            throw error
        } catch (error: Exception) {
            throw BackupCodecException("编码 $name 失败", error)
        }
    }

    private inline fun <reified T> decodeJson(name: String, bytes: ByteArray): T {
        if (bytes.size.toLong() > BackupCodecLimits.MAX_JSON_BYTES) invalidBackup("$name 超过 JSON 大小限制")
        return try {
            BackupJson.decodeFromString<T>(bytes.toString(StandardCharsets.UTF_8))
        } catch (error: BackupCodecException) {
            throw error
        } catch (error: SerializationException) {
            throw BackupCodecException("$name JSON 损坏", error)
        } catch (error: Exception) {
            throw BackupCodecException("$name JSON 无法解析", error)
        }
    }

    private fun validateMetadata(metadata: BackupSourceMetadata) {
        validateBackupShortText("createdAt", metadata.createdAt, allowBlank = false)
        validateBackupShortText("sourceAppVersionName", metadata.sourceAppVersionName, allowBlank = false)
        validateBackupShortText("sourcePackageName", metadata.sourcePackageName, allowBlank = false)
        validateBackupShortText("devicePlatform", metadata.devicePlatform, allowBlank = false)
        if (metadata.sourceVersionCode < 0 || metadata.sourceDatabaseVersion < 0) {
            invalidBackup("版本号不能为负数")
        }
    }

    private fun validateAssets(assets: List<BackupAsset>): Map<String, BackupAsset> {
        if (assets.size > BackupCodecLimits.MAX_ASSET_COUNT) invalidBackup("asset 数量超过限制")
        val byId = LinkedHashMap<String, BackupAsset>()
        assets.forEach { asset ->
            BackupStableId.requireValid(asset.assetId, BackupStableId.ASSET_PREFIX)
            if (asset.category !in BackupAssetCategory.all) invalidBackup("未知 asset category: ${asset.category}")
            if (asset.purpose !in BackupAssetPurpose.all) invalidBackup("未知 asset purpose: ${asset.purpose}")
            validateBackupShortText("asset purpose", asset.purpose, allowBlank = false)
            validateBackupShortText("asset mediaType", asset.mediaType, allowBlank = false)
            validateMimeType(asset.mediaType)
            if (asset.bytes != null) {
                if (asset.bytes.isEmpty()) invalidBackup("present asset 不能是空文件: ${asset.assetId}")
                if (asset.bytes.size.toLong() > BackupCodecLimits.MAX_ASSET_BYTES) {
                    invalidBackup("asset 超过大小限制: ${asset.assetId}")
                }
                if (!asset.missingReason.isNullOrBlank()) invalidBackup("present asset 不应有 missingReason")
            } else if (asset.missingReason.isNullOrBlank()) {
                invalidBackup("缺失 asset 必须提供 missingReason: ${asset.assetId}")
            }
            asset.missingReason?.let { validateBackupText("asset missingReason", it) }
            asset.ownerId?.let { BackupStableId.requireValid(it) }
            if (byId.put(asset.assetId, asset) != null) invalidBackup("重复 asset ID: ${asset.assetId}")
        }
        return byId
    }

    private fun validateManifest(manifest: BackupManifest, entryNames: Set<String>) {
        if (manifest.formatVersion != BackupFormatV1.FORMAT_VERSION) {
            invalidBackup("无法读取 formatVersion=${manifest.formatVersion} 的备份")
        }
        if (manifest.product != BackupFormatV1.PRODUCT) invalidBackup("不是 SleepDown Backup 文件")
        validateBackupShortText("createdAt", manifest.createdAt, allowBlank = false)
        validateBackupShortText("sourceAppVersionName", manifest.sourceAppVersionName, allowBlank = false)
        validateBackupShortText("sourcePackageName", manifest.sourcePackageName, allowBlank = false)
        validateBackupShortText("devicePlatform", manifest.devicePlatform, allowBlank = false)
        if (manifest.sourceVersionCode < 0 || manifest.sourceDatabaseVersion < 0) invalidBackup("manifest 版本号非法")
        if (manifest.assets.size > BackupCodecLimits.MAX_ASSET_COUNT) invalidBackup("manifest asset 数量超过限制")
        if (manifest.assetCount < 0 || manifest.missingAssetCount < 0) invalidBackup("manifest asset 计数非法")
        val presentCount = manifest.assets.count { it.present }
        val missingCount = manifest.assets.count { !it.present }
        if (manifest.assetCount != presentCount || manifest.missingAssetCount != missingCount) {
            invalidBackup("manifest asset 计数不一致")
        }
        val ids = HashSet<String>()
        val paths = HashSet<String>()
        manifest.assets.forEach { descriptor ->
            BackupStableId.requireValid(descriptor.assetId, BackupStableId.ASSET_PREFIX)
            if (!ids.add(descriptor.assetId)) invalidBackup("manifest 包含重复 asset ID")
            if (descriptor.category !in BackupAssetCategory.all) invalidBackup("未知 manifest asset category")
            if (descriptor.purpose !in BackupAssetPurpose.all) invalidBackup("未知 manifest asset purpose")
            validateBackupShortText("asset purpose", descriptor.purpose, allowBlank = false)
            validateBackupShortText("asset mediaType", descriptor.mediaType, allowBlank = false)
            validateMimeType(descriptor.mediaType)
            val expectedPath = assetPath(descriptor.category, descriptor.assetId)
            if (descriptor.relativePath != expectedPath) invalidBackup("asset path 不符合 manifest 规则")
            if (!paths.add(descriptor.relativePath)) invalidBackup("manifest 包含重复 asset path")
            if (descriptor.present) {
                if (descriptor.byteLength <= 0 || descriptor.byteLength > BackupCodecLimits.MAX_ASSET_BYTES) {
                    invalidBackup("manifest asset 大小非法")
                }
                if (!descriptor.sha256.matches(sha256Pattern)) invalidBackup("manifest asset checksum 非法")
                if (!entryNames.contains(descriptor.relativePath)) invalidBackup("manifest 声明的 asset 不在 ZIP 中")
                if (descriptor.missingReason != null) invalidBackup("present asset 不应有 missingReason")
            } else {
                if (descriptor.byteLength != 0L || descriptor.sha256.isNotEmpty()) invalidBackup("missing asset 不应有 bytes/checksum")
                if (descriptor.missingReason.isNullOrBlank()) invalidBackup("missing asset 缺少 missingReason")
                validateBackupText("asset missingReason", descriptor.missingReason)
                if (entryNames.contains(descriptor.relativePath)) invalidBackup("missing asset 不应出现在 ZIP 中")
            }
            descriptor.ownerId?.let { BackupStableId.requireValid(it) }
        }
        val declaredPaths = manifest.assets.filter { it.present }.mapTo(HashSet()) { it.relativePath }
        val actualAssetPaths = entryNames.filter { it.startsWith("assets/") }.toSet()
        if (actualAssetPaths != declaredPaths) invalidBackup("ZIP asset entries 与 manifest 不一致")
    }

    private fun validateChecksums(
        manifest: BackupManifest,
        checksums: BackupChecksums,
        entries: Map<String, ByteArray>
    ) {
        if (checksums.checksumVersion != BackupFormatV1.CHECKSUM_VERSION) invalidBackup("未知 checksum 版本")
        if (checksums.algorithm != BackupFormatV1.CHECKSUM_ALGORITHM) invalidBackup("不支持的 checksum 算法")
        val expected = linkedSetOf(
            BackupFormatV1.MANIFEST_ENTRY,
            BackupFormatV1.DATA_ENTRY,
            BackupFormatV1.PREFERENCES_ENTRY
        ).apply {
            manifest.assets.filter { it.present }.forEach { add(it.relativePath) }
        }
        if (checksums.entries.keys != expected) invalidBackup("checksums 覆盖范围不完整或包含未知 entry")
        checksums.entries.forEach { (name, digest) ->
            if (!digest.matches(sha256Pattern)) invalidBackup("checksum 格式非法: $name")
            val bytes = entries[name] ?: invalidBackup("checksum 对应的 entry 不存在: $name")
            if (sha256(bytes) != digest) invalidBackup("checksum mismatch: $name")
        }
    }

    private fun validateSecretFreePreferences(bytes: ByteArray) {
        val root = decodeJson<JsonElement>(BackupFormatV1.PREFERENCES_ENTRY, bytes)
        assertNoSecretKeys(root, "preferences")
    }

    private fun assertNoSecretKeys(element: JsonElement, path: String) {
        when (element) {
            is JsonObject -> element.forEach { (key, value) ->
                if (forbiddenKeyPattern.containsMatchIn(key)) invalidBackup("preferences 包含禁止的 secret 字段: $path.$key")
                assertNoSecretKeys(value, "$path.$key")
            }
            is JsonArray -> element.forEachIndexed { index, value ->
                assertNoSecretKeys(value, "$path[$index]")
            }
            else -> Unit
        }
    }

    private fun validateMimeType(value: String) {
        if (!mimeTypePattern.matches(value)) invalidBackup("asset mediaType 非法: $value")
    }

    private fun assetPath(category: String, assetId: String): String {
        if (category !in BackupAssetCategory.all) invalidBackup("未知 asset category: $category")
        BackupStableId.requireValid(assetId, BackupStableId.ASSET_PREFIX)
        return "assets/$category/$assetId"
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }

    private val sha256Pattern = Regex("[0-9a-f]{64}")
    private val forbiddenKeyPattern = Regex(
        "(?i)(api.?key|access.?token|refresh.?token|password|cookie|secret|keystore|encryption.?key|signing.?key|authorization|credential)"
    )
}
