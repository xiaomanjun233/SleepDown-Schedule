package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun CampusGradesPage(
    records: CampusRecordsSnapshot,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop? = null,
    onDataChanged: () -> Unit,
    onOpenSchoolAccount: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = records.pack
    val gradesSpec = pack?.recordsCapability(CampusCacheStore.CapabilityGrades)
    val runtime = remember { CampusPackRuntime(storage = context.applicationContext) }

    var search by remember { mutableStateOf("") }
    var sortMode by remember { mutableIntStateOf(0) } // 0 default, 1 score desc, 2 credits desc
    var syncing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val configured = records.configured
    val averageScore = records.averageScore
    val weightedGpa = records.weightedGpa

    fun syncNow() {
        if (syncing || !configured || gradesSpec == null || pack == null) return
        syncing = true
        statusText = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bindingId = CampusCredentialStore.bindingId(context, pack.id)
                    val creds = CampusCredentialStore.load(context, pack.id)
                    val records = runtime.fetchRecords(pack, creds, gradesSpec)
                    val now = System.currentTimeMillis()
                    CampusCacheStore.commitRecords(context, pack.id, bindingId, CampusCacheStore.CapabilityGrades, now) {
                        CampusCacheStore.saveGrades(context, pack.id, records, now)
                    }
                    records
                }
            }.onSuccess { records ->
                statusIsError = false
                statusText = context.getString(R.string.campus_grades_sync_ok, records.size)
                onDataChanged()
            }.onFailure { err ->
                statusIsError = true
                statusText = context.getString(R.string.campus_error_prefix, err.message ?: err.javaClass.simpleName)
            }
            syncing = false
        }
    }

    val query = search.trim()
    val termGroups = remember(records, query, sortMode) {
        if (query.isEmpty() && sortMode == 0) records.byTerm else {
            val groups = if (query.isEmpty()) records.byTerm else CampusCreditsCalculator.groupByTerm(
                records.grades.filter { it.title.contains(query, ignoreCase = true) }
            )
            groups.map { (term, items) ->
                val sorted = when (sortMode) {
                    1 -> items.sortedByDescending { CampusCreditsCalculator.scoreOf(it).toDoubleOrNull() ?: -1.0 }
                    2 -> items.sortedByDescending { CampusCreditsCalculator.creditsOf(it) ?: -1.0 }
                    else -> items
                }
                term to sorted
            }
        }
    }
    val otherTermLabel = stringResource(R.string.campus_grades_term_other)
    CampusRecordsScaffold(
        title = stringResource(R.string.campus_service_grades),
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        actions = { topBarBackdrop ->
            if (configured && gradesSpec != null) {
                CampusTopBarActionIcon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.campus_action_sync),
                    loading = syncing,
                    backdrop = topBarBackdrop,
                    onClick = ::syncNow,
                )
            }
        },
        floatingBottom = if (records.grades.isNotEmpty()) {
            { bottomBackdrop ->
                CampusFloatingSearchBar(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = stringResource(R.string.campus_search_grade_hint),
                    backdrop = bottomBackdrop,
                )
            }
        } else null,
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
            } else if (gradesSpec == null) {
                CampusCouiNoticeGroup(text = stringResource(R.string.campus_cap_unsupported), backdrop = backdrop)
            }
        }
        if (records.grades.isNotEmpty()) {
            item(key = "overview") {
                CampusCouiGroup(backdrop = backdrop, topSpacing = 8.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SummaryStat(
                            label = stringResource(R.string.campus_grades_avg_score),
                            value = averageScore?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(28.dp)
                                .background(CouiTheme.colorScheme.outlineVariant),
                        )
                        SummaryStat(
                            label = stringResource(R.string.campus_grades_gpa),
                            value = weightedGpa?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                CampusCouiSegmented(
                    labels = listOf(
                        stringResource(R.string.campus_grades_sort_default),
                        stringResource(R.string.campus_grades_sort_score),
                        stringResource(R.string.campus_grades_sort_credit),
                    ),
                    selectedIndex = sortMode,
                    onSelected = { sortMode = it },
                    backdrop = LocalCampusButtonBackdrop.current,
                    modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 12.dp),
                )
            }
            termGroups.forEachIndexed { groupIndex, (term, items) ->
                item(key = "grades:$term", contentType = "term") {
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = term.ifBlank { otherTermLabel },
                        topSpacing = if (groupIndex == 0) 2.dp else 14.dp,
                    ) {
                        items.forEachIndexed { index, record ->
                            if (index > 0) CampusCouiDivider()
                            val score = CampusCreditsCalculator.scoreOf(record)
                            val failed = CampusCreditsCalculator.isFailed(score)
                            val numeric = score.toDoubleOrNull()
                            val scoreTint = when {
                                failed -> CampusControlTokens.StatusError
                                numeric != null && numeric >= 90.0 -> CampusControlTokens.AccentGrades
                                else -> CampusControlTokens.AccentSchool
                            }
                            CampusCouiItem(
                                title = record.title,
                                summary = null,
                                trailing = if (score.isNotBlank()) {
                                    {
                                        CampusCouiBadge(
                                            label = score,
                                            selected = true,
                                            tint = scoreTint,
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        } else if (configured && gradesSpec != null) {
            item(key = "empty") {
                CampusCouiEmptyGroup(
                    message = stringResource(R.string.campus_grades_empty_hint),
                    backdrop = backdrop,
                    actionText = stringResource(if (syncing) R.string.campus_action_syncing else R.string.campus_action_sync),
                    onAction = ::syncNow,
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        CouiText(text = value, kind = CouiTextKind.TopBar, color = CouiTheme.colorScheme.onSurface)
        CouiText(text = label, kind = CouiTextKind.GroupFooter, color = CouiTheme.colorScheme.onSurfaceVariant)
    }
}
