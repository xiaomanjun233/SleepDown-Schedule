package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapterSource
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool
import com.xiaomanjun.sleepdownschedule.domain.importing.parseProtocolV2Snapshot
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.AiDockWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater

import android.content.Context
import com.xiaomanjun.sleepdownschedule.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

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

fun EduAdapter.isAiDockAdapter(): Boolean = source == EduAdapterSource.AI_DOCK

private val AiGeneratedMaintainers = setOf("nexio课程表", "sleepdown课程表ai")

/**
 * Only entries attributed to the official AI pipelines carry the "AI generated" badge;
 * entries contributed by real people in edu-ai-dock are not labeled as AI generated.
 */
fun EduAdapter.isAiGeneratedAdapter(): Boolean =
    isAiDockAdapter() &&
        !isSelfUseAdapter() &&
        !isAiEduImportTool() &&
        !isGeneralEduTool() &&
        maintainer.trim().lowercase(Locale.ROOT) in AiGeneratedMaintainers

fun EduAdapter.isGeneralEduTool(): Boolean {
    return category == "GENERAL_TOOL"
}

fun EduAdapter.isManualShareCodeTool(): Boolean {
    if (!isGeneralEduTool() || !school.id.equals("GLOBAL_TOOLS", ignoreCase = true)) {
        return false
    }
    return adapterId.equals("WakeUp", ignoreCase = true) ||
        adapterId.equals("StarLink", ignoreCase = true)
}

fun EduAdapter.isDevelopmentOnlyGeneralTool(): Boolean {
    if (!isGeneralEduTool() || !school.id.equals("GLOBAL_TOOLS", ignoreCase = true)) {
        return false
    }
    return adapterId.equals("GENERAL_TOOL_01", ignoreCase = true) ||
        adapterId.equals("GENERAL_TOOL_02", ignoreCase = true)
}

fun EduAdapter.isAiEduImportTool(): Boolean {
    return school.id == "AI_EDU_IMPORT" && adapterId == "AI_EDU_IMPORT"
}

fun EduAdapter.requiresManualEduUrl(): Boolean {
    return isAiEduImportTool()
}

fun aiEduImportAdapter(): EduAdapter = EduAdapter(
    school = EduSchool(
        id = "AI_EDU_IMPORT",
        name = "AI教务导入",
        folder = "GLOBAL_TOOLS",
        initial = "#"
    ),
    adapterId = "AI_EDU_IMPORT",
    adapterName = "AI解析当前教务页面",
    category = "AI_EDU",
    assetJsPath = "",
    importUrl = "",
    maintainer = "SleepDown",
    description = "打开学校教务系统课表页后，使用 AI 解析当前页面内容。"
)

object ShiguangWarehouse {
    /** Shared user-facing catalogue for import and automatic refresh. */
    fun loadVisibleAdapters(context: Context): List<EduAdapter> =
        loadAdapters(context).filterNot { it.isManualShareCodeTool() || it.isDevelopmentOnlyGeneralTool() }

    private const val TestRoot = "edu_adapter_test"
    private const val TestGeneration = "local-debug"

    fun loadAdapters(context: Context): List<EduAdapter> {
        val officialAdapters = runCatching {
            ShiguangWarehouseUpdater.cachedIndexFile(context)
                .takeIf { it.isFile }
                ?.readBytes()
                ?.let(::parseProtocolV2Snapshot)
                ?.adapters
                .orEmpty()
        }.getOrDefault(emptyList())
        val testAdapters = if (BuildConfig.SLEEPDOWN_LOCAL_EDU_TEST) {
            context.assets.open("$TestRoot/school_index.pb").use { input ->
                parseProtocolV2Snapshot(input.readBytes()).adapters.map {
                    it.copy(adapterName = "${it.adapterName}（本地测试）", warehouseGeneration = TestGeneration)
                }
            }
        } else emptyList()
        val testIds = testAdapters.map { it.school.id to it.adapterId }.toSet()
        val primaryAdapters = (officialAdapters.filterNot { (it.school.id to it.adapterId) in testIds } + testAdapters)
            .filter { it.category in OfficialCategories }
        val aiDockAdapters = AiDockWarehouseUpdater.loadCachedAdapters(context)
            .filter { it.category in OfficialCategories }
        val warehouseAdapters = mergeDualAdapters(primaryAdapters, aiDockAdapters)
            .sortedWith(
                compareBy<EduAdapter> { it.school.initial }
                    .thenBy { it.school.name }
                    .thenBy { it.source.ordinal }
                    .thenBy { it.adapterName }
            )
        val localAdapters = LocalEduAdapterStore.load(context)
            .filterNot { publishedAiEduAdapter(aiDockAdapters, it.adapterId) != null }
        return listOf(aiEduImportAdapter()) + localAdapters + warehouseAdapters
    }

    internal fun mergeDualAdapters(
        primary: List<EduAdapter>,
        secondary: List<EduAdapter>
    ): List<EduAdapter> {
        val canonicalSchools = mutableListOf<EduSchool>()
        fun canonicalSchool(school: EduSchool): EduSchool {
            val existing = canonicalSchools.firstOrNull { current ->
                (current.id.isNotBlank() && current.id == school.id) || current.name == school.name
            }
            if (existing != null) return existing
            return school.also { canonicalSchools += it }
        }
        val combined = buildList {
            primary.forEach { adapter ->
                val school = canonicalSchool(adapter.school)
                add(if (school == adapter.school) adapter else adapter.copy(school = school))
            }
            secondary.forEach { adapter ->
                val school = canonicalSchool(adapter.school)
                add(if (school == adapter.school) adapter else adapter.copy(school = school))
            }
        }
        return combined.distinctBy { Triple(it.school.id, it.source, it.adapterId) }
    }

    private val OfficialCategories = setOf(
        "GENERAL_TOOL",
        "BACHELOR_AND_ASSOCIATE",
        "POSTGRADUATE"
    )

    internal fun isLocalTestAdapter(adapter: EduAdapter): Boolean =
        BuildConfig.SLEEPDOWN_LOCAL_EDU_TEST && adapter.warehouseGeneration == TestGeneration

    suspend fun resolveScript(context: Context, adapter: EduAdapter): String = withContext(Dispatchers.IO) {
        if (adapter.isSelfUseAdapter()) {
            val published = publishedAiEduAdapter(AiDockWarehouseUpdater.loadCachedAdapters(context), adapter.adapterId)
            if (published == null) return@withContext LocalEduAdapterStore.source(context, adapter)
            return@withContext resolvePublishedAiScript(context, published)
        }
        if (adapter.isAiDockAdapter()) return@withContext resolvePublishedAiScript(context, adapter)
        val relativePath = ShiguangWarehouseUpdater.resourceRelativePath(adapter)
        if (isLocalTestAdapter(adapter)) {
            return@withContext context.assets.open("$TestRoot/resources/$relativePath").bufferedReader().use { it.readText() }
        }
        if (!ShiguangWarehouseUpdater.hasValidRemoteIndex(context)) {
            ShiguangWarehouseUpdater.refresh(context)
        }
        try {
            return@withContext ShiguangWarehouseUpdater.resolveRemoteScript(context, adapter)
        } catch (error: Exception) {
            throw IOException(
                "无法在线获取拾光脚本 $relativePath：${error.message}",
                error
            )
        }
    }

    private suspend fun resolvePublishedAiScript(context: Context, adapter: EduAdapter): String =
        try {
            AiDockWarehouseUpdater.resolveScript(context, adapter)
        } catch (failure: Exception) {
            if (failure is CancellationException || !isSleepDownAiEduAdapterId(adapter.adapterId)) throw failure
            runCatching { LocalEduAdapterStore.source(context, adapter.adapterId) }.getOrElse { throw failure }
        }
}
