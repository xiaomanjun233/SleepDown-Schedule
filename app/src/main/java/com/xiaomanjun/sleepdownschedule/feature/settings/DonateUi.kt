package com.xiaomanjun.sleepdownschedule.feature.settings
import com.xiaomanjun.sleepdownschedule.model.AppState

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.layout.CouiPageDefaults
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList

@Composable
fun DonateSettingsScreen(
	state: AppState,
	backdrop: Backdrop?
) {
	val scope = rememberCoroutineScope()
	val remoteConfigState by SleepDownRemoteConfig.state.collectAsStateWithLifecycle()
	val donationSection = remoteConfigState.bootstrap?.donations
	LaunchedEffect(Unit) {
		SleepDownRemoteConfig.refresh(scope, force = true)
	}
    val topPadding = detailContentTopPadding()
    val rewardCode = if (appUsesDarkTheme(state.config)) R.drawable.donate_reward else R.drawable.donate_reward_light
    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        item {
            SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    stringResource(R.string.donation_support_title),
                    stringResource(R.string.donation_support_body)
                )
            }
        }
        item(key = "donation-reward-code") {
            Image(
                painter = painterResource(rewardCode),
                contentDescription = stringResource(R.string.donation_wechat_qr_desc),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = CouiPageDefaults.groupSpacing)
                    .clip(RoundedRectangle(28.dp)),
                contentScale = ContentScale.FillWidth
            )
        }
        item {
            SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    stringResource(R.string.donation_how_to_title),
                    stringResource(R.string.donation_how_to_body)
                )
            }
        }
        if (donationSection?.published == true) {
            item(key = "donation-thanks-inline") {
                DonationThanksPanel(
                    state = state,
                    backdrop = backdrop,
                    section = donationSection
                )
            }
        }
    }
}

