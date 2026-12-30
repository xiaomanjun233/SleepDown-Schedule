package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecordsSpec
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Standard records with no dedicated dashboard. Query on user navigation only, without a shared cache. */
internal fun CampusPack.additionalRecords() = recordsCapabilities().filterNot {
    it.id in setOf("exams", "grades", "credits", "classrooms", "water", "electricity", "utilities")
}

@Composable
internal fun CampusExtraRecordsPage(
    pack: CampusPack, spec: CampusRecordsSpec, backdrop: Backdrop?, panelBackdrop: Backdrop?,
    embedded: Boolean, dark: Boolean, onBack: () -> Unit
) {
    val app = LocalContext.current.applicationContext
    var generation by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var rows by remember { mutableStateOf<List<CampusRecord>?>(null) }
    LaunchedEffect(pack.id, pack.version, spec.id, generation) {
        loading = true
        rows = try {
            withContext(Dispatchers.IO) {
                fun credentials(): Map<String, String> {
                    val selected = CampusPackRepository.shared.activePack(app)
                    check(selected?.id == pack.id && selected.version == pack.version)
                    return CampusCredentialStore.load(app, pack.id).also { check(CampusCredentialStore.isConfigured(pack, it)) }
                }
                val source = credentials()
                val result = CampusPackRuntime(storage = app).fetchRecords(pack, source, spec)
                check(CampusCredentialStore.sameAccount(pack, source, credentials()))
                result
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        loading = false
    }
    CampusRawPageScaffold(title = spec.title.resolve(), onBack = onBack, backdrop = backdrop,
        panelBackdrop = panelBackdrop, embeddedInSettings = embedded, settingsDark = dark) { padding, _ ->
        SleepDownLazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(
            start = LocalCampusSecondaryHorizontalInset.current, end = LocalCampusSecondaryHorizontalInset.current,
            top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp
        )) {
            item {
                CampusCouiGroup(backdrop = backdrop) {
                    CampusCouiButton(
                        text = stringResource(if (rows == null && !loading) R.string.campus_action_retry else R.string.campus_action_sync),
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        enabled = !loading, loading = loading, onClick = { generation++ }
                    )
                }
                if (!loading && rows.isNullOrEmpty()) {
                    CampusCouiNoticeGroup(
                        text = stringResource(if (rows == null) R.string.campus_more_records_failed else R.string.campus_more_records_empty),
                        backdrop = backdrop, isError = rows == null
                    )
                }
            }
            items(rows.orEmpty()) { record ->
                CampusCouiGroup(backdrop = backdrop) {
                    CampusCouiItem(title = record.title, summary = record.details.joinToString("\n"),
                        maxSummaryLines = Int.MAX_VALUE)
                }
            }
        }
    }
}
