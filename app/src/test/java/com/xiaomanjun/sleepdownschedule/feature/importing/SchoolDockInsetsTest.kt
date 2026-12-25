package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.core.ui.layout.floatingInputBottomInsetPx
import org.junit.Assert.assertEquals
import org.junit.Test

class SchoolDockInsetsTest {
    @Test fun fullWindowAddsTheKeyboardOnce() {
        assertEquals(800, floatingInputBottomInsetPx(800, 60, 2400, 2400))
    }

    @Test fun resizedOrPannedHostDoesNotAddAnotherKeyboard() {
        assertEquals(0, floatingInputBottomInsetPx(800, 60, 2400, 1600))
        assertEquals(60, floatingInputBottomInsetPx(800, 60, 2400, 1660))
        assertEquals(300, floatingInputBottomInsetPx(800, 60, 2400, 1900))
        assertEquals(0, floatingInputBottomInsetPx(800, 60, 2400, 1400))
    }

    @Test fun hiddenKeyboardAndMissingMeasurementPreserveSafeInsets() {
        assertEquals(60, floatingInputBottomInsetPx(0, 60, 2400, 2400))
        assertEquals(800, floatingInputBottomInsetPx(800, 60, 0, 0))
    }
}
