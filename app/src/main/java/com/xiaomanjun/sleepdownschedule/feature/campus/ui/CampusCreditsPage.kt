package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditCategoryStat
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditSummary
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCreditsCalculator
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CampusCreditsPage(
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
    val creditsSpec = pack?.recordsCapability(CampusCacheStore.CapabilityCredits)
    val gradesSpec = pack?.recordsCapability(CampusCacheStore.CapabilityGrades)
    val runtime = remember { CampusPackRuntime() }

    var syncing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val configured = records.configured
    val progressList = records.requirements
    val primaryList = remember(progressList) { CampusCreditsCalculator.primary(progressList) }
    val summary = records.gradeSummary
    val typeBreakdown = records.byType
    val termGroups = records.byTerm

    fun syncNow() {
        if (syncing || !configured || pack == null || (creditsSpec == null && gradesSpec == null)) return
        syncing = true
        statusText = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val creds = CampusCredentialStore.load(context, pack.id)
                    val now = System.currentTimeMillis()
                    if (gradesSpec != null && (records.grades.isEmpty() || CampusCacheStore.isCapabilityStale(context, CampusCacheStore.CapabilityGrades, now))) {
                        val g = runtime.fetchRecords(pack, creds, gradesSpec)
                        CampusCacheStore.saveGrades(context, pack.id, g, now)
                        CampusCacheStore.updateMeta(context) { m ->
                            m.copy(capabilitySyncedAt = m.capabilitySyncedAt + (CampusCacheStore.CapabilityGrades to now))
                        }
                    }
                    if (creditsSpec != null) {
                        val c = runtime.fetchRecords(pack, creds, creditsSpec)
                        CampusCacheStore.saveCredits(context, pack.id, c, now)
                        CampusCacheStore.updateMeta(context) { m ->
                            m.copy(capabilitySyncedAt = m.capabilitySyncedAt + (CampusCacheStore.CapabilityCredits to now))
                        }
                        c.size
                    } else {
                        CampusCacheStore.loadGrades(context).records.size
                    }
                }
            }.onSuccess { count ->
                statusIsError = false
                statusText = context.getString(R.string.campus_credits_sync_ok, count)
                onDataChanged()
            }.onFailure { err ->
                statusIsError = true
                statusText = context.getString(R.string.campus_error_prefix, err.message ?: err.javaClass.simpleName)
            }
            syncing = false
        }
    }

    val grouped = remember(progressList) { progressList.groupBy { it.group } }
    CampusRecordsScaffold(
        title = stringResource(R.string.campus_service_credits),
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        actions = { topBarBackdrop ->
            if (configured && (creditsSpec != null || gradesSpec != null)) {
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
            } else if (creditsSpec == null) {
                CampusCouiNoticeGroup(text = stringResource(R.string.campus_credits_fallback_hint), backdrop = backdrop)
            }
        }
        if (progressList.isNotEmpty()) {
            item(key = "requirements") {
                val primaryTotalEarned = primaryList.sumOf { it.earned }
                val primaryTotalRequired = primaryList.sumOf { it.required }
                CreditRequirementOverviewGroup(
                    earned = primaryTotalEarned,
                    required = primaryTotalRequired,
                    requirementCount = progressList.size,
                    backdrop = backdrop,
                )
            }
            for ((group, items) in grouped) {
                item(key = "requirement:$group", contentType = "requirement") {
                    CampusCouiGroup(backdrop = backdrop, title = group) {
                        items.forEachIndexed { index, item ->
                            if (index > 0) CampusCouiDivider()
                            CreditProgressListRow(title = item.title, earned = item.earned, required = item.required)
                        }
                    }
                }
            }
        } else if (summary.courseCount > 0) {
            item(key = "overview") {
                GradeCreditOverviewGroup(summary = summary, backdrop = backdrop)
            }
            if (typeBreakdown.isNotEmpty()) {
                item(key = "categories") {
                    val maxEarned = typeBreakdown.maxOfOrNull { it.earned }?.coerceAtLeast(1.0) ?: 1.0
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = stringResource(R.string.campus_credits_by_type_title),
                    ) {
                        typeBreakdown.forEachIndexed { index, stat ->
                            if (index > 0) CampusCouiDivider()
                            CreditCategoryStatRow(stat = stat, referenceMax = maxEarned)
                        }
                    }
                }
            }
            for ((term, records) in termGroups) {
                item(key = "credits:$term", contentType = "term") {
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = term.ifBlank { stringResource(R.string.campus_credits_by_term_title) },
                    ) {
                        records.forEachIndexed { index, record ->
                            if (index > 0) CampusCouiDivider()
                            val credit = CampusCreditsCalculator.creditsOf(record)
                            val failed = CampusCreditsCalculator.isFailed(CampusCreditsCalculator.scoreOf(record))
                            CampusCouiItem(
                                title = record.title,
                                trailing = credit?.let { value ->
                                    {
                                        CampusCouiBadge(
                                            label = stringResource(
                                                R.string.campus_credits_value,
                                                CampusCreditsCalculator.formatCredit(value),
                                            ),
                                            selected = true,
                                            tint = if (failed) CampusControlTokens.StatusError else CampusControlTokens.AccentCredits,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        } else if (configured) {
            item(key = "empty") {
                CampusCouiEmptyGroup(
                    message = stringResource(R.string.campus_credits_empty_hint),
                    backdrop = backdrop,
                    actionText = stringResource(if (syncing) R.string.campus_action_syncing else R.string.campus_action_sync),
                    onAction = ::syncNow,
                )
            }
        }
    }
}

@Composable
private fun CreditRequirementOverviewGroup(
    earned: Double,
    required: Double,
    requirementCount: Int,
    backdrop: Backdrop?,
) {
    val ratio = if (required > 0.0) (earned / required).toFloat().coerceIn(0f, 1f) else 0f
    val remain = (required - earned).coerceAtLeast(0.0)
    CampusCouiGroup(backdrop = backdrop, topSpacing = 8.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CouiText(
                    text = stringResource(
                        R.string.campus_credits_req_summary,
                        CampusCreditsCalculator.formatCredit(earned),
                        CampusCreditsCalculator.formatCredit(required),
                    ),
                    kind = CouiTextKind.ItemTitle,
                    color = CouiTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                CouiText(
                    text = stringResource(R.string.campus_credits_req_count, requirementCount),
                    kind = CouiTextKind.GroupFooter,
                    color = CouiTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CouiCapsuleShape)
                    .background(CouiTheme.colorScheme.outlineVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .clip(CouiCapsuleShape)
                        .background(
                            if (ratio >= 1f) CampusControlTokens.StatusSuccess else CampusControlTokens.AccentCredits
                        ),
                )
            }
            CouiText(
                text = if (required > 0.0 && remain <= 0.001) stringResource(R.string.campus_credits_done)
                else stringResource(R.string.campus_credits_remaining, CampusCreditsCalculator.formatCredit(remain)),
                kind = CouiTextKind.GroupFooter,
                color = CouiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GradeCreditOverviewGroup(summary: CampusCreditSummary, backdrop: Backdrop?) {
    CampusCouiGroup(backdrop = backdrop, topSpacing = 8.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiText(
                text = stringResource(
                    R.string.campus_credits_earned_summary,
                    CampusCreditsCalculator.formatCredit(summary.earned),
                    CampusCreditsCalculator.formatCredit(summary.total),
                ),
                kind = CouiTextKind.TopBar,
                color = CouiTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CampusCouiBadge(
                    label = stringResource(R.string.campus_home_grade_count, summary.courseCount),
                    selected = true,
                    tint = CampusControlTokens.AccentCredits,
                )
                if (summary.failedCount > 0) {
                    CampusCouiBadge(
                        label = stringResource(R.string.campus_credits_failed_count, summary.failedCount),
                        selected = true,
                        tint = CampusControlTokens.StatusError,
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditCategoryStatRow(stat: CampusCreditCategoryStat, referenceMax: Double) {
    val ratio = (stat.earned / referenceMax).toFloat().coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = stat.label,
                kind = CouiTextKind.ItemTitle,
                color = CouiTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            CouiText(
                text = stringResource(R.string.campus_credits_value, CampusCreditsCalculator.formatCredit(stat.earned)),
                kind = CouiTextKind.ItemValue,
                color = CouiTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CouiCapsuleShape)
                .background(CampusControlTokens.Divider),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .fillMaxHeight()
                    .clip(CouiCapsuleShape)
                    .background(CampusControlTokens.AccentCredits),
            )
        }
    }
}

@Composable
private fun CreditProgressListRow(title: String, earned: Double, required: Double) {
    val ratio = if (required > 0.0) (earned / required).toFloat().coerceIn(0f, 1f) else 0f
    val done = required > 0.0 && earned + 0.001 >= required
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = CouiTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            CouiText(
                text = stringResource(
                    R.string.campus_credits_value,
                    "${CampusCreditsCalculator.formatCredit(earned)} / ${CampusCreditsCalculator.formatCredit(required)}",
                ),
                kind = CouiTextKind.ItemValue,
                color = if (done) CampusControlTokens.StatusSuccess else CouiTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CouiCapsuleShape)
                .background(CampusControlTokens.Divider),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .fillMaxHeight()
                    .clip(CouiCapsuleShape)
                    .background(if (done) CampusControlTokens.StatusSuccess else CampusControlTokens.AccentCredits),
            )
        }
    }
}
