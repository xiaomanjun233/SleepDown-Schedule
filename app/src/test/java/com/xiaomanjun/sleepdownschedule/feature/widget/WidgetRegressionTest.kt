package com.xiaomanjun.sleepdownschedule.feature.widget

import android.app.Application
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.*
import com.xiaomanjun.sleepdownschedule.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.xiaomanjun.sleepdownschedule.data.repository.WidgetAppearanceRepository
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRegressionTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private fun weekViews(size: WidgetRenderSize): android.widget.RemoteViews {
        val config = defaultConfig().copy(
            termStartDate = java.time.LocalDate.now().minusDays(7).toString(),
            autoCurrentWeek = true,
            hideEmptyWeekends = false
        )
        val courses = (1..7).map { day ->
            CourseEntity(day.toLong(), "课程$day", null, null, day, listOf(1, 2, 4), (1..4).toList(), WeekParity.ALL, null)
        }
        val periods = List(12) { i ->
            PeriodEntity(i + 1, "%02d:00".format(i + 8), "%02d:45".format(i + 8))
        }
        return WeekScheduleWidgetRenderer.buildViews(
            context, AppState(config = config, courses = courses, periods = periods),
            WidgetAppearanceEntity.defaults(WidgetAppearanceVariant.WEEK_SCHEDULE), size
        )
    }

    @Test fun scrollingWeekBuildsAllTwelveRows() {
        val views = weekViews(WidgetRenderSize(336, 252))
        assertEquals(R.layout.widget_week_schedule_adaptive_v8, views.layoutId)
        val root = views.apply(context, android.appwidget.AppWidgetHostView(context))
        val list = root.findViewById<android.widget.ListView>(R.id.widget_week_period_list)
        assertEquals(12, list.count)
        assertEquals((1L..12L).toList(), (0 until list.count).map { list.getItemIdAtPosition(it) })
    }

    @Test fun scrollingWeekIncludesPeriodsBeyondTwelve() {
        val config = defaultConfig().copy(
            termStartDate = java.time.LocalDate.now().minusDays(7).toString(),
            autoCurrentWeek = true,
            hideEmptyWeekends = false,
        )
        val courses = listOf(
            CourseEntity(1L, "晚课", null, null, 1, listOf(13, 14), (1..4).toList(), WeekParity.ALL, null),
        )
        val periods = List(14) { i ->
            val hour = 8 + i
            PeriodEntity(i + 1, "%02d:00".format(hour), "%02d:45".format(hour))
        }
        val views = WeekScheduleWidgetRenderer.buildViews(
            context,
            AppState(config = config, courses = courses, periods = periods),
            WidgetAppearanceEntity.defaults(WidgetAppearanceVariant.WEEK_SCHEDULE),
            WidgetRenderSize(336, 252),
        )
        assertEquals(R.layout.widget_week_schedule_adaptive_v8, views.layoutId)
        val root = views.apply(context, android.appwidget.AppWidgetHostView(context))
        val list = root.findViewById<android.widget.ListView>(R.id.widget_week_period_list)
        assertEquals(14, list.count)
        assertEquals((1L..14L).toList(), (0 until list.count).map { list.getItemIdAtPosition(it) })
    }

    @Test @Config(sdk = [30]) fun legacyWeekShowsCourseTextOnlyAtItsFirstVisiblePeriod() {
        val views = weekViews(WidgetRenderSize(420, 600))
        assertEquals(R.layout.widget_week_schedule_adaptive_v7, views.layoutId)
        val root = views.apply(context, android.appwidget.AppWidgetHostView(context))
        assertEquals("课程1", root.findViewById<TextView>(R.id.widget_week_cell_name_1_1).text.toString())
        assertEquals("", root.findViewById<TextView>(R.id.widget_week_cell_name_2_1).text.toString())
    }

    @Test fun twoByTwoShowsTwoDistinctCoursesAtCompactHostHeights() = assertCompactCourseRows()

    private fun assertCompactCourseRows() {
        val target = java.time.LocalDateTime.now().let {
            if (it.hour >= 22) it.toLocalDate().plusDays(1) else it.toLocalDate()
        }
        val config = defaultConfig().copy(termStartDate = target.minusDays(7).toString(), autoCurrentWeek = true)
        val courses = listOf(
            CourseEntity(1, "连堂课", null, "教学楼", target.dayOfWeek.value, listOf(1, 2), (1..4).toList(),
                WeekParity.ALL, null, customPeriodTimes = "1,22:00-22:45;2,22:50-23:30"),
            CourseEntity(2, "第二门课", null, "报告厅", target.dayOfWeek.value, listOf(3), (1..4).toList(),
                WeekParity.ALL, null, customStartTime = "23:35", customEndTime = "23:59"),
        )
        val state = AppState(config = config, courses = courses)
        for (dpi in listOf(160, 420)) for (font in listOf(1f, 1.3f, 1.5f)) {
            val local = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                densityDpi = dpi
                fontScale = font
            })
            val density = local.resources.displayMetrics.density
            for (heightDp in listOf(150, 153, 154)) {
                val size = WidgetRenderSize(153, heightDp)
                val remote = TodayCoursesWidgetRenderer.buildViews(
                    local, state, TodayWidgetVariant.SQUARE,
                    WidgetAppearanceEntity.defaults(WidgetAppearanceVariant.COURSES_SQUARE), size,
                )
                val view = remote.apply(local, FrameLayout(local))
                val width = (size.widthDp * density).toInt()
                val height = (size.heightDp * density).toInt()
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, width, height)
                assertEquals("连堂课", view.findViewById<TextView>(R.id.widget_compact_name_1).text.toString())
                assertEquals("Second course at $heightDp dp, $dpi dpi, font $font", "第二门课",
                    view.findViewById<TextView>(R.id.widget_compact_name_2).text.toString())
                val row = view.findViewById<View>(R.id.widget_compact_row_2)
                val visible = android.graphics.Rect()
                assertTrue("Second row is visible at $heightDp dp, $dpi dpi, font $font", row.getGlobalVisibleRect(visible))
                assertEquals(row.height, visible.height())
                for (id in listOf(R.id.widget_title, R.id.widget_compact_name_2, R.id.widget_compact_detail_2)) {
                    val text = view.findViewById<TextView>(id)
                    assertTrue(
                        "${local.resources.getResourceEntryName(id)} layout=${text.layout.height} height=${text.height} " +
                            "lines=${text.layout.lineCount} at $heightDp dp, $dpi dpi, font $font",
                        text.layout.height <= text.height,
                    )
                }
            }
        }
    }

    @Test fun legacyBoundsKeepPortraitAndLandscapePairsInsteadOfInventingAShortPortraitWidget() {
        val options = android.os.Bundle().apply {
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 560)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180)
        }
        assertEquals(listOf(WidgetRenderSize(320, 180), WidgetRenderSize(560, 110)),
            legacyWidgetRenderSizes(options, WidgetAppearanceVariant.COURSES_LARGE))
        options.remove(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        options.remove(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        assertEquals(listOf(WidgetRenderSize(320, 110)),
            legacyWidgetRenderSizes(options, WidgetAppearanceVariant.COURSES_LARGE))
    }

    @Test @Config(sdk = [30]) fun legacyHostReceivesBothOrientationLayouts() {
        fun remote(title: String) = android.widget.RemoteViews(context.packageName,
            com.xiaomanjun.sleepdownschedule.R.layout.widget_today_courses_miuix).apply {
            setTextViewText(com.xiaomanjun.sleepdownschedule.R.id.widget_title, title)
        }
        val views = widgetResponsiveViews(listOf(WidgetRenderSize(320, 180) to remote("portrait"),
            WidgetRenderSize(560, 110) to remote("landscape")))
        for ((orientation, label) in listOf(Configuration.ORIENTATION_PORTRAIT to "portrait",
            Configuration.ORIENTATION_LANDSCAPE to "landscape")) {
            val local = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                this.orientation = orientation
            })
            val root = views.apply(local, FrameLayout(local))
            assertEquals(label, root.findViewById<android.widget.TextView>(
                com.xiaomanjun.sleepdownschedule.R.id.widget_title).text.toString())
        }
    }

    @Test fun fourByTwoShowsThirdAndFourthCoursesAcrossDensitiesWithoutOversizedHeader() {
        val target = java.time.LocalDateTime.now().let {
            if (it.hour >= 22) it.toLocalDate().plusDays(1) else it.toLocalDate()
        }
        val config = defaultConfig().copy(termStartDate = target.with(
            java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).toString(),
            autoCurrentWeek = true)
        for (dpi in listOf(160, 240, 420)) for (fontScale in listOf(1f, 1.5f)) {
            val local = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                densityDpi = dpi; this.fontScale = fontScale
            })
            for (size in listOf(WidgetRenderSize(280, 160), WidgetRenderSize(320, 160), WidgetRenderSize(336, 168))) {
                for (count in listOf(2, 3, 4)) {
                    val state = AppState(config = config, courses = (1..count).map { index ->
                        CourseEntity(index.toLong(), "测试课程 $index", null, "教学楼 512", target.dayOfWeek.value,
                            listOf(index), listOf(1), WeekParity.ALL, null,
                            customStartTime = "23:00", customEndTime = "23:59")
                    })
                    val remote = TodayCoursesWidgetRenderer.buildViews(local, state, TodayWidgetVariant.LARGE,
                        WidgetAppearanceEntity.defaults(WidgetAppearanceVariant.COURSES_LARGE), size)
                    val view = remote.apply(local, FrameLayout(local))
                    val density = local.resources.displayMetrics.density
                    val width = (size.widthDp * density).toInt()
                    val height = (size.heightDp * density).toInt()
                    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                    view.layout(0, 0, width, height)
                    val header = view.findViewById<android.widget.TextView>(com.xiaomanjun.sleepdownschedule.R.id.widget_title)
                    assertTrue("Header must fit its row: $dpi/$fontScale/$size", header.layout.height <= header.height)
                    assertTrue(header.textSize <= 15 * local.resources.displayMetrics.scaledDensity + 1)
                    if (count > 2) {
                        val cell = view.findViewById<View>(if (count == 3) com.xiaomanjun.sleepdownschedule.R.id.widget_grid_cell_3
                            else com.xiaomanjun.sleepdownschedule.R.id.widget_grid_cell_4)
                        val bounds = android.graphics.Rect()
                        assertTrue("Course $count should be visible: $dpi/$fontScale/$size", cell.getGlobalVisibleRect(bounds))
                        assertTrue("The second row must fit (within pixel rounding): $dpi/$fontScale/$size",
                            cell.height - bounds.height() <= 1)
                    }
                }
            }
        }
    }

    @Test fun backgroundSwitchUpdatesPinnedInstancesWithoutDiscardingTheirImagesOrOtherTypes() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = WidgetAppearanceRepository(context, database)
            val type = WidgetAppearanceVariant.COURSES_LARGE
            val first = WidgetAppearanceEntity.defaults(type).copy(enabled = true, wallpaperUri = "file:///default.jpg")
            val pinned = first.copy(appWidgetId = 42, wallpaperUri = "file:///custom.jpg", centerX = 0.3f)
            val other = first.copy(variant = WidgetAppearanceVariant.COURSES_SQUARE.key, appWidgetId = 43)
            database.widgetAppearanceDao().upsert(first)
            database.widgetAppearanceDao().upsert(pinned)
            database.widgetAppearanceDao().upsert(other)
            repo.setBackgroundEnabled(type, false)
            assertFalse(repo.get(type, 0).enabled)
            assertFalse(repo.get(type, 42).enabled)
            assertEquals("file:///custom.jpg", repo.get(type, 42).wallpaperUri)
            assertEquals(0.3f, repo.get(type, 42).centerX)
            assertTrue(repo.get(WidgetAppearanceVariant.COURSES_SQUARE, 43).enabled)
            repo.setBackgroundEnabled(type, true)
            assertTrue(repo.get(type, 42).enabled)

            repo.reset(type, 0)
            repo.reconcile(type, intArrayOf(42))
            org.junit.Assert.assertNull(repo.get(type, 42).wallpaperUri)
            val rows = repo.all().filter { it.variant == type.key }
            assertEquals(0, rows.single().appWidgetId)
            assertFalse(rows.single().enabled)
            assertEquals("file:///default.jpg", repo.get(WidgetAppearanceVariant.COURSES_SQUARE, 43).wallpaperUri)
        } finally { database.close() }
    }

    @Test fun widgetThemeAlwaysUsesSystemRegardlessOfAppPreference() {
        for (night in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(if (night) "night" else "notnight")
            assertEquals(night, widgetUsesDarkTheme(context))
        }
    }

    @Test fun eachWidgetKeepsItsOwnAndroidComponentAndRefreshScope() {
        val expected = mapOf(
            WidgetAppearanceVariant.COURSES_LARGE to "TodayCoursesWidgetProvider",
            WidgetAppearanceVariant.COURSES_SQUARE to "TodayCoursesSquareWidgetProvider",
            WidgetAppearanceVariant.TODAY_TOMORROW to "TodayTomorrowWidgetProvider",
            WidgetAppearanceVariant.WEEK_SCHEDULE to "WeekScheduleWidgetProvider",
            WidgetAppearanceVariant.TODAY_ASSISTANT to "TodayAssistantWidgetProvider"
        )
        for (type in WidgetAppearanceVariant.entries) {
            val component = widgetProviderComponent(context, type)
            assertEquals("com.xiaomanjun.sleepdownschedule." + expected.getValue(type), component.className)
            assertTrue(Class.forName(component.className).getConstructor().newInstance() is ScheduleWidgetProvider)
        }
        assertEquals(
            listOf(WidgetAppearanceVariant.COURSES_LARGE, WidgetAppearanceVariant.TODAY_TOMORROW,
                WidgetAppearanceVariant.WEEK_SCHEDULE),
            WidgetAppearanceVariant.entries.filter { it.handlesWidgetRefreshBroadcasts() }
        )
    }

    @Test fun everyPinPreviewHasIntrinsicSizeWithoutLauncherBounds() {
        val state = AppState()
        for (type in ActiveWidgetAppearanceVariants) {
            val appearance = WidgetAppearanceEntity.defaults(type)
            val size = canonicalWidgetPreviewSize(type)
            val dynamic = renderWidget(context, type, state, appearance, size, weather = null)
            for (source in listOf(dynamic, null)) {
                val preview = widgetPinPreview(context, type, source).apply(context, FrameLayout(context))
                preview.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                assertTrue("$type width", preview.measuredWidth > 0)
                assertTrue("$type height", preview.measuredHeight > 0)
                assertEquals(type.canonicalAspect, preview.measuredWidth.toFloat() / preview.measuredHeight, 0.02f)
                val image = (preview as android.widget.ImageView).drawable as android.graphics.drawable.BitmapDrawable
                val bitmap = image.bitmap
                assertTrue("$type preview must contain visible pixels", android.graphics.Color.alpha(
                    bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)) > 0)
            }
        }
    }
}
