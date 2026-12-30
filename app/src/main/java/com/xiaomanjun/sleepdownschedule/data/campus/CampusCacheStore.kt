package com.xiaomanjun.sleepdownschedule.data.campus

import android.content.Context
import android.util.AtomicFile
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackParser
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class CampusUpdateMeta(
    val intervalHours: Int = 24,
    val targetScheduleId: Int? = null,
    val targetRevision: Long = 0L,
    val lastUpdatedAt: Long = 0L,
    val lastAdded: Int = 0,
    val lastRemoved: Int = 0,
    val lastChanged: Int = 0,
    val lastTotal: Int = 0,
)

data class CampusPackMeta(
    val installedIds: Set<String> = emptySet(),
    val selectedPackId: String? = null,
    val catalogueUpdatedAt: Long = 0L,
    val packCheckedAt: Long = 0L,
    val capabilitySyncedAt: Map<String, Long> = emptyMap(),
    val update: CampusUpdateMeta = CampusUpdateMeta(),
    val userNickname: String = "",
    val userAvatarPath: String? = null,
    val dailyRecordsEnabled: Boolean = true,
    val hideGpaOnHome: Boolean = false,
)

data class CampusRecordsCacheEntry(
    val packId: String = "",
    val updatedAt: Long = 0L,
    val records: List<CampusRecord> = emptyList(),
)

data class CampusExamsCacheEntry(
    val packId: String = "",
    val updatedAt: Long = 0L,
    val exams: List<CampusExamEntry> = emptyList(),
)

/**
 * Atomic JSON cache under `filesDir/campus/` for Campus Life metadata and offline records.
 * Avoids any Room schema bump for Phase 1.
 */
object CampusCacheStore {
    const val CapabilityGrades = "grades"
    const val CapabilityCredits = "credits"
    const val CapabilityExams = "exams"
    const val SyncMaxAgeMs = 24L * 60L * 60L * 1000L
    const val CampusTimetableAutoRefreshWorkName: String = "campus_pack_timetable_auto_refresh"

    /**
     * After a full backup restore remaps schedule IDs, pause campus timetable auto-updates and
     * clear the stale target schedule binding while preserving saved login credentials.
     */
    fun pauseTimetableAutoUpdateForRestore(
        context: Context,
        restoredScheduleIds: Set<Int>,
        forceReset: Boolean = false,
    ): String? = synchronized(lock) {
        val current = loadMeta(context)
        val packId = current.selectedPackId ?: return@synchronized null
        val targetId = current.update.targetScheduleId
        val targetMissing = targetId != null && targetId !in restoredScheduleIds
        val hadActiveBinding = targetId != null || current.update.intervalHours > 0
        if (!targetMissing && !(forceReset && hadActiveBinding)) return@synchronized null
        updateMeta(context) { meta ->
            meta.copy(
                update = meta.update.copy(
                    intervalHours = 0,
                    targetScheduleId = null,
                    targetRevision = meta.update.targetRevision + 1L,
                )
            )
        }
        packId
    }

    private const val DirName = "campus"
    private const val MetaFile = "meta.json"
    private const val GradesFile = "grades.json"
    private const val CreditsFile = "credits.json"
    private const val ExamsFile = "exams.json"

    private val json = Json { ignoreUnknownKeys = true }
    internal val lock = CampusStorageLock.lock

    /** Reject late responses, including sign-out followed by a new login to the same pack. */
    internal fun commitRecords(
        context: Context, packId: String, bindingId: String, key: String, now: Long, write: () -> Unit,
    ) = synchronized(lock) {
        check(loadMeta(context).selectedPackId == packId &&
            CampusCredentialStore.bindingId(context, packId) == bindingId) { "学校账号已切换，请重新刷新" }
        write()
        updateMeta(context) { it.copy(capabilitySyncedAt = it.capabilitySyncedAt + (key to now)) }
    }

    private fun ownsCache(context: Context, obj: JsonObject): Boolean {
        val packId = obj["packId"]?.jsonPrimitive?.contentOrNull ?: return false
        return obj["bindingId"]?.jsonPrimitive?.contentOrNull == CampusCredentialStore.bindingId(context, packId)
    }

    fun rootDir(context: Context): File = File(context.applicationContext.filesDir, DirName).apply { mkdirs() }

    fun avatarDir(context: Context): File = File(rootDir(context), "avatars").apply { mkdirs() }

    fun resolveUserAvatarPath(context: Context, fallbackPath: String? = null): String? {
        val metaPath = loadMeta(context).userAvatarPath?.takeIf { it.isNotBlank() && File(it).isFile }
        if (metaPath != null) return metaPath
        return fallbackPath?.takeIf { it.isNotBlank() && File(it).isFile }
    }

    fun deleteManagedAvatar(context: Context, path: String?) {
        val target = path?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        val campusAvatars = avatarDir(context)
        val legacyAutoRefresh = File(context.applicationContext.filesDir, "auto_refresh")
        runCatching {
            val canonical = target.canonicalPath
            val allowedRoots = listOf(campusAvatars.canonicalPath, legacyAutoRefresh.canonicalPath)
            if (allowedRoots.any { root -> canonical.startsWith(root + File.separator) }) {
                target.delete()
            }
        }
    }

    fun loadMeta(context: Context): CampusPackMeta = synchronized(lock) {
        val text = readText(File(rootDir(context), MetaFile)) ?: return CampusPackMeta()
        return runCatching {
            val obj = json.parseToJsonElement(text).jsonObject
            val installed = (obj["installedIds"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(CampusPackParser::isValidId) }
                ?.toSet()
                .orEmpty()
            val selected = (obj["selectedPackId"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf(CampusPackParser::isValidId)
            val bound = selected != null &&
                obj["bindingId"]?.jsonPrimitive?.contentOrNull == CampusCredentialStore.bindingId(context, selected)
            val syncMap = (obj["capabilitySyncedAt"] as? JsonObject)
                ?.mapNotNull { (k, v) ->
                    val ts = (v as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                    k to ts
                }?.toMap().orEmpty()
            val updateObj = obj["update"] as? JsonObject
            val update = CampusUpdateMeta(
                intervalHours = (updateObj?.get("intervalHours") as? JsonPrimitive)?.intOrNull ?: CampusUpdateMeta().intervalHours,
                targetScheduleId = (updateObj?.get("targetScheduleId") as? JsonPrimitive)?.intOrNull,
                targetRevision = (updateObj?.get("targetRevision") as? JsonPrimitive)?.longOrNull ?: 0L,
                lastUpdatedAt = (updateObj?.get("lastUpdatedAt") as? JsonPrimitive)?.longOrNull ?: 0L,
                lastAdded = (updateObj?.get("lastAdded") as? JsonPrimitive)?.intOrNull ?: 0,
                lastRemoved = (updateObj?.get("lastRemoved") as? JsonPrimitive)?.intOrNull ?: 0,
                lastChanged = (updateObj?.get("lastChanged") as? JsonPrimitive)?.intOrNull ?: 0,
                lastTotal = (updateObj?.get("lastTotal") as? JsonPrimitive)?.intOrNull ?: 0,
            )
            CampusPackMeta(
                installedIds = installed,
                selectedPackId = selected,
                catalogueUpdatedAt = (obj["catalogueUpdatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L,
                packCheckedAt = (obj["packCheckedAt"] as? JsonPrimitive)?.longOrNull ?: 0L,
                capabilitySyncedAt = if (bound) syncMap else emptyMap(),
                dailyRecordsEnabled = (obj["dailyRecordsEnabled"] as? JsonPrimitive)?.booleanOrNull ?: true,
                hideGpaOnHome = (obj["hideGpaOnHome"] as? JsonPrimitive)?.booleanOrNull ?: false,
                update = if (bound || selected == null) update else CampusUpdateMeta(
                    intervalHours = update.intervalHours,
                    // An upgrade must keep the user's target, while a new account starts unbound.
                    targetScheduleId = update.targetScheduleId.takeIf { "bindingId" !in obj },
                ),
                userNickname = (obj["userNickname"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                userAvatarPath = (obj["userAvatarPath"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
            )
        }.getOrDefault(CampusPackMeta())
    }

    fun updateMeta(context: Context, transform: (CampusPackMeta) -> CampusPackMeta): CampusPackMeta = synchronized(lock) {
        val previous = loadMeta(context)
        val changed = transform(previous)
        val next = if (previous.selectedPackId == changed.selectedPackId) changed else changed.copy(
            capabilitySyncedAt = emptyMap(),
            update = CampusUpdateMeta(intervalHours = changed.update.intervalHours),
        )
        val payload = buildJsonObject {
            put("installedIds", buildJsonArray { next.installedIds.sorted().forEach { add(JsonPrimitive(it)) } })
            next.selectedPackId?.let {
                put("selectedPackId", it)
                put("bindingId", CampusCredentialStore.bindingId(context, it))
            }
            put("catalogueUpdatedAt", next.catalogueUpdatedAt)
            put("packCheckedAt", next.packCheckedAt)
            put("dailyRecordsEnabled", next.dailyRecordsEnabled)
            put("hideGpaOnHome", next.hideGpaOnHome)
            put("capabilitySyncedAt", buildJsonObject {
                next.capabilitySyncedAt.forEach { (k, v) -> put(k, v) }
            })
            put("update", buildJsonObject {
                put("intervalHours", next.update.intervalHours)
                next.update.targetScheduleId?.let { put("targetScheduleId", it) }
                put("targetRevision", next.update.targetRevision)
                put("lastUpdatedAt", next.update.lastUpdatedAt)
                put("lastAdded", next.update.lastAdded)
                put("lastRemoved", next.update.lastRemoved)
                put("lastChanged", next.update.lastChanged)
                put("lastTotal", next.update.lastTotal)
            })
            if (next.userNickname.isNotBlank()) put("userNickname", next.userNickname)
            next.userAvatarPath?.takeIf { it.isNotBlank() }?.let { put("userAvatarPath", it) }
        }.toString()
        writeText(File(rootDir(context), MetaFile), payload)
        next
    }

    fun isCapabilityStale(
        context: Context,
        key: String,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMs: Long = SyncMaxAgeMs,
    ): Boolean {
        val last = loadMeta(context).capabilitySyncedAt[key] ?: 0L
        return last <= 0L || nowMillis - last >= maxAgeMs
    }

    fun loadGrades(context: Context): CampusRecordsCacheEntry = loadRecords(context, GradesFile)
    fun saveGrades(context: Context, packId: String, records: List<CampusRecord>, nowMillis: Long = System.currentTimeMillis()) =
        saveRecords(context, GradesFile, packId, records, nowMillis)

    fun loadCredits(context: Context): CampusRecordsCacheEntry = loadRecords(context, CreditsFile)
    fun saveCredits(context: Context, packId: String, records: List<CampusRecord>, nowMillis: Long = System.currentTimeMillis()) =
        saveRecords(context, CreditsFile, packId, records, nowMillis)

    fun loadExams(context: Context): CampusExamsCacheEntry = synchronized(lock) {
        val text = readText(File(rootDir(context), ExamsFile)) ?: return CampusExamsCacheEntry()
        return runCatching {
            val obj = json.parseToJsonElement(text).jsonObject
            if (!ownsCache(context, obj)) return CampusExamsCacheEntry()
            val exams = obj.getValue("exams").jsonArray.map { el ->
                val item = el.jsonObject
                val id = requireNotNull(item["id"]?.jsonPrimitive?.contentOrNull)
                val title = requireNotNull(item["title"]?.jsonPrimitive?.contentOrNull)
                val date = requireNotNull(item["date"]?.jsonPrimitive?.contentOrNull)
                CampusExamEntry(
                    id = id,
                    title = title,
                    date = date,
                    startTime = (item["startTime"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    endTime = (item["endTime"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    location = (item["location"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    seat = (item["seat"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    note = (item["note"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    term = (item["term"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                )
            }
            CampusExamsCacheEntry(
                packId = (obj["packId"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                updatedAt = (obj["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L,
                exams = exams,
            )
        }.getOrDefault(CampusExamsCacheEntry())
    }

    fun saveExams(
        context: Context,
        packId: String,
        exams: List<CampusExamEntry>,
        nowMillis: Long = System.currentTimeMillis(),
    ) = synchronized(lock) {
        val payload = buildJsonObject {
            put("packId", packId)
            put("updatedAt", nowMillis)
            put("bindingId", CampusCredentialStore.bindingId(context, packId))
            put("exams", buildJsonArray {
                exams.forEach { exam ->
                    add(buildJsonObject {
                        put("id", exam.id)
                        put("title", exam.title)
                        put("date", exam.date)
                        put("startTime", exam.startTime)
                        put("endTime", exam.endTime)
                        put("location", exam.location)
                        put("seat", exam.seat)
                        put("note", exam.note)
                        if (exam.term.isNotBlank()) put("term", exam.term)
                    })
                }
            })
        }.toString()
        writeText(File(rootDir(context), ExamsFile), payload)
    }

    private fun loadRecords(context: Context, fileName: String): CampusRecordsCacheEntry = synchronized(lock) {
        val text = readText(File(rootDir(context), fileName)) ?: return CampusRecordsCacheEntry()
        return runCatching {
            val obj = json.parseToJsonElement(text).jsonObject
            if (!ownsCache(context, obj)) return CampusRecordsCacheEntry()
            val records = (obj["records"] as? JsonArray)?.mapNotNull { el ->
                val item = el as? JsonObject ?: return@mapNotNull null
                val title = (item["title"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val details = (item["details"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
                val fields = (item["fields"] as? JsonObject)
                    ?.mapNotNull { (k, v) ->
                        val textVal = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                        k to textVal
                    }?.toMap().orEmpty()
                CampusRecord(title, details, fields)
            }.orEmpty()
            CampusRecordsCacheEntry(
                packId = (obj["packId"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                updatedAt = (obj["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L,
                records = records,
            )
        }.getOrDefault(CampusRecordsCacheEntry())
    }

    private fun saveRecords(
        context: Context,
        fileName: String,
        packId: String,
        records: List<CampusRecord>,
        nowMillis: Long,
    ) = synchronized(lock) {
        val payload = buildJsonObject {
            put("packId", packId)
            put("updatedAt", nowMillis)
            put("bindingId", CampusCredentialStore.bindingId(context, packId))
            put("records", buildJsonArray {
                records.forEach { rec ->
                    add(buildJsonObject {
                        put("title", rec.title)
                        put("details", buildJsonArray { rec.details.forEach { add(JsonPrimitive(it)) } })
                        put("fields", buildJsonObject { rec.fields.forEach { (k, v) -> put(k, v) } })
                    })
                }
            })
        }.toString()
        writeText(File(rootDir(context), fileName), payload)
    }

    private const val UiPrefsName = "campus_ui_prefs"
    private const val KeyPullHintSeen = "campus_pull_hint_seen"

    fun hasSeenPullHint(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(UiPrefsName, Context.MODE_PRIVATE)
            .getBoolean(KeyPullHintSeen, false)

    fun markPullHintSeen(context: Context) {
        context.applicationContext
            .getSharedPreferences(UiPrefsName, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KeyPullHintSeen, true)
            .apply()
    }

    private fun readText(file: File): String? {
        if (!file.isFile) return null
        return runCatching { AtomicFile(file).readFully().toString(Charsets.UTF_8) }.getOrNull()
    }

    private fun writeText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            tmp.outputStream().use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
}
