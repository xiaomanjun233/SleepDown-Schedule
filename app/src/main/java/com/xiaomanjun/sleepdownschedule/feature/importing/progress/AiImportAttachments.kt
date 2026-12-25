package com.xiaomanjun.sleepdownschedule.feature.importing.progress

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.UnevenRoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.core.ui.text.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.conversation.AgentMessageActionBar
import com.xiaomanjun.sleepdownschedule.feature.importing.AiEduImportProgress
import com.xiaomanjun.sleepdownschedule.feature.importing.history.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xiaomanjun.sleepdownschedule.feature.ai.files.RenderedPageImage

internal data class AiEduAttachmentPreview(
    val title: String,
    val text: String = "",
    val images: List<RenderedPageImage> = emptyList()
)

internal data class AiEduAttachmentPreviewRequest(
    val attachment: AiEduAttachmentPreview,
    val sourceBounds: Rect
)

@Composable
internal fun AiEduUserMessage(
    progress: AiEduImportProgress,
    textColor: Color,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    showAttachment: Boolean,
    includeAttachment: Boolean = true,
    onPreview: (AiEduAttachmentPreviewRequest) -> Unit,
    onRecall: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    val defaultAttachmentTitle = stringResource(
        if (progress.screenshotPreviews.isNotEmpty()) R.string.import_attachment_screenshot
        else R.string.import_attachment_text
    )
    val attachment = remember(progress.attachmentTitle, progress.pageText, progress.screenshotPreviews, defaultAttachmentTitle) {
        AiEduAttachmentPreview(
            title = progress.attachmentTitle.ifBlank { defaultAttachmentTitle },
            text = progress.pageText,
            images = progress.screenshotPreviews
        )
    }
    val hasAttachment = attachment.text.isNotBlank() || attachment.images.isNotEmpty()
    var attachmentSize by remember(attachment) { mutableStateOf(IntSize.Zero) }
    var attachmentBounds by remember(attachment) { mutableStateOf(Rect.Zero) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (includeAttachment && hasAttachment) {
            if (showAttachment || attachmentSize == IntSize.Zero) {
                AiEduLiquidPanel(
                    backdrop = backdrop,
                    config = config,
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .onGloballyPositioned {
                            attachmentSize = it.size
                            attachmentBounds = it.boundsInRoot()
                        }
                        .clickable {
                            if (attachmentBounds.width > 0f) {
                                onPreview(AiEduAttachmentPreviewRequest(attachment, attachmentBounds))
                            }
                        },
                    shape = RoundedRectangle(20.dp)
                ) {
                    AiEduAttachmentCardContent(attachment = attachment, textColor = textColor)
                }
            } else {
                Spacer(
                    Modifier.size(
                        width = with(density) { attachmentSize.width.toDp() },
                        height = with(density) { attachmentSize.height.toDp() }
                    )
                )
            }
        }
        if (progress.userPrompt.isNotBlank()) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .wrapContentWidth(Alignment.End)
                        .clip(UnevenRoundedRectangle(22.dp, 22.dp, 6.dp, 22.dp))
                        .background(if (appUsesDarkTheme(config)) Color(0xFF142D49) else Color(0xFFDCEBFF))
                ) {
                    SelectionContainer {
                        Text(
                            progress.userPrompt,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            color = textColor,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                AgentMessageActionBar(
                    copyText = progress.userPrompt,
                    tint = textColor,
                    onRecall = onRecall
                )
            }
        }
    }
}

@Composable
private fun AiEduAttachmentCardContent(
    attachment: AiEduAttachmentPreview,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AiEduAttachmentThumbnail(
            attachment = attachment,
            modifier = Modifier.size(width = 44.dp, height = 50.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                attachment.title,
                color = textColor,
                style = AiImportTextStyles.SmallTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (attachment.images.isNotEmpty()) {
                    stringResource(R.string.import_attachment_pages_preview, attachment.images.size)
                } else {
                    stringResource(R.string.import_attachment_chars_preview, attachment.text.length)
                },
                color = LocalAiImportTextColors.current.muted,
                style = AiImportTextStyles.Caption,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AiEduAttachmentThumbnail(
    attachment: AiEduAttachmentPreview,
    modifier: Modifier = Modifier
) {
    val image = attachment.images.firstOrNull()
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, image?.base64) {
        value = image?.let {
            withContext(Dispatchers.Default) {
                runCatching {
                    val bytes = Base64.decode(it.base64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedRectangle(12.dp))
            .background(Color(0xFF0A84FF).copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = stringResource(R.string.import_attachment_thumb_desc, attachment.title),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_image_attachment),
                contentDescription = null,
                tint = Color(0xFF0A84FF),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun AiEduAttachmentMorphOverlay(
    request: AiEduAttachmentPreviewRequest,
    rootSize: IntSize,
    textColor: Color,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    backgroundZoom: Animatable<Float, AnimationVector1D>,
    onSourceHandoff: () -> Unit,
    onClosed: () -> Unit
) {
    if (rootSize == IntSize.Zero) return
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember(request) { Animatable(0f) }
    var closing by remember(request) { mutableStateOf(false) }
    val target = Rect(0f, 0f, rootSize.width.toFloat(), rootSize.height.toFloat())
    val screenCornerRadiusPx = deviceScreenCornerRadiusPx()
    val morphProgress = progress.value.coerceIn(0f, 1f)
    val source = request.sourceBounds
    val rect = Rect(
        left = source.left + (target.left - source.left) * morphProgress,
        top = source.top + (target.top - source.top) * morphProgress,
        right = source.right + (target.right - source.right) * morphProgress,
        bottom = source.bottom + (target.bottom - source.bottom) * morphProgress
    )
    val sourceHandoff = aiAttachmentPreviewSmoothStep(0.06f, 0.32f, morphProgress)
    val sourceAlpha = 1f - sourceHandoff
    val sourceScale = 1f - 0.018f * sourceHandoff
    val contentReveal = aiAttachmentPreviewSmoothStep(0.14f, 0.82f, morphProgress)
    val contentMotionBlurPx =
        detailMotionBlurRadiusDp(morphProgress) * 0.65f * density.density
    val sourceCornerRadiusPx = with(density) { 20.dp.toPx() }
    val cornerRadiusPx = sourceCornerRadiusPx +
        (screenCornerRadiusPx - sourceCornerRadiusPx) * morphProgress
    val fullyOpen = morphProgress >= 0.999f
    val renderedCornerRadiusPx = if (fullyOpen) 0f else cornerRadiusPx
    val shellColor = if (appUsesDarkTheme(config)) Color(0xFF202124) else Color(0xFFF7F7F8)
    fun dismiss() {
        if (!closing) {
            closing = true
            scope.launch {
                coroutineScope {
                    launch {
                        progress.animateTo(
                            0f,
                            tween(
                                AiAttachmentPreviewCloseDurationMillis,
                                easing = AiAttachmentPreviewCloseEasing
                            )
                        )
                    }
                    launch {
                        backgroundZoom.animateTo(
                            1f,
                            tween(
                                AiAttachmentPreviewBackgroundDurationMillis,
                                easing = AiAttachmentPreviewCloseEasing
                            )
                        )
                    }
                }
                onClosed()
            }
        }
    }
    LaunchedEffect(request) {
        // The overlay first commits an exact copy of the source card. Only then is the
        // original card removed from the list, matching the established Agent handoff.
        withFrameNanos { }
        onSourceHandoff()
        withFrameNanos { }
        coroutineScope {
            launch {
                progress.animateTo(
                    1f,
                    tween(
                        AiAttachmentPreviewOpenDurationMillis,
                        easing = AiAttachmentPreviewOpenEasing
                    )
                )
            }
            launch {
                backgroundZoom.animateTo(
                    AiAttachmentPreviewBackgroundScale,
                    tween(
                        AiAttachmentPreviewBackgroundDurationMillis,
                        delayMillis = 24,
                        easing = AiAttachmentPreviewOpenEasing
                    )
                )
            }
        }
    }
    BackHandler(onBack = ::dismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f * morphProgress))
            .clickable(onClick = ::dismiss)
    )
    Box(
        Modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(
                with(density) { rect.width.toDp() },
                with(density) { rect.height.toDp() }
            )
            .graphicsLayer {
                clip = !fullyOpen
                shape = RoundedRectangle(with(density) { renderedCornerRadiusPx.toDp() })
            }
            .background(
                color = shellColor,
                shape = RoundedRectangle(with(density) { renderedCornerRadiusPx.toDp() })
            )
            .clickable(enabled = false) {}
    ) {
        if (sourceAlpha > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = sourceAlpha
                        scaleX = sourceScale
                        scaleY = sourceScale
                    }
            ) {
                AiEduAttachmentCardContent(
                    attachment = request.attachment,
                    textColor = textColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        AiEduLiquidPanel(
            backdrop = backdrop,
            config = config,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentReveal
                    translationY = (1f - contentReveal) * 12.dp.toPx()
                    scaleX = 0.97f + 0.03f * contentReveal
                    scaleY = 0.97f + 0.03f * contentReveal
                    compositingStrategy = if (contentMotionBlurPx > 0.01f) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                    renderEffect = platformMotionBlurRenderEffect(contentMotionBlurPx)
                },
            shape = RoundedRectangle(0.dp)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = 34.dp, start = 16.dp, end = 16.dp, bottom = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(request.attachment.title, modifier = Modifier.weight(1f), color = textColor, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.action_done), modifier = Modifier.clickable(onClick = ::dismiss).padding(12.dp), color = controlAccentColor(Color(0xFF0A84FF)), fontWeight = FontWeight.SemiBold)
                }
                SleepDownLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (request.attachment.text.isNotBlank()) item(key = "attachment-text") {
                        Text(request.attachment.text, color = textColor, style = AiImportTextStyles.Progress)
                    }
                    itemsIndexed(
                        items = request.attachment.images,
                        key = { _, image -> image.pageIndex }
                    ) { index, image ->
                        AiEduPreviewImage(image, stringResource(R.string.import_attachment_page_desc, index + 1))
                    }
                }
            }
        }
    }

}

private const val AiAttachmentPreviewOpenDurationMillis = 430
private const val AiAttachmentPreviewCloseDurationMillis = 360
private const val AiAttachmentPreviewBackgroundDurationMillis = 280
private const val AiAttachmentPreviewBackgroundScale = 1.04f
private val AiAttachmentPreviewOpenEasing = CubicBezierEasing(0.20f, 0f, 0f, 1f)
private val AiAttachmentPreviewCloseEasing = CubicBezierEasing(0.40f, 0f, 0.20f, 1f)

private fun aiAttachmentPreviewSmoothStep(start: Float, end: Float, value: Float): Float {
    val normalized = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return normalized * normalized * (3f - 2f * normalized)
}

@Composable
internal fun deviceScreenCornerRadiusPx(): Float =
    com.xiaomanjun.sleepdownschedule.core.ui.interaction.deviceScreenCornerRadiusPx()

@Composable
private fun AiEduPreviewImage(image: RenderedPageImage, description: String) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, image.base64) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(image.base64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = description,
            modifier = Modifier.fillMaxWidth().clip(RoundedRectangle(20.dp)),
            contentScale = ContentScale.FillWidth
        )
    }
}
