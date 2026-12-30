package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import java.io.File
import java.util.UUID

/**
 * Isolates each share artifact in its own temp subdirectory so repeated shares of the same
 * schedule name never overwrite a URI already granted to another app, then expires old sessions.
 */
internal object ShareFileCache {
    internal const val RetentionMillis = 24L * 60L * 60L * 1000L

    fun writeIsolatedShareFile(
        context: Context,
        baseName: String,
        extension: String,
        content: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): File {
        val root = File(context.cacheDir, "shared_schedules").apply { mkdirs() }
        cleanupExpired(root, nowMillis)
        val safeName = baseName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "SleepDown课表" }
        val sessionDir = File(root, "${nowMillis}-${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }
        val tempFile = File(sessionDir, ".$safeName.$extension.tmp")
        val finalFile = File(sessionDir, "$safeName.$extension")
        tempFile.writeText(content, Charsets.UTF_8)
        check(tempFile.renameTo(finalFile)) { "无法写入分享文件" }
        finalFile.setLastModified(nowMillis)
        sessionDir.setLastModified(nowMillis)
        return finalFile
    }

    internal fun cleanupExpired(root: File, nowMillis: Long) {
        val cutoff = nowMillis - RetentionMillis
        root.listFiles().orEmpty().forEach { entry ->
            if (entry.lastModified() in 1L until cutoff) {
                entry.deleteRecursively()
            }
        }
    }
}

/** Shares the same canonical document that ICS embeds; readers import it without AI repair. */
object ScheduleJsonShare {
    fun writeShareFile(
        context: Context,
        scheduleName: String,
        config: ScheduleConfigEntity,
        periods: List<PeriodEntity>,
        courses: List<CourseEntity>,
        catalog: TimetableCatalog = TimetableCatalog(),
        nowMillis: Long = System.currentTimeMillis(),
    ): File = ShareFileCache.writeIsolatedShareFile(
        context = context,
        baseName = scheduleName,
        extension = "json",
        content = buildCanonicalScheduleJson(config, periods, courses, catalog),
        nowMillis = nowMillis,
    )
}
