package com.xiaomanjun.sleepdownschedule.app.ui

import android.os.Bundle
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModel
import com.xiaomanjun.sleepdownschedule.app.state.ScheduleViewModelFactory
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.feature.course.editor.MissingCourseScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.ConfirmScheduleScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.EduImportActivityScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.PendingImportSetupStore
import com.xiaomanjun.sleepdownschedule.domain.importing.eduAdapterFromIntentKey
import com.xiaomanjun.sleepdownschedule.feature.importing.isGeneralEduTool
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession
import com.xiaomanjun.sleepdownschedule.feature.settings.title
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalLegacyProgressiveBlur
import com.xiaomanjun.sleepdownschedule.transition.legacy.returnToScheduleHome

@OptIn(ExperimentalMaterial3Api::class)
open class EduImportActivityHost : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val dataOwner = application.scheduleData
            val viewModel: ScheduleViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = ScheduleViewModelFactory(application, dataOwner.repository)
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            val scheduleProfiles by viewModel.scheduleProfiles.collectAsStateWithLifecycle()
            val adapter = remember { eduAdapterFromIntentKey(intent.getStringExtra(EduAdapterExtra)) }
            val refreshRequest = remember {
                intent.getBooleanExtra(AutoRefreshWebSession.RestoreSessionExtra, false)
            }
            val retainedSession = remember(adapter) {
                if (adapter != null && refreshRequest) {
                    AutoRefreshScheduleStore.load(application)?.takeIf {
                        val binding = intent.getStringExtra(AutoRefreshWebSession.BindingExtra)
                        it.bindingId != null && it.adapterId == adapter.adapterId &&
                            (if (binding != null) it.bindingId == binding else it.schoolId == adapter.school.id)
                    }
                } else null
            }
            val browserAdapter = remember(adapter, retainedSession) {
                adapter?.copy(importUrl = retainedSession?.authenticatedUrl ?: adapter.importUrl)
            }
            var pendingDraft by remember { mutableStateOf<ImportDraft?>(null) }
            var pendingTarget by remember { mutableStateOf<com.xiaomanjun.sleepdownschedule.feature.importing.ImportOverwriteTarget?>(null) }
            var submitting by remember { mutableStateOf(false) }
            var saveError by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()
            val eduWebContentBackdrop = rememberGlassLayerBackdrop(
                domain = GlassBackdropDomain.Content,
                providerId = "edu-import-web-content"
            )
            val webToolbarColor = remember(browserAdapter) { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }
            CourseScheduleTheme(config = state.config) {
                if (pendingDraft == null) {
                    CompositionLocalProvider(LocalLegacyProgressiveBlur provides true) {
                    DetailActivityScaffold(
                        title = adapter?.school?.name ?: stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_edu_import),
                        config = state.config,
                        onBack = { finish() },
                        isolateContentFromBackdrop = true,
                        preserveStatusBarSpace = true,
                        topBarBackdropOverride = eduWebContentBackdrop,
                        topBarBackgroundColor = webToolbarColor
                    ) { backdrop ->
                        if (adapter == null || (refreshRequest && retainedSession == null)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = detailContentTopPadding())
                            ) {
                                MissingCourseScreen(onBack = { finish() })
                            }
                        } else {
                            EduImportActivityScreen(
                                state = state,
                                adapter = checkNotNull(browserAdapter),
                                webContentBackdrop = eduWebContentBackdrop,
                                webToolbarColor = webToolbarColor,
                                useDetailTopPadding = true,
                                standaloneImport = !refreshRequest,
                                browserProfileName = retainedSession?.browserProfileName,
                                initialUrl = retainedSession?.authenticatedUrl,
                                initialDesktopMode = retainedSession?.desktopMode ?: false,
                                onParsed = { draft ->
                                    if (!refreshRequest) {
                                        saveError = null
                                        val activeName = scheduleProfiles.firstOrNull { it.id == state.config.id }?.name
                                            ?: getString(com.xiaomanjun.sleepdownschedule.R.string.import_current_schedule_fallback)
                                        pendingTarget = com.xiaomanjun.sleepdownschedule.feature.importing.captureImportOverwriteTarget(
                                            state = state,
                                            scheduleName = activeName,
                                            expectedScheduleId = state.config.id,
                                        )
                                        pendingDraft = draft
                                    } else if (!submitting && retainedSession != null) {
                                        submitting = true
                                        scope.launch {
                                            try {
                                                val result = AutoRefreshScheduleCoordinator.reviewBrowserRefresh(application, retainedSession, draft)
                                                android.widget.Toast.makeText(application, result, android.widget.Toast.LENGTH_SHORT).show()
                                                returnToScheduleHome()
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (error: Exception) {
                                                android.widget.Toast.makeText(application, error.message ?: getString(com.xiaomanjun.sleepdownschedule.R.string.ui_schedule_compare_failed),
                                                    android.widget.Toast.LENGTH_LONG).show()
                                            } finally {
                                                submitting = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                    }
                } else {
                    val previewDraft = checkNotNull(pendingDraft)
                    val liveVersion = if (pendingTarget?.scheduleId == state.config.id) {
                        com.xiaomanjun.sleepdownschedule.domain.schedule.importOverwriteVersion(
                            state.config, state.periods, state.courses, state.timetableCatalog
                        )
                    } else null
                    val overwriteTarget = pendingTarget?.copy(
                        currentScheduleId = state.config.id,
                        currentVersion = liveVersion,
                    )
                    androidx.activity.compose.BackHandler {
                        if (!submitting) {
                            pendingDraft = null
                            pendingTarget = null
                        }
                    }
                    DetailActivityScaffold(
                        title = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_import_preview),
                        config = state.config,
                        onBack = {
                            if (!submitting) {
                                pendingDraft = null
                                pendingTarget = null
                            }
                        },
                        isolateContentFromBackdrop = true,
                        preserveStatusBarSpace = true
                    ) { backdrop ->
                    if (adapter == null) {
                        MissingCourseScreen(onBack = { finish() })
                    } else {
                        Box(modifier = Modifier.padding(top = detailContentTopPadding())) {
                            ConfirmScheduleScreen(
                                draft = previewDraft,
                                submitting = submitting,
                                errorMessage = saveError,
                                overwriteTarget = overwriteTarget,
                                warning = if (adapter.isGeneralEduTool()) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_edu_warning) else null,
                                backdrop = backdrop,
                                onCancel = {
                                    if (!submitting) {
                                        pendingDraft = null
                                        pendingTarget = null
                                    }
                                },
                                onConfirmOverwrite = { replaceNonCourse ->
                                    if (submitting) return@ConfirmScheduleScreen
                                    submitting = true
                                    saveError = null
                                    viewModel.importDraft(
                                        draft = previewDraft,
                                        createNewSchedule = false,
                                        expectedScheduleId = overwriteTarget?.scheduleId ?: state.config.id,
                                        expectedTargetVersion = overwriteTarget?.capturedVersion,
                                        replaceNonCourseItems = replaceNonCourse,
                                        historySource = adapter.school.name,
                                        onFailure = {
                                            submitting = false
                                            saveError = it.message ?: getString(com.xiaomanjun.sleepdownschedule.R.string.ui_save_failed_retry)
                                        },
                                    ) { scheduleId ->
                                        PendingImportSetupStore.put(this@EduImportActivityHost, scheduleId)
                                        returnToScheduleHome()
                                    }
                                },
                                onConfirm = { createNewSchedule ->
                                    if (submitting) return@ConfirmScheduleScreen
                                    submitting = true
                                    saveError = null
                                    viewModel.importDraft(
                                        draft = previewDraft,
                                        createNewSchedule = createNewSchedule,
                                        expectedScheduleId = overwriteTarget?.scheduleId ?: state.config.id,
                                        expectedTargetVersion = overwriteTarget?.capturedVersion,
                                        replaceNonCourseItems = false,
                                        historySource = adapter.school.name,
                                        onFailure = {
                                            submitting = false
                                            saveError = it.message ?: getString(com.xiaomanjun.sleepdownschedule.R.string.ui_save_failed_retry)
                                        },
                                    ) { scheduleId ->
                                        PendingImportSetupStore.put(this@EduImportActivityHost, scheduleId)
                                        returnToScheduleHome()
                                    }
                                }
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}
