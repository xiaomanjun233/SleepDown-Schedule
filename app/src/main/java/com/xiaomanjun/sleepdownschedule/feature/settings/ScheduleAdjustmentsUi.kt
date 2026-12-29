package com.xiaomanjun.sleepdownschedule.feature.settings

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.DetailActivityScaffold
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTabletDetailPaneScaffold
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.openRegisteredActivity
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

internal fun adjustmentDateLabel(date: LocalDate): String =
    DateTimeFormatter.ofPattern(if (Locale.getDefault().language == "en") "MMM d, EEE" else "M月d日 E", Locale.getDefault()).format(date)

@Composable
internal fun ScheduleAdjustmentsSettingsRow(
    config: ScheduleConfigEntity,
    value: String,
    onChange: (String) -> Unit,
    onOpen: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val currentOnChange by rememberUpdatedState(onChange)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(ScheduleAdjustmentsActivity.ArrangementsExtra)?.let(currentOnChange)
        }
    }
    val entries = remember(value) { decodeScheduleAdjustments(value) }
    SettingsNavigationRow(
        title = context.getString(R.string.adjustments_title),
        subtitle = if (entries.isEmpty()) context.getString(R.string.adjustments_empty_summary) else
            context.getString(R.string.adjustments_summary, entries.count { it.sourceDate == null }, entries.count { it.sourceDate != null }),
        onClick = {
            if (onOpen != null) onOpen()
            else context.openRegisteredActivity(TransitionRouteId.SettingsToScheduleAdjustments,
                ScheduleAdjustmentsActivity.intent(context, config, value),
                launchActivity = { launcher.launch(it) })
        },
    )
}

private data class AdjustmentDeleteConfirmation(
    val entry: ScheduleAdjustment,
    val answer: CompletableDeferred<Boolean>,
)

@Composable
internal fun ScheduleAdjustmentsScreen(
    state: AppState,
    entries: List<ScheduleAdjustment>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: suspend (previous: List<ScheduleAdjustment>, updated: List<ScheduleAdjustment>) -> Unit,
    embedded: Boolean = false,
) {
    val context = LocalContext.current
    val latestEntries by rememberUpdatedState(entries)
    val config = state.config
    var year by rememberSaveable {
        mutableIntStateOf((parseScheduleDate(config.termStartDate)?.year ?: LocalDate.now().year).coerceIn(2000, 2100))
    }
    var yearDialogMounted by remember { mutableStateOf(false) }
    var yearDialogVisible by remember { mutableStateOf(false) }
    var queuedFetchYear by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var duplicateNotice by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<HolidayAdjustmentPreview?>(null) }
    var previewVisible by remember { mutableStateOf(false) }
    var duplicateAfterPreview by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<AdjustmentDraft?>(null) }
    var draftVisible by remember { mutableStateOf(false) }
    var draftError by remember { mutableStateOf<String?>(null) }
    var deleteConfirmation by remember { mutableStateOf<AdjustmentDeleteConfirmation?>(null) }
    var departing by remember { mutableStateOf<ScheduleAdjustment?>(null) }
    val displayedEntries = remember(entries, departing) {
        val outgoing = departing
        if (outgoing != null && entries.none { it.date == outgoing.date })
            (entries + outgoing).sortedBy(ScheduleAdjustment::date)
        else entries
    }
    val scope = rememberCoroutineScope()
    val swipes = remember { AdjustmentListSwipeState() }
    val listState = rememberLazyListState()
    // Make-up days refer to the original teaching date, including days that are now days off.
    val teachingState = remember(state) { state.copy(config = state.config.copy(scheduleAdjustmentsJson = "")) }

    fun inTerm(date: LocalDate): Boolean = !config.autoCurrentWeek || scheduleWeekForDateOrNull(config, date) != null

    fun coursePreview(source: String): String {
        val date = parseScheduleDate(source) ?: return context.getString(R.string.adjustments_select_source)
        val week = adjustedTeachingWeekForDate(config, date) ?: return context.getString(R.string.adjustments_source_outside_term)
        val courses = coursesForDate(teachingState.copy(config = teachingState.config.copy(currentWeek = week)), date)
        return context.getString(R.string.adjustments_week_courses, week, courses.size) +
            courses.takeIf { it.isNotEmpty() }?.joinToString(prefix = "\n", limit = 4) { it.name }.orEmpty()
    }

    fun validEntry(target: String, origin: String?, label: String = ""): ScheduleAdjustment {
        val date = requireNotNull(parseScheduleDate(target)) { context.getString(R.string.adjustments_select_date) }
        require(inTerm(date)) { context.getString(R.string.adjustments_outside_term) }
        if (origin != null) {
            val source = requireNotNull(parseScheduleDate(origin)) { context.getString(R.string.adjustments_select_source) }
            require(adjustedTeachingWeekForDate(config, source) != null) { context.getString(R.string.adjustments_source_outside_term) }
        }
        return scheduleAdjustmentFromInput(target, origin, label)
    }

    fun beginEdit(entry: ScheduleAdjustment?) {
        if (saving) return
        draft = if (entry == null) AdjustmentDraft(LocalDate.now().toString(), rest = true, source = "")
        else AdjustmentDraft(entry.date, entry.sourceDate == null, entry.sourceDate.orEmpty(),
            originalDate = entry.date, label = entry.label, allDayPlaceholder = entry.allDayPlaceholder)
        draftError = null
        draftVisible = true
    }

    fun closeEditor() {
        draftVisible = false
    }

    fun commitDraft() {
        if (saving || !draftVisible) return
        val current = draft ?: return
        scope.launch {
            try {
                val previous = latestEntries
                val entry = validEntry(current.date, current.source.takeUnless { current.rest }, current.label)
                    .copy(allDayPlaceholder = current.rest && current.allDayPlaceholder)
                val updated = replaceScheduleAdjustment(previous, current.originalDate, entry)
                if (updated != previous) onSave(previous, updated)
                error = null
                closeEditor()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                draftError = adjustmentFailureMessage(context, failure)
            }
        }
    }

    suspend fun confirmRemoval(entry: ScheduleAdjustment): Boolean {
        if (saving || deleteConfirmation != null || departing != null) return false
        val answer = CompletableDeferred<Boolean>()
        deleteConfirmation = AdjustmentDeleteConfirmation(entry, answer)
        try {
            if (!answer.await()) return false
            val previous = latestEntries
            val updated = previous.filterNot { it.date == entry.date }
            if (updated == previous) return false
            departing = entry
            try {
                onSave(previous, updated)
                error = null
            } catch (failure: Exception) {
                departing = null
                throw failure
            }
            return true
        } finally {
            if (deleteConfirmation?.answer === answer) deleteConfirmation = null
        }
    }

    fun finishRemoval(date: String) {
        if (departing?.date == date) departing = null
    }

    fun requestBack() {
        if (saving) return
        if (preview != null) previewVisible = false else onDismiss()
    }

    fun fetchHoliday(year: Int) {
        loading = true
        error = null
        scope.launch {
            try {
                val plans = planHolidays(HolidayApi.fetch(year)).mapNotNull { plan ->
                    val rests = plan.restDates.filter(::inTerm)
                    val makeups = plan.makeups.filter { inTerm(it.date) }
                    if (rests.isEmpty() && makeups.isEmpty()) null
                    else plan.copy(restDates = rests, makeups = makeups)
                }
                if (plans.isEmpty()) {
                    error = context.getString(R.string.adjustments_no_holidays, year)
                    return@launch
                }
                val current = latestEntries
                val (added, pending) = plans.partition { it.isAlreadyAdded(current) }
                if (pending.isEmpty()) {
                    duplicateNotice = true
                    return@launch
                }
                val saved = current.associateBy { it.date }
                preview = HolidayAdjustmentPreview(year, pending.map { plan ->
                    HolidayReview(plan, restSelected = true, makeups = plan.makeups.map { makeup ->
                        val existing = saved[makeup.date.toString()]?.sourceDate?.let(LocalDate::parse)
                        val source = (existing ?: makeup.suggestedSource)?.takeIf {
                            adjustedTeachingWeekForDate(config, it) != null
                        }
                        MakeupReview(makeup.date, source?.toString().orEmpty(), source != null)
                    })
                }, added, existingDates = saved.keys)
                previewVisible = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = when (failure) {
                    is IOException -> context.getString(R.string.adjustments_holiday_service_failed)
                    is SerializationException -> context.getString(R.string.adjustments_holiday_data_failed)
                    else -> failure.message ?: context.getString(R.string.adjustments_fetch_failed)
                }
            } finally {
                loading = false
            }
        }
    }

    fun updateReview(index: Int, transform: (HolidayReview) -> HolidayReview) {
        val current = preview ?: return
        val plan = current.reviews.getOrNull(index) ?: return
        preview = current.copy(reviews = current.reviews.toMutableList().also { it[index] = transform(plan) })
        error = null
    }

    fun updateMakeup(plan: Int, index: Int, transform: (MakeupReview) -> MakeupReview) {
        updateReview(plan) { review ->
            review.copy(makeups = review.makeups.toMutableList().also { it[index] = transform(it[index]) })
        }
    }

    fun applySelected() {
        if (saving || !previewVisible) return
        val pending = preview ?: return
        scope.launch {
            try {
                val imported = buildList {
                    pending.reviews.forEach { review ->
                        if (review.restSelected) review.plan.restDates.forEach {
                            add(validEntry(it.toString(), null, review.plan.name))
                        }
                        review.makeups.filter { it.selected }.forEach {
                            add(validEntry(it.date.toString(), it.source, review.plan.name))
                        }
                    }
                }
                require(imported.isNotEmpty()) { context.getString(R.string.adjustments_choose_one) }
                val previous = latestEntries
                val dates = imported.mapTo(hashSetOf()) { it.date }
                val updated = (previous.filterNot { it.date in dates } + imported).sortedBy { it.date }
                validateScheduleAdjustments(updated)
                duplicateAfterPreview = updated == previous
                if (!duplicateAfterPreview) onSave(previous, updated)
                previewVisible = false
                error = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = adjustmentFailureMessage(context, failure)
            }
        }
    }

    BackHandler(enabled = saving || preview != null, onBack = ::requestBack)
    val content: @Composable (Backdrop?) -> Unit = { backdrop ->
        SleepDownSecondaryPageList(
            modifier = Modifier.fillMaxSize(),
            contentTopPadding = detailContentTopPadding() + 8.dp,
            contentBottomPadding = detailContentBottomPadding(),
            state = listState,
        ) {
            item("adjustment-actions") {
                SettingsGroup(backdrop, config) {
                    SettingsNavigationRow(context.getString(R.string.adjustments_add), enabled = !saving) { beginEdit(null) }
                    SettingsDivider()
                    SettingsNavigationRow(
                        title = if (loading) context.getString(R.string.adjustments_fetching) else context.getString(R.string.adjustments_fetch),
                        subtitle = context.getString(R.string.adjustments_fetch_summary),
                        enabled = !loading && !saving,
                        onClick = {
                            queuedFetchYear = null
                            yearDialogMounted = true
                            yearDialogVisible = true
                        },
                    )
                    error.takeIf { preview == null }?.let {
                        SettingsDivider()
                        SettingsInfoRow(it, "")
                    }
                }
            }
            scheduleAdjustmentItems(
                entries = displayedEntries,
                config = config,
                swipes = swipes,
                enabled = !saving,
                departingDate = departing?.date,
                onEdit = ::beginEdit,
                confirmDelete = ::confirmRemoval,
                onDelete = { finishRemoval(it.date) },
                onRowDisposed = ::finishRemoval,
                onDeleteFailed = {
                    departing = null
                    error = adjustmentFailureMessage(context, it)
                },
            )
        }

        preview?.let { pending ->
            val selectedDates = remember(pending) { pending.selectedDates() }
            val replacements = remember(pending) { selectedDates.count { it in pending.existingDates } }
            HolidayAdjustmentPreviewSheet(
                visible = previewVisible,
                saving = saving,
                preview = pending,
                config = config,
                selectedCount = selectedDates.size,
                replacementCount = replacements,
                error = error,
                coursePreview = ::coursePreview,
                onRestSelection = { plan, selected -> updateReview(plan) { it.copy(restSelected = selected) } },
                onMakeupSelection = { plan, index, selected -> updateMakeup(plan, index) { it.copy(selected = selected) } },
                onMakeupSource = { plan, index, value -> updateMakeup(plan, index) {
                    it.copy(source = parseScheduleDate(value)?.toString().orEmpty())
                } },
                onApply = ::applySelected,
                onDismiss = { if (!saving) previewVisible = false },
                onDismissFinished = {
                    preview = null
                    error = null
                    if (duplicateAfterPreview) duplicateNotice = true
                    duplicateAfterPreview = false
                },
            )
        }

        if (yearDialogMounted) HolidayYearDialog(
            show = yearDialogVisible, initialYear = year, config = config,
            onDismiss = { yearDialogVisible = false },
            onDismissFinished = {
                yearDialogMounted = false
                queuedFetchYear?.let(::fetchHoliday)
                queuedFetchYear = null
            },
            onFetch = {
                year = it
                queuedFetchYear = it
                yearDialogVisible = false
            },
        )
        if (duplicateNotice) LiquidAlertDialog(
            title = context.getString(R.string.adjustments_latest_title),
            message = context.getString(R.string.adjustments_latest_message),
            actions = listOf(LiquidAlertAction(context.getString(R.string.action_ok), LiquidAlertActionStyle.Primary) { duplicateNotice = false }), config = config, onDismissRequest = { duplicateNotice = false },
        )
        deleteConfirmation?.let { confirmation ->
            LiquidAlertDialog(
                title = context.getString(R.string.adjustments_delete_title),
                message = context.getString(R.string.adjustments_delete_message, adjustmentDateLabel(LocalDate.parse(confirmation.entry.date))),
                actions = listOf(
                    LiquidAlertAction(context.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel) { confirmation.answer.complete(false) },
                    LiquidAlertAction(context.getString(R.string.settings_detail_delete), LiquidAlertActionStyle.Destructive) { confirmation.answer.complete(true) },
                ), config = config, onDismissRequest = { confirmation.answer.complete(false) },
            )
        }
        draft?.let { current ->
            AdjustmentEditorDialog(
                show = draftVisible,
                saving = saving,
                draft = current,
                error = draftError,
                backdrop = backdrop,
                config = config,
                onDraftChange = { if (!saving) { draft = it; draftError = null } },
                coursePreview = ::coursePreview,
                onSave = ::commitDraft,
                onCancel = ::closeEditor,
                onDismissFinished = { draft = null; draftError = null },
            )
        }
    }
    if (embedded) {
        CouiSettingsTabletDetailPaneScaffold(
            title = context.getString(R.string.adjustments_title), config = config, showBackButton = true, onBack = ::requestBack, content = content
        )
    } else {
        DetailActivityScaffold(title = context.getString(R.string.adjustments_title), config = config, onBack = ::requestBack, content = content)
    }
}

private fun adjustmentFailureMessage(context: android.content.Context, failure: Exception): String =
    if (failure is IllegalArgumentException || failure is IllegalStateException)
        failure.message ?: context.getString(R.string.adjustments_save_failed)
    else context.getString(R.string.adjustments_save_failed)
