package com.xiaomanjun.sleepdownschedule.app.ui.home.page

import android.app.Application
import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import com.xiaomanjun.sleepdownschedule.feature.home.HomeDialog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeDialogStateTest {
    @get:Rule val compose = createComposeRule()

    @Test fun requestAndExitBothOwnInputEvenWhenTheDialogIsNotVisible() {
        val dialogs = HomeDialogState()
        compose.setContent { dialogs.RetainDuringExit() }
        compose.runOnIdle {
            dialogs.request = HomeDialog.EditWallpaper(Uri.EMPTY, null)
            assertFalse(dialogs.visible)
            assertTrue(dialogs.blocksInput)
        }
        compose.runOnIdle {
            assertTrue(dialogs.visible)
            dialogs.dismiss()
            assertFalse(dialogs.visible)
            assertTrue(dialogs.blocksInput)
        }
        // Let the request change recompose and start the exit delay before advancing it.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertFalse(dialogs.blocksInput) }
    }
}
