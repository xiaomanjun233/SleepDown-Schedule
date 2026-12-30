package com.xiaomanjun.sleepdownschedule.feature.home.week

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WeekCourseAdditionTest {
    @get:Rule
    val rule = createComposeRule()

    private fun multiSlotTarget() = WeekCourseAddTarget(
        scheduleId = 1,
        week = 1,
        weekday = 1,
        period = 1,
        bounds = Rect(10f, 10f, 90f, 70f),
        endPeriod = 1,
        periodSlots = listOf(
            1 to Rect(10f, 10f, 90f, 70f),
            2 to Rect(10f, 10f, 90f, 134f),
            3 to Rect(10f, 10f, 90f, 198f),
        ),
    )

    @Test
    fun draggingBodyAndHandleResizesSelectedPeriodsAndTapConfirms() {
        val addition = WeekCourseAddition().apply { select(multiSlotTarget()) }
        var confirmed: WeekCourseAddTarget? = null
        rule.setContent {
            Box(Modifier.size(300.dp, 400.dp)) {
                WeekCourseAddPreview(
                    selection = addition,
                    interactive = true,
                    config = ScheduleConfigEntity(
                        id = 1,
                        totalWeeks = 20,
                        currentWeek = 1,
                        notificationLeadMinutes = 15,
                    ),
                    backdrop = null,
                    onConfirm = { confirmed = it },
                )
            }
        }
        rule.waitForIdle()

        // Drag from the center of the 1-period slot down by ~2 periods.
        rule.onRoot().performTouchInput {
            down(Offset(50f, 40f))
            moveBy(Offset(0f, 50f))
            moveBy(Offset(0f, 50f))
            moveBy(Offset(0f, 35f))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(1, 2, 3), addition.target?.selectedPeriods)
        assertEquals(null, confirmed)

        // Drag back up from the bottom-right resize corner handle to shrink back to 2 periods.
        rule.onRoot().performTouchInput {
            down(Offset(86f, 194f))
            moveBy(Offset(0f, -35f))
            moveBy(Offset(0f, -35f))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(1, 2), addition.target?.selectedPeriods)

        // Tapping the body confirms the resized multi-period target.
        rule.onRoot().performTouchInput { click(Offset(50f, 60f)) }
        rule.waitForIdle()
        assertEquals(listOf(1, 2), confirmed?.selectedPeriods)
    }
}
