package com.xiaomanjun.sleepdownschedule

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.xiaomanjun.sleepdownschedule.app.ui.homeNeedsAllSchedulesSubscription
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.core.ui.material.VisualEffectsState
import com.xiaomanjun.sleepdownschedule.feature.schedule.GlobalSettingsSaveCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.PersonalizationSaveCoordinator
import com.xiaomanjun.sleepdownschedule.feature.settings.GeneralSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.GlowMaterialsSettingsScreen
import com.xiaomanjun.sleepdownschedule.feature.settings.about.AutoUpdateSettingsScreen
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.model.AppThemeSlice
import com.xiaomanjun.sleepdownschedule.model.AutoUpdateSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.GeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.GlobalSettingsPatch
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.VisualEffectMode
import com.xiaomanjun.sleepdownschedule.model.applying
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.toAutoUpdateSlice
import com.xiaomanjun.sleepdownschedule.model.toGeneralSettingsSlice
import com.xiaomanjun.sleepdownschedule.model.toThemeSlice
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Runtime-overhead and concurrency stability regression suite:
 * 1. Verifies focused config slices eliminate unnecessary Compose recompositions when unrelated
 *    AppState/config fields mutate.
 * 2. Verifies the Home multi-schedule subscription gate stays dormant during normal Home browsing
 *    and subscribes strictly on demand.
 * 3. Stress-tests GlobalSettingsSaveCoordinator and PersonalizationSaveCoordinator across 50
 *    rapid failure/retry/override iterations for zero race flakes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RuntimeOverheadRegressionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun focusedSlicesSkipRecompositionWhenUnrelatedAppStateMutates() {
        val stateHolder = mutableStateOf(
            AppState(
                config = defaultConfig(1).copy(
                    darkMode = true,
                    followSystemDarkMode = false,
                    autoCheckUpdates = true,
                    notificationLeadMinutes = 10,
                    currentWeek = 1,
                )
            )
        )
        val themeBodyCompositions = AtomicInteger(0)
        val generalCompositions = AtomicInteger(0)
        val glowCompositions = AtomicInteger(0)
        val autoUpdateCompositions = AtomicInteger(0)
        val onThemeCompose: () -> Unit = { themeBodyCompositions.incrementAndGet() }
        val onGeneralCompose: () -> Unit = { generalCompositions.incrementAndGet() }
        val onGlowCompose: () -> Unit = { glowCompositions.incrementAndGet() }
        val onAutoUpdateCompose: () -> Unit = { autoUpdateCompositions.incrementAndGet() }
        val visualEffects = VisualEffectsState(effectiveMode = VisualEffectMode.Glow)

        val colorScheme = darkColorScheme()

        compose.setContent {
            CompositionLocalProvider(LocalVisualEffects provides visualEffects) {
                MaterialTheme(colorScheme = colorScheme) {
                    val appState = stateHolder.value
                    val themeSlice = appState.config.toThemeSlice()
                    val generalSlice = appState.config.toGeneralSettingsSlice()
                    val autoUpdateSlice = appState.config.toAutoUpdateSlice()

                    ThemeSliceProbe(themeSlice, onThemeCompose)
                    GeneralSliceProbe(generalSlice, onGeneralCompose)
                    GlowSliceProbe(themeSlice, onGlowCompose)
                    AutoUpdateSliceProbe(autoUpdateSlice, onAutoUpdateCompose)
                }
            }
        }
        compose.waitForIdle()
        val initialTheme = themeBodyCompositions.get()
        val initialGeneral = generalCompositions.get()
        val initialGlow = glowCompositions.get()
        val initialAutoUpdate = autoUpdateCompositions.get()
        assertTrue(initialTheme >= 1)
        assertTrue(initialGeneral >= 1)
        assertTrue(initialGlow >= 1)
        assertTrue(initialAutoUpdate >= 1)

        // Mutate unrelated fields: courses, notificationLeadMinutes, cardAlpha, currentWeek, hideEmptyWeekends.
        compose.runOnUiThread {
            stateHolder.value = stateHolder.value.copy(
                config = stateHolder.value.config.copy(
                    notificationLeadMinutes = 25,
                    cardAlpha = 0.55f,
                    currentWeek = 7,
                    hideEmptyWeekends = true,
                    courseCardBlur = 22f,
                )
            )
        }
        compose.waitForIdle()

        assertEquals("Theme slice must not recompose on non-theme mutation", initialTheme, themeBodyCompositions.get())
        assertEquals("General slice must not recompose on unrelated mutation", initialGeneral, generalCompositions.get())
        assertEquals("Glow slice must not recompose on unrelated mutation", initialGlow, glowCompositions.get())
        assertEquals("Auto-update slice must not recompose on unrelated mutation", initialAutoUpdate, autoUpdateCompositions.get())

        // Mutate a field owned by AutoUpdateSettingsSlice only: only AutoUpdate should recompose.
        compose.runOnUiThread {
            stateHolder.value = stateHolder.value.copy(
                config = stateHolder.value.config.copy(autoCheckUpdates = false)
            )
        }
        compose.waitForIdle()

        assertEquals(initialTheme, themeBodyCompositions.get())
        assertEquals(initialGeneral, generalCompositions.get())
        assertEquals(initialGlow, glowCompositions.get())
        assertEquals(initialAutoUpdate + 1, autoUpdateCompositions.get())
    }

    @Test
    fun homeAllSchedulesGateStaysUnsubscribedDuringNormalBrowsing() {
        assertFalse(
            homeNeedsAllSchedulesSubscription(
                inHomePhase = true,
                previewScheduleId = null,
                hasQuickSettingsDraft = false,
                pendingSetupId = null,
                showScheduleEntryPill = false,
            )
        )
        assertTrue(
            homeNeedsAllSchedulesSubscription(
                inHomePhase = false,
                previewScheduleId = null,
                hasQuickSettingsDraft = false,
                pendingSetupId = null,
                showScheduleEntryPill = false,
            )
        )
        assertTrue(
            homeNeedsAllSchedulesSubscription(
                inHomePhase = true,
                previewScheduleId = 2,
                hasQuickSettingsDraft = false,
                pendingSetupId = null,
                showScheduleEntryPill = false,
            )
        )

        val upstreamStarts = AtomicInteger(0)
        val upstreamActive = AtomicInteger(0)
        val backing = MutableStateFlow(AppState())
        val trackedFlow = backing
            .onStart {
                upstreamStarts.incrementAndGet()
                upstreamActive.incrementAndGet()
            }
            .onCompletion { upstreamActive.decrementAndGet() }

        var inHomePhase by mutableStateOf(true)
        var showPill by mutableStateOf(false)

        compose.setContent {
            val needed = homeNeedsAllSchedulesSubscription(
                inHomePhase = inHomePhase,
                previewScheduleId = null,
                hasQuickSettingsDraft = false,
                pendingSetupId = null,
                showScheduleEntryPill = showPill,
            )
            if (needed) {
                trackedFlow.collectAsState(initial = AppState()).value
            } else {
                remember { mutableStateOf(AppState()) }.value
            }
        }
        compose.waitForIdle()
        assertEquals("Normal Home browsing must not subscribe to allSchedulesState", 0, upstreamStarts.get())
        assertEquals(0, upstreamActive.get())

        // Entering schedule picker activates the upstream subscription on demand.
        compose.runOnUiThread { inHomePhase = false }
        compose.waitForIdle()
        assertEquals(1, upstreamStarts.get())
        assertEquals(1, upstreamActive.get())

        // Returning to Home cancels the upstream multi-schedule subscription.
        compose.runOnUiThread { inHomePhase = true }
        compose.waitForIdle()
        assertEquals(0, upstreamActive.get())
    }

    @Test
    fun settingsCoordinatorsStress50IterationsHaveZeroRaceOrLostUpdate() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            repeat(50) { iteration ->
                var stored: ScheduleConfigEntity = defaultConfig(1).copy(
                    notificationsEnabled = true,
                    notificationLeadMinutes = 10,
                    cardAlpha = 0.8f,
                )
                val failOnce = AtomicInteger(1)
                val globalSaver = GlobalSettingsSaveCoordinator(
                    scope = scope,
                    persistPatch = { patch ->
                        if (failOnce.getAndDecrement() > 0) throw IOException("transient-$iteration")
                        synchronized(this@RuntimeOverheadRegressionTest) {
                            stored = stored.applying(patch)
                        }
                    },
                    persistFullGlobal = { full ->
                        synchronized(this@RuntimeOverheadRegressionTest) {
                            stored = full
                        }
                    },
                    waitMillis = {},
                )

                val base = stored
                globalSaver.enqueueNotification(
                    base.copy(notificationLeadMinutes = 15 + (iteration % 10)),
                    baseline = base,
                )
                // Simulate an Agent sibling override while coordinator is retrying or flushing.
                synchronized(this@RuntimeOverheadRegressionTest) {
                    stored = stored.copy(notificationsEnabled = false)
                }
                globalSaver.clearOverriddenFields(
                    GlobalSettingsPatch.diffNotification(
                        baseline = base,
                        updated = base.copy(notificationsEnabled = false),
                    )
                )
                globalSaver.flushPending()
                withTimeout(5_000) { globalSaver.hasPendingChanges.first { !it } }

                assertEquals(15 + (iteration % 10), stored.notificationLeadMinutes)
                assertFalse("Iteration $iteration must keep Agent notificationsEnabled=false", stored.notificationsEnabled)

                val pFailOnce = AtomicInteger(1)
                var persistedAlpha = 0.8f
                val personalizationSaver = PersonalizationSaveCoordinator(
                    scope = scope,
                    persistSnapshot = { config ->
                        if (pFailOnce.getAndDecrement() > 0) throw IOException("p-transient-$iteration")
                        persistedAlpha = config.cardAlpha
                        true
                    },
                    waitMillis = {},
                )
                val targetAlpha = 0.25f + (iteration % 5) * 0.1f
                personalizationSaver.enqueue(base.copy(cardAlpha = targetAlpha))
                personalizationSaver.flushPending()
                withTimeout(5_000) { personalizationSaver.hasPendingChanges.first { !it } }
                assertEquals(targetAlpha, persistedAlpha, 0.0001f)
            }
        } finally {
            scope.cancel()
        }
    }
}

@Composable
private fun ThemeSliceProbe(theme: AppThemeSlice, onCompose: () -> Unit) {
    CourseScheduleTheme(theme = theme) {
        SideEffect { onCompose() }
    }
}

@Composable
private fun GeneralSliceProbe(slice: GeneralSettingsSlice, onCompose: () -> Unit) {
    SideEffect { onCompose() }
    GeneralSettingsScreen(slice = slice, backdrop = null, onUpdateSlice = {})
}

@Composable
private fun GlowSliceProbe(theme: AppThemeSlice, onCompose: () -> Unit) {
    SideEffect { onCompose() }
    GlowMaterialsSettingsScreen(theme = theme, backdrop = null)
}

@Composable
private fun AutoUpdateSliceProbe(slice: AutoUpdateSettingsSlice, onCompose: () -> Unit) {
    SideEffect { onCompose() }
    AutoUpdateSettingsScreen(slice = slice, backdrop = null, onUpdateAutoCheck = {})
}
