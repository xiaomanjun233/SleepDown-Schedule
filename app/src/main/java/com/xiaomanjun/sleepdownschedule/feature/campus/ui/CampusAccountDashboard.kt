package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.campus.account.CampusAccountOverview
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusDashboardRefresh
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableFrequency
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshFrequency
import com.xiaomanjun.sleepdownschedule.ui.designsystem.ControlNameDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

@Composable
internal fun CampusAccountDashboard(
    account: CampusAccountOverview,
    avatarBitmap: Bitmap?,
    sharedPackAvailable: Boolean,
    dialogConfig: ScheduleConfigEntity,
    backdrop: Backdrop?,
    notice: AccountNotice?,
    signingOut: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onNicknameChange: (String) -> Unit,
    onAvatarChange: (String?) -> Unit,
    onFrequencyChange: (Int) -> Unit,
    onEditCredentials: () -> Unit,
    onSwitchSchool: () -> Unit,
    onOpenTimetableUpdate: () -> Unit,
    onOpenRecords: (String) -> Unit,
    onConfirmSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val pack = account.pack
    val autoRefresh = account.linkedSchool
    val packConfigured = account.configured
    val customNickname = account.nickname
    val resolvedAvatarPath = account.avatarPath
    var confirmingSignOut by remember(account.bindingId) { mutableStateOf(false) }
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cropVisible by rememberSaveable { mutableStateOf(false) }
    var showAvatarOptions by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }

    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            cropUri = uri.toString()
            cropVisible = true
        }
    }

    val embeddedInSettings = LocalCampusEmbeddedSettings.current
    val packSupportsTimetable = pack?.timetableCapability() != null
    val schoolName = pack?.name?.resolve() ?: autoRefresh?.schoolName.orEmpty()
    val statusLine = when {
        pack != null && packConfigured -> stringResource(R.string.campus_account_signed_in)
        pack != null -> stringResource(R.string.campus_account_pending_config)
        autoRefresh != null -> autoRefresh.connection.localizedLabel(context.resources)
        else -> ""
    }
    val frequencyLabel = when {
        pack != null -> when (CampusTimetableFrequency.selectedIndex(account.intervalHours)) {
            1 -> stringResource(R.string.settings_detail_daily)
            2 -> stringResource(R.string.settings_detail_weekly)
            else -> stringResource(R.string.settings_detail_never)
        }
        autoRefresh != null -> when (AutoRefreshFrequency.selectedIndex(autoRefresh.automatic, autoRefresh.frequencyMinutes)) {
            1 -> stringResource(R.string.settings_detail_daily)
            2 -> stringResource(R.string.settings_detail_weekly)
            else -> stringResource(R.string.settings_detail_never)
        }
        else -> ""
    }

    val sideInset = LocalCampusSecondaryHorizontalInset.current
    val embedded = LocalCampusEmbeddedSettings.current
    val columnModifier = if (!embedded && sideInset > 0.dp) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = columnModifier
                .pageVerticalScroll(rememberScrollState())
                .padding(start = sideInset, end = sideInset, top = topPadding, bottom = bottomPadding),
        ) {
            notice?.let { message ->
                CampusCouiNoticeGroup(
                    text = message.text,
                    backdrop = backdrop,
                    isError = message.error,
                    isSuccess = !message.error,
                )
            }

            CampusCouiGroup(backdrop = backdrop, topSpacing = 8.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier.size(76.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(CampusControlTokens.AccentSchool.copy(alpha = 0.16f))
                                .clickable(role = Role.Button) { avatarLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = avatarBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = stringResource(R.string.campus_profile_avatar_desc),
                                    tint = CampusControlTokens.AccentSchool,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (LocalCampusEmbeddedSettings.current) MaterialTheme.colorScheme.surface
                                    else Color(0xE638383C)
                                )
                                .border(1.dp, CouiTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(role = Role.Button) { avatarLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.campus_profile_avatar_title),
                                tint = CouiTheme.colorScheme.onSurface,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    CouiText(
                        text = customNickname.ifBlank { schoolName },
                        kind = CouiTextKind.TopBar,
                        color = CouiTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (customNickname.isNotBlank() && schoolName.isNotBlank()) {
                            if (statusLine.isNotBlank()) "$schoolName · $statusLine" else schoolName
                        } else statusLine,
                        color = CouiTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            CampusCouiGroup(backdrop = backdrop) {
                CampusCouiItem(
                    title = stringResource(R.string.campus_profile_nickname_title),
                    value = customNickname.ifBlank { stringResource(R.string.campus_profile_not_set) },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            CouiText(
                                text = customNickname.ifBlank { stringResource(R.string.campus_profile_not_set) },
                                kind = CouiTextKind.ItemValue,
                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        }
                    },
                    onClick = {
                        showNicknameDialog = true
                    },
                )
                CampusCouiDivider()
                CampusCouiItem(
                    title = stringResource(R.string.campus_profile_avatar_title),
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            CouiText(
                                text = stringResource(
                                    if (resolvedAvatarPath != null) R.string.campus_profile_avatar_set
                                    else R.string.campus_profile_not_set
                                ),
                                kind = CouiTextKind.ItemValue,
                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        }
                    },
                    onClick = {
                        if (resolvedAvatarPath != null) showAvatarOptions = true
                        else avatarLauncher.launch("image/*")
                    },
                )
                CampusCouiDivider()
                if (pack != null) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_account_edit_credentials),
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        },
                        onClick = onEditCredentials,
                    )
                    CampusCouiDivider()
                    if (CampusDashboardRefresh.hasRecords(pack) || packSupportsTimetable) {
                        val hasRecords = CampusDashboardRefresh.hasRecords(pack)
                        CampusCouiDropdownItem(
                            title = stringResource(R.string.settings_detail_auto_refresh),
                            summary = stringResource(
                                when {
                                    hasRecords && packSupportsTimetable -> R.string.campus_unified_refresh_summary
                                    packSupportsTimetable -> R.string.settings_detail_auto_refresh_summary
                                    else -> R.string.campus_records_refresh_summary
                                }
                            ),
                            items = listOf(
                                stringResource(R.string.settings_detail_never),
                                stringResource(R.string.settings_detail_daily),
                                stringResource(R.string.settings_detail_weekly),
                            ),
                            selectedIndex = CampusTimetableFrequency.selectedIndex(account.intervalHours),
                            enabled = packConfigured,
                            backdrop = backdrop,
                            config = dialogConfig,
                            onSelectedIndexChange = onFrequencyChange,
                        )
                        CampusCouiDivider()
                    }
                    for (spec in pack.additionalRecords()) {
                        CampusCouiItem(
                            title = spec.action.resolve(),
                            enabled = packConfigured,
                            onClick = { onOpenRecords(spec.id) },
                        )
                        CampusCouiDivider()
                    }
                } else if (autoRefresh != null && sharedPackAvailable) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_account_shared_login),
                        summary = autoRefresh.schoolName,
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        },
                        onClick = onEditCredentials,
                    )
                    CampusCouiDivider()
                }
                CampusCouiItem(
                    title = stringResource(R.string.campus_account_switch_school),
                    trailing = {
                        Icon(
                            imageVector = CouiIcons.Next,
                            contentDescription = null,
                            tint = CouiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(width = 12.dp, height = 24.dp),
                        )
                    },
                    onClick = onSwitchSchool,
                )
            }

            if (embeddedInSettings && ((pack != null && packSupportsTimetable) || autoRefresh != null)) {
                CampusCouiGroup(backdrop = backdrop) {
                    CampusCouiItem(
                        title = stringResource(R.string.campus_service_update),
                        summary = if (pack != null) null else stringResource(R.string.settings_detail_auto_refresh),
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                if (frequencyLabel.isNotBlank()) {
                                    CouiText(
                                        text = frequencyLabel,
                                        kind = CouiTextKind.ItemValue,
                                        color = CouiTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = CouiIcons.Next,
                                    contentDescription = null,
                                    tint = CouiTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(width = 12.dp, height = 24.dp),
                                )
                            }
                        },
                        onClick = onOpenTimetableUpdate,
                    )
                }
            }

            CampusCouiActionBar {
                if (confirmingSignOut) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CampusCouiButton(
                            text = stringResource(R.string.campus_action_cancel),
                            onClick = { confirmingSignOut = false },
                            primary = false,
                            modifier = Modifier.weight(1f),
                        )
                        CampusCouiButton(
                            text = stringResource(R.string.campus_account_sign_out_confirm),
                            onClick = {
                                confirmingSignOut = false
                                onConfirmSignOut()
                            },
                            primary = false,
                            destructive = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    CampusCouiButton(
                        text = stringResource(R.string.campus_account_sign_out),
                        onClick = { confirmingSignOut = true },
                        loading = signingOut,
                        primary = false,
                        destructive = true,
                    )
                }
            }
        }
    }

    if (showNicknameDialog) {
        ControlNameDialog(
            title = stringResource(R.string.campus_profile_nickname_title),
            initialName = customNickname,
            dark = if (embeddedInSettings) CouiTheme.isDark else appUsesDarkTheme(dialogConfig),
            maxLength = 24,
            placeholder = stringResource(R.string.campus_profile_nickname_hint),
            message = stringResource(R.string.campus_profile_nickname_dialog_message),
            requireNonBlank = false,
            onDismiss = { showNicknameDialog = false },
            onConfirm = { draft ->
                onNicknameChange(draft)
                showNicknameDialog = false
            },
        )
    }

    if (showAvatarOptions) {
        LiquidAlertDialog(
            title = stringResource(R.string.campus_profile_avatar_title),
            message = stringResource(R.string.campus_profile_avatar_dialog_message),
            actions = listOf(
                LiquidAlertAction(
                    label = stringResource(R.string.campus_profile_avatar_choose),
                    style = LiquidAlertActionStyle.Primary,
                    onClick = {
                        showAvatarOptions = false
                        avatarLauncher.launch("image/*")
                    },
                ),
                LiquidAlertAction(
                    label = stringResource(R.string.campus_profile_avatar_reset),
                    style = LiquidAlertActionStyle.Destructive,
                    onClick = {
                        onAvatarChange(null)
                        showAvatarOptions = false
                    },
                ),
                LiquidAlertAction(
                    label = stringResource(R.string.campus_action_cancel),
                    style = LiquidAlertActionStyle.Cancel,
                    onClick = { showAvatarOptions = false },
                ),
            ),
            config = dialogConfig,
            onDismissRequest = { showAvatarOptions = false },
        )
    }

    cropUri?.let { uriString ->
        CampusAvatarCropDialog(
            uri = Uri.parse(uriString),
            show = cropVisible,
            config = dialogConfig,
            onDismiss = { cropVisible = false },
            onDismissFinished = { cropUri = null },
            onSaved = { newPath ->
                onAvatarChange(newPath)
                cropVisible = false
            },
        )
    }
}
