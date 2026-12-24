package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import android.net.Uri
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportBatchBytes
import com.xiaomanjun.sleepdownschedule.feature.ai.files.MaxAiImportFiles
import com.xiaomanjun.sleepdownschedule.feature.ai.files.encodeAgentImageAttachment
import com.xiaomanjun.sleepdownschedule.feature.ai.files.loadAiImportFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The byte budget covers the compressed images of the whole message, including earlier picks. */
internal suspend fun appendAgentImages(
    context: Context,
    uris: List<Uri>,
    previous: List<AgentImageAttachment>
): List<AgentImageAttachment> = withContext(Dispatchers.IO) {
    val files = loadAiImportFiles(context, uris)
    require(previous.size + files.size <= MaxAiImportFiles) {
        context.getString(R.string.assistant_image_max_count, MaxAiImportFiles)
    }
    var bytes = previous.sumOf { it.encodedImageBytes() }
    previous + files.map { file ->
        ensureActive()
        val image = encodeAgentImageAttachment(file)
        bytes += image.encodedImageBytes()
        require(bytes <= MaxAiImportBatchBytes) {
            context.getString(R.string.assistant_image_max_size)
        }
        image
    }
}

private fun AgentImageAttachment.encodedImageBytes(): Long {
    val padding = when {
        base64.endsWith("==") -> 2
        base64.endsWith("=") -> 1
        else -> 0
    }
    return base64.length.toLong() / 4 * 3 - padding
}
