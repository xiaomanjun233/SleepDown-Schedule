package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.xiaomanjun.sleepdownschedule.model.AppState
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Disk is only a second-level visual cache; Room entities remain bitmap-free. */
object ScheduleSnapshotStore {
    /** Owned by the Home composition, across picker sessions. The disk key also
     * validates the in-memory image. Eviction never recycles a displayed bitmap. */
    class PreviewCache(val appearance: String) {
        internal val images = android.util.LruCache<File, Bitmap>(6)
    }

    // v4 includes native home chrome in the page capture; old previews omitted the COUI Dock.
    private fun directory(context: Context): File = File(context.filesDir, "schedule_snapshots_v4").apply { mkdirs() }

    private val writes = Dispatchers.IO.limitedParallelism(1)
    private fun file(context: Context, scheduleId: Int, state: AppState, mode: HomeMode, appearance: String?): File? {
        if (!state.loaded) return null
        // Home observes just the active timetable. Use the same inputs as the full
        // picker query without keeping a second Room subscription alive at startup.
        val activeOnly = state.schedules.isEmpty() && state.allConfigs.isEmpty() &&
            state.allPeriods.isEmpty() && state.config.id == scheduleId
        val config = if (activeOnly) state.config else state.allConfigs.firstOrNull { it.id == scheduleId } ?: return null
        val periods = if (activeOnly) state.periods else state.allPeriods.filter { it.scheduleId == scheduleId }
        if (periods.isEmpty()) return null
        val courses = if (activeOnly) state.courses else state.allCourses.filter { it.scheduleId == scheduleId }
        // Enum hash codes change across processes. Only persist a digest of the rendered inputs.
        val window = context.resources.configuration
        val inputs = listOf(config, periods, courses,
            java.time.LocalDate.now(), window.uiMode, window.screenWidthDp, window.screenHeightDp,
            window.densityDpi, window.fontScale, window.locales.toLanguageTags(), mode.name, appearance,
            state.timetableCatalog.takeIf { config.activeTimetableComboId != null })
        val signature = java.util.UUID.nameUUIDFromBytes(inputs.toString().toByteArray())
        return File(directory(context), "schedule-$scheduleId.$signature.jpg")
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
        if (!source.isFile) return@withContext null
        val images = cache?.images?.takeIf { maxEdgePx == 960 }
        images?.get(source)?.let { return@withContext it }
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@withContext null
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

    suspend fun save(
        context: Context, scheduleId: Int, bitmap: Bitmap, state: AppState, mode: HomeMode,
        cache: PreviewCache? = null,
    ) = withContext(writes) {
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
                // The v4 filename already includes the mode. Retain the other mode only
                // while its data, date and window still describe this same schedule.
                val valid = HomeMode.entries.mapNotNullTo(mutableSetOf(destination)) { other ->
                    if (other == mode) null else file(context, scheduleId, state, other, cache?.appearance)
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
