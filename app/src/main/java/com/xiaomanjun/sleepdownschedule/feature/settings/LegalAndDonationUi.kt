package com.xiaomanjun.sleepdownschedule.feature.settings
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.AppState

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.legal.SleepDownPrivacyPolicy
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import java.math.BigDecimal

@Composable
fun PrivacyPolicySettingsScreen(state: AppState, backdrop: Backdrop?) {
    val resources = LocalContext.current.resources
    val sections = androidx.compose.runtime.remember(resources) { SleepDownPrivacyPolicy.sections(resources) }
    SleepDownSecondaryPageList(
        modifier = Modifier.fillMaxSize(),
        contentTopPadding = detailContentTopPadding(),
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        item(key = "privacy-meta") {
            SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    SleepDownPrivacyPolicy.title(resources),
                    SleepDownPrivacyPolicy.metaHeader(resources)
                )
            }
        }
        sections.forEachIndexed { index, section ->
            item(key = "privacy-section-$index") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsInfoRow(section.title, section.body)
                }
            }
        }
    }
}

internal fun RemoteDonationEntry.formattedAmount(): String {
    val number = BigDecimal.valueOf(amountCents, 2).toPlainString()
    return when (currency) {
        "CNY" -> "¥$number"
		"USD" -> "\$$number"
        "EUR" -> "€$number"
        else -> "$currency $number"
    }
}

@Composable
fun DonationThanksPanel(
	state: AppState,
	backdrop: Backdrop?,
	section: RemoteDonationSection
) {
	val resources = LocalContext.current.resources
	val entries = section.entries.filter(RemoteDonationEntry::enabled).sortedBy { it.displayOrder }
	SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
		SettingsInfoRow(
			section.title.ifBlank { resources.getString(R.string.donation_thanks) },
			section.message.ifBlank { resources.getString(R.string.donation_thanks_message) }
		)
		if (entries.isNotEmpty()) DonationPodium(entries.take(3))
		if (entries.size > 3) {
		Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
			Text("ID", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			Text(resources.getString(R.string.donation_amount), modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
		entries.drop(3).forEach { item ->
			SettingsDivider()
			Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp)) {
				Text(item.supporterId, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
				Text(item.formattedAmount(), modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
			}
		}
		}
		if (entries.isEmpty()) {
			SettingsDivider()
			Text(resources.getString(R.string.donation_empty), modifier = Modifier.fillMaxWidth().padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
    }
}
