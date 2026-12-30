package com.xiaomanjun.sleepdownschedule.feature.backup

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Streaming result of a ZIP scan: fixed JSON entries in memory, assets hashed and optionally staged to disk. */
internal data class StreamedZipArchive(
    val fixedEntries: Map<String, ByteArray>,
    val entryDigests: Map<String, String>,
    val entrySizes: Map<String, Long>,
    val stagedAssetFiles: Map<String, File>,
)

/** Bounded ZIP transport. Neither stream belongs to the codec. */
internal object BackupZip {
    fun write(output: OutputStream, entries: List<Pair<String, ByteArray>>) {
        try {
            ZipOutputStream(LimitedOutputStream(output, BackupCodecLimits.MAX_ARCHIVE_BYTES)).use { zip ->
                entries.forEach { (name, bytes) -> writeEntry(zip, name, bytes) }
            }
        } catch (error: BackupCodecException) {
            throw error
        } catch (error: Exception) {
            throw BackupCodecException("写入 SleepDown 备份失败", error)
        }
    }

    fun read(input: InputStream): Map<String, ByteArray> {
        val raw = CountingInputStream(input, BackupCodecLimits.MAX_ARCHIVE_BYTES)
        val tail = TailBufferingInputStream(raw)
        val entries = readZipEntries(tail)
        try {
            tail.drain()
        } catch (error: Exception) {
            throw BackupCodecException("读取备份 ZIP 尾部失败", error)
        }
        if (!tail.hasEndOfCentralDirectory()) {
            invalidBackup("备份 ZIP 缺少有效的 end-of-central-directory")
        }
        return entries
    }

    /**
     * Streams a backup archive without buffering asset payloads in heap. Fixed JSON entries are
     * returned in memory (each bounded by [BackupCodecLimits.MAX_JSON_BYTES]); every other entry
     * is hashed on the fly and optionally written directly to [assetStagingDir].
     */
    fun readStreaming(
        input: InputStream,
        assetStagingDir: File? = null
    ): StreamedZipArchive {
        val raw = CountingInputStream(input, BackupCodecLimits.MAX_ARCHIVE_BYTES)
        val tail = TailBufferingInputStream(raw)
        val result = readZipEntriesStreaming(tail, assetStagingDir)
        try {
            tail.drain()
        } catch (error: Exception) {
            throw BackupCodecException("读取备份 ZIP 尾部失败", error)
        }
        if (!tail.hasEndOfCentralDirectory()) {
            invalidBackup("备份 ZIP 缺少有效的 end-of-central-directory")
        }
        return result
    }

    private fun readZipEntriesStreaming(
        input: InputStream,
        assetStagingDir: File?
    ): StreamedZipArchive {
        val fixedEntries = LinkedHashMap<String, ByteArray>()
        val entryDigests = LinkedHashMap<String, String>()
        val entrySizes = LinkedHashMap<String, Long>()
        val stagedAssetFiles = LinkedHashMap<String, File>()
        val canonicalStagingRoot = assetStagingDir?.let { dir ->
            if (dir.exists() && !dir.isDirectory) invalidBackup("备份暂存路径不是目录")
            if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory) invalidBackup("无法创建备份暂存目录")
            dir.canonicalFile
        }
        val zip = try {
            ZipInputStream(NonClosingInputStream(input))
        } catch (error: Exception) {
            throw BackupCodecException("无法打开备份 ZIP", error)
        }
        var entryCount = 0
        var totalUncompressed = 0L
        try {
            while (true) {
                val entry = try {
                    zip.nextEntry
                } catch (error: Exception) {
                    throw BackupCodecException("备份 ZIP 目录损坏", error)
                } ?: break
                entryCount += 1
                if (entryCount > BackupCodecLimits.MAX_ENTRY_COUNT) {
                    invalidBackup("备份 entry 数量超过限制")
                }
                validateZipEntryName(entry.name)
                if (entry.isDirectory) invalidBackup("备份不允许目录 entry: ${entry.name}")
                if (entrySizes.containsKey(entry.name)) invalidBackup("备份包含重复 entry: ${entry.name}")
                val isFixed = entry.name in BackupFormatV1.fixedEntries
                val limit = if (isFixed) {
                    BackupCodecLimits.MAX_JSON_BYTES
                } else {
                    BackupCodecLimits.MAX_ASSET_BYTES
                }
                if (isFixed) {
                    val bytes = readEntryBytes(zip, entry, limit, totalUncompressed)
                    totalUncompressed += bytes.size.toLong()
                    if (totalUncompressed > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        invalidBackup("备份解压后总大小超过限制")
                    }
                    fixedEntries[entry.name] = bytes
                    entrySizes[entry.name] = bytes.size.toLong()
                    entryDigests[entry.name] = MessageDigest.getInstance("SHA-256")
                        .digest(bytes)
                        .joinToString("") { byte -> "%02x".format(byte) }
                } else {
                    val targetFile = canonicalStagingRoot?.let { root ->
                        val candidate = File(root, entry.name).canonicalFile
                        val rootPath = root.path
                        if (candidate.path != rootPath && !candidate.path.startsWith(rootPath + File.separator)) {
                            invalidBackup("ZIP entry 路径越界: ${entry.name}")
                        }
                        candidate.parentFile?.let { parent ->
                            if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) {
                                invalidBackup("无法创建备份资源暂存目录")
                            }
                        }
                        candidate
                    }
                    val (size, digest) = streamEntry(zip, entry, limit, totalUncompressed, targetFile)
                    totalUncompressed += size
                    if (totalUncompressed > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        invalidBackup("备份解压后总大小超过限制")
                    }
                    entrySizes[entry.name] = size
                    entryDigests[entry.name] = digest
                    if (targetFile != null) stagedAssetFiles[entry.name] = targetFile
                }
                zip.closeEntry()
            }
        } catch (error: BackupCodecException) {
            throw error
        } catch (error: Exception) {
            throw BackupCodecException("读取备份 ZIP 失败", error)
        } finally {
            runCatching { zip.close() }
        }
        return StreamedZipArchive(fixedEntries, entryDigests, entrySizes, stagedAssetFiles)
    }

    private fun streamEntry(
        input: ZipInputStream,
        entry: ZipEntry,
        limit: Long,
        previousTotal: Long,
        destination: File?
    ): Pair<Long, String> {
        if (entry.size > limit) invalidBackup("entry ${entry.name} 超过大小限制")
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var written = 0L
        val output = destination?.let(::FileOutputStream)
        try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                written += count.toLong()
                if (written > limit) invalidBackup("entry ${entry.name} 超过大小限制")
                if (previousTotal + written > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    invalidBackup("备份解压后总大小超过限制")
                }
                digest.update(buffer, 0, count)
                output?.write(buffer, 0, count)
            }
            output?.flush()
        } catch (error: Throwable) {
            runCatching { output?.close() }
            runCatching { destination?.delete() }
            throw error
        } finally {
            runCatching { output?.close() }
        }
        if (entry.size >= 0 && entry.size != written) {
            runCatching { destination?.delete() }
            invalidBackup("entry ${entry.name} 的声明大小不匹配")
        }
        val compressedSize = entry.compressedSize
        if (compressedSize > 0 && written > compressedSize * BackupCodecLimits.MAX_COMPRESSION_RATIO) {
            runCatching { destination?.delete() }
            invalidBackup("entry ${entry.name} 的压缩比超过限制")
        }
        val hex = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        return written to hex
    }

    private fun readZipEntries(input: InputStream): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        val zip = try {
            ZipInputStream(NonClosingInputStream(input))
        } catch (error: Exception) {
            throw BackupCodecException("无法打开备份 ZIP", error)
        }
        var entryCount = 0
        var totalUncompressed = 0L
        try {
            while (true) {
                val entry = try {
                    zip.nextEntry
                } catch (error: Exception) {
                    throw BackupCodecException("备份 ZIP 目录损坏", error)
                } ?: break
                entryCount += 1
                if (entryCount > BackupCodecLimits.MAX_ENTRY_COUNT) {
                    invalidBackup("备份 entry 数量超过限制")
                }
                validateZipEntryName(entry.name)
                if (entry.isDirectory) invalidBackup("备份不允许目录 entry: ${entry.name}")
                if (result.containsKey(entry.name)) invalidBackup("备份包含重复 entry: ${entry.name}")
                val limit = if (entry.name in BackupFormatV1.fixedEntries) {
                    BackupCodecLimits.MAX_JSON_BYTES
                } else {
                    BackupCodecLimits.MAX_ASSET_BYTES
                }
                val bytes = readEntryBytes(zip, entry, limit, totalUncompressed)
                totalUncompressed += bytes.size.toLong()
                if (totalUncompressed > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    invalidBackup("备份解压后总大小超过限制")
                }
                result[entry.name] = bytes
                zip.closeEntry()
            }
        } catch (error: BackupCodecException) {
            throw error
        } catch (error: Exception) {
            throw BackupCodecException("读取备份 ZIP 失败", error)
        } finally {
            runCatching { zip.close() }
        }
        return result
    }

    private fun readEntryBytes(
        input: ZipInputStream,
        entry: ZipEntry,
        limit: Long,
        previousTotal: Long
    ): ByteArray {
        if (entry.size > limit) invalidBackup("entry ${entry.name} 超过大小限制")
        val output = ByteArrayOutputStream(minOf(limit, 64L * 1024L).toInt())
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            if (output.size().toLong() + count > limit) invalidBackup("entry ${entry.name} 超过大小限制")
            if (previousTotal + output.size().toLong() + count > BackupCodecLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                invalidBackup("备份解压后总大小超过限制")
            }
            output.write(buffer, 0, count)
        }
        val bytes = output.toByteArray()
        if (entry.size >= 0 && entry.size != bytes.size.toLong()) {
            invalidBackup("entry ${entry.name} 的声明大小不匹配")
        }
        val compressedSize = entry.compressedSize
        if (compressedSize > 0 && bytes.size.toLong() > compressedSize * BackupCodecLimits.MAX_COMPRESSION_RATIO) {
            invalidBackup("entry ${entry.name} 的压缩比超过限制")
        }
        return bytes
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        validateZipEntryName(name)
        val entry = ZipEntry(name)
        if (wouldExceedRatio(bytes)) {
            entry.method = ZipEntry.STORED
            entry.size = bytes.size.toLong()
            entry.compressedSize = entry.size
            entry.crc = CRC32().apply { update(bytes) }.value
        }
        zip.putNextEntry(entry)
        zip.write(bytes)
        zip.closeEntry()
    }

    // Probe raw DEFLATE with the same settings as ZipOutputStream. Stop as soon
    // as the compressed output is large enough to satisfy the reader.
    private fun wouldExceedRatio(bytes: ByteArray): Boolean {
        if (bytes.size <= BackupCodecLimits.MAX_COMPRESSION_RATIO) return false
        val compressor = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        try {
            compressor.setInput(bytes)
            compressor.finish()
            val buffer = ByteArray(8192)
            while (!compressor.finished()) {
                compressor.deflate(buffer)
                if (compressor.bytesWritten * BackupCodecLimits.MAX_COMPRESSION_RATIO >= bytes.size) return false
            }
            return true
        } finally {
            compressor.end()
        }
    }

    private fun validateZipEntryName(name: String) {
        if (name.isBlank() || name.toByteArray(StandardCharsets.UTF_8).size > BackupCodecLimits.MAX_FIELD_LENGTH) {
            invalidBackup("ZIP entry 名称非法")
        }
        if (name.contains('\\') || name.contains('\u0000') || name.startsWith('/') || name.contains(':')) {
            invalidBackup("ZIP entry 路径不安全: $name")
        }
        val segments = name.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            invalidBackup("ZIP entry 路径包含 traversal: $name")
        }
        if (name.endsWith('/')) invalidBackup("ZIP 目录 entry 不允许: $name")
    }

    private class CountingInputStream(
        input: InputStream,
        private val limit: Long
    ) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int {
            val value = super.read()
            if (value >= 0) increment(1)
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val value = super.read(buffer, offset, length)
            if (value > 0) increment(value.toLong())
            return value
        }

        private fun increment(value: Long) {
            if (value < 0 || count > limit - value) invalidBackup("备份原始输入超过大小限制")
            count += value
        }
    }

    private class TailBufferingInputStream(
        input: InputStream,
        private val capacity: Int = 65_557
    ) : FilterInputStream(input) {
        private val buffer = ByteArray(capacity)
        private var start = 0
        private var size = 0

        override fun read(): Int {
            val value = super.read()
            if (value >= 0) record(value.toByte())
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val value = super.read(buffer, offset, length)
            if (value > 0) record(buffer, offset, value)
            return value
        }

        fun drain() {
            val scratch = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = read(scratch)
                if (count < 0) return
                if (count == 0) {
                    if (read() < 0) return
                }
            }
        }

        fun hasEndOfCentralDirectory(): Boolean {
            val snapshot = snapshot()
            if (snapshot.size < 22) return false
            for (offset in 0..snapshot.size - 22) {
                if (snapshot[offset].toInt() and 0xff != 0x50 ||
                    snapshot[offset + 1].toInt() and 0xff != 0x4b ||
                    snapshot[offset + 2].toInt() and 0xff != 0x05 ||
                    snapshot[offset + 3].toInt() and 0xff != 0x06
                ) continue
                val commentLength = (snapshot[offset + 20].toInt() and 0xff) or
                    ((snapshot[offset + 21].toInt() and 0xff) shl 8)
                if (offset + 22 + commentLength == snapshot.size) return true
            }
            return false
        }

        private fun record(value: Byte) {
            if (size < capacity) {
                buffer[(start + size) % capacity] = value
                size += 1
            } else {
                buffer[start] = value
                start = (start + 1) % capacity
            }
        }

        private fun record(source: ByteArray, offset: Int, length: Int) {
            for (index in offset until offset + length) record(source[index])
        }

        private fun snapshot(): ByteArray {
            return ByteArray(size) { index -> buffer[(start + index) % capacity] }
        }
    }

    private class NonClosingInputStream(input: InputStream) : FilterInputStream(input) {
        override fun close() = Unit
    }

    private class LimitedOutputStream(
        output: OutputStream,
        private val limit: Long
    ) : FilterOutputStream(output) {
        private var count = 0L

        override fun write(value: Int) {
            ensureCapacity(1)
            out.write(value)
            count += 1
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            ensureCapacity(length.toLong())
            out.write(buffer, offset, length)
            count += length.toLong()
        }

        // The caller owns the destination. Closing the ZIP must release its deflater only.
        override fun close() = Unit

        private fun ensureCapacity(incoming: Long) {
            if (incoming < 0 || count > limit - incoming) {
                invalidBackup("备份 ZIP 原始输出超过大小限制")
            }
        }
    }
}
