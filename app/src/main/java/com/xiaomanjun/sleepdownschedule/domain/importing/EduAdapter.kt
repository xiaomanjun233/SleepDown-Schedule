package com.xiaomanjun.sleepdownschedule.domain.importing

data class EduSchool(
    val id: String,
    val name: String,
    val folder: String,
    val initial: String = "#"
)

enum class EduAdapterSource {
    SHIGUANG,
    AI_DOCK
}

data class EduAdapter(
    val school: EduSchool,
    val adapterId: String,
    val adapterName: String,
    val category: String,
    val assetJsPath: String,
    val importUrl: String,
    val maintainer: String,
    val description: String,
    val warehouseGeneration: String = "",
    val source: EduAdapterSource = EduAdapterSource.SHIGUANG,
    val scriptSha256: String = ""
) {
    val displayName: String = "${school.name} · $adapterName"
}

fun EduAdapter.toIntentKey(): String = listOf(
    school.id,
    school.name,
    school.folder,
    school.initial,
    adapterId,
    adapterName,
    category,
    assetJsPath,
    importUrl,
    maintainer,
    description,
    warehouseGeneration,
    source.name,
    scriptSha256
).joinToString("\u001F")

fun eduAdapterFromIntentKey(value: String?): EduAdapter? {
    val parts = value?.split("\u001F") ?: return null
    if (parts.size < 11) return null
    val source = parts.getOrNull(12)
        ?.let { raw -> runCatching { EduAdapterSource.valueOf(raw) }.getOrNull() }
        ?: EduAdapterSource.SHIGUANG
    return EduAdapter(
        school = EduSchool(parts[0], parts[1], parts[2], parts[3]),
        adapterId = parts[4],
        adapterName = parts[5],
        category = parts[6],
        assetJsPath = parts[7],
        importUrl = parts[8],
        maintainer = parts[9],
        description = parts[10],
        warehouseGeneration = parts.getOrElse(11) { "" },
        source = source,
        scriptSha256 = parts.getOrElse(13) { "" }
    )
}

sealed interface EduBridgeInteractionRequest {
    val requestId: String

    data class Alert(
        override val requestId: String,
        val title: String,
        val message: String,
        val confirmText: String
    ) : EduBridgeInteractionRequest

    data class Prompt(
        override val requestId: String,
        val title: String,
        val message: String,
        val defaultValue: String,
        val validator: String?
    ) : EduBridgeInteractionRequest

    data class SingleSelection(
        override val requestId: String,
        val title: String,
        val options: List<String>,
        val defaultIndex: Int
    ) : EduBridgeInteractionRequest
}
