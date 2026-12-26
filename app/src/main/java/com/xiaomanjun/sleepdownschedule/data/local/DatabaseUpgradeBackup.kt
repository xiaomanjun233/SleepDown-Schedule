package com.xiaomanjun.sleepdownschedule.data.local

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val MaxUpgradeBackupsPerDatabase = 2

/**
 * ATTACH + one transaction copies the source snapshot, including committed WAL contents.
 *
 * Deduplicates by `(databaseName, user_version)` and caps retained snapshots per database so a
 * failed migration retry loop can never exhaust internal storage.
 */
internal fun backupBeforeTimingUpgrade(context: Context, source: File) {
    if (!source.exists()) return
    SQLiteDatabase.openDatabase(source.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        val version = db.version
        if (version !in 1..49) return
        val directory = File(context.noBackupFilesDir, "database-upgrades").also { check(it.mkdirs() || it.isDirectory) }
        val versionPrefix = "${source.name}-v$version-"
        val existing = directory.listFiles().orEmpty().firstOrNull { file ->
            file.name.startsWith(versionPrefix) && file.name.endsWith(".db") &&
                isUsableSnapshot(file, version, db)
        }
        if (existing != null) {
            pruneOldUpgradeBackups(directory, source.name, existing)
            return
        }

        val stamp = System.currentTimeMillis()
        val target = File(directory, "$versionPrefix$stamp.db")
        val temp = File(directory, ".$versionPrefix$stamp.db.tmp")
        check(!target.exists()) { "升级回退副本已存在，未覆盖" }
        var completed = false
        try {
            SQLiteDatabase.openOrCreateDatabase(temp, null).close()
            db.execSQL("ATTACH DATABASE ? AS migration_backup", arrayOf(temp.absolutePath))
            try {
                db.beginTransaction()
                try {
                    val tables = buildList {
                        db.rawQuery("SELECT name,sql FROM main.sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND sql IS NOT NULL", null).use {
                            while (it.moveToNext()) add(it.getString(0) to it.getString(1))
                        }
                    }
                    fun quoted(value: String) = "\"${value.replace("\"", "\"\"")}\""
                    tables.forEach { (name, sql) ->
                        val columns = sql.indexOf('(')
                        check(columns >= 0) { "无法建立数据库升级回退副本" }
                        db.execSQL("CREATE TABLE IF NOT EXISTS migration_backup.${quoted(name)} ${sql.substring(columns)}")
                        db.execSQL("DELETE FROM migration_backup.${quoted(name)}")
                        db.execSQL("INSERT INTO migration_backup.${quoted(name)} SELECT * FROM main.${quoted(name)}")
                    }
                    db.rawQuery("SELECT 1 FROM main.sqlite_master WHERE name='sqlite_sequence'", null).use {
                        if (it.moveToFirst()) {
                            db.execSQL("DELETE FROM migration_backup.sqlite_sequence")
                            db.execSQL("INSERT INTO migration_backup.sqlite_sequence SELECT * FROM main.sqlite_sequence")
                        }
                    }
                    db.rawQuery("SELECT name,sql FROM main.sqlite_master WHERE type='index' AND sql IS NOT NULL", null).use {
                        while (it.moveToNext()) {
                            val sql = it.getString(1)
                            val on = Regex("\\sON\\s", RegexOption.IGNORE_CASE).find(sql) ?: error("数据库索引无效")
                            val unique = if (Regex("CREATE\\s+UNIQUE", RegexOption.IGNORE_CASE).containsMatchIn(sql)) "UNIQUE " else ""
                            db.execSQL("CREATE ${unique}INDEX migration_backup.${quoted(it.getString(0))}${sql.substring(on.range.first)}")
                        }
                    }
                    db.execSQL("PRAGMA migration_backup.user_version = $version")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } finally {
                db.execSQL("DETACH DATABASE migration_backup")
            }
            check(isUsableSnapshot(temp, version, db)) { "数据库升级回退副本未通过检查" }
            moveAtomically(temp, target)
            completed = true
            pruneOldUpgradeBackups(directory, source.name, target)
        } finally {
            if (!completed) {
                temp.delete()
                File("${temp.absolutePath}-wal").delete()
                File("${temp.absolutePath}-shm").delete()
                File("${temp.absolutePath}-journal").delete()
            }
        }
    }
}

private fun isUsableSnapshot(file: File, version: Int, source: SQLiteDatabase): Boolean {
    if (!file.isFile || file.length() == 0L) return false
    fun SQLiteDatabase.tables() = rawQuery(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name", null
    ).use { rows -> buildList { while (rows.moveToNext()) add(rows.getString(0)) } }
    return try {
        // The default Android corruption handler can delete the file. Validation is read-only.
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY, {}).use { snapshot ->
            snapshot.version == version && snapshot.tables() == source.tables() &&
                snapshot.rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" }
        }
    } catch (_: SQLException) {
        false
    }
}

private fun moveAtomically(source: File, target: File) {
    try {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (_: Exception) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

private fun pruneOldUpgradeBackups(directory: File, databaseName: String, keep: File) {
    val snapshotName = Regex(Regex.escape(databaseName) + "-v[0-9]+-[0-9]+\\.db")
    val backups = directory.listFiles()
        ?.filter { it != keep && it.isFile && snapshotName.matches(it.name) }
        ?.sortedByDescending { it.lastModified() }
        .orEmpty()
    backups.drop(MaxUpgradeBackupsPerDatabase - 1).forEach { stale ->
        stale.delete()
        File("${stale.absolutePath}-wal").delete()
        File("${stale.absolutePath}-shm").delete()
        File("${stale.absolutePath}-journal").delete()
    }
}
