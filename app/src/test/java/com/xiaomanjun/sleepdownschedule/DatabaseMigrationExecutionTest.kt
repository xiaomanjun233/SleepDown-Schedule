package com.xiaomanjun.sleepdownschedule

import android.app.Application
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import com.xiaomanjun.sleepdownschedule.data.local.backupBeforeTimingUpgrade
import com.xiaomanjun.sleepdownschedule.data.local.createAppDatabase
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Executes real SQLite migrations from historical database versions through [createAppDatabase]
 * on the JVM (Robolectric native SQLite) so every CI run validates actual SQL execution rather
 * than only graph connectivity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DatabaseMigrationExecutionTest {
    private val backupRoot by lazy {
        File(System.getProperty("java.io.tmpdir"), "db-mig-${UUID.randomUUID().toString().take(8)}").apply { mkdirs() }
    }
    private val context by lazy {
        object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getNoBackupFilesDir(): File = backupRoot
        }
    }
    private val openedDatabases = mutableListOf<AppDatabase>()
    private val createdNames = mutableListOf<String>()

    @After
    fun tearDown() {
        openedDatabases.forEach { runCatching { it.close() } }
        openedDatabases.clear()
        createdNames.forEach { context.deleteDatabase(it) }
        createdNames.clear()
        backupRoot.deleteRecursively()
    }

    @Test
    fun migrateFromVersion1ReachesCurrentVersionWithoutRewindOrCrash() = runBlocking {
        val name = newDbName("v1")
        createRawDatabase(name, 1) { db ->
            db.execSQL(
                "CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, teacher TEXT, location TEXT, weekday INTEGER NOT NULL, periods TEXT NOT NULL, weeks TEXT NOT NULL, weekParity TEXT NOT NULL, note TEXT)"
            )
            db.execSQL(
                "CREATE TABLE schedule_config (id INTEGER NOT NULL PRIMARY KEY, totalWeeks INTEGER NOT NULL, currentWeek INTEGER NOT NULL, notificationLeadMinutes INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE periods (periodIndex INTEGER PRIMARY KEY NOT NULL, startTime TEXT NOT NULL, endTime TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO schedule_config (id, totalWeeks, currentWeek, notificationLeadMinutes) VALUES (1, 20, 3, 10)")
            db.execSQL("INSERT INTO periods (periodIndex, startTime, endTime) VALUES (1, '08:00', '08:45')")
            db.execSQL("INSERT INTO periods (periodIndex, startTime, endTime) VALUES (2, '08:55', '09:40')")
            db.execSQL("INSERT INTO courses (id, name, teacher, location, weekday, periods, weeks, weekParity, note) VALUES (10, '高等数学', '李老师', '教101', 1, '[1,2]', '[1,2,3]', 'ALL', '老库课程')")
        }

        val db = openAndTrack(name)
        val courses = db.courseDao().getAllCourses()
        val config = requireNotNull(db.configDao().getConfig(1))
        assertEquals(1, courses.size)
        assertEquals("高等数学", courses.single().name)
        assertEquals(1, courses.single().scheduleId)
        assertEquals(3, config.currentWeek)
        assertNotNull(config.activePeriodSchemeId)
    }

    @Test
    fun migrateFromVersion25PreservesAutomaticCalendar() = runBlocking {
        val name = newDbName("v25")
        createLegacyV25Or26Database(name, version = 25)

        val db = openAndTrack(name)
        val config = requireNotNull(db.configDao().getConfig(7))
        val courses = db.courseDao().getCourses(7)

        assertEquals(1, courses.size)
        assertEquals("数据结构", courses.single().name)
        assertTrue(config.autoCurrentWeek)
        assertEquals(ScheduleTermState.ENDED, config.termState)
        assertEquals(4, config.currentWeek)
        assertNotNull(config.activePeriodSchemeId)
    }

    @Test
    fun migrateFromVersion26BuildsPeriodSchemesAndBackfillsTermState() = runBlocking {
        val name = newDbName("v26")
        createLegacyV25Or26Database(name, version = 26)

        val db = openAndTrack(name)
        val config = requireNotNull(db.configDao().getConfig(7))
        val activeScheme = requireNotNull(db.periodSchemeDao().getActiveScheme(7))

        assertEquals(activeScheme.id, config.activePeriodSchemeId)
        assertEquals("12:00", activeScheme.noonStartTime)
        assertEquals(ScheduleTermState.ENDED, config.termState)
    }

    @Test
    fun migrateFromDamagedVersion28MissingNoonStartTimeSucceedsWithoutDuplicateColumnCrash() = runBlocking {
        val name = newDbName("v28-damaged")
        createLegacyV27Database(name)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("ALTER TABLE schedule_config ADD COLUMN noonPeriodCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_config ADD COLUMN termState TEXT NOT NULL DEFAULT 'MANUAL'")
            db.execSQL("UPDATE schedule_config SET morningPeriodCount = 1, noonPeriodCount = 1, afternoonPeriodCount = 1, eveningPeriodCount = 1 WHERE id = 7")
            // Simulates a historical partial v28 upgrade where period_schemes still lacked noonStartTime.
            db.version = 28
        }

        val db = openAndTrack(name)
        val config = requireNotNull(db.configDao().getConfig(7))
        val activeScheme = requireNotNull(db.periodSchemeDao().getActiveScheme(7))
        val courses = db.courseDao().getCourses(7)

        assertEquals(1, config.noonPeriodCount)
        assertEquals("12:00", activeScheme.noonStartTime)
        assertEquals(ScheduleTermState.ENDED, config.termState)
        assertEquals("数据结构", courses.single().name)
    }

    @Test
    fun damagedSchemesKeepTheirIdentityTimesAndSectionCountsAcrossTheLibraryMigration() = runBlocking {
        for (version in listOf(44, 45, 49)) {
            val name = newDbName("missing-noon-v$version")
            createFromExportedSchema(name, version, missingNoon = true)
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.execSQL("""INSERT INTO period_schemes (
                    id, scheduleId, name, mode, isActive, classDurationMinutes, breakDurationMinutes,
                    morningStartTime, afternoonStartTime, eveningStartTime, specialBreaksJson, overridesJson
                ) VALUES (11, 7, '旧版作息', 'MANUAL', 1, 45, 10, '08:00', '14:00', '19:00', '{}', '[]')""")
                db.execSQL("INSERT INTO period_scheme_times VALUES (11, 1, '08:15', '09:00')")
                if (version >= 45) {
                    db.execSQL("""UPDATE period_schemes SET morningPeriodCount=4, noonPeriodCount=1,
                        afternoonPeriodCount=3, eveningPeriodCount=2, publicId='special', sourceScheduleName='旧课表'""")
                }
            }
            val db = openAndTrack(name)
            val dao = db.periodSchemeDao()
            val scheme = requireNotNull(dao.getScheme(11))
            assertEquals("12:00", scheme.noonStartTime)
            assertEquals("08:15", dao.getTimes(11).single().startTime)
            assertEquals(if (version == 44) "legacy-11" else "special", scheme.publicId)
            if (version >= 45) {
                assertEquals("旧课表", scheme.sourceScheduleName)
                assertEquals(listOf(4, 1, 3, 2), listOf(scheme.morningPeriodCount, scheme.noonPeriodCount,
                    scheme.afternoonPeriodCount, scheme.eveningPeriodCount))
            }
            assertEquals(APP_DATABASE_VERSION, db.openHelper.readableDatabase.version)
        }
    }

    @Test
    fun migrateFromExportedSchemas32Through52ReachCurrentSchema() = runBlocking {
        for (startVersion in listOf(32, 34, 38, 44, 49, 50, 52)) {
            val name = newDbName("schema-v$startVersion")
            createFromExportedSchema(name, startVersion)
            val db = openAndTrack(name)
            assertEquals(APP_DATABASE_VERSION, db.openHelper.readableDatabase.version)
            db.close()
        }
    }

    @Test
    fun incompleteNonemptyBackupIsNotReusedOrOverwritten() {
        val name = newDbName("partial-backup")
        createFromExportedSchema(name, 49)
        val directory = File(backupRoot, "database-upgrades").apply { mkdirs() }
        val partial = File(directory, "$name-v49-1.db")
        SQLiteDatabase.openOrCreateDatabase(partial, null).use { it.version = 49 }
        backupBeforeTimingUpgrade(context, context.getDatabasePath(name))
        val complete = directory.listFiles().orEmpty().single { it != partial && it.extension == "db" }
        assertTrue(partial.isFile)
        SQLiteDatabase.openDatabase(complete.path, null, SQLiteDatabase.OPEN_READONLY).use { copy ->
            assertEquals(49, copy.version)
            copy.rawQuery("SELECT count(*) FROM period_schemes", null).use { assertTrue(it.moveToFirst()) }
        }
    }

    @Test
    fun backupBeforeTimingUpgradeDeduplicatesSameVersionAndCapsRetainedCopies() {
        val name = newDbName("backup-cap")
        createFromExportedSchema(name, 48)
        val dbFile = context.getDatabasePath(name)
        val upgradesDir = File(backupRoot, "database-upgrades")

        repeat(4) {
            backupBeforeTimingUpgrade(context, dbFile)
        }
        val v48Backups = upgradesDir.listFiles().orEmpty().filter { it.name.endsWith(".db") }
        assertEquals("Repeated retries on same DB version must not create duplicate backups", 1, v48Backups.size)

        // Simulate additional distinct legacy versions and ensure total snapshots are capped at 2.
        for (version in listOf(47, 49)) {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.version = version
            }
            backupBeforeTimingUpgrade(context, dbFile)
        }
        val retained = upgradesDir.listFiles().orEmpty().filter { it.name.endsWith(".db") }
        assertEquals(2, retained.size)
    }

    private fun newDbName(label: String): String {
        val name = "mig-$label-${UUID.randomUUID().toString().take(6)}.db"
        createdNames += name
        return name
    }

    private fun openAndTrack(name: String): AppDatabase =
        createAppDatabase(context, name).also { openedDatabases += it }

    private fun createRawDatabase(name: String, version: Int, init: (SQLiteDatabase) -> Unit) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            init(db)
            db.version = version
        }
    }

    private fun createLegacyV25Or26Database(name: String, version: Int) {
        val autoCheckColumn = if (version >= 26) ", autoCheckUpdates INTEGER NOT NULL DEFAULT 1" else ""
        val autoCheckInsertCol = if (version >= 26) ", autoCheckUpdates" else ""
        val autoCheckInsertVal = if (version >= 26) ", 1" else ""
        createRawDatabase(name, version) { db ->
            db.execSQL("CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, teacher TEXT, location TEXT, weekday INTEGER NOT NULL, periods TEXT NOT NULL, weeks TEXT NOT NULL, weekParity TEXT NOT NULL, note TEXT, scheduleId INTEGER NOT NULL DEFAULT 1)")
            db.execSQL("CREATE TABLE schedule_profiles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isActive INTEGER NOT NULL)")
            db.execSQL(
                """
                CREATE TABLE schedule_config (
                    id INTEGER NOT NULL PRIMARY KEY, totalWeeks INTEGER NOT NULL, currentWeek INTEGER NOT NULL,
                    notificationLeadMinutes INTEGER NOT NULL, termStartDate TEXT, autoCurrentWeek INTEGER NOT NULL DEFAULT 0,
                    notificationsEnabled INTEGER NOT NULL DEFAULT 1, notificationMode TEXT NOT NULL DEFAULT 'STANDARD',
                    wallpaperUri TEXT, wallpaperBlur REAL NOT NULL DEFAULT 0, wallpaperBrightness REAL NOT NULL DEFAULT 1,
                    wallpaperPortraitCenterX REAL DEFAULT 0.5, wallpaperPortraitCenterY REAL DEFAULT 0.5, wallpaperPortraitScale REAL DEFAULT 1,
                    wallpaperLandscapeCenterX REAL DEFAULT 0.5, wallpaperLandscapeCenterY REAL DEFAULT 0.5, wallpaperLandscapeScale REAL DEFAULT 1,
                    wallpaperSourceWidth INTEGER, wallpaperSourceHeight INTEGER,
                    cardColorArgb INTEGER NOT NULL DEFAULT 4293516543, cardAlpha REAL NOT NULL DEFAULT 1,
                    courseCardBlur REAL NOT NULL DEFAULT 18, courseCardGlassEnabled INTEGER NOT NULL DEFAULT 1,
                    courseCardFontScale REAL NOT NULL DEFAULT 1, weekCardHeightDp REAL,
                    homeTextLight INTEGER NOT NULL DEFAULT 0, followSystemDarkMode INTEGER NOT NULL DEFAULT 1,
                    darkMode INTEGER NOT NULL DEFAULT 0, defaultWallpaperStyle TEXT NOT NULL DEFAULT 'KANBAN',
                    hideEmptyWeekends INTEGER NOT NULL DEFAULT 0, dockAlignment TEXT NOT NULL DEFAULT 'LEFT',
                    defaultHomeMode TEXT NOT NULL DEFAULT 'WEEK', liveUpdateActionsEnabled INTEGER NOT NULL DEFAULT 1,
                    liveUpdateChipTextMode TEXT NOT NULL DEFAULT 'LOCATION', classDurationMinutes INTEGER NOT NULL DEFAULT 45,
                    breakDurationMinutes INTEGER NOT NULL DEFAULT 10, hideFromRecents INTEGER NOT NULL DEFAULT 0$autoCheckColumn
                )
                """.trimIndent()
            )
            db.execSQL("CREATE TABLE periods (scheduleId INTEGER NOT NULL, periodIndex INTEGER NOT NULL, startTime TEXT NOT NULL, endTime TEXT NOT NULL, PRIMARY KEY(scheduleId, periodIndex))")
            db.execSQL("CREATE TABLE agent_daily_sessions (scheduleId INTEGER NOT NULL, date TEXT NOT NULL, dailyPackJson TEXT NOT NULL, providerId TEXT NOT NULL, model TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, generationStatus TEXT NOT NULL, lastError TEXT, PRIMARY KEY(scheduleId, date))")
            db.execSQL("CREATE TABLE agent_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, scheduleId INTEGER NOT NULL, sessionDate TEXT NOT NULL, role TEXT NOT NULL, content TEXT NOT NULL, createdAt INTEGER NOT NULL, status TEXT NOT NULL)")

            db.execSQL("INSERT INTO schedule_profiles (id, name, isActive) VALUES (7, '旧版课表', 1)")
            db.execSQL(
                """
                INSERT INTO schedule_config (
                    id, totalWeeks, currentWeek, notificationLeadMinutes, termStartDate, autoCurrentWeek,
                    notificationsEnabled, notificationMode, wallpaperBlur, wallpaperBrightness,
                    cardColorArgb, cardAlpha, courseCardBlur, courseCardGlassEnabled, courseCardFontScale,
                    homeTextLight, followSystemDarkMode, darkMode, defaultWallpaperStyle, hideEmptyWeekends,
                    dockAlignment, defaultHomeMode, liveUpdateActionsEnabled, liveUpdateChipTextMode,
                    classDurationMinutes, breakDurationMinutes, hideFromRecents$autoCheckInsertCol
                ) VALUES (
                    7, 20, 4, 10, '2000-09-01', 1,
                    1, 'STANDARD', 0, 1,
                    4293516543, 1, 18, 1, 1,
                    0, 1, 0, 'KANBAN', 0,
                    'LEFT', 'WEEK', 1, 'LOCATION',
                    45, 10, 0$autoCheckInsertVal
                )
                """.trimIndent()
            )
            db.execSQL("INSERT INTO periods (scheduleId, periodIndex, startTime, endTime) VALUES (7, 1, '08:00', '08:45')")
            db.execSQL("INSERT INTO periods (scheduleId, periodIndex, startTime, endTime) VALUES (7, 2, '14:00', '14:45')")
            db.execSQL("INSERT INTO courses (id, name, teacher, location, weekday, periods, weeks, weekParity, note, scheduleId) VALUES (42, '数据结构', '张老师', 'A101', 2, '[1,2]', '[1,2,3]', 'ALL', '保留', 7)")
        }
    }

    private fun createLegacyV27Database(name: String) {
        createLegacyV25Or26Database(name, version = 27)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("ALTER TABLE schedule_config ADD COLUMN morningPeriodCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_config ADD COLUMN afternoonPeriodCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedule_config ADD COLUMN eveningPeriodCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE schedule_config SET morningPeriodCount = 1, afternoonPeriodCount = 1, eveningPeriodCount = 0 WHERE id = 7")
            db.execSQL("CREATE TABLE period_schemes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, scheduleId INTEGER NOT NULL, name TEXT NOT NULL, mode TEXT NOT NULL, isActive INTEGER NOT NULL, classDurationMinutes INTEGER NOT NULL, breakDurationMinutes INTEGER NOT NULL, morningStartTime TEXT NOT NULL, afternoonStartTime TEXT NOT NULL, eveningStartTime TEXT NOT NULL, specialBreaksJson TEXT NOT NULL, overridesJson TEXT NOT NULL)")
            db.execSQL("CREATE TABLE period_scheme_times (schemeId INTEGER NOT NULL, periodIndex INTEGER NOT NULL, startTime TEXT NOT NULL, endTime TEXT NOT NULL, PRIMARY KEY(schemeId, periodIndex))")
            db.execSQL("INSERT INTO period_schemes (id, scheduleId, name, mode, isActive, classDurationMinutes, breakDurationMinutes, morningStartTime, afternoonStartTime, eveningStartTime, specialBreaksJson, overridesJson) VALUES (11, 7, '旧版作息', 'MANUAL', 1, 45, 10, '08:00', '14:00', '19:00', '{}', '{}')")
            db.execSQL("INSERT INTO period_scheme_times (schemeId, periodIndex, startTime, endTime) SELECT 11, periodIndex, startTime, endTime FROM periods WHERE scheduleId = 7")
            db.version = 27
        }
    }

    private fun createFromExportedSchema(name: String, version: Int, missingNoon: Boolean = false) {
        val schemaFile = listOf(
            File("schemas/com.xiaomanjun.sleepdownschedule.AppDatabase/$version.json"),
            File("app/schemas/com.xiaomanjun.sleepdownschedule.AppDatabase/$version.json")
        ).first { it.exists() }
        val databaseObj = JSONObject(schemaFile.readText()).getJSONObject("database")
        val entities = databaseObj.getJSONArray("entities")
        val views = databaseObj.optJSONArray("views") ?: JSONArray()
        createRawDatabase(name, version) { db ->
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                val sql = entity.getString("createSql").replace("\${TABLE_NAME}", table)
                if (missingNoon && table == "period_schemes") {
                    val damaged = sql.replace("`noonStartTime` TEXT NOT NULL, ", "")
                    check(damaged != sql)
                    db.execSQL(damaged)
                } else {
                    db.execSQL(sql)
                }
                val indices = entity.optJSONArray("indices") ?: JSONArray()
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            for (index in 0 until views.length()) {
                val view = views.getJSONObject(index)
                val viewName = view.getString("viewName")
                db.execSQL(view.getString("createSql").replace("\${VIEW_NAME}", viewName))
            }
        }
    }
}
