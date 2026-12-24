package com.xiaomanjun.sleepdownschedule.data.repository

import com.xiaomanjun.sleepdownschedule.core.wallpaper.persistManagedWallpaperImage
import com.xiaomanjun.sleepdownschedule.core.wallpaper.persistManagedWallpaperBitmap
import com.xiaomanjun.sleepdownschedule.core.wallpaper.unreferencedWallpaperFiles

import com.xiaomanjun.sleepdownschedule.AppDatabase

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.io.File
import com.xiaomanjun.sleepdownschedule.model.widget.DefaultWidgetBrightness
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetDefaultAppearanceId

class WidgetAppearanceRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val dao = database.widgetAppearanceDao()

    fun observeAll(): Flow<List<WidgetAppearanceEntity>> = dao.observeAll()

    suspend fun all(): List<WidgetAppearanceEntity> {
        ensureDefaults()
        return dao.getAll()
    }

    suspend fun ensureDefaults() {
        database.withTransaction {
            WidgetAppearanceVariant.entries.forEach { type ->
                val existing = dao.get(type.key, WidgetDefaultAppearanceId)
                if (existing == null) {
                    dao.upsert(WidgetAppearanceEntity.defaults(type))
                } else if (
                    existing.updatedAt == 0L &&
                    existing.wallpaperUri == null &&
                    !existing.enabled &&
                    existing.brightness == 0.85f
                ) {
                    dao.upsert(existing.copy(brightness = DefaultWidgetBrightness))
                }
            }
        }
    }

    suspend fun get(type: WidgetAppearanceVariant, appWidgetId: Int): WidgetAppearanceEntity =
        database.withTransaction {
            val existing = dao.get(type.key, appWidgetId)
            if (existing != null) return@withTransaction existing.normalized()
            val base = dao.get(type.key, WidgetDefaultAppearanceId)
                ?: WidgetAppearanceEntity.defaults(type).also { dao.upsert(it) }
            base.copy(appWidgetId = appWidgetId).normalized()
        }

    suspend fun save(value: WidgetAppearanceEntity): WidgetAppearanceEntity {
        val normalized = value.normalized().copy(updatedAt = System.currentTimeMillis())
        dao.upsert(normalized)
        cleanupUnreferencedFiles()
        return normalized
    }

    /** A widget type has one live appearance. Legacy rows remain readable for backup compatibility. */
    suspend fun setBackgroundEnabled(type: WidgetAppearanceVariant, enabled: Boolean) {
        database.withTransaction {
            ensureDefaults()
            val updated = System.currentTimeMillis()
            dao.getAll().filter { it.variant == type.key }.forEach {
                dao.upsert(it.copy(enabled = enabled, updatedAt = updated))
            }
        }
    }

    suspend fun reset(type: WidgetAppearanceVariant, appWidgetId: Int): WidgetAppearanceEntity {
        val reset = if (appWidgetId == WidgetDefaultAppearanceId) {
            WidgetAppearanceEntity.defaults(type).copy(updatedAt = System.currentTimeMillis())
        } else {
            get(type, WidgetDefaultAppearanceId).copy(
                appWidgetId = appWidgetId,
                updatedAt = System.currentTimeMillis()
            )
        }
        database.withTransaction {
            dao.upsert(reset)
            if (appWidgetId == WidgetDefaultAppearanceId) {
                dao.getAll().filter { it.variant == type.key && it.appWidgetId != WidgetDefaultAppearanceId }
                    .forEach { dao.delete(type.key, it.appWidgetId) }
            }
        }
        cleanupUnreferencedFiles()
        return reset
    }

    suspend fun deleteInstance(type: WidgetAppearanceVariant, appWidgetId: Int) {
        if (appWidgetId == WidgetDefaultAppearanceId) return
        dao.delete(type.key, appWidgetId)
        cleanupUnreferencedFiles()
    }

    suspend fun reconcile(type: WidgetAppearanceVariant, activeIds: IntArray) {
        ensureDefaults()
        if (activeIds.isEmpty()) {
            dao.getAll().filter { it.variant == type.key && it.appWidgetId != WidgetDefaultAppearanceId }
                .forEach { dao.delete(type.key, it.appWidgetId) }
        } else {
            dao.deleteStale(type.key, activeIds.toList())
        }
        cleanupUnreferencedFiles()
    }

    suspend fun persistSelectedImage(uri: Uri): Uri? {
        return persistManagedWallpaperImage(
            context = context,
            uri = uri,
            directoryName = "widget_wallpaper",
            filePrefix = "widget",
            maxDimension = 2200
        )
    }

    suspend fun persistSelectedBitmap(bitmap: Bitmap): Uri? {
        return persistManagedWallpaperBitmap(
            context = context,
            bitmap = bitmap,
            directoryName = "widget_wallpaper",
            filePrefix = "widget"
        )
    }

    internal suspend fun cleanupUnreferencedFiles() {
        val directory = File(context.filesDir, "widget_wallpaper")
        val files = directory.listFiles().orEmpty().filter(File::isFile)
        val referenced = dao.getAll().mapNotNull { it.wallpaperUri }
        unreferencedWallpaperFiles(referenced, files).forEach { it.delete() }
    }
}
