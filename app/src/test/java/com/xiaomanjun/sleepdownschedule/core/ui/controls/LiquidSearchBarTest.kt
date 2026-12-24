package com.xiaomanjun.sleepdownschedule.core.ui.controls

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w300dp-h680dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiquidSearchBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun clearingKeepsTheFieldFocusedAndCancelReturnsControlToTheHost() {
        var query by mutableStateOf("")
        var expanded by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                val backdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "search-test")
                Box {
                    Box(Modifier.fillMaxSize().glassBackdropProducer(backdrop))
                    LiquidSearchBar(query, { query = it }, expanded, "Search", false, backdrop,
                        modifier = Modifier.width(268.dp), actionLabel = "Cancel",
                        onExpandedChange = { expanded = it })
                }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performClick().performTextInput("week")
        compose.runOnIdle { assertTrue(expanded); assertEquals("week", query) }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.settings_clear_search))
            .performClick()
        field.assertIsFocused()
        compose.runOnIdle { assertEquals("", query) }
        compose.onNodeWithText("Cancel").performClick()
        field.assertIsNotFocused()
        compose.runOnIdle { assertFalse(expanded) }
    }

    @Test fun schoolSearchDismissesTheKeyboardWithoutDiscardingTheFilter() {
        var query by mutableStateOf("")
        var keyboardRaised by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                LiquidSearchBar(query, { query = it }, keyboardRaised, "School", true, null,
                    modifier = Modifier.width(268.dp), actionLabel = "Search")
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performClick().performTextInput("school")
        compose.onNodeWithText("Search").assertDoesNotExist()
        compose.runOnIdle { keyboardRaised = true }
        compose.onNodeWithText("Search").performClick()
        field.assertIsNotFocused()
        compose.runOnIdle { keyboardRaised = false }
        compose.onNodeWithText("Search").assertDoesNotExist()
        compose.runOnIdle { assertEquals("school", query) }
    }
}
