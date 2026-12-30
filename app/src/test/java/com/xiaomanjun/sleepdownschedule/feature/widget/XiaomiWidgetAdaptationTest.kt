package com.xiaomanjun.sleepdownschedule.feature.widget

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.widget.XiaomiVendorWidgetBridge
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.VendorScheduleWidgetProvider
import com.xiaomanjun.sleepdownschedule.feature.widget.providers.renderWidget
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceEntity
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class XiaomiWidgetAdaptationTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun everyVendorWidgetProviderMatchesComponentAndInstantiates() {
        val expected = mapOf(
            WidgetAppearanceVariant.COURSES_LARGE to "XiaomiTodayCoursesWidgetProvider",
            WidgetAppearanceVariant.COURSES_SQUARE to "XiaomiTodayCoursesSquareWidgetProvider",
            WidgetAppearanceVariant.TODAY_TOMORROW to "XiaomiTodayTomorrowWidgetProvider",
            WidgetAppearanceVariant.TODAY_ASSISTANT to "XiaomiTodayAssistantWidgetProvider"
        )
        for (variant in XiaomiVendorWidgetBridge.supportedVariants) {
            val component = XiaomiVendorWidgetBridge.providerComponent(context, variant)
            assertNotNull(component)
            assertEquals("com.xiaomanjun.sleepdownschedule.${expected.getValue(variant)}", component!!.className)
            assertTrue(
                Class.forName(component.className).getConstructor().newInstance()
                    is VendorScheduleWidgetProvider
            )
        }
        assertEquals(
            null,
            XiaomiVendorWidgetBridge.providerComponent(context, WidgetAppearanceVariant.WEEK_SCHEDULE)
        )
    }

    @Test
    fun hyperOs4SoftGlassWrapsWidgetsWithSystemBackgroundAndTranslucentSurface() {
        val today = LocalDate.now()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val state = AppState(
            config = defaultConfig().copy(termStartDate = monday.toString(), autoCurrentWeek = true),
            courses = listOf(
                CourseEntity(
                    id = 1L,
                    name = "高等数学",
                    teacher = "张老师",
                    location = "教一 201",
                    weekday = today.dayOfWeek.value,
                    periods = listOf(1, 2),
                    weeks = listOf(1),
                    weekParity = WeekParity.ALL,
                    note = null,
                    customStartTime = "23:00",
                    customEndTime = "23:55"
                )
            ),
            periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "08:55", "09:40"))
        )
        for (night in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(if (night) "night" else "notnight")
            for (variant in XiaomiVendorWidgetBridge.supportedVariants) {
                val remote = renderWidget(
                    context = context,
                    type = variant,
                    state = state,
                    appearance = WidgetAppearanceEntity.defaults(variant),
                    size = canonicalWidgetPreviewSize(variant),
                    weather = null,
                    softGlass = true,
                    useSystemBackgroundId = true
                )
                val root = remote.apply(context, FrameLayout(context))
                val systemBg = root.findViewById<View>(android.R.id.background)
                assertNotNull("$variant night=$night missing @android:id/background", systemBg)
                assertTrue(
                    "$variant night=$night expected GradientDrawable glass bg, got ${systemBg.background}",
                    systemBg.background is GradientDrawable
                )
                val innerRootId = when (variant) {
                    WidgetAppearanceVariant.TODAY_TOMORROW -> R.id.widget_tt_root
                    WidgetAppearanceVariant.TODAY_ASSISTANT -> R.id.widget_agent_root
                    else -> R.id.widget_root
                }
                val innerBg = root.findViewById<View>(innerRootId).background
                assertTrue(
                    "$variant inner root should be transparent under soft glass",
                    innerBg == null || (innerBg is ColorDrawable && innerBg.color == Color.TRANSPARENT)
                )
            }
        }
    }
}
