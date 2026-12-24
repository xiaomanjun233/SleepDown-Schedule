package com.xiaomanjun.sleepdownschedule.core.locale

import android.app.LocaleManager
import android.content.Context
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.R
import java.util.Locale

internal enum class AppLanguage(val tag: String) {
    System(""), Chinese("zh-CN"), English("en");

    fun label(context: Context): String = when (this) {
        System -> context.getString(R.string.language_system)
        Chinese -> context.getString(R.string.language_chinese)
        English -> context.getString(R.string.language_english)
    }

    companion object {
        private const val KEY = "language_tag"

        private fun preferences(context: Context) =
            context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

        fun current(context: Context): AppLanguage {
            val language = if (Build.VERSION.SDK_INT >= 33) {
                checkNotNull(context.getSystemService(LocaleManager::class.java)).applicationLocales[0]?.language
            } else {
                preferences(context).getString(KEY, null)?.substringBefore('-')
            }
            return when (language) {
                "en" -> English
                "zh" -> Chinese
                else -> System
            }
        }

        fun select(context: Context, choice: AppLanguage) {
            if (current(context) == choice) return
            if (Build.VERSION.SDK_INT >= 33) {
                checkNotNull(context.getSystemService(LocaleManager::class.java)).applicationLocales =
                    LocaleList.forLanguageTags(choice.tag)
            } else {
                preferences(context).edit().putString(KEY, choice.tag).apply()
                context.findActivity()?.recreate()
            }
        }

    }
}

// The platform applies and persists the selection on Android 13 and later.
// On older devices apply only the locale override, keeping other configuration changes live.
abstract class LocalizedActivity : ComponentActivity() {
    private var applied = AppLanguage.System

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        if (Build.VERSION.SDK_INT < 33) {
            applied = AppLanguage.current(newBase)
            if (applied != AppLanguage.System) {
                applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(applied.tag)) })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // A settings activity may have changed the selection while this one was stopped.
        if (Build.VERSION.SDK_INT < 33 && applied != AppLanguage.current(this)) recreate()
    }
}

internal class LanguageSelection(private val context: Context) {
    val labels = AppLanguage.entries.map { it.label(context) }
    var selected by mutableStateOf(AppLanguage.current(context))
        private set

    fun select(index: Int) {
        val choice = AppLanguage.entries[index]
        AppLanguage.select(context, choice)
        // Switching to the same language as the system may not recreate the activity.
        selected = choice
    }
}

@Composable
internal fun rememberLanguageSelection(): LanguageSelection {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current.locales) { LanguageSelection(context) }
}
