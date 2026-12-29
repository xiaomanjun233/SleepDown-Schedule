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
