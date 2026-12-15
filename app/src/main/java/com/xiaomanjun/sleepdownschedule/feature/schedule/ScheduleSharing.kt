package com.xiaomanjun.sleepdownschedule.feature.schedule

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.xiaomanjun.sleepdownschedule.feature.importing.CloudShortCode
import com.xiaomanjun.sleepdownschedule.feature.importing.IcsScheduleCodec
import com.xiaomanjun.sleepdownschedule.feature.importing.ScheduleJsonShare
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.model.TimetableCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ScheduleShareType { SHORT_CODE, JSON, ICS }

/** Capture the selected schedule and catalog together before leaving the UI dispatcher. */
internal class ScheduleShareSource(
    private val name: String,
    private val config: ScheduleConfigEntity,
    private val periods: List<PeriodEntity>,
    private val courses: List<CourseEntity>,
    private val catalog: TimetableCatalog
) {
    suspend fun share(context: Context, type: ScheduleShareType) {
        try {
            when (type) {
                ScheduleShareType.SHORT_CODE -> {
                    Toast.makeText(context, "正在生成短口令…", Toast.LENGTH_SHORT).show()
                    val created = withContext(Dispatchers.IO) {
                        CloudShortCode.create(CloudShortCode.buildPayload(config, periods, courses, catalog))
                    }
                    shareScheduleShortCode(context, name, created.code)
                }
                ScheduleShareType.JSON -> {
                    val file = withContext(Dispatchers.IO) {
                        ScheduleJsonShare.writeShareFile(context, name, config, periods, courses, catalog)
                    }
                    shareScheduleJson(context, name, file)
                }
                ScheduleShareType.ICS -> {
                    val file = withContext(Dispatchers.IO) {
                        IcsScheduleCodec.writeShareFile(context, name, config, periods, courses, catalog)
                    }
                    shareScheduleIcs(context, name, file)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val fallback = when (type) {
                ScheduleShareType.SHORT_CODE -> "短口令生成失败"
                ScheduleShareType.JSON -> "JSON 文件生成失败"
                ScheduleShareType.ICS -> "ICS 文件生成失败"
            }
            Toast.makeText(context, error.message ?: fallback, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun shareScheduleShortCode(context: Context, scheduleName: String, code: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "$scheduleName - SleepDown 短口令")
        putExtra(
            Intent.EXTRA_TEXT,
            "SleepDown 课表短口令（15 分钟内有效，请在「口令/文件导入」中粘贴）\n${CloudShortCode.display(code)}"
        )
    }
    context.startActivity(Intent.createChooser(intent, "分享短口令"))
}

private fun shareScheduleIcs(context: Context, scheduleName: String, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/calendar"
        putExtra(Intent.EXTRA_SUBJECT, "$scheduleName - SleepDown 课表")
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("SleepDown ICS 课表", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享或保存 ICS 课表"))
}

private fun shareScheduleJson(context: Context, scheduleName: String, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_SUBJECT, "$scheduleName - SleepDown 课表 JSON")
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("SleepDown 课表 JSON", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享或保存 JSON 课表"))
}
