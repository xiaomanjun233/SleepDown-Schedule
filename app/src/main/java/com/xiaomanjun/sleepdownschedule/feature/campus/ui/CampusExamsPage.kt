package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusDatedExam
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamParser
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.autoSyncCampusExamsToSchedule
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.syncCampusExamsToSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.TextStyle

@Composable
internal fun CampusExamsPage(
    records: CampusRecordsSnapshot,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop? = null,
    appState: AppState? = null,
    onDataChanged: () -> Unit,
    onOpenSchoolAccount: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = records.pack
    val examsSpec = pack?.recordsCapability(CampusCacheStore.CapabilityExams)
    val runtime = remember { CampusPackRuntime() }

    var syncing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val configured = records.configured

    LaunchedEffect(pack?.id, records.exams, appState?.config?.id) {
        val packId = pack?.id ?: return@LaunchedEffect
        if (records.exams.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching { autoSyncCampusExamsToSchedule(context, packId, records.exams, appState) }
        }
    }

    fun syncNow() {
        if (syncing || !configured || examsSpec == null || pack == null) return
        syncing = true
        statusText = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val creds = CampusCredentialStore.load(context, pack.id)
                    val records = runtime.fetchRecords(pack, creds, examsSpec)
                    val entries = CampusExamParser.toEntries(pack.id, records)
                        .sortedWith(compareBy({ it.date }, { it.startTime }))
                    val now = System.currentTimeMillis()
                    CampusCacheStore.saveExams(context, pack.id, entries, now)
                    CampusCacheStore.updateMeta(context) { meta ->
                        meta.copy(capabilitySyncedAt = meta.capabilitySyncedAt + (CampusCacheStore.CapabilityExams to now))
                    }
                    val scheduledCount = runCatching {
                        syncCampusExamsToSchedule(context, pack.id, entries, appState)
                    }.getOrDefault(0)
                    entries.size to scheduledCount
                }
            }.onSuccess { (totalCount, scheduledCount) ->
                statusIsError = false
                statusText = if (scheduledCount > 0) {
                    context.getString(R.string.campus_exams_synced_schedule_ok, totalCount, scheduledCount)
                } else {
                    context.getString(R.string.campus_exams_sync_ok, totalCount)
                }
                onDataChanged()
            }.onFailure { err ->
                statusIsError = true
                statusText = context.getString(R.string.campus_error_prefix, err.message ?: err.javaClass.simpleName)
            }
            syncing = false
        }
    }

    val agenda = records.examAgenda
    CampusRecordsScaffold(
        title = stringResource(R.string.campus_service_exams),
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        actions = { topBarBackdrop ->
            if (configured && examsSpec != null) {
                CampusTopBarActionIcon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.campus_action_sync),
                    loading = syncing,
                    backdrop = topBarBackdrop,
                    onClick = ::syncNow,
                )
            }
        },
    ) {
        item(key = "notices") {
            statusText?.let {
                CampusCouiNoticeGroup(text = it, backdrop = backdrop, isError = statusIsError, isSuccess = !statusIsError)
            }

            if (!configured) {
                CampusCouiEmptyGroup(
                    message = stringResource(R.string.campus_need_config),
                    backdrop = backdrop,
                    actionText = stringResource(R.string.campus_action_go_school),
                    onAction = onOpenSchoolAccount,
                )
            } else if (examsSpec == null) {
                CampusCouiNoticeGroup(text = stringResource(R.string.campus_cap_unsupported), backdrop = backdrop)
            }
        }
        if (records.exams.isEmpty()) {
            if (configured && examsSpec != null) {
                item(key = "empty") {
                    CampusCouiEmptyGroup(
                        message = stringResource(R.string.campus_exams_empty_hint),
                        backdrop = backdrop,
                        actionText = stringResource(if (syncing) R.string.campus_action_syncing else R.string.campus_action_sync),
                        onAction = ::syncNow,
                    )
                }
            }
        } else {
            if (agenda.upcoming.isNotEmpty()) {
                item(key = "upcoming") {
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = stringResource(R.string.campus_exams_upcoming),
                    ) {
                        agenda.upcoming.forEachIndexed { index, entry ->
                            if (index > 0) CampusCouiDivider()
                            ExamListItem(entry)
                        }
                    }
                }
            }
            agenda.pastByTerm.forEach { (term, exams) ->
                item(key = "past:$term", contentType = "examTerm") {
                    val parts = numericExamTerm.matchEntire(term)?.groupValues
                    val label = if (parts == null) term else stringResource(
                        R.string.campus_exams_term,
                        parts[1],
                        parts[2],
                        stringResource(
                            if (parts[3] == "1") R.string.campus_exams_term_first
                            else R.string.campus_exams_term_second
                        ),
                    )
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = label,
                        headerActions = {
                            CouiText(
                                text = stringResource(R.string.campus_exams_past),
                                kind = CouiTextKind.ItemSummary,
                                color = CouiTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    ) {
                        exams.forEachIndexed { index, exam ->
                            if (index > 0) CampusCouiDivider()
                            ExamListItem(exam)
                        }
                    }
                }
            }
        }
    }
}

private val numericExamTerm = Regex("""(\d{4})-(\d{4})-([12])""")

@Composable
private fun ExamListItem(exam: CampusDatedExam) {
    val entry = exam.entry
    val date = exam.date
    val days = exam.daysLeft
    val colors = CouiTheme.colorScheme
    val secondary = colors.onSurfaceVariant
    val time = listOf(entry.startTime, entry.endTime).filter { it.isNotBlank() }.joinToString(" – ")
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (date != null) {
            val locale = LocalConfiguration.current.locales[0]
            val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            val accent = if (days != null && days >= 0) CampusControlTokens.AccentExams else secondary
            Column(
                modifier = Modifier.widthIn(min = 42.dp)
                    .clearAndSetSemantics { contentDescription = "${entry.date} $weekday" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CouiText(text = stringResource(R.string.campus_exams_month, date.monthValue),
                    kind = CouiTextKind.ItemSummary, color = accent)
                Text(text = date.dayOfMonth.toString(), fontSize = 24.sp, lineHeight = 29.sp,
                    fontWeight = FontWeight.SemiBold, color = accent)
                CouiText(text = weekday, kind = CouiTextKind.ItemSummary, color = secondary)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            CouiText(text = entry.title, kind = CouiTextKind.ItemTitle, color = colors.onSurface)
            if ((date == null && entry.date.isNotBlank()) || time.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (date == null && entry.date.isNotBlank()) {
                        CouiText(text = entry.date, kind = CouiTextKind.ItemSummary, color = secondary)
                    }
                    if (time.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(CouiIcons.Time, null, Modifier.size(15.dp), tint = secondary)
                            Text(text = time, style = CouiTheme.typography.menuItem, color = colors.onSurface)
                        }
                    }
                }
            }
            if (entry.location.isNotBlank() || entry.seat.isNotBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (entry.location.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(CouiIcons.Filled.Location, null, Modifier.padding(top = 2.dp).size(15.dp), tint = secondary)
                            CouiText(text = entry.location, kind = CouiTextKind.ItemSummary, color = secondary)
                        }
                    }
                    if (entry.seat.isNotBlank()) {
                        CouiText(text = stringResource(R.string.campus_exams_seat, entry.seat),
                            kind = CouiTextKind.ItemSummary, color = colors.onSurface)
                    }
                }
            }
            if (entry.note.isNotBlank()) {
                CouiText(text = entry.note, kind = CouiTextKind.ItemSummary, color = secondary)
            }
        }
        if (!exam.finished && days != null) {
            CampusCouiBadge(
                label = if (days == 0) stringResource(R.string.campus_exams_today)
                    else stringResource(R.string.campus_exams_days_left, days),
                selected = days <= 7,
                tint = if (days <= 3) CampusControlTokens.StatusError else CampusControlTokens.AccentExams,
            )
        }
    }
}
