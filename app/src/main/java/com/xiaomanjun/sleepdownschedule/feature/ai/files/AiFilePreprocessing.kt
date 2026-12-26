package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiAuthType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderConfig
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.ceil

interface ScheduleFilePreprocessor {
    suspend fun preprocess(file: AiImportFile, config: AiProviderConfig): PreprocessResult
}

internal data class SmartVisualPack(
    val images: List<RenderedPageImage>,
    val note: String = "",
    val totalPages: Int = images.size
)

internal class DefaultScheduleFilePreprocessor(private val context: Context) : ScheduleFilePreprocessor {
    override suspend fun preprocess(file: AiImportFile, config: AiProviderConfig): PreprocessResult {
        val plan = AiMaterialPlanner.plan(context, listOf(file), config)
        return when (val input = plan.initialInput) {
            is AiScheduleInput.ExtractedText -> PreprocessResult.Text(input.text, plan.routeMessage)
            is AiScheduleInput.RawFile -> PreprocessResult.Raw(file, input.bytes, plan.routeMessage)
            is AiScheduleInput.Attachments -> PreprocessResult.Images(input.images, plan.routeMessage, input.text)
            is AiScheduleInput.ImageBase64 -> PreprocessResult.Images(
                listOf(RenderedPageImage(0, input.mimeType, input.base64)),
                plan.routeMessage
            )
            is AiScheduleInput.CapturedPage -> PreprocessResult.Images(input.images, plan.routeMessage, input.text)
        }
    }
}

internal val AiProviderConfig.acceptsImportImages: Boolean
    get() = supportsVision && inputMode != AiInputMode.TEXT_ONLY

internal fun canSendNativePdf(config: AiProviderConfig): Boolean =
    config.authType != AiAuthType.ChatGptOAuth &&
        config.acceptsImportImages && config.supportsPdfDirect && config.supportsFileUpload &&
        config.inputMode != AiInputMode.IMAGE_URL_BASE64

internal fun canSendNativeFile(config: AiProviderConfig): Boolean {
    return config.supportsFileUpload &&
        config.inputMode == AiInputMode.RESPONSES_FILE &&
        config.endpointStyle == AiEndpointStyle.RESPONSES
}

internal fun extractAiImportTextPreview(file: AiImportFile): LocalAiDocumentText? = when {
    file.isIcs -> {
        val digest = buildIcsAiDigest(file.bytes)
        LocalAiDocumentText(
            text = digest.text,
            formatLabel = "ICS 日历",
            structuredSummary = digest.summary
        )
    }
    file.isLocalTextDocument -> extractLocalAiDocumentText(file.displayName, file.mimeType, file.bytes)
    else -> null
}

internal fun PreprocessResult.toScheduleInput(file: AiImportFile): AiScheduleInput {
    return when (this) {
        is PreprocessResult.Text -> AiScheduleInput.ExtractedText(text, file.displayName)
        is PreprocessResult.Images -> AiScheduleInput.Attachments(images, file.displayName, text)
        is PreprocessResult.Raw -> AiScheduleInput.RawFile(
            mimeType = if (file.isPdf) "application/pdf" else file.mimeType,
            fileName = file.displayName,
            bytes = bytes
        )
    }
}

internal fun InputStream.readBytesWithLimit(maxBytes: Int): ByteArray {
    require(maxBytes > 0) { "读取上限必须大于 0" }
    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        if (count == 0) continue
        require(total <= maxBytes - count) { "文件不能超过 20MB" }
        output.write(buffer, 0, count)
        total += count
    }
    return output.toByteArray()
}

internal fun compressAiImportImage(
    bytes: ByteArray,
    maxLongSide: Int = 1800,
    maxOutputBytes: Int = 1_500_000,
): ByteArray {
    val decoded = decodeOrientedBitmap(bytes, maxLongSide)
    var normalized: Bitmap? = null
    return try {
        normalized = scaleAndFlattenToOpaque(decoded, maxLongSide)
        if (normalized !== decoded) decoded.recycle()
        encodeJpegWithBudget(normalized!!, maxOutputBytes)
    } finally {
        if (normalized != null && !normalized!!.isRecycled) normalized!!.recycle()
        else if (!decoded.isRecycled) decoded.recycle()
    }
}

/**
 * Produces either 1 compressed full-frame image for standard proportions, or 1 overview + 2..4
 * overlapping high-resolution slices for ultra-long/wide screenshots so dense text stays sharp.
 */
internal fun renderSmartImagePack(
    bytes: ByteArray,
    startIndex: Int = 0,
    maxImages: Int = 5
): SmartVisualPack {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取图片，请另存为 JPEG 或 PNG 后重试" }
    if (maxImages <= 0) return SmartVisualPack(emptyList(), totalPages = 1)

    val orientation = readExifOrientation(bytes)
    val rotated = orientation in setOf(
        ExifInterface.ORIENTATION_ROTATE_90,
        ExifInterface.ORIENTATION_ROTATE_270,
        ExifInterface.ORIENTATION_TRANSPOSE,
        ExifInterface.ORIENTATION_TRANSVERSE
    )
    val rawW = if (rotated) bounds.outHeight else bounds.outWidth
    val rawH = if (rotated) bounds.outWidth else bounds.outHeight
    val longSide = maxOf(rawW, rawH)
    val shortSide = minOf(rawW, rawH).coerceAtLeast(1)
    val aspect = longSide.toFloat() / shortSide.toFloat()

    if (aspect <= 2.2f || longSide < 2200 || maxImages < 3) {
        val compressed = compressAiImportImage(bytes)
        val image = RenderedPageImage(startIndex, "image/jpeg", Base64.encodeToString(compressed, Base64.NO_WRAP))
        return SmartVisualPack(listOf(image), note = "", totalPages = 1)
    }

    // Ultra-long vertical or ultra-wide horizontal screenshot: overview + overlapping high-res bands.
    val decoded = decodeOrientedBitmap(bytes, maxLongSide = 4800)
    return try {
        val w = decoded.width
        val h = decoded.height
        val vertical = h >= w
        val sliceSlots = (maxImages - 1).coerceIn(2, 4)
        val idealSlices = ceil(aspect / 1.45f).toInt().coerceIn(2, sliceSlots)
        val overlapRatio = 0.10f
        val images = mutableListOf<RenderedPageImage>()

        val overviewBmp = scaleAndFlattenToOpaque(decoded, maxLongSide = 1400)
        try {
            val overviewBytes = encodeJpegWithBudget(overviewBmp, 900_000)
            images += RenderedPageImage(startIndex, "image/jpeg", Base64.encodeToString(overviewBytes, Base64.NO_WRAP))
        } finally {
            if (overviewBmp !== decoded && !overviewBmp.isRecycled) overviewBmp.recycle()
        }

        val axis = if (vertical) h else w
        val step = axis.toFloat() / idealSlices
        val overlap = (step * overlapRatio).toInt()
        for (i in 0 until idealSlices) {
            val startPos = (i * step - if (i == 0) 0 else overlap).toInt().coerceAtLeast(0)
            val endPos = ((i + 1) * step + if (i == idealSlices - 1) 0 else overlap).toInt().coerceAtMost(axis)
            val cropW = if (vertical) w else (endPos - startPos).coerceAtLeast(1)
            val cropH = if (vertical) (endPos - startPos).coerceAtLeast(1) else h
            val slice = Bitmap.createBitmap(
                decoded,
                if (vertical) 0 else startPos,
                if (vertical) startPos else 0,
                cropW,
                cropH
            )
            var flattened: Bitmap? = null
            try {
                flattened = scaleAndFlattenToOpaque(slice, maxLongSide = 1800)
                val encoded = encodeJpegWithBudget(flattened, 1_200_000)
                images += RenderedPageImage(
                    startIndex + images.size,
                    "image/jpeg",
                    Base64.encodeToString(encoded, Base64.NO_WRAP)
                )
            } finally {
                if (flattened != null && flattened !== slice && !flattened.isRecycled) flattened.recycle()
                if (!slice.isRecycled) slice.recycle()
            }
        }
        val axisLabel = if (vertical) "超长竖图" else "超宽横图"
        SmartVisualPack(
            images = images,
            note = "检测到${axisLabel}（${rawW}×${rawH}），首图是全局总览，后 ${idealSlices} 张为带 10% 重叠的高清分块图；相邻分块重叠区域仅用于衔接校对，请勿重复输出同一门课。",
            totalPages = 1
        )
    } finally {
        if (!decoded.isRecycled) decoded.recycle()
    }
}

internal fun hasMeaningfulImageBounds(bytes: ByteArray): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val w = bounds.outWidth
    val h = bounds.outHeight
    return w >= 48 && h >= 48 && w.toLong() * h.toLong() >= 10_000L
}

/**
 * Compresses real embedded document images (e.g. screenshots pasted inside XLSX/DOCX/PPTX),
 * filtering out tiny decorative icons (< 48px or < 10,000 pixels) so vision budget goes to real content.
 */
internal fun renderMeaningfulEmbeddedImages(
    embedded: List<ExtractedEmbeddedImage>,
    startIndex: Int = 0,
    maxImages: Int = 4
): List<Pair<ExtractedEmbeddedImage, RenderedPageImage>> {
    if (embedded.isEmpty() || maxImages <= 0) return emptyList()
    val result = mutableListOf<Pair<ExtractedEmbeddedImage, RenderedPageImage>>()
    for (item in embedded) {
        if (result.size >= maxImages) break
        if (!hasMeaningfulImageBounds(item.bytes)) continue
        val compressed = runCatching { compressAiImportImage(item.bytes, maxLongSide = 1600) }.getOrNull() ?: continue
        result += item to RenderedPageImage(
            pageIndex = startIndex + result.size,
            mimeType = "image/jpeg",
            base64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
        )
    }
    return result
}

internal fun readExifOrientation(bytes: ByteArray): Int = runCatching {
    ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
    )
}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

private fun decodeOrientedBitmap(bytes: ByteArray, maxLongSide: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取图片，请另存为 JPEG 或 PNG 后重试" }
    val orientation = readExifOrientation(bytes)
    val rawLongSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (rawLongSide / (sample * 2) >= maxLongSide) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
        "无法解码图片，请另存为 JPEG 或 PNG 后重试"
    }
    return orientDecodedImage(decoded, orientation)
}

private fun encodeJpegWithBudget(target: Bitmap, maxOutputBytes: Int): ByteArray {
    val qualities = intArrayOf(86, 76, 66, 56)
    var encoded = ByteArray(0)
    for (quality in qualities) {
        encoded = ByteArrayOutputStream().use { output ->
            check(target.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "图片压缩失败" }
            output.toByteArray()
        }
        if (encoded.size <= maxOutputBytes) break
    }
    return encoded
}

/** Takes ownership of the decoded bitmap, returning its upright representation. */
internal fun orientDecodedImage(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return bitmap
    }
    val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
}

private fun scaleAndFlattenToOpaque(source: Bitmap, maxLongSide: Int): Bitmap {
    val currentLongSide = maxOf(source.width, source.height).coerceAtLeast(1)
    val scale = if (currentLongSide > maxLongSide) maxLongSide.toFloat() / currentLongSide else 1f
    val targetWidth = (source.width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (source.height * scale).toInt().coerceAtLeast(1)
    if (!source.hasAlpha() && scale == 1f) return source
    val output = createBitmap(targetWidth, targetHeight)
    output.eraseColor(Color.WHITE)
    Canvas(output).drawBitmap(
        source,
        Rect(0, 0, source.width, source.height),
        Rect(0, 0, targetWidth, targetHeight),
        null
    )
    return output
}

internal fun encodeAgentImageAttachment(file: AiImportFile): AgentImageAttachment {
    require(file.isImage) { "请选择图片文件" }
    val compressed = compressAiImportImage(file.bytes)
    return AgentImageAttachment(
        mimeType = "image/jpeg",
        base64 = Base64.encodeToString(compressed, Base64.NO_WRAP),
        sourceName = file.displayName
    )
}

internal fun renderAiImportPreviewImages(
    context: Context,
    file: AiImportFile,
    maxPages: Int = 10
): List<RenderedPageImage> = when {
    file.isImage -> renderSmartImagePack(file.bytes, startIndex = 0, maxImages = maxPages.coerceAtLeast(1)).images
    file.isPdf -> renderSmartPdfPack(context, file, startIndex = 0, maxImages = maxPages.coerceAtLeast(1)).images
    file.isLocalTextDocument -> {
        val doc = runCatching { extractLocalAiDocumentText(file.displayName, file.mimeType, file.bytes) }.getOrNull()
        renderMeaningfulEmbeddedImages(doc?.embeddedImages.orEmpty(), maxImages = minOf(maxPages, 4)).map { it.second }
    }
    else -> emptyList()
}

/**
 * Vision-first PDF renderer (zero local PDF text extraction):
 * - 1..3 pages (within budget): renders every page in crisp high-res so short schedules finish in 1 turn.
 * - 4..100 pages: renders page 1 in high-res + numbered 3x3 Contact Sheet thumbnail grid(s) so the
 *   model locates the exact schedule/bell pages immediately and zooms in via VIEW_IMPORT_DETAIL.
 */
internal fun renderSmartPdfPack(
    context: Context,
    file: AiImportFile,
    startIndex: Int = 0,
    maxImages: Int = 4
): SmartVisualPack {
    val temp = File.createTempFile("sleepdown_ai_pdf_", ".pdf", context.cacheDir)
    return try {
        temp.writeBytes(file.bytes)
        ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount
                require(pageCount in 1..100) { "转图片的 PDF 需为 1–100 页，请仅选择课表所在页面" }
                if (maxImages <= 0) return SmartVisualPack(emptyList(), totalPages = pageCount)
                val budget = maxImages
                if (pageCount <= minOf(3, budget)) {
                    val images = (0 until pageCount).map { idx ->
                        renderSinglePdfPage(renderer, idx, startIndex + idx, maxLongSide = 1400)
                    }
                    return SmartVisualPack(
                        images = images,
                        note = "PDF 共 $pageCount 页，已在本机逐页转为高清图片。",
                        totalPages = pageCount
                    )
                }

                val images = mutableListOf<RenderedPageImage>()
                images += renderSinglePdfPage(renderer, 0, startIndex, maxLongSide = 1400)
                if (budget == 1 || pageCount == 1) {
                    return SmartVisualPack(
                        images = images,
                        note = "PDF 共 $pageCount 页，首图展示第 1 页；其余页面请用 VIEW_IMPORT_DETAIL(page=2..$pageCount) 查看。",
                        totalPages = pageCount
                    )
                }

                // Pack pages 2..N into 3x3 numbered contact sheet thumbnails within remaining budget.
                val maxSheets = minOf(budget - 1, 2)
                var nextPage = 1
                val coveredStart = 2
                var coveredEnd = 1
                for (sheetIdx in 0 until maxSheets) {
                    if (nextPage >= pageCount) break
                    val endExclusive = minOf(pageCount, nextPage + 9)
                    val sheetImage = renderPdfContactSheet(
                        renderer = renderer,
                        pageRange = nextPage until endExclusive,
                        imageIndex = startIndex + images.size
                    )
                    images += sheetImage
                    coveredEnd = endExclusive
                    nextPage = endExclusive
                }
                val moreNote = if (coveredEnd < pageCount) {
                    "第 ${coveredEnd + 1}–$pageCount 页未在总览中展开，也可直接按页码调用 VIEW_IMPORT_DETAIL 查看。"
                } else ""
                SmartVisualPack(
                    images = images,
                    note = "PDF 共 $pageCount 页：第 1 张为第 1 页高清图，后续缩略图总览覆盖第 $coveredStart–$coveredEnd 页（左上角标有 P2–P$coveredEnd 页码）。请先定位课表与作息所在页码，再调用 VIEW_IMPORT_DETAIL(page=页码) 查看高清整页或局部裁切。$moreNote",
                    totalPages = pageCount
                )
            }
        }
    } finally {
        temp.delete()
    }
}

private fun renderSinglePdfPage(
    renderer: PdfRenderer,
    pageIndex: Int,
    outputIndex: Int,
    maxLongSide: Int
): RenderedPageImage = renderer.openPage(pageIndex).use { page ->
    val scale = maxLongSide.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1)
    val width = (page.width * scale).toInt().coerceAtLeast(1)
    val height = (page.height * scale).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(width, height)
    val bytes = try {
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        encodeJpegWithBudget(bitmap, 1_200_000)
    } finally {
        bitmap.recycle()
    }
    RenderedPageImage(outputIndex, "image/jpeg", Base64.encodeToString(bytes, Base64.NO_WRAP))
}

private fun renderPdfContactSheet(
    renderer: PdfRenderer,
    pageRange: IntRange,
    imageIndex: Int
): RenderedPageImage {
    val pages = pageRange.toList()
    val cols = when {
        pages.size <= 2 -> pages.size
        pages.size <= 4 -> 2
        else -> 3
    }
    val rows = ceil(pages.size.toFloat() / cols).toInt().coerceAtLeast(1)
    val cellW = 480
    val cellH = 480
    val padding = 16
    val canvasW = cols * cellW + (cols + 1) * padding
    val canvasH = rows * cellH + (rows + 1) * padding
    val sheet = createBitmap(canvasW, canvasH)
    return try {
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(245, 246, 248))
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(205, 210, 218)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 22, 28, 36)
            style = Paint.Style.FILL
        }
        val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            isFakeBoldText = true
        }
        pages.forEachIndexed { idx, pdfPageIdx ->
            val col = idx % cols
            val row = idx / cols
            val left = padding + col * (cellW + padding)
            val top = padding + row * (cellH + padding)
            val cellRect = Rect(left, top, left + cellW, top + cellH)
            canvas.drawRect(cellRect, Paint().apply { color = Color.WHITE })
            renderer.openPage(pdfPageIdx).use { page ->
                val fitScale = minOf(
                    (cellW - 8).toFloat() / page.width.coerceAtLeast(1),
                    (cellH - 8).toFloat() / page.height.coerceAtLeast(1)
                )
                val renderW = (page.width * fitScale).toInt().coerceAtLeast(1)
                val renderH = (page.height * fitScale).toInt().coerceAtLeast(1)
                val thumb = createBitmap(renderW, renderH)
                try {
                    thumb.eraseColor(Color.WHITE)
                    page.render(thumb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val dstLeft = left + (cellW - renderW) / 2
                    val dstTop = top + (cellH - renderH) / 2
                    canvas.drawBitmap(thumb, dstLeft.toFloat(), dstTop.toFloat(), null)
                } finally {
                    thumb.recycle()
                }
            }
            canvas.drawRect(cellRect, borderPaint)
            val label = "P${pdfPageIdx + 1}"
            val textWidth = badgeText.measureText(label)
            val pill = RectF(
                left + 8f,
                top + 8f,
                left + 8f + textWidth + 20f,
                top + 44f
            )
            canvas.drawRoundRect(pill, 8f, 8f, badgeBg)
            canvas.drawText(label, pill.left + 10f, pill.bottom - 9f, badgeText)
        }
        val encoded = encodeJpegWithBudget(sheet, 1_100_000)
        RenderedPageImage(imageIndex, "image/jpeg", Base64.encodeToString(encoded, Base64.NO_WRAP))
    } finally {
        sheet.recycle()
    }
}
