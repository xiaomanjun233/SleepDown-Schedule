package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.content.Context
import android.content.res.Configuration
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.xiaomanjun.sleepdownschedule.model.AppState
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Disk is only a second-level visual cache; Room entities remain bitmap-free. */
object ScheduleSnapshotStore {
    data class LoadedSnapshot(val bitmap: Bitmap, val isExact: Boolean)

    /** Owned by the Home composition, across picker sessions. The disk key also
     * validates the in-memory image. Eviction never recycles a displayed bitmap. */
    class PreviewCache(val appearance: String) {
        internal val images = android.util.LruCache<File, Bitmap>(6)
    }

    // v4 includes native home chrome in the page capture; old previews omitted the COUI Dock.
    private fun directory(context: Context): File = File(context.filesDir, "schedule_snapshots_v4").apply { mkdirs() }

    private val writes = Dispatchers.IO.limitedParallelism(1)
    private fun modeTag(mode: HomeMode): String = mode.name.lowercase(java.util.Locale.ROOT)
    private fun fallbackFile(context: Context, scheduleId: Int, mode: HomeMode): File =
        File(directory(context), "schedule-$scheduleId.${modeTag(mode)}.fallback.jpg")

    private fun file(context: Context, scheduleId: Int, state: AppState, mode: HomeMode, appearance: String?): File? {
        if (!state.loaded) return null
        // Home observes just the active timetable. Use the same inputs as the full
        // picker query without keeping a second Room subscription alive at startup.
        val activeOnly = state.schedules.isEmpty() && state.allConfigs.isEmpty() &&
            state.allPeriods.isEmpty() && state.config.id == scheduleId
        val config = if (activeOnly) state.config else state.allConfigs.firstOrNull { it.id == scheduleId } ?: return null
        val periods = (if (activeOnly) state.periods else state.allPeriods.filter { it.scheduleId == scheduleId })
            .sortedBy { it.periodIndex }
        if (periods.isEmpty()) return null
        val courses = (if (activeOnly) state.courses else state.allCourses.filter { it.scheduleId == scheduleId })
            .sortedBy { it.id }
        // Enum hash codes change across processes. Only persist a digest of the rendered inputs.
        val window = context.resources.configuration
        val inputs = listOf(config, periods, courses,
            java.time.LocalDate.now(), window.uiMode, window.screenWidthDp, window.screenHeightDp,
            window.densityDpi, window.fontScale, window.locales.toLanguageTags(), mode.name, appearance,
            state.timetableCatalog.takeIf { config.activeTimetableComboId != null })
        val signature = java.util.UUID.nameUUIDFromBytes(inputs.toString().toByteArray())
        return File(directory(context), "schedule-$scheduleId.${modeTag(mode)}.$signature.jpg")
    }

    private fun decodeSnapshotFile(
        source: File,
        scheduleId: Int,
        maxEdgePx: Int,
        cache: PreviewCache?,
        expectedLandscape: Boolean? = null,
    ): Bitmap? {
        if (!source.isFile) return null
        val images = cache?.images?.takeIf { maxEdgePx == 960 }
        images?.get(source)?.takeIf { !it.isRecycled }?.let { cached ->
            if (expectedLandscape == null || (cached.width > cached.height) == expectedLandscape) {
                return cached
            }
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null
            if (expectedLandscape != null && (width > height) != expectedLandscape) return null
            var sampleSize = 1
            val targetMax = maxEdgePx.coerceAtLeast(360)
            while ((width / (sampleSize * 2)) >= targetMax || (height / (sampleSize * 2)) >= targetMax) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(source.absolutePath, options)?.also { images?.put(source, it) }
        } catch (error: OutOfMemoryError) {
            android.util.Log.w("SchedulePicker", "OOM loading schedule preview $scheduleId", error)
            null
        }
    }

    suspend fun load(
        context: Context,
        scheduleId: Int,
        state: AppState,
        mode: HomeMode,
        maxEdgePx: Int = 960,
        cache: PreviewCache? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val source = file(context, scheduleId, state, mode, cache?.appearance) ?: return@withContext null
        decodeSnapshotFile(source, scheduleId, maxEdgePx, cache)
    }

    /**
     * Loads the exact snapshot when valid, or falls back to the newest orientation-compatible
     * persisted snapshot for [scheduleId] so cold launches show other schedules immediately
     * without spinning while any stale preview refreshes silently in the background.
     */
    suspend fun loadWithFallback(
        context: Context,
        scheduleId: Int,
        state: AppState,
        mode: HomeMode,
        maxEdgePx: Int = 960,
        cache: PreviewCache? = null,
    ): LoadedSnapshot? = withContext(Dispatchers.IO) {
        val exactFile = file(context, scheduleId, state, mode, cache?.appearance)
        if (exactFile != null) {
            decodeSnapshotFile(exactFile, scheduleId, maxEdgePx, cache)?.let {
                return@withContext LoadedSnapshot(it, isExact = true)
            }
        }
        val cfg = context.resources.configuration
        val expectedLandscape = cfg.screenWidthDp > cfg.screenHeightDp ||
            cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
        val prefix = "schedule-$scheduleId."
        val preferredPrefix = "schedule-$scheduleId.${modeTag(mode)}."
        val candidates = directory(context).listFiles().orEmpty()
            .filter { it.isFile && it.name.startsWith(prefix) && it.extension == "jpg" && it != exactFile }
            .sortedWith(
                compareByDescending<File> { it.name.startsWith(preferredPrefix) }
                    .thenByDescending { it.lastModified() }
            )
        for (candidate in candidates) {
            decodeSnapshotFile(candidate, scheduleId, maxEdgePx, cache, expectedLandscape = expectedLandscape)?.let {
                return@withContext LoadedSnapshot(it, isExact = false)
            }
        }
        null
    }

    suspend fun save(
        context: Context, scheduleId: Int, bitmap: Bitmap, state: AppState, mode: HomeMode,
        cache: PreviewCache? = null,
    ) = withContext(writes + NonCancellable) {
        val destination = file(context, scheduleId, state, mode, cache?.appearance) ?: return@withContext
        val temporary = File(destination.parentFile, "${destination.name}.tmp")
        var copied: Bitmap? = null
        try {
            if (bitmap.isRecycled) return@withContext
            val encodable = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { copied = it } ?: return@withContext
            } else {
                bitmap
            }
            FileOutputStream(temporary).use { output ->
                if (!encodable.compress(Bitmap.CompressFormat.JPEG, 90, output)) return@withContext
                output.fd.sync()
            }
            if (temporary.renameTo(destination)) {
                if (bitmap.config == Bitmap.Config.RGB_565 && maxOf(bitmap.width, bitmap.height) <= 960) {
                    cache?.images?.put(destination, bitmap)
                }
                // Retain the exact other-mode snapshot if still current; otherwise demote the
                // newest stale other-mode file to a `.fallback.jpg` so cold launches never lose
                // the other mode's preview while strict `load()` still rejects stale signatures.
                val valid = HomeMode.entries.mapNotNullTo(mutableSetOf(destination)) { other ->
                    if (other == mode) null else file(context, scheduleId, state, other, cache?.appearance)
                }
                for (other in HomeMode.entries) {
                    if (other == mode) continue
                    val exactOther = file(context, scheduleId, state, other, cache?.appearance)
                    if (exactOther != null && exactOther.isFile) continue
                    val otherPrefix = "schedule-$scheduleId.${modeTag(other)}."
                    val targetFallback = fallbackFile(context, scheduleId, other)
                    val newestOther = directory(context).listFiles().orEmpty()
                        .filter { it.isFile && it.name.startsWith(otherPrefix) && it.extension == "jpg" }
                        .maxByOrNull { it.lastModified() }
                    if (newestOther != null) {
                        if (newestOther != targetFallback) {
                            targetFallback.delete()
                            if (newestOther.renameTo(targetFallback)) valid += targetFallback
                        } else {
                            valid += targetFallback
                        }
                    }
                }
                removeSnapshots(context, scheduleId, except = valid)
            }
        } catch (error: java.io.IOException) {
            android.util.Log.w("SchedulePicker", "Unable to save schedule preview", error)
        } catch (error: OutOfMemoryError) {
            android.util.Log.w("SchedulePicker", "OOM saving schedule preview", error)
        } finally {
            copied?.recycle()
            temporary.delete()
        }
    }

    private fun removeSnapshots(context: Context, id: Int, except: Set<File> = emptySet()) {
        directory(context).listFiles().orEmpty().filter {
            it !in except && it.name.startsWith("schedule-$id.") && it.extension == "jpg"
        }.forEach { it.delete() }
    }

    suspend fun delete(context: Context, scheduleId: Int) = withContext(writes) {
        removeSnapshots(context, scheduleId)
    }

    suspend fun cleanupUnreferenced(context: Context, referencedScheduleIds: Collection<Int>) =
        withContext(writes) {
            val referenced = referencedScheduleIds.toSet()
            directory(context).listFiles().orEmpty().forEach { snapshot ->
                if (!snapshot.isFile) return@forEach
                val scheduleId = snapshot.name
                    .removePrefix("schedule-")
                    .substringBefore('.')
                    .toIntOrNull()
                if (scheduleId !in referenced || snapshot.name == "schedule-$scheduleId.jpg" || snapshot.extension == "tmp") {
                    runCatching { snapshot.delete() }
                }
            }
        }
}
