package com.xiaomanjun.sleepdownschedule.feature.ai.files

import android.content.Context
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiInputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderConfig

internal const val MaxFirstTurnVisionImages = 6

internal data class PlannedMaterialImport(
    val files: List<AiImportFile>,
    val initialInput: AiScheduleInput,
    val previewText: String,
    val previewImages: List<RenderedPageImage>,
    val pdfs: List<AiScheduleInput.RawFile>,
    val requiresVision: Boolean,
    val requiresNativePdf: Boolean,
    val routeMessage: String,
    val confirmationMessage: String
)

/**
 * Single source of truth for multimodal file import planning across single-file, multi-file,
 * preview confirmation, and runtime execution.
 *
 * Input handling by material type:
 * - L1 plain text/data: exact text + on-demand inspect/search/JS transform (never rasterized).
 * - L2 rich Office/HTML/external ICS: typed structured grids (preserving merges, Excel date/time
 *   formats, hidden rows, and ICS time-slot proportions) + real embedded images (never fake bitmaps).
 * - L3 images/PDF: native PDF when supported; otherwise smart vision budget (full high-res for
 *   short 1-3p PDFs, numbered Contact Sheet thumbnails for 4+p PDFs, and overlapping slices for
 *   ultra-long screenshots) backed by high-res VIEW_IMPORT_DETAIL region cropping.
 */
internal object AiMaterialPlanner {
    /** Fast bounds-only vision probe for managed AI failover routing before full preprocessing. */
    fun probeRequiresVision(file: AiImportFile, config: AiProviderConfig): Boolean {
        if (file.isImage || file.isPdf) return true
        if (!file.isLocalTextDocument) return false
        val doc = runCatching {
            extractLocalAiDocumentText(file.displayName, file.mimeType, file.bytes)
        }.getOrNull() ?: return false
        if (doc.embeddedImages.isEmpty()) return false
        val hasMeaningfulImage = doc.embeddedImages.any { hasMeaningfulImageBounds(it.bytes) }
        if (!hasMeaningfulImage) return false
        val hasSubstantialText = doc.text.isNotBlank() &&
            !doc.text.startsWith("【XLSX 工作簿】未检测到单元格文字") &&
            !doc.text.startsWith("【内嵌图片】")
        return !hasSubstantialText || config.acceptsImportImages
    }

    fun plan(
        context: Context,
        files: List<AiImportFile>,
        config: AiProviderConfig
    ): PlannedMaterialImport {
        require(files.size in 1..MaxAiImportFiles) { "每次请选择 1–$MaxAiImportFiles 个文件" }
        require(files.sumOf { it.bytes.size.toLong() } <= MaxAiImportBatchBytes) { "这组文件总大小不能超过 40MB" }
        files.forEach { file ->
            require(file.bytes.size <= MaxAiImportFileBytes) { "${file.displayName} 超过 20MB" }
        }

        val directPdf = canSendNativePdf(config)
        val visionAllowed = config.acceptsImportImages
        val singleFile = files.size == 1

        // Single non-text binary file with explicit RESPONSES_FILE native passthrough.
        if (singleFile) {
            val only = files.single()
            if (!only.isIcs && !only.isLocalTextDocument && !only.isPdf && !only.isImage) {
                if (canSendNativeFile(config)) {
                    val raw = AiScheduleInput.RawFile(only.mimeType, only.displayName, only.bytes)
                    val route = "确认后会将完整原文件和文件名发送给模型服务商，请先移除无关信息。"
                    return PlannedMaterialImport(
                        files = files,
                        initialInput = raw,
                        previewText = buildSingleFileSummaryHeader(only),
                        previewImages = emptyList(),
                        pdfs = emptyList(),
                        requiresVision = false,
                        requiresNativePdf = false,
                        routeMessage = route,
                        confirmationMessage = route
                    )
                }
                error(
                    "暂不支持该文件类型。请使用 PDF、图片、XLSX、CSV、TSV、TXT、Markdown、JSON、XML、HTML、DOCX、PPTX、ODS 或 ICS；" +
                        "旧版 XLS/DOC/PPT 请先另存为新版格式或 CSV。"
                )
            }
        }

        // Compute dynamic visual budget per visual-capable file so small multi-file sets fit Turn 1.
        var remainingVisualFiles = files.count { it.isImage || (it.isPdf && !directPdf) }
        var remainingVisionBudget = if (visionAllowed) MaxFirstTurnVisionImages else 0
        val images = mutableListOf<RenderedPageImage>()
        val pdfs = mutableListOf<AiScheduleInput.RawFile>()
        val routeHints = linkedSetOf<String>()
        var requiresVision = false
        var requiresNativePdf = false
        var hasPdfContactSheet = false
        var hasLongImageSlices = false
        var hasEmbeddedDocImages = false
        var hasExternalIcsInference = false
        var hasDeferredImages = false

        val perFileTextBudget = if (singleFile) MaxAiExtractedDocumentChars else (48_000 / files.size)
        val manifestText = buildString {
            if (!singleFile) {
                appendLine(
                    "共 ${files.size} 个文件。PDF 原件直接阅读附件；表格/文档/日历已保留结构，可用 READ_IMPORT_MATERIAL 按 file/mode/sheet/range/query 探测或检索，用 VIEW_IMPORT_DETAIL 按 file 和 page 查看高清整页或局部细节。"
                )
            }
            files.forEachIndexed { index, file ->
                if (!singleFile) appendLine("\n[文件 ${index + 1}] ${file.displayName}")

                when {
                    file.isPdf -> {
                        if (directPdf) {
                            requiresNativePdf = true
                            requiresVision = true
                            pdfs += file.asPdfInput()
                            routeHints += "PDF 原件直传"
                            if (!singleFile) appendLine("附第 ${pdfs.size} 份完整 PDF 原文件。")
                        } else {
                            require(visionAllowed) {
                                "当前模型无法接收 PDF 或页面图片，请切换支持视觉的模型或选择文字材料。"
                            }
                            requiresVision = true
                            val fileBudget = allocateFileVisionBudget(
                                remainingBudget = remainingVisionBudget,
                                remainingVisualFiles = remainingVisualFiles.coerceAtLeast(1),
                                preferred = if (singleFile) 3 else 2
                            )
                            remainingVisualFiles = (remainingVisualFiles - 1).coerceAtLeast(0)
                            val pack = renderSmartPdfPack(
                                context = context,
                                file = file,
                                startIndex = images.size,
                                maxImages = fileBudget
                            )
                            images += pack.images
                            remainingVisionBudget = (remainingVisionBudget - pack.images.size).coerceAtLeast(0)
                            val contactSheet = pack.totalPages > pack.images.size && pack.images.size > 1
                            if (contactSheet) hasPdfContactSheet = true
                            routeHints += when {
                                contactSheet -> "PDF 首页+缩略图目录"
                                pack.totalPages > pack.images.size -> "PDF 按页查看"
                                else -> "PDF 逐页高清图"
                            }
                            if (pack.images.isEmpty()) {
                                hasDeferredImages = true
                                appendLine("PDF 共 ${pack.totalPages} 页，首轮未附图。请用 VIEW_IMPORT_DETAIL(file=${index + 1}, page=1..${pack.totalPages}) 核对。")
                            }
                            if (pack.note.isNotBlank()) appendLine(pack.note)
                        }
                    }

                    file.isImage -> {
                        require(config.inputMode != AiInputMode.TEXT_ONLY) { "当前输入模式为仅本地文本，无法解析图片课表。" }
                        require(config.supportsVision) {
                            "当前模型不支持图片输入。请换视觉模型，或选择 XLSX、CSV、DOCX 等文字材料。"
                        }
                        requiresVision = true
                        val fileBudget = allocateFileVisionBudget(
                            remainingBudget = remainingVisionBudget,
                            remainingVisualFiles = remainingVisualFiles.coerceAtLeast(1),
                            preferred = if (singleFile) 5 else 3
                        )
                        remainingVisualFiles = (remainingVisualFiles - 1).coerceAtLeast(0)
                        val pack = renderSmartImagePack(
                            bytes = file.bytes,
                            startIndex = images.size,
                            maxImages = fileBudget
                        )
                        images += pack.images
                        remainingVisionBudget = (remainingVisionBudget - pack.images.size).coerceAtLeast(0)
                        if (pack.images.size > 1) hasLongImageSlices = true
                        if (pack.images.isEmpty()) {
                            hasDeferredImages = true
                            appendLine("首轮未附此图，提交课表前请用 VIEW_IMPORT_DETAIL(file=${index + 1}, page=1) 核对。")
                        }
                        routeHints += if (pack.images.size > 1) "超长图全局+重叠分块" else "图片视觉输入"
                        if (pack.note.isNotBlank()) appendLine(pack.note)
                    }

                    file.isIcs -> {
                        val digest = buildIcsAiDigest(file.bytes)
                        if (!digest.hasSleepDownPeriods) hasExternalIcsInference = true
                        routeHints += if (digest.hasSleepDownPeriods) "ICS 结构摘要" else "ICS 时段占比+节次推理"
                        appendLine(digest.text.take(perFileTextBudget))
                        if (digest.text.length > perFileTextBudget) {
                            appendLine("（日历摘要未展示完，请用 READ_IMPORT_MATERIAL 按 file=${index + 1} 和 offset/query 继续读取。）")
                        }
                    }

                    file.isLocalTextDocument -> {
                        val doc = extractLocalAiDocumentText(file.displayName, file.mimeType, file.bytes)
                            ?: error("无法从 ${file.displayName} 提取文字或图片")
                        val embedded = doc.embeddedImages.filter { hasMeaningfulImageBounds(it.bytes) }
                        val docImages = if (embedded.isNotEmpty()) {
                            val budget = allocateFileVisionBudget(remainingVisionBudget, remainingVisualFiles + 1, if (singleFile) 4 else 2)
                            if (visionAllowed && budget > 0) {
                                renderMeaningfulEmbeddedImages(embedded, startIndex = images.size, maxImages = budget)
                            } else emptyList()
                        } else emptyList()

                        val hasSubstantialText = doc.text.isNotBlank() &&
                            !doc.text.startsWith("【XLSX 工作簿】未检测到单元格文字") &&
                            !doc.text.startsWith("【内嵌图片】")
                        if (!hasSubstantialText && doc.embeddedImages.isNotEmpty() && !visionAllowed) {
                            throw IllegalArgumentException(
                                "${file.displayName} 中只有内嵌图片，没有单元格或正文文字，请切换支持图片输入的视觉模型。"
                            )
                        }
                        if (visionAllowed && embedded.isNotEmpty()) {
                            requiresVision = true
                            hasEmbeddedDocImages = true
                            images += docImages.map { it.second }
                            remainingVisionBudget = (remainingVisionBudget - docImages.size).coerceAtLeast(0)
                            routeHints += "${doc.formatLabel}（结构+内嵌图）"
                        } else {
                            routeHints += doc.structuredSummary ?: doc.formatLabel
                        }

                        if (!singleFile && doc.structuredSummary != null) {
                            appendLine("材料结构：${doc.structuredSummary}")
                        }
                        if (visionAllowed && embedded.isNotEmpty()) {
                            if (docImages.size < embedded.size) hasDeferredImages = true
                            appendLine(
                                "文档含 ${embedded.size} 张内嵌图片，首轮附 ${docImages.size} 张。请用 VIEW_IMPORT_DETAIL(file=${if (singleFile) 0 else index + 1}, page=1..${embedded.size}) 核对其余图片和细节。"
                            )
                        } else if (doc.embeddedImages.isNotEmpty() && !visionAllowed) {
                            appendLine("（文档另含 ${doc.embeddedImages.size} 张内嵌图片，当前模型不支持图片输入，已仅发送文字与表格结构。）")
                        }

                        appendLine(doc.text.take(perFileTextBudget))
                        if (doc.text.length > perFileTextBudget) {
                            appendLine("（内容未展示完，请使用 READ_IMPORT_MATERIAL 按 file=${if (singleFile) 0 else index + 1}、mode=overview/region/search 或 offset 继续读取。）")
                        }
                    }

                    else -> {
                        error("无法在本机读取 ${file.displayName}，请另存为 PDF、图片、XLSX、DOCX、CSV、HTML 或 ICS。")
                    }
                }
            }
        }.trim()

        val initialInput: AiScheduleInput = when {
            singleFile && pdfs.size == 1 && images.isEmpty() -> pdfs.single()
            images.isEmpty() && pdfs.isEmpty() -> AiScheduleInput.ExtractedText(
                text = manifestText,
                sourceName = if (singleFile) files.single().displayName else "多文件课表"
            )
            else -> AiScheduleInput.Attachments(
                images = images,
                sourceName = if (singleFile) files.single().displayName else "多文件课表",
                text = manifestText,
                pdfs = pdfs
            )
        }

        val routeMessage = buildRouteMessage(
            files = files,
            directPdf = requiresNativePdf,
            hasPdfContactSheet = hasPdfContactSheet,
            hasLongImageSlices = hasLongImageSlices,
            hasEmbeddedDocImages = hasEmbeddedDocImages,
            hasExternalIcsInference = hasExternalIcsInference,
            routeHints = routeHints
        )
        val confirmationMessage = buildConfirmationMessage(
            files = files,
            directPdf = requiresNativePdf,
            hasPdfContactSheet = hasPdfContactSheet,
            hasLongImageSlices = hasLongImageSlices,
            hasEmbeddedDocImages = hasEmbeddedDocImages,
            hasExternalIcsInference = hasExternalIcsInference,
            hasDeferredImages = hasDeferredImages
        )
        val previewText = if (singleFile) {
            buildString {
                append(buildSingleFileSummaryHeader(files.single()))
                if (manifestText.isNotBlank()) {
                    appendLine()
                    append(manifestText.take(MaxAiExtractedDocumentChars))
                }
            }.trim()
        } else {
            manifestText
        }

        return PlannedMaterialImport(
            files = files,
            initialInput = initialInput,
            previewText = previewText,
            previewImages = images,
            pdfs = pdfs,
            requiresVision = requiresVision,
            requiresNativePdf = requiresNativePdf,
            routeMessage = routeMessage,
            confirmationMessage = confirmationMessage
        )
    }

    private fun allocateFileVisionBudget(
        remainingBudget: Int,
        remainingVisualFiles: Int,
        preferred: Int
    ): Int {
        if (remainingBudget <= 1) return remainingBudget.coerceAtLeast(0)
        val reserveForOthers = (remainingVisualFiles - 1).coerceAtLeast(0)
        val available = (remainingBudget - reserveForOthers).coerceAtLeast(1)
        return minOf(preferred, available)
    }

    private fun buildSingleFileSummaryHeader(file: AiImportFile): String = buildString {
        appendLine("文件名：${file.displayName}")
        appendLine("类型：${file.mimeType}")
        appendLine("大小：${formatPlannedFileSize(file.bytes.size)}")
    }

    private fun formatPlannedFileSize(bytes: Int): String = when {
        bytes < 1024 -> "${bytes} B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    private fun buildRouteMessage(
        files: List<AiImportFile>,
        directPdf: Boolean,
        hasPdfContactSheet: Boolean,
        hasLongImageSlices: Boolean,
        hasEmbeddedDocImages: Boolean,
        hasExternalIcsInference: Boolean,
        routeHints: Set<String>
    ): String {
        if (files.size > 1) {
            return "已准备 ${files.size} 个材料（${routeHints.joinToString(" / ")}）。"
        }
        val only = files.single()
        return when {
            only.isPdf && directPdf -> "将按原件方式发送 PDF 文件。"
            only.isPdf && hasPdfContactSheet -> "已在本机生成 PDF 首页高清图与页码缩略图总览，模型将定位课表页并按需放大核对。"
            only.isPdf -> "当前接口不支持 PDF 原件，已在本机逐页转为高清图片交给视觉模型。"
            only.isImage && hasLongImageSlices -> "检测到超长课表截图，已生成全局总览与重叠高清分块交给视觉模型。"
            only.isImage -> "图片课表已压缩，将交给视觉模型解析。"
            only.isIcs && hasExternalIcsInference -> "已提取外部 ICS 课次与时段占比统计，将由 AI 推算节次与课间。"
            hasEmbeddedDocImages -> "已在本机保留文档表格结构，并提取真实内嵌图片一并交给多模态模型。"
            else -> "已在本机保留文档结构并提取文字，原文件不会上传。"
        }
    }

    private fun buildConfirmationMessage(
        files: List<AiImportFile>,
        directPdf: Boolean,
        hasPdfContactSheet: Boolean,
        hasLongImageSlices: Boolean,
        hasEmbeddedDocImages: Boolean,
        hasExternalIcsInference: Boolean,
        hasDeferredImages: Boolean
    ): String {
        val notes = mutableListOf<String>()
        if (directPdf) {
            notes += "确认后会把所选材料中的 PDF 整份发送给模型服务商，包括文件名、全部页面及文件内元数据，请先移除无关信息。"
        } else if (files.any { it.isPdf }) {
            notes += if (hasPdfContactSheet) {
                "PDF 不会发送原件；确认后将发送本机渲染的首页与页码缩略图总览，模型按需查看目标页高清细节。"
            } else {
                "PDF 不会发送原件；确认后将发送本机渲染的页面图片，模型可按需放大局部细节。"
            }
        }
        if (hasEmbeddedDocImages) {
            notes += "文档中包含真实内嵌图片，确认后会连同结构化表格文字一起发送给视觉模型。"
        }
        if (hasLongImageSlices) {
            notes += "超长截图已自动切分为重叠高清分块以保证小字清晰度。"
        }
        if (hasDeferredImages) {
            notes += "首轮最多附 $MaxFirstTurnVisionImages 张图。确认后，模型还可按需查看所选材料中未预览的图片或页面。"
        }
        if (hasExternalIcsInference) {
            notes += "外部 ICS 日历不含学校节次，AI 将根据各时段时长与占比推算单节作息与课间，导入前可在预览页确认。"
        }
        return notes.joinToString("\n")
    }
}
