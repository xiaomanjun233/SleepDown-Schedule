package com.xiaomanjun.sleepdownschedule.core.legal

import android.content.res.Resources
import com.xiaomanjun.sleepdownschedule.R

internal data class PrivacyPolicySection(
    val title: String,
    val body: String,
)

/** Locale-aware legal copy. Policy text lives in Android resources so every app locale follows the same path. */
internal object SleepDownPrivacyPolicy {
    fun title(resources: Resources): String = resources.getString(R.string.privacy_title)
    fun shortTitle(resources: Resources): String = resources.getString(R.string.privacy_short_title)
    fun metaHeader(resources: Resources): String = resources.getString(R.string.privacy_meta)

    fun sections(resources: Resources): List<PrivacyPolicySection> = listOf(
        section(resources, R.string.privacy_section_1_title, R.string.privacy_section_1_body),
        section(resources, R.string.privacy_section_2_title, R.string.privacy_section_2_body),
        section(resources, R.string.privacy_section_3_title, R.string.privacy_section_3_body),
        section(resources, R.string.privacy_section_4_title, R.string.privacy_section_4_body),
        section(resources, R.string.privacy_section_5_title, R.string.privacy_section_5_body),
        section(resources, R.string.privacy_section_6_title, R.string.privacy_section_6_body),
        section(resources, R.string.privacy_section_7_title, R.string.privacy_section_7_body),
        section(resources, R.string.privacy_section_8_title, R.string.privacy_section_8_body),
        section(resources, R.string.privacy_section_9_title, R.string.privacy_section_9_body),
        section(resources, R.string.privacy_section_10_title, R.string.privacy_section_10_body),
        section(resources, R.string.privacy_section_11_title, R.string.privacy_section_11_body),
    )

    private fun section(resources: Resources, title: Int, body: Int) =
        PrivacyPolicySection(resources.getString(title), resources.getString(body))
}
