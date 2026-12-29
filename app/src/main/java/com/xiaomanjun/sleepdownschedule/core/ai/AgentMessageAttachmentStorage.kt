package com.xiaomanjun.sleepdownschedule.core.ai

import android.content.Context
import java.io.File

private val AgentAttachmentMarkerRegex =
    Regex("""^\[\[agent_image:([A-Za-z0-9._-]+)]]\r?\n?""")

private val ManagedAgentAttachmentFileRegex =
    Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.(?:jpg|png|webp)$")

internal fun parseAgentAttachmentFileNames(content: String): List<String> {
    val names = mutableListOf<String>()
    var remaining = content
    while (true) {
        val match = AgentAttachmentMarkerRegex.find(remaining) ?: break
        names += match.groupValues[1]
        remaining = remaining.removeRange(match.range)
    }
    return names
}

internal fun orphanedManagedAgentAttachmentNames(
    existingNames: Set<String>,
    referencedNames: Set<String>
): Set<String> = existingNames.filterTo(linkedSetOf()) { name ->
    ManagedAgentAttachmentFileRegex.matches(name) && name !in referencedNames
}

internal fun cleanupOrphanedAgentAttachments(
    context: Context,
    referencedMessageContents: Iterable<String>
): Int {
    val directory = File(context.applicationContext.filesDir, "agent_attachments")
    if (!directory.isDirectory) return 0
    val referencedNames = referencedMessageContents
        .flatMap(::parseAgentAttachmentFileNames)
        .toSet()
    val existingNames = directory.listFiles()
        ?.asSequence()
        ?.filter(File::isFile)
        ?.map(File::getName)
        ?.toSet()
        .orEmpty()
    var deleted = 0
    orphanedManagedAgentAttachmentNames(existingNames, referencedNames).forEach { fileName ->
        if (runCatching { File(directory, fileName).delete() }.getOrDefault(false)) {
            deleted += 1
        }
    }
    return deleted
}
