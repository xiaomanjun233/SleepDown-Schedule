package com.xiaomanjun.sleepdownschedule.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.xiaomanjun.sleepdownschedule.R

/**
 * Step 8 (New Users Only): Lets users choose whether to import their first timetable now or skip
 * cleanly into Home, alongside a read-only overview of SleepDown's supported import channels.
 */
@Composable
internal fun OnboardingImportSetupPage(
    title: String,
    reducedMotion: Boolean,
    wantImport: Boolean,
    onSelectWantImport: (Boolean) -> Unit,
    hasExistingCourses: Boolean,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageColors = onboardingCouiPageColors()

    OnboardingScrollableStepPage(
        step = OnboardingStep.ImportSetup,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        CouiGroup(
            title = "是否现在导入课表",
            footer = "随时也可以在进入首页后，点击右下角「+」按钮添加或导入课表",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
            topSpacing = 4.dp,
        ) {
            if (hasExistingCourses) {
                CouiItem(
                    title = {
                        CouiText(
                            text = "已导入第一张课表",
                            kind = CouiTextKind.ItemTitle,
                            color = OnboardingTokens.AccentBlue,
                        )
                    },
                    summary = {
                        CouiText(
                            text = "课程数据已就绪，可直接点击「完成设置」进入课表",
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    },
                    dark = false,
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                )
            } else {
                OnboardingRadioOptionItem(
                    title = "立即导入第一张课表",
                    badge = "推荐",
                    summary = "下一步将引导你通过教务登录、AI 识别或口令导入课表",
                    selected = wantImport,
                    onClick = { onSelectWantImport(true) },
                )
                CouiDivider(color = pageColors.divider)
                OnboardingRadioOptionItem(
                    title = "暂不导入，先进入课表",
                    badge = null,
                    summary = "先体验空白课表，稍后可从首页右下角「+」随时导入或手动添加",
                    selected = !wantImport,
                    onClick = { onSelectWantImport(false) },
                )
            }
        }

        CouiGroup(
            title = "支持多种导入方式",
            colors = pageColors,
            shape = OnboardingTokens.CardShape,
        ) {
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_school_import,
                title = "教务系统一键导入",
                summary = "支持 80+ 所高校教务系统，登录后自动同步课表与作息",
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_ai_import,
                title = "AI 智能识别导入",
                summary = "支持课表截图、PDF、Excel 与文本，自动整理节次与周次",
            )
            CouiDivider(color = pageColors.divider)
            ImportCapabilityInfoRow(
                iconRes = R.drawable.ic_share_schedule,
                title = "口令与 ICS 日历",
                summary = "兼容 SleepDown、WakeUp、星链分享口令及 ICS 文件",
            )
        }
    }
}

@Composable
private fun ImportCapabilityInfoRow(
    iconRes: Int,
    title: String,
    summary: String,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = OnboardingTokens.AccentBlue,
                modifier = Modifier.size(22.dp),
            )
        },
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = pageColors.title,
            )
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
        },
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}

@Composable
private fun OnboardingRadioOptionItem(
    title: String,
    badge: String?,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pageColors = onboardingCouiPageColors()
    CouiItem(
        modifier = Modifier.semantics {
            role = Role.RadioButton
            this.selected = selected
            contentDescription = title
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .clip(CouiCapsuleShape)
                            .background(OnboardingTokens.AccentBlue.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        BasicText(
                            text = badge,
                            style = rememberCouiTextStyle(CouiTextKind.GroupFooter).copy(
                                color = OnboardingTokens.AccentBlue,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        },
        summary = {
            CouiText(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = pageColors.summary,
            )
        },
        trailing = {
            RadioButton(
                selected = selected,
                colors = CouiRadioButtonDefaults.colors(OnboardingTokens.AccentBlue, dark = false),
            )
        },
        onClick = onClick,
        dark = false,
        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
    )
}
