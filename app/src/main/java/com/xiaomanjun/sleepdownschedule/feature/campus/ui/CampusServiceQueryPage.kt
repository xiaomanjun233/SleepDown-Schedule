package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryOption
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryParameter
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceQuery
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryWidget
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusServiceFilters
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusHttpException
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusPackRuntime
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusSessionExpiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private fun campusQueryDateLabel(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) + " · " +
        date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

// Credentials and results are never placed in the dashboard snapshot or background sync.
private suspend fun <T> withSchoolAccount(
    context: Context,
    pack: CampusPack,
    service: CampusServiceQuery,
    request: suspend (Map<String, String>) -> T,
): T = withContext(Dispatchers.IO) {
    fun credentials(): Map<String, String> {
        val active = CampusPackRepository.shared.activePack(context)
        if (active?.id != pack.id || active.version != pack.version) throw CampusSessionExpiredException("学校已变更")
        val available = CampusPackRepository.shared.availableServices(context, active)
        val current = available?.services?.firstOrNull { it.id == service.id } as? CampusServiceQuery
        if (current?.version != service.version) throw CampusSessionExpiredException("学校服务已变更")
        if (service.auth.independent != null) return emptyMap()
        val saved = CampusCredentialStore.load(context, pack.id)
        if (!CampusCredentialStore.isConfigured(pack, saved)) {
            throw CampusSessionExpiredException("学校账号已变更")
        }
        return saved
    }
    val account = credentials()
    val result = request(account)
    if (!CampusCredentialStore.sameAccount(pack, account, credentials())) throw CampusSessionExpiredException("学校账号已变更")
    result
}

@Composable
internal fun CampusServiceQueryPage(
    pack: CampusPack,
    service: CampusServiceQuery,
    profileFields: Map<String, String>,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onOpenSchoolAccount: () -> Unit,
    onEditProfile: (() -> Unit)?,
    onBack: () -> Unit,
) {
    if (service.id != "classrooms" || service.parameters.isEmpty()) {
        CampusQueryContent(pack, service, profileFields, backdrop, panelBackdrop, onOpenSchoolAccount, onEditProfile, onBack)
        return
    }
    ClassroomPages(
        selector = { open ->
            CampusQueryContent(pack, service, profileFields, backdrop, panelBackdrop, onOpenSchoolAccount, onEditProfile,
                onBack, open = open)
        },
        results = { target, close ->
            CampusQueryContent(pack, service, profileFields, backdrop, panelBackdrop, onOpenSchoolAccount, onEditProfile,
                close, destination = target)
        },
    )
}

// An empty UI selection means all day. Keep optional fields empty for the school's
// all-day expression, and expand required ranges using only the returned school slots.
internal fun CampusQueryParameter.classroomPeriodValue(selection: String, periods: List<CampusTimeSlot>): String {
    if (selection.isNotBlank() || !required) return selection
    val numbers = periods.map { it.number }.filter { it in bounds }
    return if (numbers.isEmpty()) "" else "${numbers.min()}-${numbers.max()}"
}

@Composable
private fun CampusQueryContent(
    pack: CampusPack,
    service: CampusServiceQuery,
    profileFields: Map<String, String>,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onOpenSchoolAccount: () -> Unit,
    onEditProfile: (() -> Unit)?,
    onBack: () -> Unit,
    open: ((ClassroomDestination) -> Unit)? = null,
    destination: ClassroomDestination? = null,
) {
    val context = LocalContext.current.applicationContext
    val focus = LocalFocusManager.current
    val classrooms = service.id == "classrooms"
    val building = service.parameters.firstOrNull {
        classrooms && it.key == "building" && it.widget == CampusQueryWidget.CHOICE
    }
    val pickingBuilding = open != null && building != null
    // Delay dependent floor/period requests and validation until the user confirms a building.
    val queryFields = if (pickingBuilding) service.parameters.filter { it == building || it.key == "campus" }
        else service.parameters
    val runtime = remember { CampusPackRuntime(storage = context.applicationContext) }
    val today = remember { LocalDate.now() }
    val days = remember { List(14) { today.with(DayOfWeek.MONDAY).plusDays(it.toLong()) } }
    var values by remember {
        val defaults = (destination?.values ?: service.defaults(today)).toMutableMap()
        for (field in service.parameters) {
            if (classrooms && destination == null && field.widget == CampusQueryWidget.TIME) defaults[field.key] = ""
            if (field.widget == CampusQueryWidget.DATE && days.none { it.toString() == defaults[field.key] }) {
                defaults[field.key] = today.toString()
            }
        }
        mutableStateOf<Map<String, String>>(defaults)
    }
    var filters by remember { mutableStateOf(destination?.filters ?: CampusServiceFilters()) }
    var initialQuery by remember { mutableStateOf(destination != null) }
    var adjusting by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var request by remember { mutableStateOf<Map<String, String>?>(values.takeIf { service.parameters.isEmpty() }) }
    var result by remember { mutableStateOf<List<CampusRecord>?>(null) }
    var failure by remember { mutableStateOf<Int?>(null) }
    var failureDetail by remember { mutableStateOf<String?>(null) }
    var failureExpired by remember { mutableStateOf(false) }
    val dependencies = queryFields.mapNotNull { field ->
        val source = field.source
        if (source != null || field.widget == CampusQueryWidget.TIME) {
            field.key to source?.dependsOn.orEmpty().map { values[it] }
        } else null
    }.toMap()
    var loaded by remember { mutableStateOf(destination?.loaded.orEmpty()) }
    val keys = dependencies.keys.filterTo(mutableSetOf()) { loaded[it] != dependencies[it] }

    LaunchedEffect(dependencies, reload) {
        if (keys.isEmpty()) return@LaunchedEffect
        val input = values
        loaded = loaded - keys
        filters = filters.copy(options = filters.options - keys, failed = filters.failed - keys)
        try {
            val next = withSchoolAccount(context, pack, service) { account ->
                runtime.serviceFilters(pack, account, service, input, keys, profileFields)
            }
            filters = CampusServiceFilters(
                options = filters.options + next.options,
                periods = next.periods.ifEmpty { filters.periods },
                failed = filters.failed + next.failed,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            filters = filters.copy(failed = filters.failed + keys)
        }
        loaded = dependencies
    }

    fun change(name: String, value: String) {
        if (value == values[name]) return
        initialQuery = false
        values = service.edit(values, name, value)
        request = null
        result = null
        failure = null
        failureDetail = null
        failureExpired = false
    }

    LaunchedEffect(request) {
        val input = request ?: return@LaunchedEffect
        try {
            val rows = withSchoolAccount(context, pack, service) {
                runtime.fetchServiceRecords(pack, it, service, input, profileFields)
            }
            if (request === input) result = rows
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (request === input) {
                val expired = classrooms && (error is CampusSessionExpiredException ||
                    (error is CampusHttpException && error.status in listOf(401, 403)))
                failureExpired = expired
                failureDetail = resolveCampusQueryFailureDetail(error, expired)
                failure = if (!classrooms) R.string.campus_utilities_failed
                else if (expired) R.string.campus_classrooms_expired else R.string.campus_classrooms_failed
            }
        } finally {
            if (request === input) request = null
        }
    }

    val rows = result
    val dayTime = if (classrooms) service.parameters.singleOrNull { it.widget == CampusQueryWidget.TIME }
        ?.takeIf { field -> filters.periods.any { it.number in field.bounds } } else null
    val day = remember(service, profileFields, values, filters, rows) { ClassroomDayState() }
    val inputValues = if (!classrooms) values else values.toMutableMap().apply {
        for (field in queryFields) if (field.widget == CampusQueryWidget.TIME) {
            this[field.key] = field.classroomPeriodValue(values[field.key].orEmpty(), filters.periods)
        }
    }
    val canSubmit = queryFields.all { field ->
        val current = inputValues[field.key].orEmpty().trim()
        when {
            current.isEmpty() -> !field.required
            field.widget == CampusQueryWidget.CHOICE ->
                (field.available(values) + filters.options[field.key].orEmpty()).any { it.value == current }
            field.widget == CampusQueryWidget.TIME -> {
                val range = field.parseRange(current)
                filters.periods.any { it.number == range.first } && filters.periods.any { it.number == range.last }
            }
            else -> true
        }
    }
    fun submit() {
        focus.clearFocus()
        result = null
        failure = null
        failureDetail = null
        failureExpired = false
        adjusting = false
        request = inputValues
    }
    LaunchedEffect(initialQuery, keys, canSubmit) {
        if (initialQuery && keys.isEmpty()) {
            initialQuery = false
            if (canSubmit) submit() else adjusting = true
        }
    }
    val buttonTitle = stringResource(when {
        !classrooms -> R.string.campus_utilities_search
        service.parameters.isEmpty() && pack.recordsCapability("classrooms") != null -> R.string.campus_classrooms_today
        else -> R.string.campus_classrooms_search
    })
    val busy = initialQuery || request != null || keys.isNotEmpty()
    val resultsTitle = building?.choices(values, filters)?.firstOrNull { it.value == values["building"] }?.label
        ?: stringResource(R.string.campus_classrooms_results)
    CampusRecordsScaffold(
        title = destination?.title ?: service.title.resolve(),
        onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop, actions = {},
        floatingBottom = if (classrooms) { { chrome ->
            ClassroomQueryButton(buttonTitle, canSubmit, busy, chrome) { anchor ->
                if (open == null) submit() else {
                    focus.clearFocus()
                    open(ClassroomDestination(resultsTitle, anchor, values, filters, loaded))
                }
            }
        } } else null,
    ) {
        item("filters") {
            val fields = if (destination == null) queryFields else queryFields.filterNot { field ->
                field.key == "building" || field.key == "campus" || (building == null && !adjusting && failure == null && !rows.isNullOrEmpty() &&
                    (field.widget == CampusQueryWidget.DATE || field.widget == CampusQueryWidget.TIME))
            }
            if (classrooms) ClassroomFilters(
                fields, days, today, values, filters, keys, backdrop,
                change = ::change,
            )
            val remaining = if (classrooms) fields.filterNot { it.inClassroomPicker() } else fields
            if (remaining.isNotEmpty()) CampusCouiGroup(backdrop = backdrop, topSpacing = if (classrooms) 12.dp else null) {
                remaining.forEachIndexed { index, field ->
                    val label = field.label.resolve()
                    val current = values[field.key].orEmpty()
                    if (index > 0) CampusCouiDivider()
                    when (field.widget) {
                        CampusQueryWidget.TEXT -> CampusCouiTextFieldRow(
                            value = current, onValueChange = { change(field.key, it) }, label = label,
                            placeholder = if (field.required) stringResource(R.string.campus_service_enter, label)
                                else stringResource(R.string.campus_service_optional),
                        )
                        CampusQueryWidget.RANGE -> CampusNumberRange(field, current, backdrop) { change(field.key, it) }
                        CampusQueryWidget.DATE -> CampusCouiDropdownItem(
                            title = label, summary = null, backdrop = backdrop,
                            items = days.map(::campusQueryDateLabel),
                            selectedIndex = days.indexOfFirst { it.toString() == current },
                            onSelectedIndexChange = { change(field.key, days[it].toString()) },
                        )
                        CampusQueryWidget.CHOICE -> {
                            val choices = (field.available(values) + filters.options[field.key].orEmpty()).distinctBy { it.value }
                            CampusCouiDropdownItem(
                                title = label, summary = null, backdrop = backdrop,
                                items = choices.map(CampusQueryOption::label),
                                enabled = choices.isNotEmpty() && field.key !in keys,
                                selectedIndex = choices.indexOfFirst { it.value == current },
                                onSelectedIndexChange = { change(field.key, choices[it].value) },
                            )
                        }
                        CampusQueryWidget.TIME -> CampusPeriodRange(
                            label, current, filters.periods, backdrop,
                        ) { change(field.key, it) }
                    }
                }
            }
            if (filters.failed.isNotEmpty()) {
                CampusCouiEmptyGroup(
                    stringResource(R.string.campus_classrooms_filters_failed), backdrop,
                    stringResource(R.string.campus_action_retry),
                    onAction = { loaded = loaded - filters.failed; reload++ },
                )
            }
            if (!classrooms) CampusCouiButton(
                text = buttonTitle, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                enabled = canSubmit, loading = busy, backdrop = backdrop, onClick = ::submit,
            )
            if (onEditProfile != null) CampusCouiButton(
                text = stringResource(R.string.campus_service_edit_account), primary = false,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), backdrop = backdrop, onClick = onEditProfile,
            )
            failure?.let {
                val message = failureDetail ?: stringResource(it)
                if (service.auth.independent == null) {
                    if (!classrooms || failureExpired) {
                        CampusCouiEmptyGroup(
                            message, backdrop, stringResource(R.string.campus_action_go_school), onOpenSchoolAccount,
                        )
                    } else {
                        CampusCouiEmptyGroup(
                            message, backdrop, stringResource(R.string.campus_action_retry), ::submit,
                        )
                    }
                } else CampusCouiNoticeGroup(message, backdrop, isError = true)
            }
            if (rows?.isEmpty() == true) CampusCouiEmptyGroup(
                stringResource(if (classrooms) R.string.campus_classrooms_empty else R.string.campus_utilities_empty), backdrop,
            )
        }
        if (!rows.isNullOrEmpty()) {
            if (classrooms) {
                val labels = service.records.columns.filter { it.key.isNotEmpty() }
                    .associate { it.key to it.label?.resolve().orEmpty().trim() }
                classroomResults(rows, backdrop, labels, service.parameters, values, filters.periods, today,
                    onRoomClick = if (dayTime != null) day::open else null,
                    onAdjust = if (destination == null || building != null) null else { { adjusting = !adjusting } })
            } else items(rows) { row ->
                CampusCouiGroup(backdrop = backdrop, topSpacing = 10.dp) {
                    CampusCouiItem(title = row.title)
                    val entries = service.records.columns.mapNotNull { column ->
                        val value = row.fields[column.key] ?: return@mapNotNull null
                        column.label?.resolve().orEmpty() to value
                    }
                    val display = if (entries.size == row.details.size) entries else row.details.map { "" to it }
                    for ((label, value) in display) {
                        CampusCouiDivider()
                        if (label.isEmpty()) CampusCouiItem(title = value)
                        else CampusCouiItem(title = label, value = value)
                    }
                }
            }
        }
    }
    if (dayTime != null && day.room != null) {
        ClassroomDayDialog(day, dayTime, values, filters) { input, missing ->
            withSchoolAccount(context, pack, service) { account ->
                runtime.fetchClassroomDay(pack, account, service, input, missing, profileFields)
            }
        }
    }
}

internal fun resolveCampusQueryFailureDetail(error: Exception, expired: Boolean): String? {
    if (expired) return null
    val detail = error.message?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return detail.take(180)
}

@Composable
private fun CampusNumberRange(
    field: CampusQueryParameter,
    value: String,
    backdrop: Backdrop?,
    onChange: (String) -> Unit,
) {
    val range = value.takeIf { it.isNotEmpty() }?.let(field::parseRange)
    val choices = field.bounds.toList()
    CampusCouiDropdownItem(
        title = field.label.resolve(), summary = null, backdrop = backdrop,
        items = listOf(stringResource(R.string.campus_service_range_any)) + choices.map { it.toString() },
        selectedIndex = range?.let { choices.indexOf(it.first) + 1 } ?: 0,
        onSelectedIndexChange = { index ->
            val start = choices.getOrNull(index - 1)
            onChange(if (start == null) "" else "$start-$start")
        },
    )
    if (range != null) {
        CampusCouiDivider()
        CampusCouiDropdownItem(
            title = stringResource(R.string.campus_service_range_end), summary = null, backdrop = backdrop,
            items = (range.first..field.bounds.last).map { it.toString() },
            selectedIndex = range.last - range.first,
            onSelectedIndexChange = { onChange("${range.first}-${range.first + it}") },
        )
    }
}

@Composable
private fun CampusPeriodRange(
    label: String,
    value: String,
    periods: List<CampusTimeSlot>,
    backdrop: Backdrop?,
    onChange: (String) -> Unit,
) {
    val start = value.substringBefore('-').toIntOrNull()
    val end = value.substringAfter('-').toIntOrNull()
    val first = periods.indexOfFirst { it.number == start }
    val options = periods.map { stringResource(R.string.campus_classrooms_period, it.number, it.start, it.end) }
    CampusCouiDropdownItem(
        title = label, summary = null, backdrop = backdrop,
        items = listOf(stringResource(R.string.campus_classrooms_all_day)) + options,
        selectedIndex = first + 1, enabled = periods.isNotEmpty(),
        onSelectedIndexChange = { index ->
            val number = periods.getOrNull(index - 1)?.number
            onChange(if (number == null) "" else "$number-$number")
        },
    )
    if (first >= 0) {
        CampusCouiDivider()
        CampusCouiDropdownItem(
            title = stringResource(R.string.campus_classrooms_end), summary = null, backdrop = backdrop,
            items = options.drop(first), selectedIndex = periods.indexOfFirst { it.number == end } - first,
            onSelectedIndexChange = { onChange("$start-${periods[first + it].number}") },
        )
    }
}
