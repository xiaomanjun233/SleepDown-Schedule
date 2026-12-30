package com.xiaomanjun.sleepdownschedule.domain.importing

import java.io.EOFException
import java.security.MessageDigest

private const val ProtocolV2 = 2

/** Parses one immutable official protocol-v2 warehouse snapshot. */
fun parseProtocolV2Snapshot(bytes: ByteArray): ShiguangWarehouseSnapshot {
    val reader = ProtoReader(bytes)
    var protocolVersion = 0
    var versionId = ""
    val schools = mutableListOf<ProtocolSchool>()
    while (!reader.exhausted) {
        val tag = reader.readTag()
        when (tag.fieldNumber) {
            1 -> protocolVersion = reader.readInt32(tag.wireType)
            2 -> versionId = reader.readString(tag.wireType)
            3 -> schools += parseProtocolSchool(reader.readMessage(tag.wireType))
            else -> reader.skip(tag.wireType)
        }
    }
    require(protocolVersion == ProtocolV2) {
        "不支持的拾光仓库索引协议：v$protocolVersion（需要 v$ProtocolV2）"
    }
    require(schools.isNotEmpty()) { "拾光仓库 v2 索引中没有学校数据" }
    val indexSha = bytes.sha256Hex()
    val adapters = schools.flatMap { record ->
        val school = EduSchool(
            id = record.id,
            name = record.name,
            folder = record.resourceFolder,
            initial = record.initial.ifBlank { "#" }
        )
        record.adapters.map { adapter ->
            EduAdapter(
                school = school,
                adapterId = adapter.id,
                adapterName = adapter.name,
                category = adapter.category,
                assetJsPath = adapter.assetJsPath,
                importUrl = adapter.importUrl,
                maintainer = adapter.maintainer,
                description = adapter.description,
                warehouseGeneration = indexSha
            )
        }
    }
    require(adapters.isNotEmpty()) { "拾光仓库 v2 索引中没有适配器" }
    return ShiguangWarehouseSnapshot(
        protocolVersion = protocolVersion,
        versionId = versionId,
        indexSha = indexSha,
        adapters = adapters
    )
}

private fun parseProtocolSchool(reader: ProtoReader): ProtocolSchool {
    var id = ""
    var name = ""
    var initial = "#"
    var resourceFolder = ""
    val adapters = mutableListOf<ProtocolAdapter>()
    while (!reader.exhausted) {
        val tag = reader.readTag()
        when (tag.fieldNumber) {
            1 -> id = reader.readString(tag.wireType)
            2 -> name = reader.readString(tag.wireType)
            3 -> initial = reader.readString(tag.wireType)
            4 -> resourceFolder = reader.readString(tag.wireType)
            5 -> adapters += parseProtocolAdapter(reader.readMessage(tag.wireType))
            else -> reader.skip(tag.wireType)
        }
    }
    require(id.isNotBlank() && name.isNotBlank() && resourceFolder.isNotBlank()) {
        "拾光仓库 v2 索引包含不完整的学校记录"
    }
    return ProtocolSchool(id, name, initial, resourceFolder, adapters)
}

private fun parseProtocolAdapter(reader: ProtoReader): ProtocolAdapter {
    var id = ""
    var name = ""
    var category = "ADAPTER_CATEGORY_UNKNOWN"
    var assetJsPath = ""
    var importUrl = ""
    var description = ""
    var maintainer = ""
    while (!reader.exhausted) {
        val tag = reader.readTag()
        when (tag.fieldNumber) {
            1 -> id = reader.readString(tag.wireType)
            2 -> name = reader.readString(tag.wireType)
            3 -> category = when (reader.readInt32(tag.wireType)) {
                1 -> "GENERAL_TOOL"
                2 -> "BACHELOR_AND_ASSOCIATE"
                3 -> "POSTGRADUATE"
                else -> "ADAPTER_CATEGORY_UNKNOWN"
            }
            4 -> assetJsPath = reader.readString(tag.wireType)
            5 -> importUrl = reader.readString(tag.wireType)
            6 -> description = reader.readString(tag.wireType)
            7 -> maintainer = reader.readString(tag.wireType)
            else -> reader.skip(tag.wireType)
        }
    }
    require(id.isNotBlank() && name.isNotBlank()) {
        "拾光仓库 v2 索引包含不完整的适配器记录"
    }
    return ProtocolAdapter(id, name, category, assetJsPath, importUrl, description, maintainer)
}

private data class ProtocolSchool(
    val id: String,
    val name: String,
    val initial: String,
    val resourceFolder: String,
    val adapters: List<ProtocolAdapter>
)

private data class ProtocolAdapter(
    val id: String,
    val name: String,
    val category: String,
    val assetJsPath: String,
    val importUrl: String,
    val description: String,
    val maintainer: String
)

private data class ProtoTag(val fieldNumber: Int, val wireType: Int)

/** Minimal bounded protobuf reader for the stable fields used by school_index.proto. */
private class ProtoReader(private val bytes: ByteArray) {
    private var position = 0
    val exhausted: Boolean get() = position >= bytes.size

    fun readTag(): ProtoTag {
        val raw = readVarint().toInt()
        require(raw != 0) { "拾光仓库 v2 索引包含无效字段标签" }
        return ProtoTag(fieldNumber = raw ushr 3, wireType = raw and 0x07)
    }

    fun readInt32(wireType: Int): Int {
        require(wireType == 0) { "拾光仓库 v2 索引字段类型不匹配" }
        return readVarint().toInt()
    }

    fun readString(wireType: Int): String = readBytes(wireType).toString(Charsets.UTF_8)

    fun readMessage(wireType: Int): ProtoReader = ProtoReader(readBytes(wireType))

    fun skip(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> advance(8)
            2 -> advance(readLength())
            5 -> advance(4)
            else -> error("拾光仓库 v2 索引使用了不支持的字段类型：$wireType")
        }
    }

    private fun readBytes(wireType: Int): ByteArray {
        require(wireType == 2) { "拾光仓库 v2 索引字段类型不匹配" }
        val length = readLength()
        val end = position + length
        if (length < 0 || end < position || end > bytes.size) throw EOFException("拾光仓库 v2 索引已截断")
        return bytes.copyOfRange(position, end).also { position = end }
    }

    private fun readLength(): Int {
        val length = readVarint()
        require(length <= Int.MAX_VALUE) { "拾光仓库 v2 索引字段过大" }
        return length.toInt()
    }

    private fun advance(count: Int) {
        val end = position + count
        if (count < 0 || end < position || end > bytes.size) throw EOFException("拾光仓库 v2 索引已截断")
        position = end
    }

    private fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (position >= bytes.size) throw EOFException("拾光仓库 v2 索引已截断")
            val value = bytes[position++].toInt() and 0xFF
            result = result or ((value and 0x7F).toLong() shl shift)
            if ((value and 0x80) == 0) return result
            shift += 7
        }
        error("拾光仓库 v2 索引包含过长的 varint")
    }
}

private fun ByteArray.sha256Hex(): String = MessageDigest.getInstance("SHA-256")
    .digest(this)
    .joinToString("") { byte -> "%02x".format(byte) }

data class ShiguangWarehouseSnapshot(
    val protocolVersion: Int,
    val versionId: String,
    val indexSha: String,
    val adapters: List<EduAdapter>
)
