package com.xiaomanjun.sleepdownschedule.feature.importing.history
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.os.Bundle
import android.view.WindowManager
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.importing.progress.*
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.CrossActivityTransitionHost
import com.xiaomanjun.sleepdownschedule.transition.legacy.returnToScheduleHome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AiImportHistoryDetailActivityHost : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        val entryId = intent.getStringExtra(AiImportHistoryEntryIdExtra).orEmpty()
        val app = application.scheduleData
        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle(AppState())
            CourseScheduleTheme(config = state.config) {
                val record by rememberHistoryRecord(entryId)
                CrossActivityTransitionHost(
                    activity = this@AiImportHistoryDetailActivityHost,
                    sourceContent = {
                        Box(Modifier.fillMaxSize().background(Color.Transparent)) {
                            record?.entry?.let {
                                AiImportHistoryRowContent(
                                    entry = it,
                                    modifier = Modifier.fillMaxSize(),
                                    textColor = glassForegroundColor(settingsVisualConfig(state.config))
                                )
                            }
                        }
                    }
                ) { requestClose ->
                    AiImportHistoryRecordContent(state.config, record, requestClose, { returnToScheduleHome() })
                }
            }
        }
    }
}

private data class LoadedHistoryRecord(val entry: AiImportHistoryEntry?)

@Composable
private fun rememberHistoryRecord(entryId: String): State<LoadedHistoryRecord?> {
    val context = LocalContext.current
    return produceState<LoadedHistoryRecord?>(null, context, entryId) {
        value = LoadedHistoryRecord(withContext(Dispatchers.IO) { AiImportHistoryStore.loadEntry(context, entryId) })
    }
}

@Composable
internal fun AiImportHistoryRecordPane(
    config: ScheduleConfigEntity,
    entryId: String,
    onBack: () -> Unit,
    onImportSubmitted: () -> Unit,
) {
    val record by rememberHistoryRecord(entryId)
    AiImportHistoryRecordContent(config, record, onBack, onImportSubmitted, embedded = true)
}

@Composable
private fun AiImportHistoryRecordContent(
    config: ScheduleConfigEntity,
    record: LoadedHistoryRecord?,
    onBack: () -> Unit,
    onImportSubmitted: () -> Unit,
    embedded: Boolean = false,
) {
    val context = LocalContext.current
    val entry = record?.entry
    val draft = remember(entry, config.id) { entry?.let { AiImportHistoryStore.restore(it, config).getOrNull() } }
    if (entry == null || draft == null) {
        DetailActivityScaffold(
            title = stringResource(R.string.import_history), config = config, onBack = onBack,
            avoidHomeTabBar = embedded
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (record != null) stringResource(R.string.import_history_not_found)
                    else stringResource(R.string.import_history_loading),
                    color = glassForegroundColor(settingsVisualConfig(config)).copy(alpha = 0.52f)
                )
            }
        }
        return
    }
    val progress = remember(entry, draft, context) { historyConversationProgress(entry, draft, context.resources) }
    if (embedded) {
        AiEduImportConversationPane(
            config = config, onClose = onBack, onImportSubmitted = onImportSubmitted,
            historicalProgress = progress, historicalDraft = draft, historicalEntryId = entry.id,
            showHistoryAction = false, embedded = true
        )
    } else {
        AiEduImportProgressPage(
            config = config, onClose = onBack, onImportSubmitted = onImportSubmitted,
            historicalProgress = progress, historicalDraft = draft, historicalEntryId = entry.id,
            showHistoryAction = false
        )
    }
}
