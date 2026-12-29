package com.xiaomanjun.sleepdownschedule.feature.importing.history
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.ui.theme.CourseScheduleTheme
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.WindowManager
import com.xiaomanjun.sleepdownschedule.core.locale.LocalizedActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.scroll.couiVerticalScroll
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeleteBottomSpace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeletionSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionChrome
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTabletDetailPaneScaffold
import com.xiaomanjun.sleepdownschedule.feature.importing.*
import com.xiaomanjun.sleepdownschedule.feature.importing.progress.*
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.CrossActivityTransitionHost
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AiImportHistoryActivityHost : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ActivityTransitionCoordinator.prepareDestinationBeforeOnCreate(this)
        super.onCreate(savedInstanceState)
        ActivityTransitionCoordinator.installDestinationWindowBackground(this)
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        val app = application.scheduleData
        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle(AppState())
            CourseScheduleTheme(config = state.config) {
                val transitionScope = rememberCoroutineScope()
                val pageConfig = settingsVisualConfig(state.config)
                val pageBackgroundArgb = settingsPageBackground(pageConfig).toArgb()
                CrossActivityTransitionHost(
                    activity = this@AiImportHistoryActivityHost,
                    sourceContent = {
                        Box(
                            Modifier.fillMaxSize().background(
                                if (appUsesDarkTheme(state.config)) {
                                    Color.White.copy(alpha = 0.10f)
                                } else {
                                    Color.White.copy(alpha = 0.28f)
                                }
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_history),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                ) { requestClose ->
                    AiImportHistoryPage(
                        config = state.config,
                        onBack = requestClose,
                        onOpen = { entry, rowBounds, sourceSnapshot, backgroundSnapshot, returnBoundsProvider ->
                            if (sourceSnapshot != null && backgroundSnapshot != null) {
                                val anchor = TransitionAnchorFrame(
                                    boundsInWindow = rowBounds,
                                    cornerRadiusPx = with(resources.displayMetrics) { 18f * density },
                                    bitmap = sourceSnapshot
                                )
                                transitionScope.launch {
                                    ActivityTransitionCoordinator.open(
                                        activity = this@AiImportHistoryActivityHost,
                                        routeId = TransitionRouteId.AiHistoryToDetail,
                                        intent = AppComponentNames.intentFor(
                                            this@AiImportHistoryActivityHost,
                                            AppComponentNames.AiImportHistoryDetailActivity
                                        ).putExtra(AiImportHistoryEntryIdExtra, entry.id),
                                        payload = TransitionPayload(
                                            openingAnchor = anchor,
                                            // The row may scroll, be reshuffled or disappear while the
                                            // detail is open; resolve the live landing position by ID.
                                            returnAnchorProvider = TransitionAnchorProvider {
                                                returnBoundsProvider()?.let { anchor.copy(boundsInWindow = it) }
                                            },
                                            backgroundBitmap = backgroundSnapshot,
                                            backgroundColor = pageBackgroundArgb
                                        )
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }

}

@Composable
internal fun AiImportHistoryPage(
    config: ScheduleConfigEntity,
    onBack: () -> Unit,
    onOpenInPane: ((AiImportHistoryEntry) -> Unit)? = null,
    onOpen: ((
        AiImportHistoryEntry,
        androidx.compose.ui.geometry.Rect,
        Bitmap?,
        Bitmap?,
        () -> androidx.compose.ui.geometry.Rect?
    ) -> Unit)? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pageConfig = settingsVisualConfig(config)
    val pageColor = settingsPageBackground(pageConfig)
    val textColor = glassForegroundColor(pageConfig)
    var entries by remember { mutableStateOf<List<AiImportHistoryEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        entries = withContext(Dispatchers.IO) { AiImportHistoryStore.load(context) }
        loaded = true
    }
    var revealedEntryId by remember { mutableStateOf<String?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val strings = context.resources
    val selectionPrompt = stringResource(R.string.import_history_select_prompt)
    val selection = remember(selectionPrompt) { CardDeletionSelection(selectionPrompt) }
    val listBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "import-history-list") {
        drawRect(pageColor)
        drawContent()
    }
    suspend fun deleteEntries(ids: Set<String>) {
        deleteError = null
        withContext(Dispatchers.IO) { AiImportHistoryStore.delete(context, ids) }
        entries = entries.filterNot { it.id in ids }
    }
    val scope = rememberCoroutineScope()
    val snapshotLayer = if (onOpen != null) rememberGraphicsLayer() else null
    val snapshotRequested = remember { AtomicBoolean(false) }
    var snapshotRequestVersion by remember { mutableStateOf(0) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    // Only fully visible cards can be used as the return anchor.
    val rowBounds = remember {
        mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()
    }
    Box(
        Modifier
            .semantics { testTag = "benchmark_import_history_list" }
            .fillMaxSize()
            .onGloballyPositioned {
                rootPosition = it.positionInWindow()
                rootSize = it.size
            }
            .drawWithContent {
                if (snapshotLayer != null && snapshotRequestVersion >= 0 &&
                    snapshotRequested.compareAndSet(true, false)) {
                    snapshotLayer.record { this@drawWithContent.drawContent() }
                }
                drawContent()
            }
    ) {
        val listContent: @Composable (Backdrop?) -> Unit = {
            val scrollable = Modifier.fillMaxSize().glassBackdropProducer(listBackdrop)
                .couiVerticalScroll(rememberScrollState())
            if (entries.isEmpty()) {
                Box(scrollable, contentAlignment = Alignment.Center) {
                    if (loaded) Text(stringResource(R.string.import_history_empty), color = textColor.copy(alpha = 0.52f))
                }
            } else {
                Column(
                    modifier = scrollable.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = detailContentTopPadding() + 10.dp,
                        bottom = detailContentBottomPadding() +
                            if (selection.active) CardDeleteBottomSpace else 0.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    entries.forEach { entry ->
                        key(entry.id) {
                            AiImportHistorySwipeRow(
                                entry = entry,
                                textColor = textColor,
                                selection = selection,
                                onStartSelection = {
                                    revealedEntryId = null
                                    deleteError = null
                                    selection.start(entry.id)
                                },
                                revealed = revealedEntryId == entry.id,
                                onRevealChange = { open ->
                                    if (open && !selection.active) revealedEntryId = entry.id
                                    else if (revealedEntryId == entry.id) revealedEntryId = null
                                },
                                onDelete = { deleteEntries(setOf(entry.id)) },
                                onDeleteFailed = { deleteError = it },
                                onOpen = { bounds ->
                                    if (onOpenInPane != null) {
                                        onOpenInPane(entry)
                                    } else if (snapshotLayer != null && onOpen != null) scope.launch {
                                        snapshotRequested.set(true)
                                        snapshotRequestVersion += 1
                                        withFrameNanos { }
                                        withFrameNanos { }
                                        val frame = runCatching {
                                            snapshotLayer.toImageBitmap().asAndroidBitmap()
                                        }.getOrNull()
                                        if (selection.active || entries.none { it.id == entry.id }) return@launch
                                        onOpen(
                                            entry,
                                            bounds,
                                            frame?.cropToWindowBounds(bounds, rootPosition),
                                            frame,
                                            { rowBounds[entry.id] }
                                        )
                                    }
                                },
                                onBoundsChanged = { bounds ->
                                    val fullyVisible = rootSize.height > 0 && bounds.width > 0f && bounds.height > 0f &&
                                        bounds.top >= rootPosition.y &&
                                        bounds.bottom <= rootPosition.y + rootSize.height &&
                                        bounds.left >= rootPosition.x &&
                                        bounds.right <= rootPosition.x + rootSize.width
                                    if (fullyVisible) rowBounds[entry.id] = bounds
                                    else rowBounds.remove(entry.id)
                                }
                            )
                            DisposableEffect(entry.id) {
                                onDispose { rowBounds.remove(entry.id) }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                CardSelectionChrome(
                    selection = selection,
                    cards = remember(entries) { entries.associateBy(AiImportHistoryEntry::id) },
                    config = pageConfig,
                    backdrop = listBackdrop,
                    confirmationTitle = stringResource(R.string.import_history_delete_title),
                    confirmationMessage = { count -> strings.getString(R.string.import_history_delete_message, count) },
                    onDelete = { selected -> deleteEntries(selected.mapTo(mutableSetOf()) { it.id }) }
                )
            }
        }
        val historyTitle = stringResource(R.string.import_history)
        if (onOpenInPane != null) {
            CouiSettingsTabletDetailPaneScaffold(
                title = historyTitle, config = config, showBackButton = true, onBack = onBack, content = listContent
            )
        } else {
            DetailActivityScaffold(
                title = historyTitle, config = config, onBack = onBack,
                content = listContent
            )
        }
    }
}

private fun Bitmap.cropToWindowBounds(
    bounds: androidx.compose.ui.geometry.Rect,
    rootPosition: Offset
): Bitmap? = runCatching {
    val left = (bounds.left - rootPosition.x).roundToInt().coerceIn(0, width - 1)
    val top = (bounds.top - rootPosition.y).roundToInt().coerceIn(0, height - 1)
    val cropWidth = bounds.width.roundToInt().coerceIn(1, width - left)
    val cropHeight = bounds.height.roundToInt().coerceIn(1, height - top)
    Bitmap.createBitmap(this, left, top, cropWidth, cropHeight)
}.getOrNull()
